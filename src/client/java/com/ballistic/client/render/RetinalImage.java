package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;

/** Capture one retinal imprint, then refocus the live image independently of camera motion. */
final class RetinalImage {
	private static final RenderPipeline PIPELINE=register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/retina"))
			.withVertexShader(Ballistic.id("core/retina"))
			.withFragmentShader(Ballistic.id("core/retina"))
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Exposure",UniformType.UNIFORM_BUFFER)
					.withUniform("Imprint",UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("Live",UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
	private static RenderPipeline register(RenderPipeline p) {
		try { return RenderPipelines.precompiled(p,RenderPassLayouts.COLOR_ONLY); }
		catch (IllegalStateException e) { return p; }
	}
	private static TextureTarget imprint,live;
	private static boolean pending;
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;

	static void init() {}
	static void expose() { pending=true; }

	static void capture() {
		if (!pending) return;
		pending=false;
		var target=Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (imprint==null) imprint=new TextureTarget("Flash memory",target.width,target.height,GpuFormat.RGBA8_UNORM,null);
		else if (imprint.width!=target.width || imprint.height!=target.height) imprint.resize(target.width,target.height);
		imprint.copyColorFrom(target);
	}

	static void render(float strength,float time,float x,float y) {
		if (strength<=0 || time>=1) {
			if (imprint!=null) { imprint.destroyBuffers(); imprint=null; }
			if (live!=null) { live.destroyBuffers(); live=null; }
			return;
		}
		if (imprint==null || time<0 && strength>=.71f) return;
		var target=Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (live==null) live=new TextureTarget("Flash focus",target.width,target.height,GpuFormat.RGBA8_UNORM,null);
		else if (live.width!=target.width || live.height!=target.height) live.resize(target.width,target.height);
		live.copyColorFrom(target);
		var device=RenderSystem.getDevice();
		if (uniforms==null) uniforms=new DynamicGpuDataStorageMapped<>("Flash exposure",16,GpuBuffer.USAGE_UNIFORM,4);
		try (var pass=device.createCommandEncoder().createRenderPass(()->"Flash recovery",RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
			var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
			pass.setUniform("Live",live.getColorTextureView(),sampler);
			pass.setUniform("Imprint",imprint.getColorTextureView(),sampler);
			pass.setUniform("Exposure",uniforms.writeData(b->Std140Builder.intoBuffer(b).putVec4(strength,time,x,y)));
			pass.draw(6,1,0,0);
		} finally { uniforms.endFrame(); }
	}
}
