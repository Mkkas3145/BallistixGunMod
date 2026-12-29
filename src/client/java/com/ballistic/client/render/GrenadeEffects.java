package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.gun.Grenade;
import com.ballistic.item.GrenadeItem.Kind;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Depth-aware smoke and expanding hot gas, composited before the hand and scope. */
public final class GrenadeEffects {
	private static final List<SmokeCloud> clouds=new ArrayList<>();
	private static ClientLevel world;
	private static long pulse;
	private static float impulse;

	public static float[] shake() {
		float t=(System.nanoTime()-pulse)*1e-9f;
		if (t<0 || t>.65f || impulse<=0) return null;
		float w=impulse*(float)Math.exp(-8*t);
		return new float[]{-w*1.65f*(float)Math.sin(t*54),w*.74f*(float)Math.sin(t*68),w*(float)Math.sin(t*39)};
	}
	private static final int BYTES=16*(4+4+2*SmokeCloud.MAX_CUTS)+SmokeCloud.CELLS*4;
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static final RenderPipeline PIPELINE=register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/grenade_volume"))
			.withVertexShader(Ballistic.id("core/grenade_volume"))
			.withFragmentShader(Ballistic.id("core/grenade_volume"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Gas",UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth",UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

	static RenderPipeline register(RenderPipeline p) {
		try { return RenderPipelines.precompiled(p,RenderPassLayouts.COLOR_ONLY); }
		catch (IllegalStateException e) { return p; }
	}

	public static void init() {
		RetinalImage.init();
		BlastVolume.init();
		Grenade.effects=GrenadeEffects::burst;
		ClientTickEvents.END_CLIENT_TICK.register(GrenadeEffects::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(BlastDebris::submit);
	}

	private static void reset(ClientLevel level) {
		if (level!=world) {
			world=level;
			impulse=0;
			clouds.clear();
			BlastDebris.clear();
		}
	}

	private static void burst(Grenade g) {
		var mc=Minecraft.getInstance();
		if (mc.level==null || mc.level!=g.level()) return;
		reset(mc.level);
		if (g.kind()==Kind.FLASH && !FlashExposure.trigger(g)) return;
		if (g.kind()==Kind.FRAG) {
			BlastDebris.emit(g);
			if (mc.player!=null) {
				var eye=mc.player.getEyePosition();
				float force=(float)Math.max(0,1-eye.distanceTo(g.position())/22)*(g.visible(eye)?1:.26f);
				if (force>0) { pulse=System.nanoTime(); impulse=force; }
			}
		}
		clouds.removeIf(c -> c.seed==g.getId());
		if (clouds.size()>=24) {
			// Recycle transient flashes before persistent screens.
			var victim=clouds.stream().filter(c->c.kind!=Kind.SMOKE).findFirst().orElse(null);
			if (victim==null && g.kind()!=Kind.SMOKE) return;
			clouds.remove(victim==null?clouds.getFirst():victim);
		}
		clouds.add(new SmokeCloud(g,world));
	}

	private static void tick(Minecraft mc) {
		reset(mc.level);
		FlashExposure.tick(mc);
		if (world==null || mc.isPaused()) return;
		clouds.removeIf(c -> c.tick(world));
		BlastDebris.tick(world);
	}
	public static void disperse(ClientLevel level,Vec3 origin) {
		if (world==null || world!=level) return;
		for (var c:clouds) c.disperse(level,origin);
	}

	// One short channel per trigger pull, shared by the shooter and observers.
	// Keep it separate so an off-axis muzzle never bends the actual bullet channel.
	public static void muzzle(Vec3 eye,Vec3 muzzle) {
		for (var c:clouds) c.cut(eye,muzzle,true);
	}
	public static void bullet(Vec3 from,Vec3 to) {
		for (var c:clouds) c.cut(from,to,false);
	}
	public static boolean hides(Vec3 target) {
		if (clouds.isEmpty()) return false;
		var eye=Minecraft.getInstance().gameRenderer.mainCamera().position();
		for (var c:clouds) if (c.hides(eye,target)) return true;
		return false;
	}

	public static void render(CameraRenderState camera,Matrix4f vp) {
		RetinalImage.capture();
		if (clouds.isEmpty()) return;
		var mc=Minecraft.getInstance();
		if (world!=mc.level) return;
		var target=mc.gameRenderer.mainRenderTarget();
		if (target.getDepthTextureView()==null || target.getColorTextureView()==null) return;
		float partial=mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		var lights=new ArrayList<MuzzleLight.Glow>();
		for (var c:clouds) if (c.kind==Kind.MOLOTOV) {
			lights.add(new MuzzleLight.Glow(c.center,6,(float)(3.4+.63*Math.sin((c.age+partial)*1.36))
					*Math.min(1,(c.life-c.age)/14f),1,.41f,.09f));
		} else if (c.age<6 && c.kind!=Kind.SMOKE) {
			boolean frag=c.kind==Kind.FRAG;
			lights.add(new MuzzleLight.Glow(c.center,frag?9:13,frag?(float)(21*Math.exp(-.6*(c.age+partial))):(6-c.age-partial)*2.7f,1,frag?.56f:1,frag?.22f:1));
		}
		MuzzleLight.glows(camera,vp,lights);
		clouds.sort(Comparator.comparingDouble(c->-c.center.distanceToSqr(camera.pos)));
		var device=RenderSystem.getDevice();
		boolean gasDrawn=false,blastDrawn=false;
		Matrix4f inverse=new Matrix4f(vp).invert();
		float depth=device.getDeviceInfo().isZZeroToOne()?-1:-2;
		try(var pass=device.createCommandEncoder().createRenderPass(()->"BALLISTIC gas",RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			for (var c:clouds) {
				if (!camera.cullFrustum.isVisible(new AABB(c.center,c.center).inflate(6))) continue;
				Vec3 rel=c.center.subtract(camera.pos);
				float radius=c.kind==Kind.SMOKE?5:4;
				var bounds=BloodMist.Bounds.project(rel,radius,vp);
				if (bounds==null) continue;
				if (c.kind==Kind.FRAG) {
					blastDrawn=true;
					BlastVolume.draw(pass,target.getDepthTextureView(),inverse,bounds,rel,depth,c,partial);
					continue;
				}
				if (uniforms==null) uniforms=new DynamicGpuDataStorageMapped<>("BALLISTIC gas",BYTES,GpuBuffer.USAGE_UNIFORM,8);
				gasDrawn=true;
				pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
				pass.setUniform("SceneDepth",target.getDepthTextureView(),RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				var data=uniforms.writeData(buffer -> {
					var u=Std140Builder.intoBuffer(buffer).putMat4f(inverse)
							.putVec4(bounds.left(),bounds.bottom(),bounds.right(),bounds.top())
							.putVec4((float)rel.x,(float)rel.y,(float)rel.z,depth)
							.putVec4(c.age+partial,c.kind.ordinal(),c.ambient,c.seed%337)
							.putVec4(c.cuts.size(),c.life,radius,0);
					for (int i=0;i<SmokeCloud.MAX_CUTS;i++) {
						if (i>=c.cuts.size()) { u.putVec4(0,0,0,0).putVec4(0,0,0,0); continue; }
						var cut=c.cuts.get(i);
						var a=cut.a;
						var v=cut.b.subtract(a);
						u.putVec4((float)a.x,(float)a.y,(float)a.z,(c.age+partial-cut.time)/14)
								.putVec4((float)v.x,(float)v.y,(float)v.z,(float)(1/v.lengthSqr()));
					}
					for (int i=0;i<SmokeCloud.CELLS;i+=4)
						u.putVec4(c.sample(i,partial),c.sample(i+1,partial),c.sample(i+2,partial),c.sample(i+3,partial));
				});
				pass.setUniform("Gas",data);
				pass.draw(6,1,0,0);
			}
		} finally {
			if (gasDrawn) uniforms.endFrame();
			if (blastDrawn) BlastVolume.endFrame();
		}
	}
}
