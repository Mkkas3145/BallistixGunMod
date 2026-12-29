package com.ballistic.world;

import com.ballistic.Fixture;
import com.ballistic.StreetPart;
import com.ballistic.StreetFixtureBlock;
import com.ballistic.RuinDetailBlock.Kind;
import static com.ballistic.RuinDetailBlock.detail;
import com.ballistic.FurnitureBlock;
import com.ballistic.RoadPropBlock;
import com.ballistic.RoadVehicle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkAccess;

import static com.ballistic.Fixture.*;
import static com.ballistic.ModBlocks.*;
import static com.ballistic.world.RuinedTown.finish;
import static com.ballistic.world.RuinedTown.window;

/** Two 69 m wings, a daylight courtyard and two independently accessible stair cores.
 * All measurements are local to the four-parcel campus. Never write across chunks. */
final class HospitalBuilder {
	private static final int FLOORS=7, ROOF=5*FLOORS;
	private static final Block WALL=finish("white_stucco").block(), PLINTH=finish("basalt_ashlar").block();
	private static final Block PAVING=finish("flagstone").block(), CAP=finish("fair_concrete").slab();
	private static final Block TILE=TILES.get(7);
	private static final int[] SIGNS={-1,1};
	private final int x,z,y,left,right,front,back;
	private final long salt;
	private final ChunkAccess chunk;
	private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();

	HospitalBuilder(SettlementPlan.Town town,ChunkAccess chunk) {
		x=town.x()+town.pitch(); z=town.z()+town.pitch(); y=town.y();
		salt=town.salt();
		this.chunk=chunk;
		left=chunk.getPos().getMinBlockX()-x;
		front=chunk.getPos().getMinBlockZ()-z;
		right=left+15; back=front+15;
	}

	private void put(int u,int h,int v,BlockState state) {
		if (u>=left && u<=right && v>=front && v<=back)
			chunk.setBlockState(pos.set(x+u,y+h,z+v),state);
	}

	private void box(int u,int h,int v,int a,int k,int b,Block block) {
		for (int i=Math.max(left,Math.min(u,a));i<=Math.min(right,Math.max(u,a));i++)
			for (int j=Math.max(front,Math.min(v,b));j<=Math.min(back,Math.max(v,b));j++)
				for (int t=h;t<=k;t++) put(i,t,j,block.defaultBlockState());
	}

	private void prop(Fixture piece,int u,int h,int v,int facing) {
		FurnitureBlock.place(this::put,0,piece,u,h,v,facing);
	}

	void build() {
		if (left>40 || right< -40 || front>40 || back< -40) return;
		for (int u=Math.max(-34,left);u<=Math.min(34,right);u++)
			for (int v=Math.max(-32,front);v<=Math.min(32,back);v++) column(u,v);
		for (int floor=0;floor<FLOORS;floor++) {
			int h=5*floor;
			for (int sign:SIGNS) {
				core(sign,h);
				for (int center=-20;center<=20;center+=8) {
					if (center+4<left || center-4>right) continue;
					// Two rows of rooms facing a five metre circulation and stretcher lane.
					for (int row:SIGNS) {
						int wall=sign*(20+row*3);
						if (wall+9<front || wall-9>back) continue;
						if (Math.abs(center)==4 && (floor==0 || floor==1 && sign<0 && row>0)) continue;
						room(center,h,wall,sign*row,floor,sign);
					}
					if (HighlandTerrain.random(salt+h,center,sign)>.29)
						prop(STRIP_LIGHT,center,h+4,sign*20,0);
				}
				if (floor==0) admissions(sign);
				else if (floor==1 && sign<0) gallery();
				for (int end:SIGNS) service(sign,end,h);
			}
		}
		exterior();
	}

	private void column(int u,int v) {
		int a=Math.abs(u),b=Math.abs(v);
		if (a<16 && b<8) {
			put(u,0,v,(a<=2 || b<=1 ? PAVING : MOSSY_SOIL).defaultBlockState());
			return;
		}
		boolean end=b==32 || b==8 && a<=16;
		boolean side=a==34 || a==16 && b<8;
		boolean shell=end || side;
		boolean court=a<=16 && b<=8;
		boolean stair=a>=30 && a<=31 && b<=2;
		boolean lobby=a<=6 && v>=-30 && v<=-25;
		for (int f=0;f<=FLOORS;f++) {
			int h=f*5;
			if (!(stair && f>0 && f<FLOORS) && !(f==1 && lobby))
				put(u,h,v,(shell || f==FLOORS ? CONCRETE : TILE).defaultBlockState());
			if (!shell) continue;
			if (f==FLOORS) {
				put(u,h+1,v,CAP.defaultBlockState());
				continue;
			}
			boolean door=f==0 && (end && a<=2 || side && !court && Math.abs(b-20)<=2);
			int t=end?u:v;
			boolean bay=end ? a<24 && Math.floorMod(t,8)>=3 && Math.floorMod(t,8)<=5
					: !court && b>6 && b<29 && Math.floorMod(t,6)<2;
			boolean window=bay && !(f==0 && end && a<=8) && !(v==-32 && a<6 && f==1);
			for (int j=door?4:1;j<=4;j++) {
				if (window && (j==2 || j==3)) put(u,h+j,v,window(end?Direction.SOUTH:Direction.EAST));
				else put(u,h+j,v,(j==4 || t%8==0 || a==34 && b==32 ? CONCRETE :
						f==0 && j==1 ? PLINTH : WALL).defaultBlockState());
			}
		}
	}

	private void core(int s,int h) {
		if (s*34<left && s*16<left || s*34>right && s*16>right) return;
		// Fire stairs. Each run arrives at a landing with a clear route back around it.
		box(s*29,h+1,-2,s*29,h+4,2,CONCRETE);
		box(s*32,h+1,-2,s*32,h+4,2,CONCRETE);
		if (h+5<ROOF) {
			var stair=finish("tread_plate").stairs().defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH);
			var underside=stair.setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.FACING,Direction.NORTH);
			for (int i=30;i<=31;i++) for (int j=0;j<5;j++) {
				put(s*i,h+1+j,j-2,stair);
				if (j>0) put(s*i,h+j,j-2,underside);
			}
		}
		// Inoperative lifts, facing the main hall.
		box(s*17,h+1,-4,s*21,h+4,4,CONCRETE);
		for (int v=-3;v<=3;v+=3) {
			prop(LIFT_PANEL,s*22,h+1,v,s>0?3:1);
			prop(LIFT_PANEL,s*22,h+1,v+1,s>0?3:1);
		}
		for (int z=-16;z<=16;z+=8) prop(STRIP_LIGHT,s*26,h+4,z,1);
		for (int end:SIGNS) {
			int v=end*12;
			for (int i=-2;i<=2;i++) prop(i==0 ? NURSE_STATION : RECEPTION,s*29,h+1,v+i,s>0?3:1);
			prop(OFFICE_CHAIR,s*30,h+1,v,s>0?1:3);
			prop(MEDICINE_CART,s*31,h+1,v+2,0);
			prop(WHEELCHAIR,s*33,h+1,v-2,s>0?1:3);
		}
	}

	private void service(int s,int end,int h) {
		// Staff changing rooms and utility rooms in the four corners.
		box(s*25,h+1,end*24,s*25,h+4,end*31,WALL);
		for (int i=25;i<=33;i++) box(s*i,h+(i==28 || i==29?4:1),end*23,s*i,h+4,end*23,WALL);
		int turn=end>0 ? 2 : 0;
		for (int i=26;i<=31;i++) prop(end>0?LOCKER:SUPPLY_CABINET,s*i,h+1,30*end,turn);
		prop(SINK,32*s,h+1,27*end,s>0?1:3);
		prop(end>0?CHAIR:MEDICINE_CART,s*27,h+1,27*end,turn);
		prop(STRIP_LIGHT,s*29,h+4,end*27,0);
	}

	private void admissions(int sign) {
		// Separate the public entrance and ambulance intake. Keep the route to the garden open.
		for (int side:SIGNS) {
			box(side*8,1,sign*23,side*8,4,sign*31,CONCRETE);
			box(side*8,1,sign*9,side*8,4,sign*17,CONCRETE);
			int u=side*5;
			for (int j=-2;j<=2;j++) {
				prop(j==0 ? NURSE_STATION : RECEPTION,u,1,sign*26+j,side<0?1:3);
				prop(sign<0 ? WAITING_SEAT : WHEELCHAIR,u,1,sign*13+j,side<0?3:1);
			}
			prop(OFFICE_CHAIR,u+side,1,sign*26,side<0?3:1);
			prop(sign<0?WHEELCHAIR:GURNEY,u,1,sign*30,sign<0?0:2);
		}
	}

	private void gallery() {
		for (int x=-7;x<=7;x++) {
			box(x,6,-31,x,6,-31,CAP);
			box(x,6,-24,x,6,-24,CAP);
		}
		for (int s:SIGNS) {
			box(s*7,6,-30,s*7,6,-25,CAP);
			box(s*8,6,-31,s*8,9,-23,WALL);
			prop(STRIP_LIGHT,s*3,9,-27,0);
		}
	}

	private void room(int u,int h,int v,int step,int floor,int wing) {
		int turn=step>0?2:0;
		int near=v+step*2, mid=v+step*4, far=v+step*7;
		for (int i=-4;i<=4;i++) {
			boolean door=i==0 || i==1;
			box(u+i,h+(door?4:1),v,u+i,h+4,v,door?CONCRETE:WALL);
		}
		for (int s:SIGNS) box(u+4*s,h+1,v+step,u+4*s,h+4,v+step*8,WALL);
		if (Math.abs(u)>16 && Math.abs(v)==17)
			box(u-4,h+1,v+step*9,u+4,h+4,v+step*9,WALL);
		boolean surgical=floor==2 && wing>0;
		if (surgical || HighlandTerrain.random(salt+v,h,u)>.34)
			prop(surgical ? SURGICAL_LIGHT : STRIP_LIGHT,u,h+4,mid,0);
		if (floor>=3) {
			// Bedside clearance, an ensuite and a separate visitor area.
			box(u-1,h+1,v+step,u-1,h+4,v+step*3,WALL);
			box(u-3,h+1,v+step*3,u-3,h+4,v+step*3,WALL);
			put(u-2,h+4,v+step*3,WALL.defaultBlockState());
			prop(TOILET,u-3,h+1,v+step,2-turn);
			prop(SINK,u-2,h+1,v+step,2-turn);
			for (int s:SIGNS) {
				prop(WARD_BED,u+2*s,h+1,far+step,turn);
				prop(NIGHTSTAND,u+3*s,h+1,far+step,turn);
				prop(IV_POLE,u+3*s,h+1,far,turn);
			}
			prop(SCREEN,u,h+1,far-step,1);
			prop(CHAIR,u+3,h+1,mid,1);
			prop(WARDROBE,u+3,h+1,near,1);
			prop(RADIATOR,u,h+1,v+step*8,turn);
		} else if (surgical || floor==0 && wing>0) {
			prop(surgical?OPERATING_TABLE:GURNEY,u,h+1,mid+step,turn);
			prop(MONITOR_CART,u+2,h+1,mid+step,1);
			prop(IV_POLE,u-1,h+1,mid+step,0);
			prop(MEDICINE_CART,u-2,h+1,mid,3);
			prop(SUPPLY_CABINET,u+3,h+1,near,1);
			prop(SINK,u-3,h+1,near,3);
			if (!surgical) prop(SCREEN,u+2,h+1,near,0);
		} else if (floor==1 && wing>0) {
			prop(XRAY,u,h+1,far,turn);
			prop(GURNEY,u,h+1,mid,turn);
			prop(SCREEN,u-2,h+1,mid,1);
			prop(DESK,u+3,h+1,near,1);
			prop(OFFICE_CHAIR,u+2,h+1,near,3);
			prop(SUPPLY_CABINET,u-3,h+1,far,3);
		} else {
			prop(DESK,u-2,h+1,mid,turn);
			prop(OFFICE_CHAIR,u-2,h+1,mid-step,2-turn);
			prop(CHAIR,u-1,h+1,mid+step,turn);
			prop(FILING_CABINET,u-3,h+1,far,turn);
			prop(SINK,u+3,h+1,near,1);
			prop(floor==2?MONITOR_CART:MEDICINE_CART,u+3,h+1,mid,1);
			prop(floor==2?WARD_BED:GURNEY,u+2,h+1,far,turn);
		}
	}

	private void exterior() {
		for (int s:SIGNS) {
			box(-5,0,s*33,5,0,s*40,PAVING);
			put(0,5,s*40,StreetFixtureBlock.of(StreetPart.SIGN_HOSPITAL,s<0?Direction.NORTH:Direction.SOUTH));
			box(-7,5,s*33,7,5,s*39,s<0 ? OLIVE_STEEL : RED_PANEL);
			for (int a:SIGNS) {
				for (int h=1;h<=4;h++) put(6*a,h,38*s,RoadPropBlock.pillar(h,4));
				box(s*35,0,20*a-2,s*40,0,20*a+2,PAVING);
				box(19*s-3,ROOF+1,20*a-2,19*s+3,ROOF+2,20*a+2,VENT_GRILLE);
				box(19*s-3,ROOF+3,20*a-2,19*s+3,ROOF+3,20*a+2,CAP);
				for (int i=10;i<=30;i+=8) {
					int cx=a*i,cz=s*37;
					box(cx-2,0,cz-2,cx+2,0,cz+2,MOSSY_SOIL);
					box(cx,1,cz,cx,6,cz,OAK_LOG);
					for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++)
						for (int dh=-2;dh<=2;dh++)
							if ((dx!=0 || dz!=0 || dh>0) && dx*dx+dz*dz+dh*dh<6+HighlandTerrain.random(salt+dx,i,dz+dh)*3)
								put(cx+dx,6+dh,cz+dz,OAK_LEAVES.defaultBlockState());
				}
			}
		}
		// Park beside the emergency canopy, clear of tree pits and ambulance access.
		for (int s:SIGNS) {
			box(s*11,0,33,s*16,0,35,CRACKED_ASPHALT);
			RoadVehicle.AMBULANCE.place(this::put,s*14,1,33,false,s<0);
		}
		// Remnants of a triage point tucked behind the intake, off the ambulance route.
		for (int s:SIGNS) {
			put(6*s,3,-39,detail(Kind.PENNANT,Direction.NORTH));
			put(5*s,1,-36,detail(Kind.CASE,Direction.SOUTH));
			put(5*s,1,-35,detail(Kind.BEDROLL,Direction.SOUTH));
			put(5*s,1,34,detail(Kind.REFUSE,Direction.WEST));
			for (int i=9;i<31;i++) {
				double growth=Reclamation.wear(x+s*i,z-29);
				if (HighlandTerrain.random(salt,i,s)<growth*.63)
					put(s*i,ROOF+1,-29,detail(i%7==0?Kind.SAPLING:Kind.BRAMBLE,Direction.WEST));
				if (HighlandTerrain.random(salt-3,i,s)<growth*.32)
					put(s*i,ROOF+1,-32,detail(Kind.REBAR,Direction.NORTH));
			}
		}
		box(-3,6,-33,3,10,-33,CONCRETE);
		box(-2,8,-34,2,8,-34,RED_PANEL);
		box(0,6,-34,0,10,-34,RED_PANEL);
	}
}
