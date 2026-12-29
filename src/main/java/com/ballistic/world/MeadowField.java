package com.ballistic.world;

import static com.ballistic.world.HighlandTerrain.noise;

/** World-space gradients shared across species and chunk borders. No seed is sent to clients.
 * The server adds the world seed for patch boundaries, coverage and species selection. */
public record MeadowField(float height, float leanX, float leanZ, float warmth) {
	// Rotate the sampling lattice away from both block axes. A block only owns
	// roots inside its half-open bounds. Blades can cross any edge, even into
	// a different chunk. Sampling a union gives exactly the same set of roots.
	private static final double DX=.3357, DZ=.1849, INV=1/(DX*DX+DZ*DZ);
	public static final double ROOTS_PER_BLOCK = INV;

	@FunctionalInterface
	public interface Roots {
		void accept(double x,double z,int id);
	}

	public static void scatter(int x,int z,int width,int depth,Roots roots) {
		double low=(x*DX+z*DZ)*INV, high=low+(width*DX+depth*DZ)*INV;
		double left=(z*DX-(x+width)*DZ)*INV, right=left+(width*DZ+depth*DX)*INV;
		for (int i=(int)Math.floor(low);i<=Math.floor(high);i++) {
			for (int j=(int)Math.floor(left);j<=Math.floor(right);j++) {
				double u=i+.10+.80*HighlandTerrain.random(7351,i,j);
				double v=j+.10+.80*HighlandTerrain.random(7352,i,j);
				double px=u*DX-v*DZ, pz=u*DZ+v*DX;
				if (px>=x && px<x+width && pz>=z && pz<z+depth)
					roots.accept(px,pz,(int)(HighlandTerrain.random(7353,i,j)*0x1p31));
			}
		}
	}

	public static MeadowField at(double x,double z) {
		double a=noise(5101,x,z,19), b=noise(5102,x,z,13);
		double u=x+4.1*b, v=z+3.7*a;
		double growth=.64*noise(5103,u,v,8.7)+.36*noise(5104,u,v,3.1);
		return new MeadowField((float)(.94+.135*growth),
				(float)(.24*a+.11*noise(5105,u,v,5)), (float)(.26*b+.09*noise(5106,u,v,4)),
				(float)(.63*noise(5107,u,v,12)+.37*noise(5108,u,v,4)));
	}

	public int tint(int rgb) {
		int red=Math.clamp(Math.round(((rgb>>16)&255)*(.96f+.24f*warmth)),0,255);
		int green=Math.clamp(Math.round(((rgb>>8)&255)*(.97f+.08f*warmth)),0,255);
		int blue=Math.clamp(Math.round((rgb&255)*(.94f-.14f*warmth)),0,255);
		return 0xff000000 | red<<16 | green<<8 | blue;
	}
}
