package com.ballistic.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static com.ballistic.world.SettlementPlan.*;
import static com.ballistic.world.HighlandTerrain.random;

/** Parcel programmes are assigned once, after roads have been joined. A
 * village gets local services, while a city also draws regional facilities. */
enum Facility {
	POLICE(1,0,.36), FIRE(1,0,.64), CIVIC(1,0,.28), HALL(0,1,.28), STATION(3,1,.59),
	CLINIC(2,1,.53), POST(2,1,.35), SENIOR(2,1,.61), LIBRARY(1,0,.45),
	NURSERY(3,1,.66), REFUGE(2,1,.8), WC(3,1,.44), BANK(3,0,.3),
	BAZAAR(2,1,.48), FUEL(4,1,.94), PARKING(5,1,.55),
	CONVENIENCE(7,2,.65), RESTAURANT(6,1,.45), CAFE(5,1,.37),
	PHARMACY(4,1,.45), SALON(3,0,.55), LAUNDRY(3,0,.61), VILLA(12,0,.73);

	private final int city,village;
	private final double radius;
	Facility(int city,int village,double radius) {
		this.city=city;
		this.village=village;
		this.radius=radius;
	}

	static Map<Parcel,Facility> plan(Town town) {
		var sites=new ArrayList<Parcel>();
		for (var lot:town.lots()) {
			var use=town.use(lot.i(),lot.j());
			if (use==Use.HOUSE || use==Use.FLATS) sites.add(lot);
		}
		var result=new HashMap<Parcel,Facility>();
		int p=town.pitch(), limit=Math.min(sites.size()*2/3,town.lots().size()/3);
		// Assign the first of each service before any duplicates. Preserve
		// established schools, hospitals, shops and industrial yards.
		for (int pass=0;pass<12 && result.size()<limit;pass++) for (var f:values()) {
			if (pass>=(town.city()?f.city:f.village) || result.size()>=limit) continue;
			double best=Double.NEGATIVE_INFINITY;
			Parcel choice=null;
			for (var site:sites) {
				int i=site.i(),j=site.j();
				boolean avenue=false;
				int access=0;
				for (int k=0;k<4;k++) {
					int x=town.x()+i+(k==0?0:k==1?p:p/2);
					int z=town.z()+j+(k==2?0:k==3?p:p/2);
					if (town.street(x,z)!=0) continue;
					access++;
					avenue|=town.mainRoad(x,z);
				}
				if (access==0) continue;
				double score=random(town.salt()+1900+f.ordinal(),i,j)-Math.abs(town.radius(i,j)-f.radius)*1.7;
				score+=switch(f) {
					case FIRE,FUEL,POLICE,PARKING -> (avenue?1.3:0)+.25*access;
					case NURSERY,VILLA,SENIOR -> avenue?-.7:.25;
					case PHARMACY -> town.city() && Math.abs(i)+Math.abs(j)<=4*p?1.4:0;
					case WC -> town.use(i,j+p)==Use.PARK || town.use(i+p,j)==Use.PARK ? 1:0;
					default -> avenue?.4:0;
				};
				if (pass>0) for (var e:result.entrySet()) if (e.getValue()==f) {
					int gap=Math.max(Math.abs(e.getKey().i()-i),Math.abs(e.getKey().j()-j))/p;
					score-=Math.max(0,4-gap)*.75;
				}
				if (score>best) { best=score; choice=site; }
			}
			if (choice!=null) {
				result.put(choice,f);
				sites.remove(choice);
			}
		}
		return Map.copyOf(result);
	}
}
