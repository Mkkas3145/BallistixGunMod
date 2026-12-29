package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.GlassChip;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Two translucent facets and a brighter cut edge. The shard rotates about its own centre. */
public final class ChipRenderer extends EntityRenderer<GlassChip,ChipRenderer.State> {
	public static final class State extends EntityRenderState {
		float size,angle,tilt,bank,tip,breadth,air;
	}
	public ChipRenderer(EntityRendererProvider.Context context) { super(context); }
	@Override public State createRenderState() { return new State(); }
	@Override public void extractRenderState(GlassChip chip,State s,float partial) {
		super.extractRenderState(chip,s,partial);
		int seed=chip.getId();
		s.size=chip.width();
		s.tip=chip.tip();
		s.breadth=chip.breadth();
		s.air=chip.air(partial);
		// Fade from the contact orientation. Wrapping a moving angle during
		// this blend would flip the shard when it crosses a full turn.
		float spinTime=s.ageInTicks-(1-s.air)*3;
		s.angle=chip.heading()+(spinTime*(12+seed%13)%360-180)*s.air;
		s.tilt=((seed*57f+spinTime*(23+seed%19))%360-180)*s.air;
		s.bank=((seed*71f+spinTime*16)%360-180)*s.air;
	}

	@Override public void submit(State s,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0,.008+s.air*s.size*.42,0);
		pose.rotateDegrees(Axis.YP,s.angle);
		pose.rotateDegrees(Axis.XP,s.tilt);
		pose.rotateDegrees(Axis.ZP,s.bank);
		float a=s.size,b=s.breadth*a;
		float[] x={-.57f*a,s.tip*a,.53f*a},z={b,-b,.45f*b};
		int light=s.lightCoords;
		float h=Math.min(a*.065f,.0055f);
		collector.submitCustomGeometry(pose,RenderTypes.entityTranslucentCull(Ballistic.id("textures/item/reticle_white.png")),
				(matrix,buffer)->{
			for(int sign=-1;sign<=1;sign+=2) {
				for(int k=0;k<4;k++) {
					int i=k==3?0:sign>0?(3-k)%3:k;
					vertex(matrix,buffer,light,sign>0?0x87bddeeb:0x749fc7d4,x[i],sign*h,z[i],0,sign,0);
				}
			}
			for(int i=0;i<3;i++) {
				int j=(i+1)%3;
				float dx=x[j]-x[i],dz=z[j]-z[i],len=(float)Math.hypot(dx,dz);
				float nx=dz/len,nz=-dx/len;
				for(int k=0;k<4;k++) {
					int at=k<2?i:j;
					vertex(matrix,buffer,light,0xe2d1f3ff,x[at],k==1||k==2?h:-h,z[at],nx,0,nz);
				}
			}
		});
		pose.popPose();
	}
	private static void vertex(PoseStack.Pose pose,VertexConsumer out,int light,int color,float x,float y,float z,
			float nx,float ny,float nz) {
		out.addVertex(pose,x,y,z).setColor(color).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose,nx,ny,nz);
	}
}
