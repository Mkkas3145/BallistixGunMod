package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** The gun supplies emission positions only. Detached smoke is drawn with the world camera. */
final class BarrelSmoke {
	private static final RenderPipeline PIPELINE = GrenadeEffects.register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/barrel_smoke"))
			.withVertexShader(Ballistic.id("core/barrel_smoke"))
			.withFragmentShader(Ballistic.id("core/barrel_smoke"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Smoke", UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
	private static final int CAPACITY = 64;
	private static final double STEP = 1.0/50, LIFE = 1.22;
	private static final Map<Integer, Trail> trails = new HashMap<>();
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static ClientLevel world;
	private static double now;
	private static Matrix4f view;

	private BarrelSmoke() {}

	private record Puff(Vec3 origin, double born, float power, float light, float phase) {}

	private static final class Trail {
		final ArrayDeque<Puff> puffs = new ArrayDeque<>(CAPACITY);
		Vec3 last;
		double lastTime, next;

		void emit(int id, Vec3 pos, float power, float light) {
			double dt = now-lastTime;
			if (last != null && dt <= 0) return;
			// Fixed-rate births between frames. Never bridge a teleport, viewpoint cut or a gap in fire.
			if (last == null || dt > .15 || last.distanceToSqr(pos) > .25) {
				last = pos;
				next = now;
			}
			while (next <= now) {
				double u = dt <= 0 ? 1 : Math.clamp((next-lastTime)/dt, 0, 1);
				float phase = (float)((next*5.7 + id*1.31) % (Math.PI*2));
				if (puffs.size() == CAPACITY) puffs.removeFirst();
				puffs.addLast(new Puff(last.lerp(pos,u), next, power, light, phase));
				next += STEP;
			}
			last = pos;
			lastTime = now;
		}

		boolean expired() {
			while (!puffs.isEmpty() && now-puffs.peekFirst().born >= LIFE) puffs.removeFirst();
			return puffs.isEmpty();
		}
	}

	static void init() {
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (uniforms != null) uniforms.close();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> reset(null));
	}

	private static void reset(ClientLevel level) {
		world = level;
		view = null;
		trails.clear();
	}

	static void begin(CameraRenderState camera, Matrix4f vp) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) { reset(null); return; }
		double seconds = (level.getGameTime() + (double)camera.cameraEntityPartialTicks)/20;
		if (level != world || seconds < now-.1) reset(level);
		now = seconds;
		view = vp;
		trails.values().removeIf(Trail::expired);
	}

	static void emit(CameraRenderState camera, int id, Vector3f tip, boolean local, float heat, float light) {
		if (view == null || heat <= .19f) return;
		Vector3f offset = tip;
		if (local) {
			if (tip.z >= -.05f) return;
			var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			if (target.width <= 0 || target.height <= 0) return;
			// Match the muzzle's hand FOV and bob on this frame only.
			offset = GunHandRenderer.muzzleOffset(tip, camera.hudFov, target.width, target.height, camera.projectionMatrix, view);
		}
		float power = Math.min(1, (heat-.19f)/.86f);
		power = power*power*(3-2*power);
		Vec3 pos = camera.pos.add(offset.x,offset.y,offset.z);
		trails.computeIfAbsent(id, key -> new Trail()).emit(id,pos,power,light);
	}

	static void render(CameraRenderState camera) {
		if (trails.isEmpty()) return;
		var mc = Minecraft.getInstance();
		var target = mc.gameRenderer.mainRenderTarget();
		if (target.getColorTextureView() == null || target.getDepthTextureView() == null) return;
		var device = RenderSystem.getDevice();
		float depthScale = device.getDeviceInfo().isZZeroToOne() ? 1 : .5f;
		float focal = Math.abs(camera.projectionMatrix.m11());
		float aspect = (float)target.height/target.width;
		float aim = camera.isFirstPerson ? com.ballistic.client.AimState.progress(camera.cameraEntityPartialTicks) : 0;
		if (uniforms == null) uniforms = new DynamicGpuDataStorageMapped<>("Barrel smoke",80+32*CAPACITY,GpuBuffer.USAGE_UNIFORM,8);
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "Barrel smoke",
				RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
			pass.setUniform("SceneDepth",target.getDepthTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			for (var entry : trails.entrySet()) {
				var puffs = entry.getValue().puffs;
				float visibility = mc.player != null && entry.getKey() == mc.player.getId() ? 1-.6f*aim : 1;
				pass.setUniform("Smoke",uniforms.writeData(buf -> {
					var data = Std140Builder.intoBuffer(buf).putMat4f(view).putVec4(focal,aspect,depthScale,visibility);
					for (Puff puff : puffs) {
						Vec3 p = puff.origin;
						float age = (float)Math.clamp((now-puff.born)/LIFE,0,1);
						data.putVec4((float)(p.x-camera.pos.x),(float)(p.y-camera.pos.y),(float)(p.z-camera.pos.z),age)
								.putVec4(puff.power,puff.light,puff.phase,0);
					}
				}));
				pass.draw(6*puffs.size(),1,0,0);
			}
		} finally {
			uniforms.endFrame();
		}
	}
}
