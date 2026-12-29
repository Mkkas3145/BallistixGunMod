package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.gun.Grenade;
import com.ballistic.item.GrenadeItem.Kind;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Quaternionf;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class GrenadeRenderer extends EntityRenderer<Grenade,GrenadeRenderer.State> {
	public static class State extends EntityRenderState {
		final ItemStackRenderState body=new ItemStackRenderState();
		final Quaternionf rotation=new Quaternionf();
		float lift,scale;
		boolean visible;
	}
	private final ItemModelResolver models;
	public GrenadeRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		models=ctx.getItemModelResolver();
		shadowRadius=.09f;
	}
	@Override public State createRenderState() { return new State(); }
	@Override public void extractRenderState(Grenade g,State s,float dt) {
		super.extractRenderState(g,s,dt);
		s.visible=!g.active() || g.kind()==Kind.SMOKE;
		if (!s.visible) return;
		s.scale=g.kind()==Kind.MOLOTOV?.249f:.17f;
		g.rotation(dt,s.rotation);
		float up=Math.abs(1-2*(s.rotation.x*s.rotation.x+s.rotation.z*s.rotation.z));
		// Match the mesh's support height as it tips from its base onto its side.
		s.lift=.08f;
		if (g.onGround() && g.kind()!=Kind.MOLOTOV) {
			float side=(float)Math.sqrt(Math.max(0,1-up*up));
			s.lift=g.kind()==Kind.FRAG ? (float)Math.hypot(.046f*side,.07f*up) : .034f*side+.073f*up;
		}
		models.updateForNonLiving(s.body,new ItemStack(g.kind().item()),ItemDisplayContext.NONE,g);
		var layers=(ItemStackRenderStateAccessor)s.body;
		if (g.kind()==Kind.MOLOTOV) {
			GrenadeMesh.flame(s.body,s.ageInTicks,1);
		} else if (layers.ballistic$activeLayerCount()>=3) {
			layers.ballistic$layers()[2].setLocalTransform(DrinkAnim.HIDDEN);
			float t=Math.min(1,s.ageInTicks/6);
			layers.ballistic$layers()[1].setLocalTransform(t>=1 || g.active() || g.cooked()?DrinkAnim.HIDDEN:
					new Matrix4f().translate(.42f+1.8f*t,.9f+1.6f*t-2.8f*t*t,.5f)
							.rotateZ(5*t).translate(-.42f,-.9f,-.5f));
		}
	}
	@Override public void submit(State s,PoseStack pose,SubmitNodeCollector out,CameraRenderState camera) {
		if (!s.visible) return;
		pose.pushPose();
		pose.translate(0,s.lift,0);
		pose.rotate(s.rotation);
		float scale=s.scale;
		pose.scale(scale,scale,scale);
		s.body.submit(pose,out,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
		pose.popPose();
	}
}
