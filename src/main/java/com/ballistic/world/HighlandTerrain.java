package com.ballistic.world;

/** Stateless fields in world coordinates. No chunk-local random sequence or mutable noise cache. */
final class HighlandTerrain {
	static final int SEA = 63;
	static final int BOTTOM = -64;

	private HighlandTerrain() {}

	static double random(long seed, int x, int z) {
		long n = seed + x * 0x632BE59BD9B4E019L + z * 0x9E3779B97F4A7C15L;
		n = (n ^ n >>> 30) * 0xBF58476D1CE4E5B9L;
		n = (n ^ n >>> 27) * 0x94D049BB133111EBL;
		return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
	}

	private static double smooth(double x) {
		return x*x*(3 - 2*x);
	}

	private static double ramp(double lo, double hi, double x) {
		return smooth(Math.clamp((x-lo)/(hi-lo), 0, 1));
	}

	private static double mix(double a, double b, double t) {
		return a + (b-a)*t;
	}

	static double noise(long seed, double x, double z, double scale) {
		x /= scale;
		z /= scale;
		int i = (int)Math.floor(x), j = (int)Math.floor(z);
		double u = smooth(x-i), v = smooth(z-j);
		double a = mix(random(seed,i,j), random(seed,i+1,j), u);
		double b = mix(random(seed,i,j+1), random(seed,i+1,j+1), u);
		return mix(a,b,v)*2-1;
	}

	// One large, irregular island per region. The ocean margin keeps adjacent regions continuous.
	static final int REGION = 3584;

	private static int local(int coordinate) {
		return Math.floorMod(coordinate + REGION/2, REGION) - REGION/2;
	}

	static boolean nearLanding(int x, int z, int radius) {
		int dx = local(x), dz = local(z);
		return dx*dx + dz*dz < radius*radius;
	}

	record Land(double height, double road, double track, double river, boolean field, boolean developed) {
		Land(double height, double road, double track, double river, boolean field) {
			this(height,road,track,river,field,false);
		}
		boolean bridge() {
			return road <= 4.5 && river < 21;
		}

		int deckTop() {
			return road > 3.5 ? 70 : 69;
		}

		boolean deckSolid(int y) {
			return bridge() && y <= deckTop() && (y >= 68 || (Math.abs(river - 9) < 1.2 && road < 3));
		}

		boolean cleared() {
			return developed || road < 6 || track < 2.8 || field;
		}
	}

	static double elevation(long seed, int x, int z) {
		return land(seed, x, z).height;
	}

	static Land land(long seed, int x, int z) {
		Land base = natural(seed,x,z);
		var plan = SettlementPlan.at(seed,x,z);
		var garrison=plan.base();
		if (garrison!=null) base=garrison.grade(base,x,z);
		var town = plan.near(x,z,46);
		if (town != null) return town.grade(base,x,z);
		var site = plan.outposts().at(x,z);
		return site == null ? base : site.grade(base,x,z);
	}

	static double ring(long seed, int x, int z) {
		double roadX = local(x) + 76*noise(seed+55,x,z,324);
		double roadZ = local(z) + 63*noise(seed+56,x,z,298);
		return Math.sqrt(.91*roadX*roadX + 1.12*roadZ*roadZ) - 701
				+ 83*noise(seed+59,x,z,341) + 21*noise(seed+60,x,z,140);
	}

	static Land natural(long seed, int x, int z) {
		int rx = local(x);
		int rz = local(z);
		double wx = rx + 74*noise(seed+5,x,z,252) + 23*noise(seed+7,x,z,84);
		double wz = rz + 65*noise(seed+11,x,z,225) + 19*noise(seed+10,x,z,62);
		double coast = 1230 - Math.sqrt(wx*wx*.92 + wz*wz*1.13)
				+ 155*noise(seed+12,x,z,362) + 52*noise(seed+14,x,z,105) + 9*noise(seed+15,x,z,21);
		// Let valleys break through to the sea, leaving coves and small headlands.
		double radius = Math.sqrt(.92*rx*rx + 1.13*rz*rz);
		double bay = 1 - Math.abs(noise(seed+16,wx,wz,369));
		coast -= 310*ramp(.61,.97,bay)*ramp(888,1190,radius);
		coast += 72*noise(seed+18,wx,wz,101)*ramp(940,1120,radius);
		coast = mix(coast,-190,ramp(1630,1780,Math.max(Math.abs(rx), Math.abs(rz))));
		double offshore = 32 + 7*noise(seed+1,x,z,124);
		if (coast < -180) return new Land(offshore, 9999, 9999, 9999, false);

		// Broad shoulders and ridgelines alternate with low rolling ground.
		double mass = noise(seed+13,x,z,345) + .29*noise(seed+17,x,z,132);
		double upland = ramp(.06,.93,mass);
		double ridge = 1 - Math.abs(noise(seed+23,wx,wz,152) + .16*noise(seed+29,x,z,47));
		double relief = upland*(24 + 43*ridge*ridge + 6*noise(seed+31,x,z,54));
		double hills = noise(seed+37,x,z,107)*6.4 + noise(seed+38,x,z,39)*2.35;
		double ground = 82 + 9*mass + hills + relief;
		double detail = (.87+upland*1.6)*noise(seed+61,x,z,13) + .36*noise(seed+67,x,z,5);

		// Sweep a ring and two connecting routes over the island, with a level cross section.
		double ring = ring(seed,x,z);
		double chord = rz - 117 - 65*noise(seed+57,x,0,260) + 22*noise(seed+62,x,0,121);
		double road = ring > 0 ? ring : Math.min(-ring, Math.abs(chord));
		double track = ring > 0 ? 9999 : Math.abs(rx + 203 + 87*noise(seed+58,0,z,251));
		double riverX = rx - 342 - 110*noise(seed+41,z,0,290) - 27*noise(seed+42,z,0,97);
		double river = Math.abs(riverX);
		double riverWidth = 12 + 5*noise(seed+43,x,z,86);
		double grade = 79 + 5*mass + .31*hills + 12*upland;
		double graded = mix(69,grade,ramp(23,103,river));
		double roadBlend = ramp(5,45+upland*60,road);
		coast = Math.max(coast, 100 - road*1.55);
		ground = mix(graded,ground,roadBlend);
		detail *= Math.min(roadBlend, .2+.8*ramp(2,10,track));
		double bank = 56 + 10*ramp(-10,6,river-riverWidth);
		double valley = mix(bank,ground,ramp(riverWidth+5,riverWidth+81,river));
		// Abutments at both ends meet the bridge at deck level.
		double crossingGrade = mix(55,69,ramp(12,21,river));
		double inland = mix(mix(crossingGrade,graded,ramp(21,40,river)), valley, roadBlend);
		double beach = mix(offshore,59,ramp(-180,-13,coast)) + 6*ramp(-15,14,coast);
		beach -= 9*(1-ramp(7,42,river))*ramp(-120,-12,coast);
		double h = mix(beach,inland,ramp(10,96,coast)) + detail*ramp(-180,0,coast);
		h = mix(80,h,ramp(10,95,Math.sqrt(rx*rx+rz*rz)));

		// Rotated plots with narrow verges, grouped on the lower slopes.
		double a = (x*.96+z*.28)/88, b = (z*.96-x*.28)/57;
		boolean field = coast>125 && river>62 && road>9 && track>4 && mass<.24 && noise(seed+71,x,z,139)<.32
				&& noise(seed+83,x,z,166)>-.08 && random(seed+84,(int)Math.floor(a),(int)Math.floor(b))<.64
				&& Math.abs(a-Math.rint(a))>.027 && Math.abs(b-Math.rint(b))>.037;
		return new Land(h,road,track,river,field);
	}

	record Column(int y, int slope, double moisture, double patch, double variation, int deep, int soil, Land land) {}

	static Column column(long seed, int x, int z) {
		return column(seed,x,z,land(seed,x,z),elevation(seed,x+1,z),elevation(seed,x,z+1));
	}

	static Column column(long seed,int x,int z,Land land,double east,double south) {
		int y = (int)Math.floor(land.height);
		double dx = east - land.height;
		double dz = south - land.height;
		int slope = (int)Math.round(Math.sqrt(dx*dx+dz*dz));
		double moisture = .68*noise(seed+71,x,z,139) + .32*noise(seed+73,x,z,41);
		double patch = noise(seed+79,x,z,20)*.7 + noise(seed+82,x,z,7)*.3;
		double variation = random(seed+89,x,z);
		int deep = (int)(15 + 7*noise(seed+97,x,z,58));
		int soil = Math.max(1,(int)(3.5 + 2*patch + variation) - slope);
		return new Column(y, slope, moisture, patch, variation, deep, soil, land);
	}
}
