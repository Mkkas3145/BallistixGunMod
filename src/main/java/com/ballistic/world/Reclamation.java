package com.ballistic.world;

import static com.ballistic.world.HighlandTerrain.noise;

/** Shared by terrain generation and chunk meshing. No chunk-local RNG or seed sync. */
public final class Reclamation {
	private Reclamation() {}

	// Skew the broad districts relative to street axes and feather their edges.
	public static float wear(double x, double z) {
		double a=x+.38*z, b=z-.38*x;
		return (float)Math.clamp(.53 + .52*noise(8117,a,b,67) + .29*noise(8118,a,b,23)
				+ .12*noise(8119,a,b,6.5),0,1);
	}

	public static float damp(double x,double z) {
		return (float)Math.clamp(.18 + .64*wear(x,z) + .39*noise(8116,x,z,16),0,1);
	}

	// Coordinates in the plane of a facade. The low frequencies describe whole
	// patches of delamination. Shorter ones break up the chipped margins.
	public static double spall(long plane, double u, double y) {
		return noise(plane,u+.18*y,.8*y-.16*u,2.35)
				+.40*noise(plane+1,u-.21*y,y,.98)
				+.18*noise(plane+2,u,y,.43);
	}

	// Broken runs of weeds with open stretches between them, independent of the block grid.
	public static double verge(double x, double z) {
		double u=x+.47*z, v=z-.47*x;
		return Math.clamp(.86+1.72*noise(8141,u,v,2.6)+.68*noise(8142,u,v,1.1),0,2.6);
	}

	public static double ripple(double x,double z) {
		return .065*noise(8138,x,z,.52)+.024*noise(8139,x,z,.21);
	}

	public static double pool(double x,double z) {
		return noise(8120,x+.45*z,z-.45*x,3.6)+.32*noise(8121,x,z,1.5);
	}
}
