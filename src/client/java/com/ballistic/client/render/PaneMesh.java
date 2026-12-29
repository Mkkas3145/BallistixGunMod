package com.ballistic.client.render;

import com.ballistic.PaneFracture;
import com.ballistic.PaneFracture.Point;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;

import java.util.Random;

/** Two faces of one fractured sheet. The glass, chipped lip and cracks share the same contour. */
final class PaneMesh {
	private final QuadEmitter out;
	private final TextureAtlasSprite glass,edge;
	private final boolean alongX;
	private final int u,v;
	private final Random random;

	PaneMesh(QuadEmitter out,TextureAtlasSprite glass,TextureAtlasSprite edge,BlockPos pos,boolean alongX) {
		this.out=out;
		this.glass=glass;
		this.edge=edge;
		this.alongX=alongX;
		u=(alongX?pos.getX():-pos.getZ())&3;
		v=(-pos.getY())&3;
		random=new Random(pos.asLong()^0xb7a);
	}

	void draw(PaneFracture pane) {
		for(var tile:pane.strips()) sheet(tile.a(),tile.b(),tile.c(),tile.d(),glass,0xffffffff,0);
		var lines=pane.edges();
		for(int i=0;i<lines.size();i++) {
			var e=lines.get(i);
			if(e.border()) continue;
			Point a=e.a(),b=e.b();
			line(a,b,.0038f,0xc8e1f6ff);
			var next=lines.get((i+1)%lines.size());
			if(!b.equals(next.a()) || next.border()) continue;
			Point c=next.b();
			float dx=b.x()-a.x(),dy=b.y()-a.y();
			float ex=c.x()-b.x(),ey=c.y()-b.y();
			if(dx*ey-dy*ex<.00004f) continue;
			// The right-hand normal of a contour points into the remaining sheet.
			float length=(float)Math.hypot(dx+ex,dy+ey);
			if(length<.012f) continue;
			float vx=(dy+ey)/length,vy=-(dx+ex)/length;
			float reach=random.nextFloat(.055f,.16f);
			Point bend=extend(pane,b,vx,vy,reach*.57f,.0023f,0xb1daf4ff);
			float kink=random.nextFloat(-.48f,.48f);
			extend(pane,bend,vx+vy*kink,vy-vx*kink,reach*.43f,.0015f,0x98daf4ff);
			if(random.nextBoolean()) extend(pane,bend,vx*.5f-vy,vy*.5f+vx,.032f,.0012f,0x82daf4ff);
		}
	}

	private Point extend(PaneFracture pane,Point a,float dx,float dy,float dist,float width,int tint) {
		Point end=a;
		for(int i=1;i<=12;i++) {
			Point p=new Point(a.x()+dx*dist*i/12,a.y()+dy*dist*i/12);
			if(!pane.contains(p.x(),p.y())) break;
			end=p;
		}
		if(end!=a) line(a,end,width,tint);
		return end;
	}

	private void line(Point a,Point b,float width,int tint) {
		float dx=b.x()-a.x(),dy=b.y()-a.y();
		float scale=width/(float)Math.max(.001,Math.hypot(dx,dy));
		Point p=new Point(a.x()-dy*scale,a.y()+dx*scale),q=new Point(a.x()+dy*scale,a.y()-dx*scale);
		Point s=new Point(b.x()+dy*scale,b.y()-dx*scale),t=new Point(b.x()-dy*scale,b.y()+dx*scale);
		sheet(p,q,s,t,edge,tint,.0018f);
	}

	private void sheet(Point a,Point b,Point c,Point d,TextureAtlasSprite sprite,int tint,float lift) {
		for (int sign=-1;sign<=1;sign+=2) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.TRANSLUCENT).ambientOcclusion(TriState.FALSE);
			for (int i=0;i<4;i++) {
				int index=(sign>0)==alongX?i:3-i;
				Point p=switch(index) {case 0->a;case 1->b;case 2->c;default->d;};
				float depth=.5f+sign*(.045f+lift);
				float x=Math.clamp(p.x(),0,1),y=Math.clamp(p.y(),0,1);
				out.pos(i,alongX?x:depth,y,alongX?depth:x)
						.uv(i,sprite.getU((u+x)/4),sprite.getV((v+1-y)/4)).color(i,tint);
			}
			out.emit();
		}
	}
}
