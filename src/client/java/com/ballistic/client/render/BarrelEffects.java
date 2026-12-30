package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModComponents;
import com.ballistic.client.AimState;
import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.util.HashMap;
import java.util.Map;

/** Refract a small patch above the barrel. World guns use scene depth before hands are drawn. */
public final class BarrelEffects {
	private static final RenderPipeline PIPELINE = GrenadeEffects.register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/barrel_heat"))
			.withVertexShader(Ballistic.id("core/barrel_heat"))
			.withFragmentShader(Ballistic.id("core/barrel_heat"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Plume", UniformType.UNIFORM_BUFFER)
					.withUniform("Scene", UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
	private static final Projection projection = new Projection();
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static TextureTarget scene;
	private record Barrel(Vector3f tip, Vector3f base, float heat, float time, float light) {}
	private static final Map<Integer, Barrel> others = new HashMap<>();
	private static Barrel held;
	private static boolean drawn;

	private BarrelEffects() {}

	public static void init() {
		BarrelSmoke.init();
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (uniforms != null) uniforms.close();
			if (scene != null) scene.destroyBuffers();
		});
	}

	public static void begin() {
		others.clear();
		held = null;
		drawn = false;
	}

	private static Barrel barrel(ItemStack gun, GunRefs refs, Matrix4f model, int id, boolean local, float heat) {
		var mc = Minecraft.getInstance();
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		double ticks = mc.level.getGameTime() + (double)camera.cameraEntityPartialTicks;

		Vector3f tip = new Vector3f(refs.anim().muzzle()).div(16);
		var muzzle = gun.get(ModComponents.MUZZLE);
		if (muzzle != null) {
			var part = PartRefs.get(muzzle).orElse(null);
			var offset = part == null ? null : refs.partOffset(part);
			if (offset != null) tip.z = Math.min(tip.z, GunParts.frontZ(muzzle) + offset.z/16);
		}
		if (local && refs.breakAction() != null) {
			Matrix4f hinge = new Matrix4f();
			ReloadAnim.barrels(hinge, true);
			model.mul(hinge);
		}
		var base = model.transformPosition(new Vector3f(tip).add(0,.055f,.32f));
		model.transformPosition(tip);
		var pos = local ? camera.pos : camera.pos.add(tip.x,tip.y,tip.z);
		float light = mc.level.getMaxLocalRawBrightness(BlockPos.containing(pos))/15f;
		return new Barrel(tip, base, heat, (float)(ticks%81920)/20 + (id & 255)*1.31f, light);
	}

	private static float heat(ItemStack gun) {
		var state = gun.get(ModComponents.BARREL_HEAT);
		if (state == null) return 0;
		var mc = Minecraft.getInstance();
		if (mc.level == null || mc.level.getGameTime()-state.tick() > 460) return 0;
		return state.at(mc.level.getGameTime() + (double)mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.cameraEntityPartialTicks);
	}

	public static void hand(ItemStack gun, GunRefs refs, Matrix4f pose) {
		float heat = heat(gun);
		if (heat <= .12f) return;
		var mc = Minecraft.getInstance();
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		if (mc.level == null || mc.player == null || !camera.isFirstPerson || mc.player.isUnderWater()) return;
		if (AimState.progress(camera.cameraEntityPartialTicks) >= ScopeLens.AIM_FROM
				&& refs.aim(gun).lens() != null && ScopeLens.lookingThrough()) return;
		boolean shaders = ScopeLens.shaderPack();
		var model = new Matrix4f(shaders ? GunHandRenderer.handView() : camera.viewRotationMatrix).mul(pose);
		var barrel = barrel(gun, refs, model, mc.player.getId(), true, heat);
		// Vanilla has queued the hand geometry, but hasn't drawn it yet. Composite behind it.
		// Iris submits hands into its own pipeline; wait for the resolved scene and hand depth.
		if (shaders) held = barrel;
		else {
			BarrelSmoke.emit(camera, mc.player.getId(), barrel.tip, true, heat, barrel.light);
			drawHand(camera, barrel, false);
		}
	}

	public static void capture(AvatarRenderState avatar, ItemStackRenderState item, ItemStack gun, PoseStack pose) {
		float heat = heat(gun);
		if (heat <= .12f || avatar.isInvisible || avatar.isSpectator || ScopeLens.shadowPass()) return;
		var mc = Minecraft.getInstance();
		var entity = mc.level == null ? null : mc.level.getEntity(avatar.id);
		if (entity == null || entity.isUnderWater()) return;
		var refs = GunRefs.get(gun).orElse(null);
		var layers = (ItemStackRenderStateAccessor)item;
		if (refs == null || refs.anim() == null || layers.ballistic$activeLayerCount() == 0) return;
		var display = ((LayerRenderStateAccessor)layers.ballistic$layers()[0]).ballistic$itemTransform();
		pose.pushPose();
		display.apply(avatar.mainArm == HumanoidArm.LEFT, pose.last());
		Barrel b = barrel(gun, refs, pose.last().pose(), avatar.id, false, heat);
		pose.popPose();
		others.put(avatar.id, b);
	}

	public static void world(CameraRenderState camera, Matrix4f vp) {
		BarrelSmoke.begin(camera, vp);
		for (var entry : others.entrySet()) {
			var b = entry.getValue();
			BarrelSmoke.emit(camera, entry.getKey(), b.tip, false, b.heat, b.light);
			draw(b, vp, Math.abs(camera.projectionMatrix.m11()), false, false);
		}
		if (held != null) {
			BarrelSmoke.emit(camera, Minecraft.getInstance().player.getId(), held.tip, true, held.heat, held.light);
			drawHand(camera, held, true);
		}
		BarrelSmoke.render(camera);
	}

	private static void drawHand(CameraRenderState camera, Barrel barrel, boolean shaders) {
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (target.width <= 0 || target.height <= 0) return;
		projection.setupPerspective(.05f, camera.depthFar, camera.hudFov, target.width, target.height);
		var matrix = projection.getMatrix(new Matrix4f());
		draw(barrel, matrix, Math.abs(matrix.m11()), true, shaders);
	}

	public static void finish() {
		if (drawn) uniforms.endFrame();
	}

	private static void draw(Barrel b, Matrix4f vp, float focal, boolean local, boolean shaders) {
		var mc = Minecraft.getInstance();
		var target = mc.gameRenderer.mainRenderTarget();
		if (target.getColorTextureView() == null || target.getDepthTextureView() == null) return;
		var tip = vp.transform(new Vector4f(b.tip, 1));
		var base = vp.transform(new Vector4f(b.base, 1));
		if (tip.w < .12f || base.w < .06f) return;
		int w = target.width, h = target.height;
		float height = Math.min(.48f, .31f*focal/tip.w);
		if (height*h < 3) return;
		float x = .5f+.5f*tip.x/tip.w, y = .5f+.5f*tip.y/tip.w;
		float aspect = (float)w/h;
		float dx = Math.clamp((.5f+.5f*base.x/base.w-x)*aspect/height,-.52f,.52f);
		float dy = Math.clamp((.5f+.5f*base.y/base.w-y)/height,-.32f,.32f);
		float aim = local ? AimState.progress(mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.cameraEntityPartialTicks) : 0;
		// Copy only the patch sampled by this plume, including a guard band for refraction.
		int left = Math.max(0,(int)((x-.73f*height/aspect)*w)-8);
		int bottom = Math.max(0,(int)((y-.34f*height)*h)-8);
		int right = Math.min(w,(int)((x+.73f*height/aspect)*w)+9);
		int top = Math.min(h,(int)((y+.83f*height)*h)+9);
		if (left >= right || bottom >= top) return;
		if (scene == null) scene = new TextureTarget("Barrel heat",w,h,GpuFormat.RGBA8_UNORM,null);
		else if (scene.width != w || scene.height != h) scene.resize(w,h);
		if (uniforms == null) uniforms = new DynamicGpuDataStorageMapped<>("Barrel heat",48,GpuBuffer.USAGE_UNIFORM,8);
		var device = RenderSystem.getDevice();
		var encoder = device.createCommandEncoder();
		encoder.copyTextureToTexture(target.getColorTexture(),scene.getColorTexture(),0,left,bottom,left,bottom,right-left,top-bottom);
		// Iris maps the hand's reversed depth into a separate band starting at 0.4375.
		float depth = shaders ? -.4375f : local ? -1 : 1+(tip.z/tip.w-1)*(device.getDeviceInfo().isZZeroToOne() ? 1 : .5f);
		try (var pass = encoder.createRenderPass(() -> "Barrel heat", RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
			pass.setUniform("Scene",scene.getColorTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.setUniform("SceneDepth",target.getDepthTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.setUniform("Plume",uniforms.writeData(buf -> Std140Builder.intoBuffer(buf)
					.putVec4(x,y,height/aspect,height)
					.putVec4(dx,dy,depth,b.light)
					.putVec4(b.heat,b.time,0,1-.6f*aim)));
			drawn = true;
			pass.draw(6,1,0,0);
		}
	}
}
