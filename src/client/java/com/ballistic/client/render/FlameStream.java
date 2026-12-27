package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModSounds;
import com.ballistic.gun.FlamePuff;
import com.ballistic.gun.Flamethrower;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * 화염 방사기의 불줄기를 날리고 그린다. 파티클을 쓰지 않는다: 줄기의 마디(FlamePuff)를 이은 관 속의 불과 연기를
 * 화면 공간에서 직접 그린다 (shaders/core/flame_stream.fsh). 불빛이 주변을 비추고, 뿜는 동안 뿜는 소리를 겹쳐 튼다.
 * <p>
 * 마디는 서버와 같은 계산으로 이 화면에서 따로 날린다. 내 것은 방아쇠를 당기고 있는 동안, 남의 것은 서버가 "뿜고 있다"고 알려 오는 동안 나온다.
 * 줄기의 머리는 프레임마다 분사구에 붙어 있다 (마디는 틱마다 하나씩 나오지만 줄기는 끊김 없이 분사구에서 이어진다).
 */
public final class FlameStream {
	/** 한 줄기를 그릴 때 셰이더에 넘기는 마디의 최대 수 (셰이더의 Nodes 배열 크기의 절반). */
	private static final int MAX_NODES = 20;
	/** 유니폼 블록 크기: mat4 + vec4 4개 + 마디마다 vec4 2개. */
	private static final int UNIFORM_BYTES = 16 * 4 + 16 * 4 + 16 * 2 * MAX_NODES;
	/** 분사구에 붙은 줄기 머리의 굵기 (블록). */
	private static final float NOZZLE_RADIUS = 0.055F;
	/** 서버의 소식이 끊긴 뒤에도 이 틱 동안은 계속 뿜는다 (소식은 2틱에 한 번쯤 온다). */
	private static final int REMOTE_HOLD_TICKS = 4;
	/** 뿜는 소리를 겹쳐 트는 간격 (틱) 과 한 번의 크기. 소리는 0.3초까지 크고 0.9초쯤 끝난다. */
	private static final int SOUND_INTERVAL = 2;
	private static final float SOUND_VOLUME = 0.6F;
	/** 불빛: 줄기에서 이 나이(틱)의 마디 자리에 하나씩 둔다. 반경 (블록), 세기. */
	private static final int[] LIGHT_AGES = {2, 7, 12};
	private static final float LIGHT_RADIUS = 8.5F;
	private static final float LIGHT_GAIN = 3.4F;
	/** 주변이 이미 밝을 때(한낮의 야외) 불빛이 남는 비율. */
	private static final float LIGHT_BRIGHT_SCALE = 0.22F;

	private static final RenderPipeline PIPELINE = register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/flame_stream"))
			.withVertexShader(Ballistic.id("core/flame_stream"))
			.withFragmentShader(Ballistic.id("core/flame_stream"))
			.withBindGroupLayout(BindGroupLayout.builder()
					.withUniform("FlameUniforms", UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.build())
			// 결과 = 불빛 + 원래 색 x (1 - 가린 정도). 불은 스스로 빛나므로 더해지고, 연기는 뒤를 가린다 (알파는 그대로 둔다)
			.withColorTargetState(new ColorTargetState(
					new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE)))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.build());

	private static final Map<Integer, Stream> STREAMS = new LinkedHashMap<>();
	private static final List<MuzzleLight.Glow> GLOWS = new ArrayList<>();
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static ClientLevel level;

	/** 1인칭으로 그려진 내 방사기의 분사구 자리 (손을 그리는 좌표계에서 눈 기준) 와, 그것을 잰 시각. */
	private static final Vector3f handNozzle = new Vector3f();
	private static long handNozzleNanos;

	// 연기는 불줄기에서 떨어져 나온 뒤에도 독립적으로 떠오른다. 판정에는 쓰지 않는다.
	private record Smoke(Vec3 origin, long born, float seed, float width) {}
	private static final int SMOKE_TICKS = 30;

	private static final class Stream {
		final List<Smoke> smoke = new ArrayList<>();
		Vec3 anchor;
		Vec3 flow = Vec3.ZERO;
		Vec3 previousFlow = Vec3.ZERO;
		Vec3 flowStep = Vec3.ZERO;
		final int entityId;
		/** 오래된 것이 앞. */
		final List<FlamePuff> puffs = new ArrayList<>();
		/** 이 틱까지 뿜는다. */
		long until = Long.MIN_VALUE;
		/** 줄기의 머리가 분사구에 붙어 있는가 (지난 틱에 마디를 냈다). */
		boolean attached;
		/** 이 줄기가 처음 나온 틱: 마디가 떠난 시각을 여기서부터 잰다 (셰이더에 작은 수로 넘기려고). */
		final long born;
		/** 뿜는 소리를 다음에 틀 틱. */
		long nextSound = Long.MIN_VALUE;

		Stream(int entityId, long born) {
			this.entityId = entityId;
			this.born = born;
		}
	}

	private FlameStream() {
	}

	/** 클래스를 일찍 불러서 파이프라인이 게임 시작 때 함께 컴파일되게 한다. */
	public static void init() {
	}

	private static RenderPipeline register(RenderPipeline pipeline) {
		try {
			return RenderPipelines.precompiled(pipeline, RenderPassLayouts.COLOR_ONLY);
		} catch (IllegalStateException tooLate) {
			return pipeline;
		}
	}

	/** 이 엔티티가 지금 뿜고 있다. 내 것은 방아쇠를 당기고 있는 동안 프레임마다, 남의 것은 서버의 소식이 올 때마다 불린다. */
	public static void hold(ClientLevel world, int entityId, boolean mine) {
		useLevel(world);
		long now = world.getGameTime();
		Stream stream = STREAMS.computeIfAbsent(entityId, id -> new Stream(id, now));
		stream.until = Math.max(stream.until, now + (mine ? 1 : REMOTE_HOLD_TICKS));
	}

	/** 1인칭 총을 그릴 때 불린다: 분사구의 자리 (손을 그리는 좌표계에서 눈 기준, 블록). */
	public static void handNozzle(Vector3f eyeSpace) {
		handNozzle.set(eyeSpace);
		handNozzleNanos = System.nanoTime();
	}

	private static void useLevel(ClientLevel world) {
		if (level != world) {
			level = world;
			STREAMS.clear();
		}
	}

	public static void tick(Minecraft minecraft) {
		useLevel(minecraft.level);
		if (level == null || minecraft.isPaused() || STREAMS.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		for (Iterator<Stream> iterator = STREAMS.values().iterator(); iterator.hasNext();) {
			Stream stream = iterator.next();
			Entity entity = level.getEntity(stream.entityId);
			boolean spraying = now <= stream.until && entity instanceof LivingEntity living && living.isAlive()
					&& Flamethrower.is(living.getMainHandItem()) && !living.isUnderWater();
			// 방아쇠를 놓은 틱에도 마디를 하나 더 낸다: 분사구와 마지막 마디 사이에 있던 불이 끊기지 않고 흘러 나간다
			if (entity != null && (spraying || stream.attached)) {
				Vec3[] aim = aim(minecraft, entity, 1.0F);
				stream.flowStep = aim[1].normalize().scale(0.30);
				FlamePuff puff = new FlamePuff(aim[0], aim[1], entity.getKnownMovement(), level.getRandom().nextFloat(), stream.attached);
				puff.born = now;
				stream.puffs.add(puff);
				if (spraying && now >= stream.nextSound) {
					sound(minecraft, entity);
					stream.nextSound = now + SOUND_INTERVAL;
				}
				stream.attached = spraying;
			} else {
				stream.attached = false;
			}
			stream.puffs.removeIf(puff -> !puff.step(level));
			// 방향 전환 때 무늬가 순간이동하지 않도록 매 틱 이동량을 누적한다.
			stream.previousFlow = stream.flow;
			stream.flow = stream.flow.add(stream.flowStep);
			stream.smoke.removeIf(cloud -> now - cloud.born > SMOKE_TICKS);
			for (FlamePuff puff : stream.puffs) {
				if ((puff.age == 4 || puff.age == 7 || puff.age == 10 || puff.age == 14) && (puff.born - stream.born) % 6 == 0) {
					stream.smoke.add(new Smoke(puff.position, now, puff.seed, 0.44F + puff.age * 0.057F));
				}
			}
			if (stream.puffs.isEmpty() && stream.smoke.isEmpty() && !stream.attached) {
				iterator.remove();
			}
		}
	}

	private static boolean mine(Minecraft minecraft, Entity entity) {
		return minecraft.player != null && minecraft.player.getId() == entity.getId();
	}

	/** 뿜는 소리 한 번. 뿜는 동안 SOUND_INTERVAL 틱마다 겹쳐 튼다: 앞의 소리가 잦아드는 위로 다음 소리가 터져서 불길 소리가 이어진다. */
	private static void sound(Minecraft minecraft, Entity entity) {
		level.playLocalSound(entity.getX(), entity.getEyeY(), entity.getZ(),
				mine(minecraft, entity) ? ModSounds.FLAMETHROWER_FIRE_LOCAL : ModSounds.FLAMETHROWER_FIRE, SoundSource.PLAYERS, SOUND_VOLUME,
				0.96F + level.getRandom().nextFloat() * 0.08F, false);
	}

	/**
	 * 분사구의 자리와 불줄기가 향하는 방향 {자리, 방향}.
	 * 1인칭의 나는 화면에 그려진 방사기의 분사구에서 나간다. 그 밖에는 눈에서 어림한 자리다 (서버와 같은 계산).
	 */
	private static Vec3[] aim(Minecraft minecraft, Entity entity, float partialTicks) {
		Vec3 eye = entity.getEyePosition(partialTicks);
		Vec3 forward = entity.getViewVector(partialTicks);
		Vec3 nozzle = null;
		if (mine(minecraft, entity) && minecraft.options.getCameraType().isFirstPerson()
				&& System.nanoTime() - handNozzleNanos < 250_000_000L) {
			nozzle = drawnNozzle(minecraft);
		}
		if (nozzle == null) {
			double side = entity instanceof LivingEntity living && living.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
			nozzle = Flamethrower.nozzle(level, eye, forward, side);
		}
		return new Vec3[] {nozzle, Flamethrower.direction(eye, forward, nozzle)};
	}

	/**
	 * 화면에 그려진 내 방사기의 분사구가 월드에서 있는 자리. 손은 월드와 다른 시야각으로 그려지므로, 화면에서 같은 자리에 보이도록
	 * 옆·위 방향의 거리를 두 시야각의 비율만큼 늘이거나 줄인다 (깊이는 그대로 둔다).
	 */
	private static @Nullable Vec3 drawnNozzle(Minecraft minecraft) {
		CameraRenderState camera = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		if (camera == null || camera.projectionMatrix == null || !(handNozzle.z() < -0.05F)) {
			return null;
		}
		Matrix4f projection = camera.projectionMatrix;
		float worldScale = (float) Math.sqrt(projection.m01() * projection.m01() + projection.m11() * projection.m11()
				+ projection.m21() * projection.m21());
		float handTan = (float) Math.tan(Math.toRadians(camera.hudFov * 0.5));
		if (!(worldScale > 0.0F) || !(handTan > 0.0F)) {
			return null;
		}
		float ratio = 1.0F / (handTan * worldScale);
		var view = minecraft.gameRenderer.mainCamera();
		Vector3f offset = new Quaternionf(view.rotation()).transform(new Vector3f(handNozzle.x() * ratio, handNozzle.y() * ratio, handNozzle.z()));
		return view.position().add(offset.x(), offset.y(), offset.z());
	}

	/** 월드를 다 그린 뒤(손을 그리기 전)에 호출된다. viewProjection 은 카메라 위치를 원점으로 한 행렬. */
	public static void render(CameraRenderState camera, Matrix4f viewProjection) {
		if (STREAMS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		var target = minecraft.gameRenderer.mainRenderTarget();
		if (minecraft.level != level || level == null || target.getDepthTextureView() == null || target.getColorTextureView() == null
				|| target.width <= 0 || target.height <= 0) {
			return;
		}
		float partial = camera.cameraEntityPartialTicks;
		Vec3 eye = camera.pos;
		long now = level.getGameTime();
		GLOWS.clear();
		List<float[]> draws = new ArrayList<>();
		List<BloodMist.Bounds> rects = new ArrayList<>();
		for (Stream stream : STREAMS.values()) {
			if (!stream.smoke.isEmpty()) {
				queue(stream, smokeNodes(stream, eye, partial, now), eye, partial, now, viewProjection, draws, rects);
			}
			float[] nodes = nodes(minecraft, stream, eye, partial, now);
			if (nodes != null) {
				queue(stream, nodes, eye, partial, now, viewProjection, draws, rects);
			}
		}
		// 불빛을 먼저: 불길 자체는 밝아지지 않고, 불길 뒤의 장면만 밝아진다
		MuzzleLight.glows(camera, viewProjection, GLOWS);
		if (draws.isEmpty()) {
			return;
		}
		var device = RenderSystem.getDevice();
		if (uniforms == null) {
			uniforms = new DynamicGpuDataStorageMapped<>("BALLISTIC flame stream uniforms", UNIFORM_BYTES, GpuBuffer.USAGE_UNIFORM, 8);
		}
		Matrix4f inverse = new Matrix4f(viewProjection).invert();
		float clipDepthScale = device.getDeviceInfo().isZZeroToOne() ? -1.0F : -2.0F;
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "BALLISTIC flame stream", RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
			pass.setUniform("SceneDepth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			for (int index = 0; index < draws.size(); index++) {
				float[] draw = draws.get(index);
				BloodMist.Bounds rect = rects.get(index);
				var data = uniforms.writeData(buffer -> {
					Std140Builder builder = Std140Builder.intoBuffer(buffer)
							.putMat4f(inverse)
							.putVec4(rect.left(), rect.bottom(), rect.right(), rect.top())
							.putVec4(target.width, target.height, clipDepthScale, 1.0F)
							.putVec4(draw[0], draw[1], draw[2], draw[3])
							.putVec4(draw[4], draw[5], draw[6], draw[7]);
					for (int i = 0; i < MAX_NODES * 2; i++) {
						int at = 8 + i * 4;
						if (at < draw.length) {
							builder.putVec4(draw[at], draw[at + 1], draw[at + 2], draw[at + 3]);
						} else {
							builder.putVec4(0.0F, 0.0F, 0.0F, 0.0F);
						}
					}
				});
				pass.setUniform("FlameUniforms", data);
				pass.draw(6, 1, 0, 0);
			}
		} finally {
			uniforms.endFrame();
		}
	}

	private static float[] smokeNodes(Stream stream, Vec3 eye, float partial, long now) {
		int count = Math.min(MAX_NODES, stream.smoke.size());
		float[] nodes = new float[count * 8];
		for (int i = 0; i < count; i++) {
			Smoke cloud = stream.smoke.get(stream.smoke.size() - 1 - i);
			float age = Math.min(1.0F, (now - cloud.born + partial) / SMOKE_TICKS);
			float drift = age * (0.45F + cloud.seed);
			Vec3 pos = cloud.origin.subtract(eye);
			int at = i * 8;
			nodes[at] = (float) pos.x + drift * Mth.sin(cloud.seed * 37.0F);
			nodes[at + 1] = (float) pos.y + 0.45F + age * (4.6F + cloud.seed);
			nodes[at + 2] = (float) pos.z + drift * Mth.cos(cloud.seed * 37.0F);
			nodes[at + 3] = cloud.width + age * 1.45F;
			nodes[at + 4] = age;
			nodes[at + 6] = 4.0F; // 독립된 연기 구름
			nodes[at + 7] = cloud.seed;
		}
		return nodes;
	}

	private static void queue(Stream stream, float[] nodes, Vec3 eye, float partial, long now, Matrix4f viewProjection,
			List<float[]> draws, List<BloodMist.Bounds> rects) {
		int count = nodes.length / 8;
		// 줄기가 화면에서 차지하는 사각형: 마디마다의 것을 합친다
		float left = 1.0F, bottom = 1.0F, right = -1.0F, top = -1.0F;
		float near = Float.MAX_VALUE, far = 0.0F;
		for (int i = 0; i < count; i++) {
			Vec3 center = new Vec3(nodes[i * 8], nodes[i * 8 + 1], nodes[i * 8 + 2]);
			float reach = nodes[i * 8 + 3] * 1.6F + 0.05F;
			float distance = (float) center.length();
			near = Math.min(near, distance - reach);
			far = Math.max(far, distance + reach);
			BloodMist.Bounds bounds = BloodMist.Bounds.project(center, reach, viewProjection);
			if (bounds != null) {
				left = Math.min(left, bounds.left());
				bottom = Math.min(bottom, bounds.bottom());
				right = Math.max(right, bounds.right());
				top = Math.max(top, bounds.top());
			}
		}
		if (right <= left || top <= bottom) {
			return;
		}
		Vec3 middle = new Vec3(nodes[(count / 2) * 8], nodes[(count / 2) * 8 + 1], nodes[(count / 2) * 8 + 2]).add(eye);
		float ambient = level.getMaxLocalRawBrightness(BlockPos.containing(middle)) / 15.0F;
		float[] draw = new float[nodes.length + 8];
		draw[0] = count;
		draw[1] = near;
		draw[2] = far;
		draw[3] = ambient;
		draw[4] = (float) ((now - stream.born + partial) / 20.0);
		// 카메라가 움직여도 난류 무늬가 월드에 고정되도록 작은 상대 좌표를 넘긴다.
		if (stream.anchor == null) stream.anchor = eye;
		Vec3 offset = eye.subtract(stream.anchor);
		if (nodes[6] < 4.0F) {
			offset = offset.subtract(stream.previousFlow.lerp(stream.flow, partial));
		}
		draw[5] = (float) offset.x;
		draw[6] = (float) offset.y;
		draw[7] = (float) offset.z;
		System.arraycopy(nodes, 0, draw, 8, nodes.length);
		draws.add(draw);
		rects.add(new BloodMist.Bounds(left, bottom, right, top));
		if (nodes[6] < 4.0F) lights(stream, partial, ambient, now);
	}

	/**
	 * 이 줄기의 마디들을 셰이더에 넘길 차례로 (분사구 쪽이 앞) 모은다. 마디마다 수 여덟 개:
	 * 자리 xyz (카메라 기준), 굵기, 나이 (0~1), 떠난 시각 (초), 다음 마디와 이어졌는가 (+ 2 x 면에 붙었는가), 씨앗.
	 * 오래된 마디는 느려져서 서로 바싹 붙어 있으므로 솎아 낸다 (둘에 하나, 셋에 하나).
	 */
	private static float @Nullable [] nodes(Minecraft minecraft, Stream stream, Vec3 eye, float partial, long now) {
		List<float[]> out = new ArrayList<>(MAX_NODES);
		if (stream.attached) {
			Entity entity = level.getEntity(stream.entityId);
			if (entity != null) {
				Vec3 nozzle = aim(minecraft, entity, partial)[0].subtract(eye);
				out.add(new float[] {(float) nozzle.x, (float) nozzle.y, (float) nozzle.z, NOZZLE_RADIUS, 0.0F,
						(float) ((now - stream.born + partial) / 20.0), 1.0F, 0.5F});
			}
		}
		// 솎아 낸 마디를 건너 이어도 되는가: 그 사이의 마디가 모두 이어져 있었어야 한다
		boolean chain = true;
		for (int i = stream.puffs.size() - 1; i >= 0 && out.size() < MAX_NODES; i--) {
			FlamePuff puff = stream.puffs.get(i);
			boolean keep = puff.age <= 9 || (puff.age <= 16 ? puff.born % 2 == 0 : puff.born % 3 == 0) || i == 0;
			if (!keep) {
				chain &= puff.linked;
				continue;
			}
			if (!out.isEmpty() && !chain) {
				out.getLast()[6] -= 1.0F;       // 앞의 마디와 이어지지 않는다
			}
			float age = puff.age - 1 + partial;
			Vec3 at = puff.previous.lerp(puff.position, partial).subtract(eye);
			out.add(new float[] {(float) at.x, (float) at.y, (float) at.z, FlamePuff.radius(age, puff.landed), age / FlamePuff.LIFE,
					(float) ((puff.born - stream.born) / 20.0), 1.0F + (puff.landed ? 2.0F : 0.0F), puff.seed});
			chain = puff.linked;
		}
		if (out.isEmpty()) {
			return null;
		}
		out.getLast()[6] -= 1.0F;               // 맨 끝 마디 뒤에는 아무것도 없다
		float[] flat = new float[out.size() * 8];
		for (int i = 0; i < out.size(); i++) {
			System.arraycopy(out.get(i), 0, flat, i * 8, 8);
		}
		return flat;
	}

	/** 불줄기가 주변을 비추는 불빛. 타오르는 마디 몇 군데에 두고, 불길처럼 일렁이게 한다. */
	private static void lights(Stream stream, float partial, float ambient, long now) {
		float seconds = (now + partial) / 20.0F;
		for (int index = 0; index < LIGHT_AGES.length; index++) {
			for (FlamePuff puff : stream.puffs) {
				if (puff.age != LIGHT_AGES[index]) {
					continue;
				}
				float flicker = 0.8F + 0.12F * Mth.sin(seconds * 23.0F + index * 2.1F) + 0.08F * Mth.sin(seconds * 41.0F + index * 4.7F);
				GLOWS.add(new MuzzleLight.Glow(puff.previous.lerp(puff.position, partial), LIGHT_RADIUS,
						LIGHT_GAIN * flicker * Mth.lerp(ambient, 1.0F, LIGHT_BRIGHT_SCALE) * (index == 0 ? 0.7F : 1.0F), 1.0F, 0.62F, 0.26F));
				break;
			}
		}
	}
}
