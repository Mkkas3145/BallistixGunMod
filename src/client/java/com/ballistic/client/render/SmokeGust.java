package com.ballistic.client.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import static com.ballistic.client.render.SmokeCloud.*;

/** Finite-volume transport of existing smoke away from a detonation. */
final class SmokeGust {
	private static final double RADIUS = 5;
	private static final int PUSH_TICKS = 18;
	private final float[] vx = new float[CELLS], vy = new float[CELLS], vz = new float[CELLS];
	private final int[] cells = new int[CELLS];
	private int count, ticks;

	SmokeGust(ClientLevel level, Vec3 origin, Vec3 center, boolean[] solid) {
		// Sample cover once per explosion. Only unobstructed cells get the impulse.
		for (int z=1; z<WIDTH-1; z++) for (int y=1; y<HEIGHT-1; y++) for (int x=1; x<WIDTH-1; x++) {
			int i=x+y*WIDTH+z*STRIDE;
			if (solid[i]) continue;
			Vec3 point=center.add((x-8.5)*.5, (y-2.5)*.5, (z-8.5)*.5);
			Vec3 delta=point.subtract(origin);
			double r2=delta.lengthSqr();
			if (r2>=RADIUS*RADIUS) continue;
			if (level.clip(new ClipContext(origin, point, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, CollisionContext.empty())).getType()!=HitResult.Type.MISS) continue;
			if (r2<1e-8) delta=new Vec3(0,1,0);
			// A cell can send at most its own mass to its three downstream neighbours.
			double speed=.96*(1-r2/(RADIUS*RADIUS));
			double scale=speed/(Math.abs(delta.x)+Math.abs(delta.y)+Math.abs(delta.z));
			vx[i]=(float)(delta.x*scale);
			vy[i]=(float)(delta.y*scale);
			vz[i]=(float)(delta.z*scale);
			cells[count++]=i;
		}
	}

	boolean empty() { return count==0; }

	// The plume leaving the canister is swept away until the local flow subsides.
	float emission(int i) {
		float force=Math.abs(vx[i])+Math.abs(vy[i])+Math.abs(vz[i]);
		return Math.clamp((ticks-52*force+7)/7f,0,1);
	}

	boolean step(float[] field, float[] before, boolean[] solid) {
		if (ticks<PUSH_TICKS) {
			float strength=1f-(float)ticks*ticks/(PUSH_TICKS*PUSH_TICKS);
			System.arraycopy(field,0,before,0,CELLS);
			for (int n=0; n<count; n++) {
				int i=cells[n];
				if (solid[i]) continue;
				float mass=before[i]*strength;
				transfer(field,solid,i,1,vx[i],mass);
				transfer(field,solid,i,WIDTH,vy[i],mass);
				transfer(field,solid,i,STRIDE,vz[i],mass);
			}
			for (int i=0; i<CELLS; i++) field[i]=Math.clamp(field[i],0,1);
		}
		return ++ticks>=52;
	}

	private static void transfer(float[] field, boolean[] solid, int i, int stride, float v, float mass) {
		int dest=i+(v>0 ? stride : -stride);
		if (solid[dest]) return;
		float moved=mass*Math.abs(v);
		field[i]-=moved;
		field[dest]+=moved;
	}
}
