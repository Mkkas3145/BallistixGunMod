package com.ballistic.client.render;

/** Shared server clock, no local RNG. The shader continues these phases from the eye to each plant. */
record WindField(float dx, float dz, float base, float front, float ripple, float flutter) {
	private static final double TAU = 2 * Math.PI;

	static WindField at(double ticks, int dimension, double x, double z) {
		double t = ticks / 20 + Math.floorMod(dimension, 5003);
		double angle = dimension % 17 + .6 * Math.sin(.053 * t) + .29 * Math.sin(.128 * t);
		double dx = Math.cos(angle), dz = Math.sin(angle);
		double base = .38 + .25 * Math.sin(.153 * t) + .15 * Math.sin(.331 * t);
		// Keep the wave normals fixed while the breeze veers, so distant fronts never pivot around spawn.
		double a = dimension % 17;
		double along = x * Math.cos(a) + z * Math.sin(a);
		double across = z * Math.cos(a) - x * Math.sin(a);
		return new WindField((float)dx, (float)dz, (float)base,
				(float)((t * .91 - along * .112 - across * .035) % TAU),
				(float)((t * 2.06 - along * .27 + across * .12) % TAU),
				(float)((t * 5.84) % TAU));
	}

	float strength() {
		double crest = .5 + .5 * Math.sin(front);
		return (float)Math.clamp(base + .30 * crest * crest + .065 * Math.sin(ripple), .025, 1);
	}
}
