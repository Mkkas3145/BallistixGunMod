package com.ballistic.client;

import com.ballistic.Ballistic;
import com.ballistic.ModSounds;
import com.ballistic.gun.GunFire;
import net.minecraft.client.Minecraft;
import com.ballistic.client.sound.FilteredSound;
import com.ballistic.client.sound.GunshotFilter;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 남이 쏜 총성. 거리에 따라 크기만 줄지 않고 소리 자체가 달라진다. 소리 파일은 가까이서 녹음한 것 하나를 그대로 쓴다.
 * <ul>
 * <li><b>음색</b>: 공기는 높은 소리를 먼저 먹는다. 가까이서는 "탕!" 하고 날카롭던 총성이 멀리서는 높은 소리가 다 빠진 "툭" 이 된다.
 * 소리가 재생되는 순간, 소리 데이터를 주파수마다 그 거리에서 줄어드는 만큼 걸러서 낸다 (GunshotFilter, AirAbsorption).</li>
 * <li><b>지연</b>: 소리는 초속 343m 로 온다. 멀리서 쏜 총성은 그만큼 늦게 들린다 (600블록이면 약 1.7초).
 * 탄은 그보다 훨씬 빠르므로, 먼 곳에서 쏜 탄은 총성보다 먼저 도착한다.</li>
 * <li><b>크기</b>: 멀수록 작아지되, 들리는 거리의 끝에서 완전히 사라진다. 보통 총성은 600블록, 소음기를 단 총성은 150블록.</li>
 * <li><b>간격</b>: 쏜 사람은 실제 시간 간격으로 쏘지만, 그 소식은 서버의 틱(초에 20번)에 묶여서 온다. 온 대로 틀면 연사가
 * 50ms 눈금에 맞춰 뭉쳐 들린다 (두 발이 겹치거나 사이가 들쭉날쭉하다). 그래서 쏜 사람마다 앞의 총성이 난 시각을 기억해 두고,
 * 다음 총성은 그 총의 연사 간격만큼 뒤에 낸다 (그보다 늦게 왔으면 온 대로 낸다). 연사의 첫 발 뒤로는 간격이 고르다.
 * 소리는 틱이 아니라 화면을 그릴 때마다 실제 시각을 보고 튼다 (frame).</li>
 * </ul>
 * 소리는 쏜 자리에서 나므로 방향은 그대로 느껴진다.
 */
public final class DistantGunshot {
	/** 음속 (블록/초). */
	private static final double SPEED_OF_SOUND = 343.0;
	/** 크기가 줄어드는 빠르기: 크기 = (1 + 거리 / REFERENCE) ^ -FALLOFF. 실제(거리에 반비례)보다 완만하다: 게임에서 들려야 하므로. */
	private static final float REFERENCE = 24.0F;
	private static final float FALLOFF = 0.6F;
	private static final float SUPPRESSED_REFERENCE = 12.0F;
	private static final float SUPPRESSED_FALLOFF = 0.8F;
	/** 들리는 거리의 끝에서 이 비율만큼의 구간에 걸쳐 완전히 사라진다. */
	private static final float FADE_SHARE = 0.15F;

	/** 간격을 맞추느라 총성을 늦출 수 있는 가장 긴 시간 (나노초). 소식이 한꺼번에 몰려 와도 이보다 뒤로는 밀리지 않는다. */
	private static final long MAX_HOLD_NANOS = 250_000_000L;

	/** 할 일(총성, 총구 불빛, 쏘는 자세)과 그 시각. */
	private record Pending(Runnable action, long nanos) {
	}

	private static final java.util.ArrayList<Pending> PENDING = new java.util.ArrayList<>();
	/** 쏜 사람(엔티티 번호)마다, 마지막 총성이 총구에서 난 것으로 친 시각 (나노초). */
	private static final java.util.HashMap<Integer, Long> LAST_SHOT = new java.util.HashMap<>();

	private DistantGunshot() {
	}

	/** nanos 가 되면 action 을 한다 (이미 지났으면 지금 한다). 총구 불빛과 쏘는 자세도 총성과 같은 간격으로 나오게 여기에 맡긴다. */
	public static void at(long nanos, Runnable action) {
		if (nanos <= System.nanoTime()) {
			action.run();
		} else {
			PENDING.add(new Pending(action, nanos));
		}
	}

	/**
	 * shooter 가 gun 으로 방금 쏜 발이 총구에서 난 시각 (나노초): 앞의 발에서 연사 간격만큼 뒤. 그보다 늦게 왔으면 지금이다.
	 * 한 발에 한 번만 부른다 (부를 때마다 그 발을 마지막 발로 기억한다).
	 */
	public static long shotNanos(int shooter, Identifier gun) {
		long now = System.nanoTime();
		long shot = now;
		float perTick = com.ballistic.gun.GunStats.get(new net.minecraft.world.item.ItemStack(
				net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(gun))).map(com.ballistic.gun.GunStats::shotsPerTick).orElse(0.0F);
		Long last = LAST_SHOT.get(shooter);
		if (last != null && perTick > 0.0F) {
			long interval = (long) (50_000_000.0 / perTick);
			shot = Math.clamp(last + interval, now, now + MAX_HOLD_NANOS);
		}
		if (LAST_SHOT.size() > 256) {
			LAST_SHOT.clear();
		}
		LAST_SHOT.put(shooter, shot);
		return shot;
	}

	/** 화면을 그릴 때마다: 때가 된 일을 한다. */
	public static void frame(Minecraft minecraft) {
		if (PENDING.isEmpty()) {
			return;
		}
		if (minecraft.level == null) {
			PENDING.clear();
			LAST_SHOT.clear();
			return;
		}
		long now = System.nanoTime();
		for (java.util.Iterator<Pending> iterator = PENDING.iterator(); iterator.hasNext();) {
			Pending pending = iterator.next();
			if (now >= pending.nanos()) {
				iterator.remove();
				pending.action().run();
			}
		}
	}

	/** from 에서 gun 을 shot (shotNanos) 에 쐈다. 듣는 사람까지의 거리에 맞는 총성을 낸다. */
	public static void play(Minecraft minecraft, Vec3 from, Identifier gun, boolean suppressed, long shot) {
		if (minecraft.level == null || minecraft.player == null || !gun.getNamespace().equals(Ballistic.MOD_ID)) {
			return;
		}
		Identifier sound = Ballistic.id("gun." + gun.getPath() + (suppressed ? ".fire_suppressed" : ".fire"));
		float reach = (float) (suppressed ? GunFire.SUPPRESSED_GUNSHOT_DISTANCE : GunFire.GUNSHOT_DISTANCE);
		carry(minecraft, sound, from, shot, reach, suppressed, false);
	}

	public static void blast(Minecraft minecraft, Vec3 from) {
		if (minecraft.level == null || minecraft.player == null) return;
		carry(minecraft, ModSounds.GRENADE_BLAST.location(), from, System.nanoTime(), ModSounds.BLAST_RANGE, false, true);
	}

	private static void carry(Minecraft minecraft, Identifier id, Vec3 from, long shot, float reach, boolean suppressed, boolean blast) {
		float distance = (float) minecraft.gameRenderer.mainCamera().position().distanceTo(from);
		if (distance > reach) return;
		float volume = (float) Math.pow(1.0F + distance / (suppressed ? SUPPRESSED_REFERENCE : REFERENCE),
				-(suppressed ? SUPPRESSED_FALLOFF : FALLOFF));
		float pitch = 1;
		if (blast) {
			// Keep the low rumble audible right up to the server's listening radius.
			GunshotFilter.prepareBlast(distance);
		} else {
			volume *= Math.clamp((reach - distance) / (reach * FADE_SHARE), 0.0F, 1.0F);
			if (volume < 0.003F) return;
			pitch = 0.97F + minecraft.player.getRandom().nextFloat() * 0.06F;
		}
		var world = minecraft.level;
		var sound = new FilteredSound(id, SoundSource.PLAYERS, Math.min(volume, 1.0F), pitch, from.x, from.y, from.z, distance);
		long due = shot + (long) (distance / SPEED_OF_SOUND * 1.0E9);
		at(due, () -> {
			if (minecraft.level == world) minecraft.getSoundManager().play(sound);
		});
	}
}
