package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Full resolution fragmentation bursts share one value-noise lattice across all frames. */
final class BlastVolume {
	private static final RenderPipeline PIPELINE=GrenadeEffects.register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/blast_volume"))
			.withVertexShader(Ballistic.id("core/grenade_volume"))
			.withFragmentShader(Ballistic.id("core/blast_volume"))
			.withShaderDefine("BLAST_VOLUME")
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Gas",UniformType.UNIFORM_BUFFER)
					.withUniform("SceneDepth",UniformType.COMBINED_IMAGE_SAMPLER)
					.withUniform("Lattice",UniformType.COMBINED_IMAGE_SAMPLER).build())
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static GpuTextureView lattice;

	static void init() {
		ClientLifecycleEvents.CLIENT_STARTED.register(mc->createLattice());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc->{
			if (lattice!=null) {
				var texture=lattice.texture();
				lattice.close();
				texture.close();
				lattice=null;
			}
			if (uniforms!=null) uniforms.close();
		});
	}

	private static void createLattice() {
		final int size=256;
		var values=new byte[size*size];
		new Random(0xBA11571CL).nextBytes(values);
		var pixels=ByteBuffer.allocateDirect(2*values.length);
		// G(x,y) = R(x+37,y+17), the next slice in blast_volume.fsh.
		for (int y=0;y<size;y++) for (int x=0;x<size;x++)
			pixels.put(values[y*size+x]).put(values[(y+17)%size*size+(x+37)%size]);
		var device=RenderSystem.getDevice();
		var texture=device.createTexture("BALLISTIC blast lattice",GpuTexture.USAGE_COPY_DST|GpuTexture.USAGE_TEXTURE_BINDING,
				GpuFormat.RG8_UNORM,size,size,1,1);
		device.createCommandEncoder().writeToTexture(texture,pixels.flip(),0,0,0,0,size,size);
		lattice=device.createTextureView(texture);
		uniforms=new DynamicGpuDataStorageMapped<>("BALLISTIC blast",8*16,GpuBuffer.USAGE_UNIFORM,8);
	}

	static void draw(RenderPass pass,GpuTextureView depthTexture,Matrix4f inverse,BloodMist.Bounds bounds,
			Vec3 rel,float depth,SmokeCloud c,float partial) {
		float age=c.age+partial;
		float radius=.14f+1.91f*(1-(float)Math.exp(-age*.43));
		float loft=1-(float)Math.exp(-Math.max(0,age-3)*.034);
		float ring=3.52f*(1-(float)Math.exp(-age*.21));
		float u=Math.clamp((age-13)/(c.life-13),0,1);
		float fade=1-u*u*(3-2*u);
		var data=uniforms.writeData(buffer->Std140Builder.intoBuffer(buffer).putMat4f(inverse)
				.putVec4(bounds.left(),bounds.bottom(),bounds.right(),bounds.top())
				.putVec4((float)rel.x,(float)rel.y,(float)rel.z,depth)
				.putVec4(age,0,c.ambient,c.seed%337)
				.putVec4(radius+.26f*loft,loft,fade,ring));
		pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE,pass.activeSubpass()));
		pass.setUniform("Gas",data);
		pass.setUniform("SceneDepth",depthTexture,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		pass.setUniform("Lattice",lattice,RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
		pass.draw(6,1,0,0);
	}

	static void endFrame() { uniforms.endFrame(); }
}
