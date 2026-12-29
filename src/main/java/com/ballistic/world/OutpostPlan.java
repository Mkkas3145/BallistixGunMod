package com.ballistic.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.ballistic.world.HighlandTerrain.*;

/** Small, independent clearings. Their search consumes none of the town or road RNG. */
final class OutpostPlan {
	enum Kind { GARAGE, FARM, LODGE, RELAY }

	// These cells line up with chunk boundaries. Even the longest approach stays in its own cell.
	private static final int N = 16, CELL = REGION/N, MARGIN = 46;
	private final Site[] grid = new Site[N*N];
	final List<Site> sites;

	record Site(int x,int y,int z,int side,Kind kind,long salt,int approach) {
		// Local -v points towards the road or downhill.
		int worldX(int u,int v) {return x + switch (side) {case 0->u;case 1->-v;case 2->-u;default->v;};}
		int worldZ(int u,int v) {return z + switch (side) {case 0->v;case 1->u;case 2->-v;default->-u;};}

		Land grade(Land base,int a,int b) {
			int dx=a-x, dz=b-z;
			if (Math.abs(dx)>42 || Math.abs(dz)>42 || base.road()<=4.7) return base;
			int u=switch(side) {case 0->dx;case 1->dz;case 2->-dx;default->-dz;};
			int v=switch(side) {case 0->dz;case 1->-dx;case 2->-dz;default->dx;};
			int margin=Math.max(Math.abs(u)-14,Math.abs(v)-12);
			double track=base.track();
			if (v<=-4 && v>=-approach) {
				double bend=1.6*Math.sin(Math.PI*(-v-4)/(approach-4));
				track=Math.min(track,Math.abs(u-bend));
			}
			if (margin>=14 && track==base.track()) return base;
			double t=Math.clamp(margin/14.0,0,1);
			double height=y+.5+(base.height()-y-.5)*t*t*(3-2*t);
			return new Land(height,base.road(),track,base.river(),base.field() && margin>2 && track>2,
					margin<=3);
		}
	}

	Site at(int x,int z) {
		return grid[Math.floorMod(z+REGION/2,REGION)/CELL*N+Math.floorMod(x+REGION/2,REGION)/CELL];
	}

	OutpostPlan(long seed,int ox,int oz,List<SettlementPlan.Town> towns,GarrisonPlan garrison) {
		var accepted=new ArrayList<Site>();
		for (int i=0;i<grid.length;i++) {
			int ax=ox-REGION/2+i%N*CELL, az=oz-REGION/2+i/N*CELL;
			var rng=new Random(Double.doubleToLongBits(random(seed+9173,ax,az)));
			if (rng.nextDouble()<.31) continue;
			Site best=null;
			double bestScore=Double.MAX_VALUE;
			for (int n=0;n<12;n++) {
				int x=ax+rng.nextInt(MARGIN,CELL-MARGIN),z=az+rng.nextInt(MARGIN,CELL-MARGIN);
				if (garrison!=null && (garrison.margin(x,z)<84 || garrison.accessDistance(x,z)<88)) continue;
				var base=natural(seed,x,z);
				if (base.height()<69 || base.height()>132 || base.river()<62 || base.road()<20
						|| nearLanding(x,z,90) || crowded(x,z,towns,accepted)) continue;
				int y=(int)Math.floor(base.height());
				double change=survey(seed,x,y,z);
				if (change>4.5) continue;
				int side=0, approach=17;
				double slope=Double.MAX_VALUE;
				// Look in all four directions. A road stop must have a real driveway.
				for (int k=0;k<4;k++) {
					int ux=k==1?1:k==3?-1:0, uz=k==0?-1:k==2?1:0;
					for (int distance=16;distance<=42;distance+=2) {
						var edge=natural(seed,x+ux*distance,z+uz*distance);
						if (edge.river()<29 || edge.height()<67) break;
						if (edge.road()<=4.7 || distance==16) {
							double cost=edge.road()<=4.7 ? distance-50 : edge.height();
							if (cost<slope) {
								side=k;
								slope=cost;
								approach=distance+1;
							}
							if (cost<0) break;
						}
						if (edge.road()>42-distance+9) break;
					}
				}
				Kind kind=slope<0 ? Kind.GARAGE : base.field()?Kind.FARM
						:y>99 || rng.nextInt(5)==0?Kind.RELAY:Kind.LODGE;
				double score=change+rng.nextDouble()*4-(kind==Kind.GARAGE || kind==Kind.FARM ? 3 : 0);
				if (score<bestScore) {
					bestScore=score;
					best=new Site(x,y,z,side,kind,rng.nextLong(),approach);
				}
			}
			if (best!=null) {
				accepted.add(best);
				grid[i]=best;
			}
		}
		sites=List.copyOf(accepted);
	}

	private static boolean crowded(int x,int z,List<SettlementPlan.Town> towns,List<Site> accepted) {
		for (var town:towns) if (town.margin(x,z)<96) return true;
		for (var site:accepted) {
			int a=x-site.x, b=z-site.z;
			if (a*a+b*b<155*155) return true;
		}
		return false;
	}

	private static double survey(long seed,int x,int y,int z) {
		double change=0;
		for (int a=-14;a<=14;a+=7) for (int b=-14;b<=14;b+=7) {
			var land=natural(seed,x+a,z+b);
			if (land.road()<11 || land.river()<40 || land.height()<67) return Double.MAX_VALUE;
			change=Math.max(change,Math.abs(land.height()-y-.5));
		}
		return change;
	}
}
