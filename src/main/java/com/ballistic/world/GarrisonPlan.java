package com.ballistic.world;

import java.util.List;

import static com.ballistic.world.HighlandTerrain.*;

/** Reserve a dry plateau after town growth. The two gates share a north/south service road. */
record GarrisonPlan(int x,int y,int z,int link,int bend) {
	static final int W=96, D=80;

	int margin(int a,int b) { return Math.max(Math.abs(a-x)-W,Math.abs(b-z)-D); }

	Land grade(Land base,int a,int b) {
		int edge=margin(a,b), dx=Math.abs(a-x), dz=b-z;
		int access=accessDistance(a,b);
		if (edge>40 && access>6) return base;
		double t=Math.clamp((edge-7)/33.0,0,1);
		double height=y+.5+(base.height()-y-.5)*t*t*(3-2*t);
		double road=edge<0 ? 9999 : base.road();
		road=Math.min(road,access);
		if (Math.abs(dz)<=D+6) road=Math.min(road,dx);
		return new Land(height,road,edge<=4?9999:base.track(),base.river(),
				base.field() && edge>6 && access>6,edge<=5);
	}

	int accessDistance(int a,int b) {
		int dz=b-z;
		if (link==0 || dz*link<=0 || Math.abs(dz)>Math.abs(link)) return 9999;
		return Math.abs(a-x-offset(Math.abs(dz),bend));
	}

	private static int offset(int d,int bend) {
		return (int)Math.round(Math.max(0,d-D-8)*bend*.5);
	}

	static GarrisonPlan find(long seed,int ox,int oz,List<SettlementPlan.Town> towns) {
		GarrisonPlan best=null;
		double bestCost=Double.MAX_VALUE;
		for (int a=-39;a<=39;a++) for (int b=-36;b<=36;b++) {
			int x=ox+a*32, z=oz+b*32;
			if (nearLanding(x,z,200)) continue;
			double cost=random(seed+13801,x,z)*5;
			var center=natural(seed,x,z);
			if (center.river()<W+55 || center.height()<69 || center.height()>126 || center.road()<50) continue;
			if (crowded(towns,x,z)) continue;
			double low=center.height(), high=low, sum=0;
			boolean dry=true;
			for (int i=-2;i<=2 && dry;i++) for (int j=-2;j<=2;j++) {
				var land=natural(seed,x+52*i,z+44*j);
				if (land.river()<30) { dry=false; break; }
				if (land.height()<66) cost+=120;
				low=Math.min(low,land.height());
				high=Math.max(high,land.height());
				sum+=land.height();
				if (land.road()<9) cost+=18;
			}
			if (!dry) continue;
			cost+=high-low;
			if (cost>=bestCost) continue;
			int link=0, bend=0;
			// Try the straight route first, then angle away from water and occupied parcels.
			search: for (int turn=0;turn<=4;turn++) {
				int slope=(turn%2==0?1:-1)*((turn+1)/2);
				for (int side=-1;side<=1;side+=2) {
					for (int d=D+8;d<355;d+=4) {
						int u=x+offset(d,slope), v=z+side*d;
						var land=natural(seed,u,v);
						if (land.river()<30 || land.height()<66) break;
						boolean endpoint=land.road()<=3.5, occupied=false;
						for (var town:towns) {
							int edge=town.margin(u,v);
							if (edge<=2 && town.street(u,v)<=3) endpoint=true;
							if (edge<-3) occupied=true;
						}
						if (occupied) break;
						if (endpoint) {
							link=d*side;
							bend=slope;
							break search;
						}
					}
				}
			}
			cost+=link==0?850:(Math.abs(link)-D)*.09+Math.abs(bend)*3;
			if (cost<bestCost) {
				bestCost=cost;
				best=new GarrisonPlan(x,Math.max(68,(int)(sum/25)),z,link,bend);
			}
		}
		return best;
	}

	private static boolean crowded(List<SettlementPlan.Town> towns,int x,int z) {
		for (var town:towns) {
			if (Math.abs(x-town.x())>town.width()+W+56 || Math.abs(z-town.z())>town.depth()+D+56) continue;
			for (var lot:town.lots()) {
				int half=town.pitch()/2;
				if (Math.abs(x-town.x()-lot.i()-half)<W+half+56 &&
						Math.abs(z-town.z()-lot.j()-half)<D+half+56) return true;
			}
		}
		return false;
	}
}
