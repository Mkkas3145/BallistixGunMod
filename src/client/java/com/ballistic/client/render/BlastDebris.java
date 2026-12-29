package com.ballistic.client.render;

import com.ballistic.gun.Grenade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.ArrayList;
import java.util.Random;

final class BlastDebris {
	private static final ArrayList<Piece> pieces=new ArrayList<>();
	private static final class Piece {
		Vec3 pos,prev,velocity;
		int age,life;
		Piece(Vec3 pos,Vec3 v,int life) { this.pos=prev=pos; velocity=v; this.life=life; }
	}
	static void clear() { pieces.clear(); }
	static void emit(Grenade g) {
		Random rng=new Random(g.getId());
		for(int i=0;i<132 && pieces.size()<550;i++) {
			var v=new Vec3(rng.nextGaussian(),rng.nextGaussian()+.58,rng.nextGaussian()).normalize();
			pieces.add(new Piece(g.getBoundingBox().getCenter(),v.scale(.25+rng.nextDouble()*1.24),7+rng.nextInt(19)));
		}
	}
	static void tick(ClientLevel level) {
		pieces.removeIf(p->{
			if (++p.age>=p.life) return true;
			p.prev=p.pos;
			var hit=level.clip(new ClipContext(p.pos,p.pos.add(p.velocity),ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE,CollisionContext.empty()));
			p.pos=hit.getLocation();
			if (hit.getType()!=HitResult.Type.MISS) {
				var n=Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
				p.pos=p.pos.add(n.scale(.012));
				p.velocity=p.velocity.subtract(n.scale(1.6*n.dot(p.velocity))).scale(.47);
				if (p.velocity.lengthSqr()<.001) return true;
			}
			p.velocity=p.velocity.scale(.88).add(0,-.026,0);
			return false;
		});
	}
	static void submit(LevelSubmitContext ctx) {
		if (pieces.isEmpty()) return;
		var mc=Minecraft.getInstance();
		var eye=ctx.gameRenderer().mainCamera().position();
		float dt=mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(),RenderTypes.lightning(),(pose,out)->{
			for(var p:pieces) {
				var head=p.prev.lerp(p.pos,dt).subtract(eye);
				var tail=head.subtract(p.velocity.scale(.94));
				float a=1-(p.age+dt)/p.life;
				var side=head.cross(p.velocity).normalize().scale(.018*a);
				int color=((int)(255*a)<<24)|0xff9125;
				vertex(out,pose,head.add(side),color);
				vertex(out,pose,head.subtract(side),color);
				vertex(out,pose,tail.subtract(side),0x00d53909);
				vertex(out,pose,tail.add(side),0x00d53909);
			}
		});
	}
	private static void vertex(VertexConsumer out,PoseStack.Pose pose,Vec3 point,int color) {
		out.addVertex(pose,(float)point.x,(float)point.y,(float)point.z).setColor(color);
	}
}
