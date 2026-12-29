package com.ballistic.world;

import com.ballistic.RoadVehicle;
import com.ballistic.RuinDetailBlock;
import com.ballistic.StreetFixtureBlock;
import com.ballistic.StreetPart;
import com.ballistic.UtilityLineBlock;
import net.minecraft.core.Direction;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.RuinDetailBlock.Kind.*;
import static com.ballistic.StreetPart.*;
import static com.ballistic.world.HighlandTerrain.random;

/** Street segments own their positive verge. All positions, including the far
 * ends of wires and signal arms, are recomputed on both sides of a chunk seam. */
record Streets(SettlementPlan.Town town, RoadVehicle.Writer write) {
	void build(int x0,int z0) {
		int p=town.pitch();
		for (int x=x0-Math.floorMod(x0-town.x(),p)-p;x<=x0+15+7;x+=p)
			for (int z=z0-Math.floorMod(z0-town.z(),p)-p;z<=z0+15+7;z+=p) {
				if (town.street(x,z)!=0) continue;
				if (hasSignals(town,x,z)) junction(x,z);
				if (town.street(x+p/2,z)==0) segment(x,z,true);
				if (town.street(x,z+p/2)==0) segment(x,z,false);
			}
	}

	private void fixture(int x,int y,int z,StreetPart part,Direction face) {
		write.put(x,y,z,StreetFixtureBlock.of(part,face));
	}

	static boolean hasSignals(SettlementPlan.Town town,int x,int z) {
		if (!town.city() || !town.mainRoad(x,z)) return false;
		int count=0;
		for (var d:Direction.Plane.HORIZONTAL)
			if (town.street(x+10*d.getStepX(),z+10*d.getStepZ())==0) count++;
		return count>=3;
	}

	private void junction(int x,int z) {
		for (var face:Direction.Plane.HORIZONTAL) {
			int dx=face.getStepX(),dz=face.getStepZ(), ax=-dz,az=dx;
			if (town.street(x+10*dx,z+10*dz)!=0) continue;
			int a=x+5*dx-4*ax,b=z+5*dz-4*az;
			if (town.margin(a,b)>=0) continue;
			for (int h=1;h<=5;h++)
				fixture(a,h,b,h==1?POLE_BASE:h==3?PEDESTRIAN:POLE,face);
			fixture(a,6,b,ELBOW,face);
			fixture(a+ax,6,b+az,ARM,face);
			fixture(a+2*ax,6,b+2*az,SIGNAL,face);
			if (town.mainRoad(x+10*dx,z+10*dz))
				for (int k=5;k<=6;k++) for (int side:new int[]{-4,4})
					write.put(x+k*dx+side*ax,0,z+k*dz+side*az,WARNING_TILE.defaultBlockState());
		}
	}

	private boolean verge(int x,int z,int dx,int dz) {
		int mid=town.pitch()/2;
		return town.street(x+mid*dx,z+mid*dz)==0
				&& town.contains(x-town.x(),z-town.z());
	}

	private void segment(int x,int z,boolean east) {
		int p=town.pitch(), half=p/2, dx=east?1:0,dz=1-dx;
		Direction face=east?Direction.NORTH:Direction.WEST;
		boolean arterial=town.mainRoad(x+dx*half,z+dz*half);
		if (town.city()) {
			// Keep covers out of crossing stripes and off the centre paint.
			write.put(x+dx*12+dz,0,z+dz*12+dx,MANHOLE.defaultBlockState());
		}
		if (!verge(x,z,dx,dz)) return;
		int a=x+4*dz,b=z+4*dx;
		boolean next=verge(x+p*dx,z+p*dz,dx,dz);
		boolean prev=verge(x-p*dx,z-p*dz,dx,dz);
		// Feeders run along a continuous street, never across a merged lot.
		// The higher north-south circuits clear the east-west lines at crossings.
		if ((prev || next) && (east || arterial || !town.city())) {
			int height=east?8:10;
			for (int k=8;k<=8+half;k+=half) {
				int u=a+dx*k,v=b+dz*k;
				boolean transformer=k==8 && (!prev || random(town.salt()+281,u,v)<.24);
				for (int h=1;h<height;h++) {
					if (transformer && h==height-1) fixture(u,h,v,TRANSFORMER,face);
					else write.put(u,h,v,RuinDetailBlock.detail(MAST,face));
				}
				write.put(u,height,v,RuinDetailBlock.detail(WIRE,face));
				if (k==8 || next) for (int t=1;t<half;t++)
					write.put(u+dx*t,height,v+dz*t,UtilityLineBlock.line(face.getClockWise().getAxis(),half,t));
			}
		}
		if (town.city()) fixture(a+dx*(p-9),1,b+dz*(p-9),HYDRANT,face);
		int i=x-town.x(),j=z-town.z();
		// Leave fire bays and station driveways unobstructed.
		var site=town.facility(i,j);
		if (site==Facility.FIRE || site==Facility.FUEL || site==Facility.PARKING) return;
		boolean school=town.use(i,j)==SettlementPlan.Use.SCHOOL || site==Facility.NURSERY;
		boolean stop=arterial && (Math.floorMod((east?i:j)/p,3)==(east?0:1) || east && town.hospital(i,j))
				|| !town.city() && (east?j:i)==0 && (east?i:j)==0 && east;
		if (stop) {
			for (int k=-2;k<=2;k++) {
				int u=a+dx*(14+k)+dz,v=b+dz*(14+k)+dx;
				boolean end=Math.abs(k)==2;
				write.put(u,0,v,SIDEWALK.defaultBlockState());
				write.put(u-dz,0,v-dx,SIDEWALK.defaultBlockState());
				fixture(u,1,v,end?SHELTER_SUPPORT:BENCH,face);
				fixture(u,2,v,end?SHELTER_SUPPORT:k==0?TIMETABLE:SHELTER_BACK,face);
				fixture(u,3,v,end?STOP_ROOF:ROOF,face);
			}
			fixture(a+14*dx+dz,3,b+14*dz+dx,SIGN_BUS,face);
		} else if (school || !town.contains(i-p*dz,j-p*dx)) {
			for (int k=10;k<half-4;k++)
				fixture(a+k*dx,1,b+k*dz,k%3==1 || k==half-5?RAIL_POST:RAIL,face);
		}
	}
}
