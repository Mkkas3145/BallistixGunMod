package com.ballistic.client.sound;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import javax.sound.sampled.AudioFormat;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.audio.SoundBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * 소리가 재생되려는 순간, 소리 데이터를 "이 거리를 지나온 소리"로 걸러서 내준다. 소리 파일은 가까이서 녹음한 것 하나뿐이다.
 * <p>
 * 거르는 법: 소리를 주파수 성분으로 나누고(FFT), 주파수마다 그 거리에서 줄어드는 양(AirAbsorption.loss)을 곱한 다음 다시 합친다.
 * 소리 엔진에 딸린 필터 하나로 고음만 완만히 깎는 것과 달리, 주파수마다 계산된 만큼 정확히 줄어든다. 그래서 멀리서는 높은 소리가
 * 거의 다 사라진다. 그다음 파열음과 그 뒤의 작은 소리를 가려서, 멀수록 파열음만 남긴다 (burstOnly). 그래서 멀리서는
 * 낮고 짧은 "툭" 만 들린다.
 * <p>
 * 총성은 초에 열 발 넘게 날 수 있으므로, 거리를 6% 간격으로 나눠 한 번 거른 것은 잠깐 기억해 둔다 (같은 사람이 같은 자리에서
 * 연사하면 한 번만 거른다). 6% 차이는 귀로 구별되지 않는다. 기억해 둔 것이 많아지면 오래 안 쓴 것부터 버린다.
 */
public final class GunshotFilter {
	/** 이보다 가까우면 거르지 않는다 (블록). */
	private static final float NEAR = 4.0F;
	private static final Identifier BLAST = Ballistic.id("sounds/grenade/blast.ogg");
	/** 거리를 나누는 간격 (배수). */
	private static final double STEP = 1.06;
	/** 기억해 두는 거른 소리의 수. */
	private static final int KEEP = 96;
	/** 버린 소리의 엔진 쪽 버퍼를 지우기까지 기다리는 시간. 그 소리가 아직 나고 있을 수 있다. */
	private static final long RELEASE_AFTER_NANOS = 6_000_000_000L;
	/** 거른 소리의 꼭대기 크기 (원본의 꼭대기에 대한 비율). 크기는 거리에 따라 부르는 쪽이 정하므로 여기서는 맞춰만 둔다. */
	private static final double PEAK = 0.8;
	/** 파열음: 꼭대기를 지나 이 시간(초) 동안은 온전히 파열음이고, 그 뒤 이 시간(초)마다 약 1/3 로 잦아든다. */
	private static final float BURST_HOLD = 0.012F;
	private static final float BURST_FADE = 0.030F;
	/** 파열음이 아닌 나머지(울림과 잔향)는 이 거리(블록)까지는 그대로이고, 그 뒤로 (거리의 비)^-REST_FALLOFF 로 작아진다. */
	private static final double REST_FULL_AT = 10.0;
	private static final double REST_FALLOFF = 0.9;

	private record Source(float[] samples, AudioFormat format, float peak) {
	}

	private record Key(Identifier path, int bucket) {
	}

	private record Retired(SoundBuffer buffer, long nanos) {
	}

	private static final Map<Identifier, CompletableFuture<Source>> SOURCES = new ConcurrentHashMap<>();
	/** 거른 소리들 (가장 최근에 쓴 것이 맨 뒤). 메인 스레드에서만 만진다. */
	private static final LinkedHashMap<Key, CompletableFuture<SoundBuffer>> FILTERED = new LinkedHashMap<>(64, 0.75F, true);
	private static final ArrayDeque<Retired> RETIRED = new ArrayDeque<>();

	private GunshotFilter() {
	}

	/**
	 * path 의 소리를 distance 만큼 지나온 소리로 걸러 낸 버퍼. 거를 수 없으면 (모노 16비트가 아닌 소리 등) original 을 그대로 쓴다.
	 * soundThread 는 엔진 쪽 버퍼를 지울 때 쓴다 (버퍼는 소리 스레드에서만 지울 수 있다).
	 */
	public static CompletableFuture<SoundBuffer> buffer(Identifier path, float distance, CompletableFuture<SoundBuffer> original,
			Executor soundThread) {
		if (distance < NEAR) {
			return original;
		}
		release(soundThread);
		return filtered(path, distance).exceptionallyCompose(error -> {
			Ballistic.LOGGER.warn("Could not filter {} for distance, playing it as it is", path, error);
			return original;
		});
	}

	// Use the propagation delay to decode and filter the long explosion sample.
	public static void prepareBlast(float distance) {
		if (distance >= NEAR) filtered(BLAST, distance);
	}

	private static CompletableFuture<SoundBuffer> filtered(Identifier path, float distance) {
		int bucket = (int) Math.round(Math.log(distance) / Math.log(STEP));
		Key key = new Key(path, bucket);
		CompletableFuture<SoundBuffer> cached = FILTERED.get(key);
		if (cached != null && !cached.isCompletedExceptionally()) {
			return cached;
		}
		double heard = Math.pow(STEP, bucket);
		CompletableFuture<SoundBuffer> made = SOURCES.computeIfAbsent(path, GunshotFilter::decode)
				.thenApplyAsync(source -> carried(source, heard, path.equals(BLAST)), Util.nonCriticalIoPool());
		FILTERED.put(key, made);
		// 많아지면 오래 안 쓴 것부터 버린다. 엔진 쪽 버퍼는 그 소리가 끝났을 만큼 기다렸다가 지운다
		Iterator<CompletableFuture<SoundBuffer>> oldest = FILTERED.values().iterator();
		while (FILTERED.size() > KEEP && oldest.hasNext()) {
			CompletableFuture<SoundBuffer> dropped = oldest.next();
			oldest.remove();
			if (dropped.isDone() && !dropped.isCompletedExceptionally()) {
				RETIRED.add(new Retired(dropped.join(), System.nanoTime()));
			}
		}
		return made;
	}

	/** 리소스를 다시 불러올 때: 기억해 둔 것을 모두 버린다. */
	public static void clear(Executor soundThread) {
		for (CompletableFuture<SoundBuffer> buffer : FILTERED.values()) {
			if (buffer.isDone() && !buffer.isCompletedExceptionally()) {
				RETIRED.add(new Retired(buffer.join(), System.nanoTime() - RELEASE_AFTER_NANOS));
			}
		}
		FILTERED.clear();
		SOURCES.clear();
		release(soundThread);
	}

	private static void release(Executor soundThread) {
		long now = System.nanoTime();
		while (!RETIRED.isEmpty() && now - RETIRED.peek().nanos() >= RELEASE_AFTER_NANOS) {
			SoundBuffer buffer = RETIRED.poll().buffer();
			soundThread.execute(buffer::discardAlBuffer);
		}
	}

	/** 소리 파일을 풀어 표본들로 만든다. */
	private static CompletableFuture<Source> decode(Identifier path) {
		return CompletableFuture.supplyAsync(() -> {
			try (InputStream in = Minecraft.getInstance().getResourceManager().open(path);
					JOrbisAudioStream stream = new JOrbisAudioStream(in)) {
				AudioFormat format = stream.getFormat();
				if (format.getChannels() != 1 || format.getSampleSizeInBits() != 16) {
					throw new IllegalStateException("only mono 16-bit sounds can be filtered: " + format);
				}
				ByteBuffer data = stream.readAll().order(format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
				float[] samples = new float[data.remaining() / 2];
				float peak = 0.0F;
				for (int i = 0; i < samples.length; i++) {
					samples[i] = data.getShort() / 32768.0F;
					peak = Math.max(peak, Math.abs(samples[i]));
				}
				return new Source(samples, format, peak);
			} catch (Exception e) {
				throw new CompletionException(e);
			}
		}, Util.nonCriticalIoPool());
	}

	/** source 가 distance 만큼 지나온 뒤의 소리. */
	private static SoundBuffer carried(Source source, double distance, boolean blast) {
		float[] samples = source.samples();
		int size = Integer.highestOneBit(Math.max(samples.length - 1, 1)) << 1;
		double[] real = new double[size];
		double[] imaginary = new double[size];
		for (int i = 0; i < samples.length; i++) {
			real[i] = samples[i];
		}
		transform(real, imaginary, false);
		// 주파수마다 그 거리에서 줄어드는 만큼 곱한다. 위쪽 절반은 아래쪽 절반의 거울이다
		double binHz = source.format().getSampleRate() / size;
		for (int i = 0; i <= size / 2; i++) {
			double gain = Math.pow(10.0, -AirAbsorption.loss(i * binHz, distance) / 20.0);
			real[i] *= gain;
			imaginary[i] *= gain;
			if (i > 0 && i < size / 2) {
				real[size - i] *= gain;
				imaginary[size - i] *= gain;
			}
		}
		transform(real, imaginary, true);
		double peak = 0.0;
		for (int i = 0; i < samples.length; i++) {
			peak = Math.max(peak, Math.abs(real[i]));
		}
		// Keep the explosion tail. Only gunshots use the short transient envelope.
		if (!blast) burstOnly(real, samples.length, peak, source.format().getSampleRate(), distance);
		double scale = peak > 1.0E-9 ? source.peak() * (blast ? 1 : PEAK) / peak : 1.0;
		ByteBuffer out = ByteBuffer.allocateDirect(samples.length * 2).order(ByteOrder.nativeOrder());
		boolean swap = source.format().isBigEndian() != (ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
		for (int i = 0; i < samples.length; i++) {
			short value = (short) Math.clamp(Math.round(real[i] * scale * 32767.0), -32768, 32767);
			out.putShort(swap ? Short.reverseBytes(value) : value);
		}
		out.flip();
		return new SoundBuffer(out, source.format());
	}

	/**
	 * 멀수록 파열음만 남긴다. 총성은 맨 앞의 짧고 큰 파열음과, 그 뒤로 길게 이어지는 작은 소리(울림과 잔향)로 되어 있다.
	 * 멀어지면 둘 다 같은 만큼 작아지는데, 작은 쪽이 먼저 들리지 않게 된다. 그래서 멀리서는 파열음만 "툭" 하고 들린다.
	 * <p>
	 * 파형을 둘로 나눈다. 가장 큰 꼭대기를 찾아 그 둘레를 파열음으로 친다: 꼭대기 바로 앞에서 시작해, 꼭대기를 지나 BURST_HOLD 동안은
	 * 온전히, 그 뒤로는 BURST_FADE 의 빠르기로 잦아드는 몫이 파열음이고, 남은 몫이 나머지다. 두 몫을 더하면 원래 파형이 된다.
	 * 나머지에는 거리에 따라 정해지는 값 하나를 통째로 곱한다 (가까우면 그대로, 멀수록 작게).
	 * <p>
	 * 그 순간의 크기를 보고 누르는 방식(작으면 누른다)은 쓰지 않는다. 잔향이 기준을 넘나드는 자리마다 소리가 갑자기 꺼지거나
	 * 되살아나기 때문이다. 여기서는 곱하는 값이 꼭대기 뒤로 한 번, 매끄럽게 내려갈 뿐이라 중간에 튀는 곳이 없다.
	 */
	private static void burstOnly(double[] wave, int length, double peak, float rate, double distance) {
		if (peak <= 1.0E-9) {
			return;
		}
		double rest = Math.pow(REST_FULL_AT / Math.max(distance, REST_FULL_AT), REST_FALLOFF);     // 나머지에 곱하는 값
		int top = 0;
		for (int i = 1; i < length; i++) {
			if (Math.abs(wave[i]) > Math.abs(wave[top])) {
				top = i;
			}
		}
		int hold = top + Math.round(rate * BURST_HOLD);
		double fade = rate * BURST_FADE;
		for (int i = hold; i < length; i++) {
			double burst = Math.exp(-(i - hold) / fade);              // 이 표본에서 파열음의 몫 (꼭대기 앞은 모두 1)
			wave[i] *= burst + (1.0 - burst) * rest;
		}
	}

	/** 고속 푸리에 변환 (길이는 2의 거듭제곱). inverse 면 역변환. */
	private static void transform(double[] real, double[] imaginary, boolean inverse) {
		int n = real.length;
		for (int i = 1, j = 0; i < n; i++) {
			int bit = n >> 1;
			for (; (j & bit) != 0; bit >>= 1) {
				j ^= bit;
			}
			j ^= bit;
			if (i < j) {
				double t = real[i];
				real[i] = real[j];
				real[j] = t;
				t = imaginary[i];
				imaginary[i] = imaginary[j];
				imaginary[j] = t;
			}
		}
		for (int length = 2; length <= n; length <<= 1) {
			double angle = 2.0 * Math.PI / length * (inverse ? 1.0 : -1.0);
			double stepReal = Math.cos(angle);
			double stepImaginary = Math.sin(angle);
			for (int start = 0; start < n; start += length) {
				double wReal = 1.0;
				double wImaginary = 0.0;
				for (int k = 0; k < length / 2; k++) {
					int a = start + k;
					int b = a + length / 2;
					double xReal = real[b] * wReal - imaginary[b] * wImaginary;
					double xImaginary = real[b] * wImaginary + imaginary[b] * wReal;
					real[b] = real[a] - xReal;
					imaginary[b] = imaginary[a] - xImaginary;
					real[a] += xReal;
					imaginary[a] += xImaginary;
					double next = wReal * stepReal - wImaginary * stepImaginary;
					wImaginary = wReal * stepImaginary + wImaginary * stepReal;
					wReal = next;
				}
			}
		}
		if (inverse) {
			for (int i = 0; i < n; i++) {
				real[i] /= n;
				imaginary[i] /= n;
			}
		}
	}
}
