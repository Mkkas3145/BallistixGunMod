package com.ballistic.world;

import com.ballistic.RoadPaintBlock;
import com.ballistic.RoadVehicle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.Fixture.*;
import static com.ballistic.DepotSignBlock.Board.*;
import static com.ballistic.world.GarrisonPlan.*;
import static net.minecraft.core.Direction.*;

/** Abandoned air logistics compound. All floor heights are relative to the graded apron. */
final class GarrisonBuilder extends CompoundBuilder {
	private final GarrisonPlan site;

	GarrisonBuilder(ChunkAccess chunk,GarrisonPlan site) {
		super(chunk,site.x(),site.y(),site.z());
		this.site=site;
	}

	void build() {
		yard();
		defences();
		command();
		for (int row=0;row<4;row++) barracks(-53+row*30,row);
		for (int x:new int[]{41,74}) hangar(x);
		logistics();
		// Disused fuel yard behind the command building.
		for (int i:SIGNS) {
			for (int u=-4;u<=4;u++) for (int v=-4;v<=4;v++) if (u*u+v*v<=19) {
				int x=i*8+u, z=-53+v;
				box(x,1,z,x,9,z,OLIVE_STEEL);
				at(x,5,z,RED_PANEL);
				at(x,6,z,WHITE);
				at(x,10,z,CAP);
			}
			box(i*8,10,-53,i*8,11,-53,VENT_GRILLE);
			box(i*8,1,-48,i*8,7,-48,RUSTED_STEEL);
			box(i*8,1,-47,i*8,1,-46,VENT_GRILLE);
			for (int j=-1;j<=1;j++) {
				at(i*15+j,1,-7,HAZARD_BARRIER);
				at(i*15+j,1,35,HAZARD_BARRIER);
			}
		}
		RoadVehicle.PICKUP.place(this::put,14,1,30,false,true);
		RoadVehicle.AMBULANCE.place(this::put,-16,1,-2,true,false);
		container(-12,1,34,OLIVE_STEEL);
		container(9,1,-6,RUSTED_STEEL);
		for (int s:SIGNS) {
			for (int i=0;i<4;i++) {
				tree(s*15,-48-i*5,7+i%2);
				tree(s*30,16+i*7,6+i%3);
			}
			for (int i=0;i<5;i++) {
				int x=s*(34+i*11);
				box(x-2,1,63,x+2,1,63,HAZARD_BARRIER);
			}
		}
	}

	private void yard() {
		for (int x=Math.max(left,-W);x<=Math.min(right,W);x++)
			for (int z=Math.max(near,-D);z<=Math.min(far,D);z++) {
				int a=Math.abs(x), b=Math.abs(z);
				int lane=Math.min(Math.abs(a-24),Math.min(Math.abs(z-54),Math.abs(z+65)));
				if (b>=39) lane=Math.min(lane,a);
				if (x<-24 && z>=-42 && z<=26) lane=Math.min(lane,Math.abs(Math.floorMod(z-7,30)-15));
				if (a<W-4 && b<D-5 || a<=5) {
					Block floor=MEADOW_GRASS;
					if (x>29 && z<-5 || a<=18 && z>=-12 && z<=40 || x>29 && z>=15) floor=CONCRETE;
					if (a<20 && z>=-43 && z<-12) floor=BOARD;
					if (lane<=5) floor=RIVER_GRAVEL;
					if (lane<=3) floor=HighlandTerrain.noise(332,site.x()+x,site.z()+z,5)>.25?CRACKED_ASPHALT:ASPHALT;
					if (lane==0 && (a+b)%8<4) floor=ROAD_PAINT;
					if (x>31 && x<86 && z>=-25 && z<=-9 && Math.floorMod(x,6)==0) floor=WHITE;
					// Weathered landing circle and crossbar, painted flush with the concrete.
					double r=Math.hypot(x,z-14);
					if (r<15) floor=ASPHALT;
					if (Math.abs(r-12)<.75 || Math.abs(z-14)<=6 && (a==4 || a<4 && z==14)) floor=WHITE;
					if (lane==0 && floor==ROAD_PAINT && !(a==24 || a==0))
						put(x,0,z,ROAD_PAINT.defaultBlockState().setValue(RoadPaintBlock.AXIS,Direction.Axis.X));
					else at(x,0,z,floor);
					if (floor==MEADOW_GRASS && HighlandTerrain.random(96,site.x()+x,site.z()+z)<.52)
						at(x,1,z,WILD_GRASS);
				}
			}
	}

	private record Tower(int x,int z,int height) {}
	private static final Tower[] EAST_TOWERS={
			new Tower(90,0,10), new Tower(90,-74,11), new Tower(90,74,11),
			new Tower(17,-74,9), new Tower(17,74,9)
	};

	// Only replace intact original runs under a tower mast. Never rebuild missing rungs.
	static void upgradeLadders(LevelChunk chunk,long seed) {
		var pos=chunk.getPos();
		for (var section:chunk.getSections()) {
			if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.LADDER))) continue;
			var site=SettlementPlan.at(seed,pos.getMinBlockX(),pos.getMinBlockZ()).base();
			if (site==null || site.margin(pos.getMinBlockX()+8,pos.getMinBlockZ()+8)>8) return;
			var old=Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,EAST);
			for (int side:SIGNS) for (var tower:EAST_TOWERS) {
				var floor=new BlockPos(site.x()+side*tower.x-1,site.y(),site.z()+tower.z);
				if (!pos.contains(floor) || !chunk.getBlockState(floor.above(tower.height+4)).is(OLIVE_STEEL)) continue;
				int rung=tower.height;
				while (rung>0 && chunk.getBlockState(floor.above(rung))==old) rung--;
				if (rung>0) continue;
				for (int i=1;i<=tower.height;i++)
					chunk.setBlockState(floor.above(i),TOWER_LADDER,Block.UPDATE_CLIENTS);
			}
			return;
		}
	}

	private void defences() {
		for (int s:SIGNS) {
			for (int n=Math.max(left,-W);n<=Math.min(right,W);n++) if (Math.abs(n)>5) {
				int z=s*D;
				if (s<0 && n>=48 && n<=52) { at(n,1,z,HAZARD_BARRIER); continue; }
				box(n,1,z,n,5,z,n%8==0?DARK:BOARD);
				var rail=perimeterRail(n,z,W,D);
				if (s<0 && n==47) rail=rail.setValue(BlockStateProperties.EAST,false);
				if (s<0 && n==53) rail=rail.setValue(BlockStateProperties.WEST,false);
				put(n,6,z,rail);
				if (n%8==0) box(n,1,z-s,n,4,z-s,CONCRETE);
			}
			for (int n=Math.max(near,-D);n<=Math.min(far,D);n++) {
				box(s*W,1,n,s*W,5,n,n%8==0?DARK:BOARD);
				put(s*W,6,n,perimeterRail(s*W,n,W,D));
				if (n%8==0) box(s*(W-1),1,n,s*(W-1),4,n,CONCRETE);
			}
			for (var t:EAST_TOWERS) tower(s*t.x,t.z,t.height);
			for (int k:SIGNS) {
				box(s*6,1,k*D,s*6,7,k*D,OLIVE_STEEL);
				for (int i=0;i<4;i++) at(s*(i+2),1,k*76,HAZARD_BARRIER);
			}
			box(-7,6,s*D,7,7,s*D,OLIVE_STEEL);
			box(-8,8,s*D-1,8,8,s*D+1,CAP);
			sign(BASE,0,6,s*(D+1),s>0?SOUTH:NORTH);
			// Staggered inspection islands leave a pedestrian route between the barriers.
			box(6*s-2,0,67*s-3,6*s+2,1,67*s+3,CONCRETE);
			for (int i=-2;i<=2;i++) for (int j=-3;j<=3;j++) {
				if (Math.abs(i)!=2 && Math.abs(j)!=3 || j==0 && i==s*2) continue;
				at(s*6+i,2,67*s+j,OLIVE_STEEL);
				put(s*6+i,3,67*s+j,RuinedTown.window(Math.abs(i)==2?EAST:NORTH));
			}
			box(6*s-3,4,67*s-4,6*s+3,4,67*s+4,CAP);
			prop(CHAIR,6*s,2,67*s,0);
			RoadVehicle.PATROL.place(this::put,-7*s,1,64*s,true,s>0);
		}
	}

	private void command() {
		if (!intersects(-19,-43,19,-8)) return;
		for (int floor=0;floor<3;floor++) {
			int y=floor*5;
			box(-17,y,-40,17,y,-14,CONCRETE);
			for (int s:SIGNS) {
				for (int i=-17;i<=17;i++) {
					int z=-27+13*s;
					if (Math.abs(i)<3 && floor==0) continue;
					box(i,y+1,z,i,y+4,z,i%5==0?BOARD:BRICK);
					if (i%5!=0 && Math.abs(i)<17 && Math.abs(i)>2)
						for (int j=2;j<=3;j++) put(i,y+j,z,RuinedTown.window(SOUTH));
				}
				box(17*s,y+1,-40,17*s,y+4,-14,BOARD);
				for (int j=-38;j<=-16;j++) if (j%5!=0)
					for (int h=2;h<=3;h++) put(17*s,y+h,j,RuinedTown.window(EAST));
				for (int i=-15;i<=15;i++) if (Math.abs(i)>2 && Math.abs(i)!=10 && Math.abs(i)!=11 && !(s<0 && (i==4 || i==5)))
					box(i,y+1,-27+s*4,i,y+4,-27+s*4,WHITE);
				for (int i=5;i<=15;i+=3) {
					prop(floor==0?LOCKER:BOOKCASE,s*i,y+1,-15,2);
					if (s>0 && i<11) continue;
					prop(floor==0?RACK:DESK,s*i,y+1,-37,0);
					prop(OFFICE_CHAIR,s*i,y+1,-36,2);
				}
			}
			if (floor>0) box(4,y,-34,5,y,-31,Blocks.AIR);
			if (floor>0) for (int n=0;n<5;n++) {
				for (int i=4;i<=5;i++) put(i,y-4+n,-30-n,Blocks.STONE_BRICK_STAIRS.defaultBlockState()
						.setValue(BlockStateProperties.HORIZONTAL_FACING,NORTH));
			}
			for (int i=-3;i<=3;i++) prop(TABLE,i,y+1,-27,0);
			for (int i:SIGNS) prop(OFFICE_CHAIR,0,y+1,-27+i,i>0?2:0);
		}
		box(-18,15,-41,18,15,-13,CONCRETE);
		for (int i:SIGNS) {
			box(i*4,1,-12,i*4,4,-12,OLIVE_STEEL);
			box(5*i-2,16,-37,5*i+2,17,-35,VENT_GRILLE);
		}
		box(-5,5,-14,5,5,-11,OLIVE_STEEL);
		sign(HQ,0,5,-10,SOUTH);
		for (int y=16;y<=36;y++) {
			for (int s:SIGNS) at(9+s,y,-22,y%6<3?RED_PANEL:WHITE);
			if (y%3==0) at(9,y,-22,OLIVE_STEEL);
		}
		for (int h:new int[]{25,31,36}) box(6,h,-22,12,h,-22,VENT_GRILLE);
		box(9,37,-22,9,42,-22,Blocks.IRON_BARS);
		at(9,43,-22,RED_PANEL);
	}

	private void barracks(int z,int row) {
		if (!intersects(-83,z-10,-32,z+10)) return;
		box(-80,0,z-8,-36,0,z+8,WOOD);
		box(-80,1,z-8,-36,1,z+8,Blocks.AIR);
		for (int s:SIGNS) {
			for (int x=-80;x<=-36;x++) {
				if (Math.abs(x+58)<2 || Math.abs(x+43)<2) continue;
				box(x,1,z+s*8,x,4,z+s*8,x%6==0?CONCRETE:row%2==0?BRICK:BOARD);
				if (x%6!=0) for (int h=2;h<=3;h++) put(x,h,z+s*8,RuinedTown.window(SOUTH));
			}
			box(-58+22*s,1,z-8,-58+22*s,4,z+8,BOARD);
			box(-58+22*s,1,z-1,-58+22*s,3,z+1,Blocks.AIR);
			for (int x=-77;x<=-38;x+=3) {
				if (Math.abs(x+58)<3 || Math.abs(x+43)<3) continue;
				prop(row==3?SUPPLY_CABINET:BED,x,1,z+s*7,s>0?2:0);
				prop(LOCKER,x+1,1,z+s*7,s>0?2:0);
				if (row==3) {
					prop(TABLE,x,1,z+s*4,0);
					prop(CHAIR,x+1,1,z+s*4,1);
				}
			}
		}
		box(-81,5,z-9,-35,5,z+9,CONCRETE);
		box(-80,6,z-8,-36,6,z-8,OLIVE_STEEL);
		for (int x=-78;x<-36;x+=8) {
			box(x,6,z-2,x+3,6,z+2,VENT_GRILLE);
			box(x,6,z-1,x+3,7,z+1,OLIVE_STEEL);
		}
		sign(BARRACKS,-35,4,z,EAST);
		box(-36,4,z-3,-36,4,z+3,OLIVE_STEEL);
		for (int i=-1;i<=1;i++) prop(CHAIR,-34,1,z+5+i,3);
	}

	private void hangar(int x) {
		if (!intersects(x-15,-61,x+15,-24)) return;
		box(x-14,0,-60,x+14,0,-26,BOARD);
		box(x-14,1,-60,x+14,8,-60,OLIVE_STEEL);
		box(x-14,1,-26,x+14,8,-26,OLIVE_STEEL);
		box(x-8,1,-26,x+8,7,-26,Blocks.AIR);
		for (int s:SIGNS) {
			for (int z=-60;z<=-26;z++) {
				int u=x+14*s;
				if (z==-45 || z==-44) { box(u,4,z,u,8,z,OLIVE_STEEL); continue; }
				box(u,1,z,u,8,z,z%6==0?BOARD:OLIVE_STEEL);
				if (z%6!=0) for (int h=5;h<=6;h++) put(u,h,z,RuinedTown.window(EAST));
				if (z%6==0) box(x-14,8,z,x+14,8,z,RUSTED_STEEL);
				if (z%3==0 && z>-59 && z<-28 && z!=-45) prop(RACK,x+s*12,1,z,s>0?1:3);
			}
			box(x+s*9,1,-26,x+s*9,8,-26,RUSTED_STEEL);
			box(x+s*11,3,-26,x+s*11,6,-26,VENT_GRILLE);
			container(x+s*6-3,1,-56,s>0?RUSTED_STEEL:RED_PANEL);
			RoadVehicle.PICKUP.place(this::put,x+s*5,1,-37,true,s>0);
			prop(TOOL_CART,x+s*7,1,-39,0);
		}
		gable(x,-43,14,17,9,OLIVE_STEEL,"iron_roof");
		sign(HANGAR,x,8,-25,SOUTH);
		for (int i=-3;i<=3;i++) at(x+i,11,-26,VENT_GRILLE);
	}

	private void logistics() {
		if (!intersects(27,-25,87,54)) return;
		for (int i=0;i<8;i++) {
			int x=33+i*6;
			if (i==2 || i==6) continue;
			(i%2==0?RoadVehicle.PATROL:RoadVehicle.VAN).place(this::put,x,1,-16,true,i%2==0);
		}
		for (int i=0;i<=3;i++) for (int j=0;j<=3;j++) {
			int x=38+i*12,z=15+j*8;
			if ((i+j)%4==0) continue;
			container(x,1,z,(i+j)%3==0?RED_PANEL:OLIVE_STEEL);
			if ((i*3+j)%3==1) container(x,4,z,RUSTED_STEEL);
		}
		box(34,0,-3,80,0,8,CONCRETE);
		box(34,1,-3,80,1,8,Blocks.AIR);
		box(34,1,-3,80,5,-3,BRICK);
		for (int i=34;i<=80;i++) {
			if ((i-34)%9<2) box(i,1,8,i,5,8,BOARD);
			else prop(RACK,i,1,-2,0);
		}
		box(34,1,-2,34,5,8,BRICK);
		box(80,1,-2,80,5,8,BRICK);
		box(34,5,8,80,5,8,OLIVE_STEEL);
		box(33,6,-4,81,6,9,CAP);
		sign(STORAGE,57,5,9,SOUTH);
		for (int i=37;i<80;i+=9) container(i,1,2,OLIVE_STEEL);
	}
}
