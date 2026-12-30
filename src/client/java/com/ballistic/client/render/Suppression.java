package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.world.phys.Vec3;

/** 내 주변을 지나간 탄과 서버가 피해를 확인한 내 피격에만 반응한다. */
public final class Suppression {
	private static final RenderPipeline PIPELINE = GrenadeEffects.register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/suppression"))
			.withVertexShader(Ballistic.id("core/retina"))
			.withFragmentShader(Ballistic.id("core/suppression"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Stress", UniformType.UNIFORM_BUFFER)
					.withUniform("Scene", UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static TextureTarget scene;
	private static LocalPlayer owner;
	private static SuppressionResponse response;
	private static long nextBeat, lastBeat;
	private static final float[] shake = new float[3];

	private Suppression() {}

	public interface HurtSource {
		boolean ballistic$bulletHit();
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Suppression::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> reset());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (uniforms != null) uniforms.close();
			if (scene != null) scene.destroyBuffers();
		});
	}

	private static void reset() {
		owner = null;
		response = null;
		nextBeat = lastBeat = 0;
	}

	private static boolean record(LocalPlayer player, Vec3 source, float strength, boolean hit) {
		if (!player.isAlive() || player.isSpectator()) return false;
		long now = System.nanoTime();
		if (player != owner) {
			reset();
			owner = player;
			response = new SuppressionResponse();
			nextBeat = now + 110_000_000L;
		}
		// 수평 시선 기준 오른쪽. 정면·후면에서 온 탄도 매번 같은 쪽으로만 기울지 않게 한다.
		double yaw = Math.toRadians(player.getYRot());
		float side = (float) (-Math.cos(yaw)*source.x - Math.sin(yaw)*source.z);
		if (Math.abs(side)<.04f) side = player.getRandom().nextBoolean() ? .04f : -.04f;
		side = Math.copySign(.48f + .52f*Math.min(1,Math.abs(side)),side);
		return response.add(now,hit,strength,side);
	}

	public static boolean pass(LocalPlayer player, Vec3 offset, float fraction, double speed) {
		return record(player, offset.normalize(), SuppressionResponse.intensity(fraction,speed), false);
	}

	public static void hit(LocalPlayer player, Vec3 outward) {
		record(player, outward, 1, true);
	}

	private static boolean sample(Minecraft mc, long now) {
		if (response == null) return false;
		if (mc.player != owner || !owner.isAlive() || owner.isSpectator() || !response.sample(now)) {
			reset();
			return false;
		}
		return true;
	}

	private static void tick(Minecraft mc) {
		long now = System.nanoTime();
		if (!sample(mc,now) || now < nextBeat || response.pressure < .18f) return;
		float urgency = response.pressure;
		lastBeat = now;
		nextBeat = now + (long)((.82f - .40f*urgency)*1e9);
	}

	public static float[] shake(Minecraft mc) {
		if (!sample(mc,System.nanoTime()) || response.shock < .001f) return null;
		float scale = mc.options.damageTiltStrength().get().floatValue();
		for (int i=0; i<3; i++) shake[i] = response.rotation[i]*scale;
		return shake;
	}

	// HUD와 섬광탄 합성 전의 장면만 읽는다. 복사용 버퍼는 연사 도중 다시 만들지 않는다.
	public static void render() {
		var mc = Minecraft.getInstance();
		long now = System.nanoTime();
		if (!sample(mc,now) || !mc.options.getCameraType().isFirstPerson()) return;
		float scale = mc.options.screenEffectScale().get().floatValue();
		if (response.pressure*scale < .018f) return;
		float beat = lastBeat == 0 ? 0 : (float)Math.exp(-12*(now-lastBeat)*1e-9);
		float stress = response.pressure*scale*(1+.12f*beat);
		var target = mc.gameRenderer.mainRenderTarget();
		if (target.width <= 0 || target.height <= 0 || target.getColorTextureView() == null) return;
		if (scene == null) scene = new TextureTarget("Suppression scene",target.width,target.height,GpuFormat.RGBA8_UNORM,null);
		else if (scene.width != target.width || scene.height != target.height) scene.resize(target.width,target.height);
		scene.copyColorFrom(target);
		if (uniforms == null) uniforms = new DynamicGpuDataStorageMapped<>("Suppression",32,GpuBuffer.USAGE_UNIFORM,4);
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				() -> "Suppression",RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
			pass.setUniform("Scene",scene.getColorTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.setUniform("Stress",uniforms.writeData(b -> Std140Builder.intoBuffer(b)
					.putVec4(stress,response.shock*scale,response.wound*scale,response.direction)
					.putVec4(response.doubleVision*scale, response.drift, (float)target.height/target.width, beat)));
			pass.draw(6,1,0,0);
		} finally {
			uniforms.endFrame();
		}
	}
}
