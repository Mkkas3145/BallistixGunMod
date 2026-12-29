package com.ballistic.client.render;

import com.ballistic.gun.Grenade;
import com.ballistic.item.GrenadeItem.Kind;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Half-block cells, buoyant advection and diffusion with impermeable solid boundaries.
 * The same field supplies the volume shader and the nameplate visibility check. */
final class SmokeCloud {
	static final int WIDTH=18, HEIGHT=12, STRIDE=WIDTH*HEIGHT, CELLS=STRIDE*WIDTH, MAX_CUTS=16;
	final Vec3 center;
	final Kind kind;
	final int seed;
	final float ambient;
	final int life;
	int age;
	private float[] density;
	private float[] next;
	private final List<SmokeGust> gusts=new ArrayList<>();
	private float[] transport;

	void disperse(ClientLevel level,Vec3 origin) {
		if (kind!=Kind.SMOKE || origin.distanceToSqr(center)>12*12) return;
		var gust=new SmokeGust(level,origin,center,solid);
		if (gust.empty()) return;
		if (gusts.size()>=4) gusts.removeFirst();
		gusts.add(gust);
		if (transport==null) transport=new float[CELLS];
	}

	// The ping-pong buffer holds the previous density after every solver step.
	float sample(int i,float partial) {
		if (kind!=Kind.SMOKE) return density[i];
		return next[i]+partial*(density[i]-next[i]);
	}
	private final boolean[] solid;
	private final float[] curl;
	static final class Cut {
		final Vec3 a;
		Vec3 b;
		int time;
		final boolean muzzle;
		Cut(Vec3 a,Vec3 b,int time,boolean muzzle) { this.a=a; this.b=b; this.time=time; this.muzzle=muzzle; }
	}
	final List<Cut> cuts=new ArrayList<>();

	SmokeCloud(Grenade grenade,ClientLevel level) {
		kind=grenade.kind();
		seed=grenade.getId();
		center=grenade.getBoundingBox().getCenter();
		ambient=level.getMaxLocalRawBrightness(BlockPos.containing(center))/15f;
		life=switch(kind) { case SMOKE -> Grenade.SMOKE_TICKS; case FRAG -> 46; case FLASH -> 6; case MOLOTOV -> Grenade.FIRE_TICKS; };
		// Fragmentation bursts use a procedural volume and never sample a simulation grid.
		density=kind==Kind.FRAG?null:new float[CELLS];
		next=kind==Kind.SMOKE?new float[CELLS]:null;
		solid=kind==Kind.SMOKE?new boolean[CELLS]:null;
		curl=kind==Kind.SMOKE?new float[CELLS]:null;
		if (kind==Kind.MOLOTOV) {
			age=grenade.elapsed();
			java.util.Arrays.fill(density,-10);
			for (var patch:grenade.firePoints()) {
				var delta=patch.point().subtract(center);
				int i=8+Math.round((float)delta.x*2)+WIDTH*(8+Math.round((float)delta.z*2));
				density[i]=(float)delta.y;
				density[i+324]=patch.ignition();
				density[i+648]=patch.end();
			}
		}
		if (kind!=Kind.SMOKE) return;
		for (int i=0;i<CELLS;i++) curl[i]=(float)Math.sin(i*.13+seed);
		updateSolids(level);
		// Reconstruct an already deployed screen when entering tracking range.
		int elapsed=Math.min(life,grenade.elapsed());
		for (int i=0;i<Math.min(elapsed,56);i++) { evolve(); age++; }
		age=elapsed;
	}

	private void updateSolids(ClientLevel level) {
		var pos=new BlockPos.MutableBlockPos();
		for (int z=0;z<WIDTH;z++) for (int y=0;y<HEIGHT;y++) for (int x=0;x<WIDTH;x++) {
			double px=center.x+(x-8.5)*.5, py=center.y+(y-2.5)*.5, pz=center.z+(z-8.5)*.5;
			pos.set(px,py,pz);
			var shape=level.getBlockState(pos).getCollisionShape(level,pos);
			int i=x+y*WIDTH+z*STRIDE;
			solid[i]=!shape.isEmpty() && shape.bounds().move(pos).inflate(.001).contains(px,py,pz);
			if (solid[i]) density[i]=0;
		}
	}

	boolean tick(ClientLevel level) {
		if (++age>=life) return true;
		if (kind==Kind.SMOKE) {
			if (age%20==0) updateSolids(level);
			evolve();
			cuts.removeIf(c -> age-c.time>=14);
		}
		return false;
	}

	private float flux(int i,int step,float velocity) {
		if (solid[i+step]) return 0;
		return (density[i+step]-density[i])*(.044f+Math.max(0,velocity));
	}

	private void evolve() {
		float t=age*.095f;
		float pressure=.14f+.19f*Math.max(0,1-age/60f);
		float drift=.045f*(float)Math.sin(t*.37+seed);
		for (int z=1;z<WIDTH-1;z++) for (int y=1;y<HEIGHT-1;y++) for (int x=1;x<WIDTH-1;x++) {
			int i=x+y*WIDTH+z*STRIDE;
			if (solid[i]) { next[i]=0; continue; }
			float dx=x-8.5f,dz=z-8.5f,dy=y-2.5f;
			float rr=dx*dx+dz*dz, r=(float)Math.sqrt(rr+1);
			float noise=curl[i]+(float)Math.sin(t+y*.87f+x*.54f+z*.25f);
			float vx=pressure*dx/r+drift-.012f*dz*noise;
			float vz=pressure*dz/r+.012f*dx*noise;
			float vy=.17f-.039f*dy+.042f*noise;
			float value=density[i]+flux(i,-1,vx)+flux(i,1,-vx)
					+flux(i,-WIDTH,vy)+flux(i,WIDTH,-vy)+flux(i,-STRIDE,vz)+flux(i,STRIDE,-vz);
			float decay=.004f+.028f*Math.max(0,r-5.35f)+.035f*Math.max(0,dy-4);
			if (age>life-75) decay+=.028f;
			next[i]=Math.clamp(value*(1-decay),0,1);
			if (rr<2.6f && dy>=0 && dy<2 && age<life-70) {
				float source=1;
				for (var gust:gusts) source=Math.min(source,gust.emission(i));
				next[i]=Math.max(next[i],source);
			}
		}
		if (!gusts.isEmpty()) gusts.removeIf(gust->gust.step(next,transport,solid));
		var swap=density; density=next; next=swap;
	}

	void cut(Vec3 from,Vec3 to,boolean muzzle) {
		if (kind!=Kind.SMOKE || age>life-5) return;
		Vec3 v=to.subtract(from);
		double len=v.lengthSqr();
		if (len<1e-7 || from.add(v.scale(Math.clamp(center.subtract(from).dot(v)/len,0,1))).distanceToSqr(center)>36) return;
		Vec3 a=from.subtract(center),b=to.subtract(center);
		for (int i=cuts.size()-1;i>=0;i--) {
			Cut c=cuts.get(i);
			if (muzzle && c.muzzle && c.a.distanceToSqr(a)<.00001 && c.b.distanceToSqr(b)<.00001) {
				cuts.remove(i);
				break;
			}
			if (!muzzle && !c.muzzle && age-c.time<=2 && c.b.distanceToSqr(a)<.00001 && c.b.subtract(c.a).normalize().dot(v.normalize())>.995) {
				c.b=b; c.time=age;
				return;
			}
		}
		if (cuts.size()>=MAX_CUTS) cuts.removeFirst();
		cuts.add(new Cut(a,b,age,muzzle));
	}

	boolean hides(Vec3 eye,Vec3 target) {
		if (kind!=Kind.SMOKE) return false;
		Vec3 d=target.subtract(eye);
		double len=d.length();
		if (len<.25) return false;
		d=d.scale(1/len);
		Vec3 origin=eye.subtract(center);
		double closest=-origin.dot(d);
		if (closest < -6 || closest>len+6 || origin.add(d.scale(closest)).lengthSqr()>36) return false;
		float depth=0;
		for (double t=Math.max(.1,closest-6);t<Math.min(len,closest+6);t+=.25) {
			Vec3 p=origin.add(d.scale(t));
			int x=(int)Math.floor(p.x*2+9),y=(int)Math.floor(p.y*2+3),z=(int)Math.floor(p.z*2+9);
			if (x<0 || y<0 || z<0 || x>=WIDTH || y>=HEIGHT || z>=WIDTH) continue;
			double r2=p.x*p.x+p.z*p.z+2*(p.y-.85)*(p.y-.85);
			float rho=density[x+y*WIDTH+z*STRIDE]*(float)Math.clamp((17-r2)/11,0,1);
			for (Cut c:cuts) {
				Vec3 v=c.b.subtract(c.a);
				double u=Math.clamp(p.subtract(c.a).dot(v)/v.lengthSqr(),0,1);
				if (p.distanceToSqr(c.a.add(v.scale(u)))<.09*(1-(age-c.time)/14.0)) rho*=.08f;
			}
			depth+=rho;
			if (depth>2) return true;
		}
		return false;
	}
}
