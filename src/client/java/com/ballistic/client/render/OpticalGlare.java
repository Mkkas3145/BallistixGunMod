package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModComponents;
import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.WeakHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Small depth-tested images of distant light sources, before volumetric smoke. */
public final class OpticalGlare {
	private OpticalGlare() {}
	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/optical_glare"))
			.withVertexShader(Ballistic.id("core/optical_glare"))
			.withFragmentShader(Ballistic.id("core/optical_glare"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Glare",UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth",UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(new BlendFunction(
					BlendFactor.ONE_MINUS_DST_COLOR,BlendFactor.ONE,BlendFactor.ZERO,BlendFactor.ONE)))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build();
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private record Source(Vec3 position, float radius, float power, boolean muzzle) {}
	private static final Map<Integer,Source> lenses = new HashMap<>();
	private static final Map<ItemQuads,Float> fronts = new WeakHashMap<>();
	private static final ArrayList<Pulse> flashes = new ArrayList<>();
	private static ClientLevel world;
	private static final class Pulse {
		final Vec3 origin, direction;
		long start;
		Pulse(Vec3 origin, Vec3 velocity) {
			this.origin = origin;
			direction = velocity.normalize();
		}
	}

	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (uniforms != null) uniforms.close();
		});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) ->
				mc.execute(() -> reset(null)));
	}

	private static void reset(ClientLevel level) {
		flashes.clear();
		lenses.clear();
		fronts.clear();
		world = level;
	}

	public static void begin() {
		var level = Minecraft.getInstance().level;
		if (level != world) reset(level);
		lenses.clear();
	}

	public static void fire(ClientLevel level, Vec3 origin, Vec3 velocity) {
		if (!level.hasChunkAt(BlockPos.containing(origin))) return;
		if (world != level) reset(level);
		flashes.add(new Pulse(origin,velocity));
	}

	private static float front(ItemQuads layer) {
		float z = Float.POSITIVE_INFINITY;
		for (var quad : layer.all()) for (int i=0;i<4;i++) z = Math.min(z,quad.position(i).z());
		return z;
	}

	// Work in the same frame and hand transform as the third-person attachment.
	public static void capture(AvatarRenderState state, ItemStackRenderState model, ItemStack gun, PoseStack pose) {
		if (world == null || state.isInvisible || state.isSpectator || state.isUsingItem || state.isVisuallySwimming
				|| state.isFallFlying || !gun.has(ModComponents.SIGHT)) return;
		float alignment = ThirdPersonPose.scopeAlignment(state.id);
		if (alignment <= 0 || !(world.getEntity(state.id) instanceof Player player)) return;
		var mc = Minecraft.getInstance();
		if (player == mc.player || player == mc.getCameraEntity() || !player.isAlive()) return;
		var refs = GunRefs.get(gun).orElse(null);
		var sight = refs == null ? null : refs.sight(gun);
		if (sight == null || sight.lens() == null || sight.lens().magnification() <= 1) return;
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		float partial = camera.cameraEntityPartialTicks;
		Vec3 toViewer = camera.pos.subtract(player.getEyePosition(partial)).normalize();
		double cosine = player.getViewVector(partial).dot(toViewer);
		float zoom = sight.lens().magnification();
		double cone = Math.toRadians(2.6 + 10.0/Math.sqrt(zoom));
		double offset = Math.max(0,1-cosine)/(1-Math.cos(cone));
		if (offset >= 1) return;

		float z = Float.POSITIVE_INFINITY;
		for (var layer : GunParts.quadsOf(refs.alias(gun.get(ModComponents.SIGHT))))
			z = Math.min(z,fronts.computeIfAbsent(layer,OpticalGlare::front));
		var layers = (ItemStackRenderStateAccessor)model;
		if (!Float.isFinite(z) || layers.ballistic$activeLayerCount()==0) return;
		var display = ((LayerRenderStateAccessor)layers.ballistic$layers()[0]).ballistic$itemTransform();
		var lens = new Vector3f(sight.sightPoint()).div(16);
		lens.z = z + refs.sightOffset(gun).z/16;
		pose.pushPose();
		display.apply(state.mainArm == HumanoidArm.LEFT,pose.last());
		var matrix = pose.last().pose();
		float radius = matrix.transformDirection(new Vector3f(sight.lens().radius()/16,0,0)).length();
		matrix.transformPosition(lens);
		pose.popPose();
		Vec3 source = camera.pos.add(lens.x,lens.y,lens.z);
		var at = BlockPos.containing(source);
		float light = world.getMaxLocalRawBrightness(at)/15f;
		// A narrow specular return sits inside the broader reflection from the coating.
		float daylight = world.getBrightness(net.minecraft.world.level.LightLayer.SKY,at)/15f;
		float weather = 1 - .38f*daylight*world.getRainLevel(partial);
		float reflection = (float)((.72*Math.exp(-2.6*offset)+.28*Math.exp(-32*offset))*(1-offset)*(1-offset));
		float power = alignment * reflection * weather * (.065f+1.50f*light*light) * (.55f+.16f*(float)Math.sqrt(zoom));
		lenses.put(state.id,new Source(source,radius,power,false));
	}

	private static float smooth(double x) {
		x = Math.clamp(x,0,1);
		return (float)(x*x*(3-2*x));
	}

	public static void render(CameraRenderState camera, Matrix4f vp) {
		if (lenses.isEmpty() && flashes.isEmpty()) return;
		var sources = new ArrayList<>(lenses.values());
		long now = System.nanoTime();
		for (var iterator=flashes.iterator();iterator.hasNext();) {
			Pulse f = iterator.next();
			if (f.start == 0) f.start = now;
			float t = (now-f.start)*1e-9f;
			if (t > .075f) { iterator.remove(); continue; }
			Vec3 delta = camera.pos.subtract(f.origin);
			float amount = smooth((delta.length()-6)/16);
			if (amount == 0) continue;
			float facing = (float)Math.max(0,f.direction.dot(delta.normalize()));
			float energy = amount*(.68f+1.45f*facing*facing)*(float)Math.exp(-Math.max(0,t-.011f)*56);
			sources.add(new Source(f.origin,.064f,energy,true));
		}
		if (sources.isEmpty()) return;
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (target.getColorTextureView()==null || target.getDepthTextureView()==null) return;
		var device = RenderSystem.getDevice();
		float depthScale = device.getDeviceInfo().isZZeroToOne() ? 1 : .5f;
		if (uniforms == null) uniforms = new DynamicGpuDataStorageMapped<>("Optical glare",48,GpuBuffer.USAGE_UNIFORM,16);
		try (var pass=device.createCommandEncoder().createRenderPass(() -> "Optical glare",
				RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
			pass.setUniform("SceneDepth",target.getDepthTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			for (var source : sources) {
				Vec3 v = source.position.subtract(camera.pos);
				var clip = vp.transform(new Vector4f((float)v.x,(float)v.y,(float)v.z,1));
				if (clip.w <= .12f || Math.abs(clip.x)>=clip.w || Math.abs(clip.y)>=clip.w) continue;
				float distance = (float)v.length();
				float px = .5f*target.height*Math.abs(camera.projectionMatrix.m11())/clip.w;
				float footprint = source.radius*px;
				float intensity = source.power / (1+distance*distance*(source.muzzle ? .000018f : .000043f));
				float size = Math.min(.022f*target.height,(float)Math.hypot(footprint,target.height*.0024f));
				// Compare the centre of the source with the scene before spreading any glare.
				float depth = 1+(clip.z/clip.w-1)*depthScale;
				pass.setUniform("Glare",uniforms.writeData(buf -> Std140Builder.intoBuffer(buf)
						.putVec4(clip.x/clip.w,clip.y/clip.w,depth,clip.w)
						.putVec4(target.width,target.height,size,Math.min(footprint*.66f,3.0f))
						.putVec4(intensity,source.muzzle?1:0,0,0)));
				pass.draw(6,1,0,0);
			}
		}
		uniforms.endFrame();
	}
}
