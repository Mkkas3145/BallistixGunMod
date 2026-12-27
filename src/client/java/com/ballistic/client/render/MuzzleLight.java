package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.client.AimState;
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
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;

/**
 * 총을 쏘는 순간 총구 주변이 잠깐 밝아지는 불빛.
 * 다 그려진 장면 위에, 화면 공간에서 밝기를 곱해서 그린다.
 */
public final class MuzzleLight {
	private static final int SLOTS = 3;
	/** 눈에서 총구까지의 거리, 불빛이 닿는 반경 (블록), 세기. 소총 기준. */
	private static final double BARREL_REACH = 0.85;
	private static final float RADIUS = 5.7F;
	private static final float POWER = 1.46F;
	/** 세기 1 일 때 바로 앞의 면이 밝아지는 배율 (원래 밝기에 더해지는 몫). */
	private static final float GAIN = 4.4F;
	/** 주변이 이미 밝을 때(한낮의 야외) 남기는 비율. 밝은 곳에서는 총구 불빛이 거의 티 나지 않는다. */
	private static final float BRIGHT_SCALE = 0.12F;
	/** 불빛 색 (화약 불꽃의 따뜻한 색). */
	private static final float TINT_R = 1.0F, TINT_G = 0.84F, TINT_B = 0.58F;
	/** 켜져 있는 시간 / 그중 최대 밝기를 유지하는 시간. 처음 그려진 프레임부터 잰다. */
	private static final long PULSE_NANOS = 28_000_000L;
	private static final long HOLD_NANOS = 4_000_000L;
	/** 같은 것을 겹쳐 그리는 횟수. 한 번에 2배까지만 밝힐 수 있어서 세 번이면 8배까지. 셰이더의 세제곱근과 짝이다. */
	private static final int LAYERS = 3;
	/** 유니폼 블록 크기: mat4 + vec4 4개. */
	private static final int UNIFORM_BYTES = 16 * 4 + 16 * 4;

	private static final RenderPipeline PIPELINE = register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/muzzle_light"))
			.withVertexShader(Ballistic.id("core/muzzle_light"))
			.withFragmentShader(Ballistic.id("core/muzzle_light"))
			.withBindGroupLayout(BindGroupLayout.builder()
					.withUniform("LightUniforms", UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
					.build())
			// 결과 = 원래 색 + 원래 색 x 셰이더 출력 (알파는 그대로 둔다)
			.withColorTargetState(new ColorTargetState(
					new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.build());

	private static final List<Flash> FLASHES = new ArrayList<>(SLOTS);
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static ClientLevel level;

	private MuzzleLight() {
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

	/** 내가 쏜 경우: 들고 있는 총의 총구 자리에서 켠다. */
	public static void shot(Minecraft minecraft, LivingEntity shooter, float partialTicks) {
		if (!(shooter.level() instanceof ClientLevel world)) {
			return;
		}
		float aim = AimState.progress(partialTicks);
		Vec3 eye = shooter.getEyePosition(partialTicks);
		Vec3 forward = shooter.getViewVector(partialTicks);
		double hand = shooter.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
		emit(world, eye, forward, hand * Mth.lerp(aim, 0.23, 0.035), Mth.lerp(aim, 0.24, 0.085));
	}

	/** 다른 사람이 쏜 경우: 눈 위치와 탄이 날아간 방향만 안다. */
	public static void shot(ClientLevel world, Vec3 eye, Vec3 direction) {
		if (direction.lengthSqr() > 1.0e-8) {
			emit(world, eye, direction.normalize(), 0.23, 0.24);
		}
	}

	private static void emit(ClientLevel world, Vec3 eye, Vec3 forward, double side, double drop) {
		Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 center = eye.add(forward.scale(BARREL_REACH)).add(right.scale(side)).add(0.0, -drop, 0.0);
		// 총구가 벽 속에 들어가면 벽 바로 앞으로 당긴다
		BlockHitResult wall = world.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				CollisionContext.empty()));
		if (wall.getType() == HitResult.Type.BLOCK) {
			center = wall.getLocation().add(eye.subtract(center).normalize().scale(0.065));
		}
		// 주변이 밝을수록 불빛은 덜 드러난다
		float ambient = world.getMaxLocalRawBrightness(BlockPos.containing(center)) / 15.0F;
		float power = POWER * Mth.lerp(ambient, 1.0F, BRIGHT_SCALE);

		if (level != world) {
			level = world;
			FLASHES.clear();
		}
		long now = System.nanoTime();
		FLASHES.removeIf(flash -> flash.started != 0L && now - flash.started >= PULSE_NANOS);
		if (FLASHES.size() == SLOTS) {
			Flash weakest = FLASHES.getFirst();
			for (Flash flash : FLASHES) {
				if (flash.power < weakest.power) {
					weakest = flash;
				}
			}
			if (weakest.power > power) {
				return;
			}
			FLASHES.remove(weakest);
		}
		FLASHES.add(new Flash(center, power));
	}

	/** 월드를 다 그린 뒤(손을 그리기 전)에 호출된다. viewProjection 은 카메라 위치를 원점으로 한 행렬. */
	public static void render(CameraRenderState camera, Matrix4f viewProjection) {
		if (FLASHES.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		var target = minecraft.gameRenderer.mainRenderTarget();
		if (minecraft.level != level) {
			FLASHES.clear();
			return;
		}
		if (target.getDepthTextureView() == null || target.getColorTextureView() == null
				|| target.width <= 0 || target.height <= 0) {
			return;
		}
		long now = System.nanoTime();
		FLASHES.removeIf(flash -> flash.started != 0L && now - flash.started >= PULSE_NANOS);
		if (FLASHES.isEmpty()) {
			return;
		}

		var device = RenderSystem.getDevice();
		if (uniforms == null) {
			uniforms = new DynamicGpuDataStorageMapped<>("BALLISTIC muzzle light uniforms", UNIFORM_BYTES, GpuBuffer.USAGE_UNIFORM, 8);
		}
		Matrix4f inverse = new Matrix4f(viewProjection).invert();
		float clipDepthScale = device.getDeviceInfo().isZZeroToOne() ? -1.0F : -2.0F;
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "BALLISTIC muzzle light", RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			boolean bound = false;
			for (Flash flash : FLASHES) {
				// 발마다 적어도 한 프레임은 온전히 보이도록, 처음 그리는 순간부터 시간을 잰다
				if (flash.started == 0L) {
					flash.started = now;
				}
				float strength = 1.0F - Math.max(0L, now - flash.started - HOLD_NANOS) / (float) (PULSE_NANOS - HOLD_NANOS);
				strength = strength * strength * (3.0F - 2.0F * strength);
				Vec3 relative = flash.center.subtract(camera.pos);
				if (strength <= 0.0F || !camera.cullFrustum.isVisible(new AABB(flash.center, flash.center).inflate(RADIUS))) {
					continue;
				}
				BloodMist.Bounds bounds = BloodMist.Bounds.project(relative, RADIUS, viewProjection);
				if (bounds == null) {
					continue;
				}
				if (!bound) {
					pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
					pass.setUniform("SceneDepth", target.getDepthTextureView(),
							RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
					bound = true;
				}
				float gain = GAIN * flash.power * strength;
				var data = uniforms.writeData(buffer -> Std140Builder.intoBuffer(buffer)
						.putMat4f(inverse)
						.putVec4(bounds.left(), bounds.bottom(), bounds.right(), bounds.top())
						.putVec4(target.width, target.height, clipDepthScale, 1.0F)
						.putVec4((float) relative.x, (float) relative.y, (float) relative.z, RADIUS)
						.putVec4(gain, TINT_R, TINT_G, TINT_B));
				pass.setUniform("LightUniforms", data);
				for (int layer = 0; layer < LAYERS; layer++) {
					pass.draw(6, 1, 0, 0);
				}
			}
		} finally {
			uniforms.endFrame();
		}
	}

	/** 계속 켜져 있는 불빛 하나 (화염 방사기의 불줄기). 프레임마다 그리는 쪽이 넘긴다. gain = 바로 앞의 면이 밝아지는 배율. */
	public record Glow(Vec3 center, float radius, float gain, float red, float green, float blue) {
	}

	private static DynamicGpuDataStorageMapped<DynamicGpuData> glowUniforms;

	/** 불빛들을 그린다 (총구 불빛과 같은 방식: 다 그려진 장면의 밝기를 곱한다). */
	public static void glows(CameraRenderState camera, Matrix4f viewProjection, List<Glow> glows) {
		if (glows.isEmpty()) {
			return;
		}
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (target.getDepthTextureView() == null || target.getColorTextureView() == null || target.width <= 0 || target.height <= 0) {
			return;
		}
		var device = RenderSystem.getDevice();
		if (glowUniforms == null) {
			glowUniforms = new DynamicGpuDataStorageMapped<>("BALLISTIC glow uniforms", UNIFORM_BYTES, GpuBuffer.USAGE_UNIFORM, 16);
		}
		Matrix4f inverse = new Matrix4f(viewProjection).invert();
		float clipDepthScale = device.getDeviceInfo().isZZeroToOne() ? -1.0F : -2.0F;
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "BALLISTIC glow", RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			boolean bound = false;
			for (Glow glow : glows) {
				if (glow.gain() <= 0.0F || !camera.cullFrustum.isVisible(new AABB(glow.center(), glow.center()).inflate(glow.radius()))) {
					continue;
				}
				Vec3 relative = glow.center().subtract(camera.pos);
				BloodMist.Bounds bounds = BloodMist.Bounds.project(relative, glow.radius(), viewProjection);
				if (bounds == null) {
					continue;
				}
				if (!bound) {
					pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
					pass.setUniform("SceneDepth", target.getDepthTextureView(),
							RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
					bound = true;
				}
				var data = glowUniforms.writeData(buffer -> Std140Builder.intoBuffer(buffer)
						.putMat4f(inverse)
						.putVec4(bounds.left(), bounds.bottom(), bounds.right(), bounds.top())
						.putVec4(target.width, target.height, clipDepthScale, 1.0F)
						.putVec4((float) relative.x, (float) relative.y, (float) relative.z, glow.radius())
						.putVec4(glow.gain(), glow.red(), glow.green(), glow.blue()));
				pass.setUniform("LightUniforms", data);
				for (int layer = 0; layer < LAYERS; layer++) {
					pass.draw(6, 1, 0, 0);
				}
			}
		} finally {
			glowUniforms.endFrame();
		}
	}

	private static final class Flash {
		final Vec3 center;
		final float power;
		long started;

		Flash(Vec3 center, float power) {
			this.center = center;
			this.power = power;
		}
	}
}
