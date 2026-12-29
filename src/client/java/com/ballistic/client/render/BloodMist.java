package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 총알이 생물에 맞는 순간 피어나는 붉은 안개. 짧게 터지는 액체와 천천히 흩어지는 안개를 함께 그린다.
 * 안개의 밝기는 그 자리의 밝기를 따른다.
 */
public final class BloodMist {
	private static final int MAX_VOLUMES = 40;
	/** 유니폼 블록 크기: mat4 + vec4 5개. */
	private static final int UNIFORM_BYTES = 16 * 4 + 16 * 5;
	/** 가장 어두운 곳에서도 남기는 밝기. */
	private static final float MIN_LIGHT = 0.16F;

	private static final RenderPipeline PIPELINE = register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/blood_mist"))
			.withVertexShader(Ballistic.id("core/blood_mist"))
			.withFragmentShader(Ballistic.id("core/blood_mist"))
			.withBindGroupLayout(BindGroupLayout.builder()
					.withUniform("VolumeUniforms", UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.build());

	private static final List<Volume> VOLUMES = new ArrayList<>(MAX_VOLUMES);
	private static final List<Draw> VISIBLE = new ArrayList<>(MAX_VOLUMES);
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static ClientLevel level;

	private BloodMist() {
	}

	/** 클래스를 일찍 불러서 파이프라인이 게임 시작 때 함께 컴파일되게 한다. */
	public static void init() {
	}

	private static RenderPipeline register(RenderPipeline pipeline) {
		try {
			return RenderPipelines.precompiled(pipeline, RenderPassLayouts.COLOR_ONLY);
		} catch (IllegalStateException tooLate) {
			// 미리 컴파일할 시점을 놓쳤으면 처음 쓸 때 컴파일된다
			return pipeline;
		}
	}

	/** direction은 탄환의 진행 방향이다. */
	public static void spawn(ClientLevel world, Vec3 position, Vec3 direction, float seed, boolean ownHit) {
		useLevel(world);
		if (VOLUMES.size() == MAX_VOLUMES) {
			VOLUMES.removeFirst();
		}
		VOLUMES.add(new Volume(position, direction, seed, ownHit));
	}

	public static void tick(Minecraft minecraft) {
		useLevel(minecraft.level);
		if (!minecraft.isPaused()) {
			VOLUMES.removeIf(Volume::tick);
		}
	}

	private static void useLevel(ClientLevel world) {
		if (level != world) {
			level = world;
			VOLUMES.clear();
		}
	}

	/** 월드를 다 그린 뒤(손을 그리기 전)에 호출된다. viewProjection 은 카메라 위치를 원점으로 한 행렬. */
	public static void render(CameraRenderState camera, Matrix4f viewProjection) {
		if (VOLUMES.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		var target = minecraft.gameRenderer.mainRenderTarget();
		if (minecraft.level != level || target.getDepthTextureView() == null || target.getColorTextureView() == null
				|| target.width <= 0 || target.height <= 0) {
			return;
		}
		Vec3 eye = camera.pos;
		float partial = camera.cameraEntityPartialTicks;
		VISIBLE.clear();
		boolean firstPerson = camera.isFirstPerson && minecraft.getCameraEntity() == minecraft.player;
		for (Volume volume : VOLUMES) {
			if (firstPerson && volume.ownHit) continue;
			float ticks = Math.clamp(volume.age + partial, 0F, (float) volume.lifetime);
			float age = ticks / volume.lifetime;
			// Expand quickly under drag. Only gravity moves the common origin
			// so the forward jet and the shorter back spray stay at the wound.
			Vec3 center = volume.origin.add(0, -.0026 * ticks * ticks, 0);
			float remaining = 1F - age;
			float burst = (float) -Math.expm1(-.61 * ticks);
			float radius = (.13F + 1.30F * burst + .085F * age) * (.9F + .22F * volume.seed);
			if (!camera.cullFrustum.isVisible(new AABB(center, center).inflate(radius))) {
				continue;
			}
			Vec3 relative = center.subtract(eye);
			Bounds bounds = Bounds.project(relative, radius, viewProjection);
			if (bounds == null) {
				continue;
			}
			float fade = Math.min(1F, remaining / .78F);
			BlockPos at = BlockPos.containing(center);
			float light = Math.max(MIN_LIGHT, level.getMaxLocalRawBrightness(at) / 15.0F);
			VISIBLE.add(new Draw(relative, bounds, radius, age, fade * fade * (3.0F - 2.0F * fade), light, volume));
		}
		if (VISIBLE.isEmpty()) {
			return;
		}
		// 먼 것부터 그려야 겹친 안개가 올바르게 섞인다
		VISIBLE.sort(Comparator.comparingDouble((Draw draw) -> draw.center.lengthSqr()).reversed());

		var device = RenderSystem.getDevice();
		if (uniforms == null) {
			uniforms = new DynamicGpuDataStorageMapped<>("BALLISTIC blood mist uniforms", UNIFORM_BYTES, GpuBuffer.USAGE_UNIFORM, 32);
		}
		Matrix4f inverse = new Matrix4f(viewProjection).invert();
		// 깊이 버퍼는 가까울수록 1 인 뒤집힌 값이다. 셰이더가 쓰는 "앞에서부터의 깊이"를 클립 좌표로 되돌리는 계수
		float clipDepthScale = device.getDeviceInfo().isZZeroToOne() ? -1.0F : -2.0F;
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "BALLISTIC blood mist", RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
			pass.setUniform("SceneDepth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			for (Draw draw : VISIBLE) {
				Vec3 direction = draw.volume.direction;
				var data = uniforms.writeData(buffer -> Std140Builder.intoBuffer(buffer)
						.putMat4f(inverse)
						.putVec4(draw.bounds.left, draw.bounds.bottom, draw.bounds.right, draw.bounds.top)
						.putVec4(target.width, target.height, clipDepthScale, 1.0F)
						.putVec4((float) draw.center.x, (float) draw.center.y, (float) draw.center.z, draw.radius)
						.putVec4((float) direction.x, (float) direction.y, (float) direction.z, draw.age)
						.putVec4(draw.fade, draw.volume.seed, draw.light, 0.0F));
				pass.setUniform("VolumeUniforms", data);
				pass.draw(6, 1, 0, 0);
			}
		} finally {
			uniforms.endFrame();
			VISIBLE.clear();
		}
	}

	private static final class Volume {
		final boolean ownHit;
		final float seed;
		final int lifetime;
		final Vec3 direction;
		final Vec3 origin;
		int age;

		Volume(Vec3 origin, Vec3 direction, float seed, boolean ownHit) {
			this.origin = origin;
			this.direction = direction;
			this.ownHit = ownHit;
			this.seed = seed;
			this.lifetime = 8 + (int) (seed * 3);
		}

		boolean tick() {
			return ++age >= lifetime;
		}
	}

	private record Draw(Vec3 center, Bounds bounds, float radius, float age, float fade, float light, Volume volume) {
	}

	/** 구가 화면에서 차지하는 사각형 (-1~1). */
	record Bounds(float left, float bottom, float right, float top) {
		private static final Bounds FULL = new Bounds(-1, -1, 1, 1);

		static Bounds project(Vec3 center, float radius, Matrix4f projection) {
			float left = 1.0F, bottom = 1.0F, right = -1.0F, top = -1.0F;
			Vector4f point = new Vector4f();
			for (int corner = 0; corner < 8; corner++) {
				point.set((float) center.x + ((corner & 1) == 0 ? -radius : radius),
						(float) center.y + ((corner & 2) == 0 ? -radius : radius),
						(float) center.z + ((corner & 4) == 0 ? -radius : radius), 1.0F).mul(projection);
				if (point.w <= 0.001F) {
					return FULL;
				}
				float x = point.x / point.w, y = point.y / point.w;
				left = Math.min(left, x);
				right = Math.max(right, x);
				bottom = Math.min(bottom, y);
				top = Math.max(top, y);
			}
			if (right <= -1 || left >= 1 || top <= -1 || bottom >= 1) {
				return null;
			}
			return new Bounds(Math.max(-1, left), Math.max(-1, bottom), Math.min(1, right), Math.min(1, top));
		}
	}
}
