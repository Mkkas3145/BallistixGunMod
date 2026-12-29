package com.ballistic.world;

import java.util.Random;

import static com.ballistic.world.HighlandTerrain.random;
import static com.ballistic.world.SettlementPlan.*;

/** Local +v points away from the street. The building can move within the plot;
 * the pavement, service paths and shared alleys stay on the parcel edges. */
record BuildingPlot(int side, int w, int d, int du, int dv, int left, int right, int back) {
	private static final int[] DX={0,1,0,-1}, DZ={-1,0,1,0};

	static BuildingPlot plan(Town town,int i,int j,Use use,Random rng,boolean legacy) {
		int p=town.pitch(), half=p/2, limit=half-4;
		int x=town.x()+i+half,z=town.z()+j+half;
		boolean central=Math.abs(i+half)<=p && Math.abs(j+half)<=p;
		int side=central ? (j<0 ? 2 : 0) : rng.nextInt(4);
		int streets=0;
		for (int k=0;k<4;k++) {
			if (town.street(x+DX[k]*half,z+DZ[k]*half)==0 ||
					legacy && town.contains(i+DX[k]*p,j+DZ[k]*p)) streets|=1<<k;
		}
		for (int k=0;k<4 && (streets & (1<<side))==0;k++) side=(side+1)&3;

		// Retain the original random stream for materials, damage and old-world repairs.
		int w=switch (use) {
			case HOUSE -> 9+rng.nextInt(3);
			case SCHOOL -> limit-3;
			case DEPOT -> limit-2;
			default -> limit-3-rng.nextInt(2);
		};
		int d=switch (use) {
			case HOUSE -> 8+rng.nextInt(3);
			case SCHOOL -> limit-4;
			case DEPOT -> limit-3;
			default -> limit-4-rng.nextInt(2);
		};
		if (legacy || use==Use.PARK || use==Use.CHECKPOINT || use==Use.YARD)
			return new BuildingPlot(side,w,d,0,0,-limit,limit,limit);

		long salt=town.salt();
		if (town.city()) {
			// Keep the room/stair minima for each floor plan. Narrow apartment
			// wings shorten the recessed corner too, preserving the last bedroom.
			switch (use) {
				case FLATS -> {
					w=14+(int)(random(salt+831,i,j)*3);
					d=10+(int)(random(salt+832,i,j)*5);
				}
				case SCHOOL, MARKET, DEPOT -> {
					w-=(int)(random(salt+833,i,j)*4);
					d-=(int)(random(salt+834,i,j)*4);
				}
				default -> {}
			}
		}
		// Reclaim the verge on one axis only. Even at a T junction the
		// projecting corners then stay out of the intersecting carriageway.
		boolean rearFree=(streets & (1<<((side+2)&3)))==0;
		boolean extendBack=rearFree && (Integer.bitCount(streets)==3 || random(salt+835,i,j)<.55);
		int left=-limit,right=limit,back=limit;
		if (extendBack) back+=3;
		else {
			if ((streets & (1<<((side+3)&3)))==0) left-=3;
			if ((streets & (1<<((side+1)&3)))==0) right+=3;
		}

		// Shops favour the pavement, schools a forecourt. Bias lateral siting
		// towards a party boundary so the opposite side can open into a yard.
		double lateral=random(salt+836,i,j);
		lateral=.5-.5*Math.cos(Math.PI*lateral);
		double setback=random(salt+837,i,j);
		if (use==Use.MARKET) setback*=setback;
		if (use==Use.SCHOOL || use==Use.DEPOT) setback=Math.sqrt(setback);
		int du=left+w+2+(int)Math.round(lateral*(right-left-2*w-4));
		int dv=-limit+d+3+(int)Math.round(setback*(back+limit-2*d-5));
		return new BuildingPlot(side,w,d,du,dv,left-du,right-du,back-dv);
	}
}
