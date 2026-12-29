package com.ballistic.world;

import com.ballistic.RoadVehicle;
import com.ballistic.DepotFittingBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.ballistic.HelicopterBlock;
import com.ballistic.RoadPaintBlock;
import com.ballistic.RoadPropBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.core.BlockPos;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.Fixture.*;
import static com.ballistic.DepotSignBlock.Board.*;
import static com.ballistic.world.RuinedTown.finish;
import static net.minecraft.core.Direction.*;

/** A freight station reclaimed by residents. North is the covered market. */
final class DepotBuilder extends CompoundBuilder {
	// Shift by a whole region so already saved chunks of the old courtyard remain intact.
	static final int CENTER=1024, FLOOR=80, WALL=72, CEILING=40, EXTENT=WALL+74;
	static final int RANGE_LEFT=-63, RANGE_RIGHT=-33;
	private static final Block POPPY=flower(Plant.FIELD_POPPY), DAISY=flower(Plant.DAISY);
	private static Block flower(Plant kind) {
		return PLANTS.entrySet().stream().filter(e->e.getValue()==kind).findFirst().orElseThrow().getKey();
	}

	private static final Block COPING=finish("fair_concrete").block();
	@Override Block ladder() { return DEPOT_LADDER; }
	private static final Block PAVERS=finish("basketweave_pavers").block(), STONE=finish("flagstone").block();

	DepotBuilder(ChunkAccess chunk) { super(chunk,CENTER,FLOOR,0); }

	void build() {
		if (!intersects(-EXTENT,-EXTENT,EXTENT,EXTENT)) return;
		for (int x=left;x<=right;x++) for (int z=near;z<=far;z++) {
			int a=Math.abs(x), b=Math.abs(z), r=Math.max(a,b);
			if (r>EXTENT) continue;
			if (r>WALL) {
				int rise=hillside(x,z);
				box(x,-3,z,x,rise-1,z,SOIL);
				at(x,rise,z,MEADOW_GRASS);
				continue;
			}
			at(x,-2,z,DEPOT_BOUNDARY);
			at(x,-1,z,CONCRETE);
			Block ground=a<=5 || b<=4 ? STONE : PAVERS;
			if (a==6 || b==5) ground=DARK;
			if (z>=17 || x<=-12 && b<8) ground=ASPHALT;
			if (z==17 || z==28 || a==5 && z>28) ground=CONCRETE;
			if (z==23 && Math.floorMod(x,7)<4) ground=ROAD_PAINT;
			if (z>=29 && a<=6) ground=a==6?CONCRETE:z>=62 && Math.floorMod(x+z,4)<2?YELLOW_ROAD_PAINT:ASPHALT;
			if (z>=30 && a>6) ground=a<10?STONE:CONCRETE;
			if (z<-34 || a>32 && z<13) ground=MEADOW_GRASS;
			if (z<-33 && (a>=15 && a<=21 || b>=47 && b<=51)) ground=STONE;
			if (z>=10 && z<=14 && a>10) ground=STONE;
			if (ground==ROAD_PAINT) put(x,0,z,ground.defaultBlockState().setValue(RoadPaintBlock.AXIS,Direction.Axis.X));
			else at(x,0,z,ground);
			if (r==WALL) box(x,1,z,x,CEILING,z,DEPOT_BOUNDARY);
			at(x,CEILING,z,DEPOT_BOUNDARY);
		}
		// Forest silhouettes are visible beyond the parapet, including from the tower decks.
		for (int x=-135;x<=135;x+=5) for (int z=-135;z<=135;z+=5) {
			if (!intersects(x-4,z-4,x+8,z+8) || Math.max(Math.abs(x),Math.abs(z))<WALL+9) continue;
			int u=x+(int)(4*HighlandTerrain.random(5,x,z)), v=z+(int)(4*HighlandTerrain.random(8,x,z));
			int top=hillside(u,v)+6+(int)(HighlandTerrain.random(7,x,z)*6);
			tree(u,v,top);
		}
		if (!intersects(-WALL,-WALL,WALL,WALL)) return;
		perimeter();
		market();
		range();
		course();
		flightLine();
		gardens();
		freight();
		lighting();
		for (int s:SIGNS) {
			wing(s);
			for (int z:new int[]{-4,10}) planter(s*10,z);
			container(18*s-3,1,30,s>0?OLIVE_STEEL:RED_PANEL);
			for (int x=8;x<=24;x+=4) at(s*x,1,18,HAZARD_BARRIER);
			for (int z=-27;z<=-16;z+=10) planter(s*23,z);
		}
		RoadVehicle.VAN.place(this::put,-17,1,20,false,false);
		RoadVehicle.PICKUP.place(this::put,14,1,20,false,true);
		RoadVehicle.PATROL.place(this::put,8,1,31,true,false);
		// A patched stack of freight containers and an elevated clean-water tank.
		container(-21,4,30,OLIVE_STEEL);
		for (int i:SIGNS) for (int j:SIGNS) box(-24+2*i,1,11+2*j,-24+2*i,11,11+2*j,OLIVE_STEEL);
		for (int i=-3;i<=3;i++) for (int j=-3;j<=3;j++) if (i*i+j*j<=12) {
			box(-24+i,12,11+j,-24+i,17,11+j,OLIVE_STEEL);
			at(-24+i,14,11+j,WHITE);
			at(-24+i,18,11+j,CAP);
		}
		for (int y=1;y<=12;y++) put(-24,y,11,DepotFittingBlock.pipe(y));
	}

	static int hillside(int x,int z) {
		int r=Math.max(Math.abs(x),Math.abs(z));
		return (int)((r-WALL)*(.31+.16*HighlandTerrain.noise(321,x,z,28)));
	}

	private void perimeter() {
		int edge=WALL-1;
		for (int s:SIGNS) {
			for (int n=-edge;n<=edge;n++) {
				boolean post=n%6==0;
				Block panel=post?DARK:BOARD;
				box(n,1,s*edge,n,7,s*edge,panel);
				box(s*edge,1,n,s*edge,7,n,panel);
				at(n,8,s*edge,post?OLIVE_STEEL:COPING);
				at(s*edge,8,n,post?OLIVE_STEEL:COPING);
				put(n,9,s*edge,perimeterRail(n,s*edge,edge,edge));
				put(s*edge,9,n,perimeterRail(s*edge,n,edge,edge));
				if (post) {
					box(n,1,s*(edge-1),n,6,s*(edge-1),CONCRETE);
					box(s*(edge-1),1,n,s*(edge-1),6,n,CONCRETE);
					if (n%12==0) {
						at(n,5,s*(edge-1),DEPOT_LIGHT);
						at(s*(edge-1),5,n,DEPOT_LIGHT);
					}
				}
			}
			for (int t:SIGNS) tower(s*66,t*66,9);
			box(s*6,1,67,s*6,9,69,DARK);
			for (int x=1;x<=5;x++) {
				box(x*s,1,68,x*s,6,68,x%3==0?RUSTED_STEEL:OLIVE_STEEL);
				at(x*s,3,68,RED_PANEL);
			}
			box(2*s-1,1,64,2*s+1,1,64,HAZARD_BARRIER);
			box(s*5,1,66,s*5,3,66,RED_PANEL);
			at(s*5,2,66,DEPOT_LIGHT);
		}
		box(0,1,68,0,6,68,DARK);
		box(-6,7,67,6,8,69,CONCRETE);
		box(-7,9,66,7,9,69,CAP);
		sign(SEALED,0,7,66,NORTH);
	}

	private void planter(int x,int z) {
		box(x-2,1,z-2,x+2,1,z+2,CAP);
		box(x-1,1,z-1,x+1,1,z+1,MOSSY_SOIL);
		tree(x,z,7+(x+z&1));
		for (int i:SIGNS) {
			at(x+i,2,z, WILD_GRASS);
			at(x+i,2,z+i,i>0?POPPY:DAISY);
		}
		for (int i=-1;i<=1;i++) prop(WAITING_SEAT,x-Integer.signum(x)*3,1,z+i,x<0?3:1);
	}

	private void market() {
		if (!intersects(-15,-32,15,-6)) return;
		box(-12,0,-31,12,0,-9,CONCRETE);
		box(-3,0,-31,3,0,-9,STONE);
		box(-12,1,-31,12,6,-31,BRICK);
		box(-12,1,-9,12,6,-9,BRICK);
		box(-4,1,-9,4,4,-9,Blocks.AIR);
		for (int s:SIGNS) {
			box(s*12,1,-31,s*12,6,-9,BRICK);
			for (int i=5;i<=12;i++) {
				if (i==5 || i==12) box(i*s,1,-9,i*s,7,-9,BOARD);
				else {
					at(i*s,1,-9,DARK);
					for (int y=2;y<=4;y++) put(i*s,y,-9,RuinedTown.window(SOUTH));
				}
				at(i*s,5,-9,OLIVE_STEEL);
				if (i==7 || i==8) at(i*s,6,-9,PATCH);
			}
			for (int z=-30;z<=-10;z++) {
				if (z%5==0) box(s*12,1,z,s*12,6,z,BOARD);
				else for (int y=3;y<=5;y++) put(s*12,y,z,RuinedTown.window(EAST));
			}
			for (int z=-29;z<=-11;z+=9) {
				box(s*5,1,z,s*5,5,z,OLIVE_STEEL);
				box(Math.min(s*5,s*11),5,z,Math.max(s*5,s*11),5,z,WOOD);
			}
			for (int z:new int[]{-25,-16}) stall(s,z);
			box(5*s,1,-8,5*s,5,-8,OLIVE_STEEL);
			box(5*s,1,-6,5*s,4,-6,OLIVE_STEEL);
			box(9*s,1,-8,9*s,1,-8,HAZARD_BARRIER);
		}
		gable(0,-20,12,11,7,BRICK,"iron_roof");
		for (int z=-29;z<=-11;z+=6) {
			box(-12,6,z,12,6,z,OLIVE_STEEL);
			box(0,7,z,0,12,z,OLIVE_STEEL);
			for (int i=1;i<=4;i++) for (int s:SIGNS) at(s*i,6+i,z,OLIVE_STEEL);
		}
		for (int x=-3;x<=3;x++) box(x,8,-9,x,9,-9,x%3==0?OLIVE_STEEL:DEPOT_SKYLIGHT);
		box(-5,5,-8,5,5,-6,SHELF);
		box(-5,6,-9,5,6,-9,BRICK);
		sign(MARKET,0,5,-5,SOUTH);
		// Replacement glazing in two strips of the sheet metal roof admits daylight.
		for (int s:SIGNS) for (int z=-28;z<=-12;z++) if ((z+29)%6!=0)
			for (int i=2;i<=5;i++) at(i*s,7+(13-i)/2,z,DEPOT_SKYLIGHT);
		for (int s:SIGNS) {
			box(6*s,1,-7,6*s,2,-7,WOOD);
			prop(s<0?TOOL_CART:MEDICINE_CART,7*s,1,-7,0);
			box(10*s,1,-8,10*s,6,-8,OLIVE_STEEL);
			at(10*s,2,-8,VENT_GRILLE);
		}
		for (int x=-5;x<=5;x++) at(x,5,-6,x%4==0?WHITE:OLIVE_STEEL);
		for (int x=-3;x<=3;x++) prop(x==0?PUMP:RACK,x,1,-30,0);
		for (int s:SIGNS) {
			for (int z:new int[]{-28,-21,-14}) {
				prop(WAITING_SEAT,2*s,1,z,s<0?3:1);
				prop(WAITING_SEAT,2*s,1,z+1,s<0?3:1);
			}
			box(8*s,1,-30,8*s,3,-30,WOOD);
			prop(TOOL_CART,7*s,1,-30,0);
		}
	}

	private void stall(int s,int z) {
		boolean front=z==-16;
		var name=s<0?(front?FOOD:ARMORY):(front?CLINIC:TOOLS);
		Block color=s<0?(front?SAFETY_YELLOW:OLIVE_STEEL):(front?RED_PANEL:RUSTED_STEEL);
		for (int i=-3;i<=3;i++) {
			boolean stripe=Math.abs(i)==2;
			box(Math.min(s*4,s*6),4,z+i,Math.max(s*4,s*6),4,z+i,stripe?WHITE:color);
			if (Math.abs(i)<3) {
				prop(i==0?CHECKOUT:RECEPTION,s*7,1,z+i,s<0?3:1);
				prop(switch (name) {
					case CLINIC -> i==0?MEDICINE_CART:SUPPLY_CABINET;
					case TOOLS -> i==0?WORKBENCH:RACK;
					case FOOD -> i==0?FRIDGE:MARKET_SHELF;
					default -> i==0?WORKBENCH:LOCKER;
				},s*11,1,z+i,s<0?3:1);
			}
		}
		sign(name,s*3,4,z,s<0?EAST:WEST);
		prop(name==CLINIC?WHEELCHAIR:name==FOOD?MARKET_SHELF:TOOL_CART,s*5,1,z-3,s<0?3:1);
	}

	private void wing(int s) {
		int x=s*24;
		if (!intersects(x-7,-9,x+7,9)) return;
		Block wall=s<0?BOARD:WHITE;
		box(x-6,0,-8,x+6,0,8,s<0?CONCRETE:WOOD);
		for (int i:SIGNS) {
			box(x-6,1,i*8,x+6,5,i*8,wall);
			box(x+i*6,1,-8,x+i*6,5,8,wall);
			for (int u=-4;u<=4;u++) if (u!=0)
				for (int y=2;y<=3;y++) put(x+u,y,i*8,RuinedTown.window(SOUTH));
			box(x-s*6,1,i*7,x-s*6,5,i*7,BRICK);
			for (int j=3;j<=6;j++) for (int y=2;y<=3;y++) put(x-s*6,y,i*j,RuinedTown.window(EAST));
		}
		box(x-s*6,1,-2,x-s*6,3,2,Blocks.AIR);
		box(x-s*6,4,-5,x-s*6,4,5,s<0?RUSTED_STEEL:OLIVE_STEEL);
		sign(s<0?REPAIR:LODGING,x-s*7,4,0,s<0?EAST:WEST);
		gable(x,0,6,8,6,wall,s<0?"iron_roof":"slate_roof");
		if (s<0) {
			for (int z=-6;z<=6;z++) prop(z%3==0?WORKBENCH:RACK,x-5,1,z,3);
			for (int i:SIGNS) {
				prop(TOOL_CART,x+2,1,i*4,0);
				for (int k=-3;k<=2;k++) prop(k%2==0?LOCKER:WORKBENCH,x+k,1,i*7,i>0?2:0);
				box(x-2,1,i*2,x+1,1,i*2,RUBBER_BLOCK);
				box(x-2,2,i*2,x+1,2,i*2,RED_PANEL);
			}
		} else {
			for (int i:SIGNS) for (int u=-4;u<=4;u+=2) {
				prop(BED,x+u,1,i*7,i>0?2:0);
				prop(NIGHTSTAND,x+u+1,1,i*7,0);
			}
			for (int i=-2;i<=2;i++) prop(LOCKER,x+5,1,i,1);
			for (int i=-1;i<=1;i++) {
				prop(TABLE,x,1,i,0);
				prop(CHAIR,x+1,1,i,1);
				prop(CHAIR,x-1,1,i,3);
			}
		}
	}

	private void range() {
		if (!intersects(RANGE_LEFT,-61,RANGE_RIGHT,12)) return;
		box(RANGE_LEFT,0,-60,RANGE_RIGHT,0,-7,FINE_SAND);
		box(RANGE_LEFT,0,-6,RANGE_RIGHT,0,10,CONCRETE);
		for (int x: new int[]{RANGE_LEFT,RANGE_RIGHT}) {
			box(x,1,-60,x,5,5,BOARD);
			box(x,6,-60,x,6,5,CAP);
			for (int z=-56;z<=4;z+=10) at(x,4,z,DEPOT_LIGHT);
		}
		box(RANGE_LEFT,1,-60,RANGE_RIGHT,8,-59,DARK);
		// Receding rubber backstop behind the long targets.
		for (int i=0;i<3;i++) box(RANGE_LEFT+1,1,-58+i,RANGE_RIGHT-1,6-i*2,-58+i,RUBBER_BLOCK);
		box(RANGE_LEFT,5,-7,RANGE_RIGHT,5,5,OLIVE_STEEL);
		box(RANGE_LEFT,6,-7,RANGE_RIGHT,6,5,CAP);
		box(RANGE_LEFT,4,5,RANGE_RIGHT,4,5,DARK);
		sign(RANGE,-48,4,6,SOUTH);
		for (int x=RANGE_LEFT;x<=RANGE_RIGHT;x+=6) {
			box(x,1,-6,x,4,-3,OLIVE_STEEL);
			box(x,1,5,x,4,5,OLIVE_STEEL);
			at(x,3,5,SAFETY_YELLOW);
			if (x==RANGE_RIGHT) break;
			box(x+1,0,-6,x+5,0,-3,RUBBER_BLOCK);
			box(x+1,0,-2,x+5,0,-2,YELLOW_ROAD_PAINT);
			box(x+1,1,-7,x+5,1,-7,WOOD);
			// Recess both lights into the roof so the distance panel is readable from the aisle.
			at(x+3,5,-4,DEPOT_LIGHT);
			at(x+3,5,2,DEPOT_LIGHT);
			for (int z=-8;z>=-55;z--) {
				at(x,0,z,CONCRETE);
				if (z%5==0) at(x,0,z,YELLOW_ROAD_PAINT);
				if (z%10==0) at(x,0,z,DEPOT_LIGHT);
			}
			int distance=switch ((x-RANGE_LEFT)/6%3) { case 0 -> 10; case 1 -> 25; default -> 50; };
			int end=-6-distance;
			box(x+1,4,-6,x+5,4,-6,DARK);
			sign(distance==10?SHORT_LANE:distance==25?MID_LANE:LONG_LANE,x+3,4,-5,SOUTH);
			put(x+3,1,end,RoadPropBlock.cell(RoadPropBlock.STEM,false));
			at(x+3,2,end,RANGE_TARGET);
			at(x+3,0,end+1,DEPOT_LIGHT);
			for (int i:SIGNS) {
				at(x+3+i,1,end,HAZARD_BARRIER);
				prop(i<0?LOCKER:WORKBENCH,x+3+i,1,4,2);
			}
		}
		for (int x:new int[]{-58,-38}) planter(x,9);
	}

	private void course() {
		if (!intersects(31,-59,64,12)) return;
		box(34,0,-57,62,0,6,RIVER_GRAVEL);
		for (int x=34;x<=62;x+=7) {
			box(x,0,-57,x,0,6,CONCRETE);
			box(x,1,6,x,5,6,OLIVE_STEEL);
			at(x,4,6,DEPOT_LIGHT);
			if (x==62) break;
			box(x+1,0,3,x+6,0,3,YELLOW_ROAD_PAINT);
			box(x+1,0,-54,x+6,0,-54,RED_PANEL);
			for (int j=0;j<5;j++) {
				int u=x+(j%2==0?1:4);
				box(u,1,-3-j*3,u+2,1,-3-j*3,RUBBER_BLOCK);
				at(u+1,2,-3-j*3,HAZARD_BARRIER);
			}
			// Stepped approaches and centred two-metre balance beams above rubber matting.
			box(x+1,0,-35,x+6,0,-19,RUBBER_BLOCK);
			for (int i=0;i<3;i++) {
				box(x+2,1,-21-i,x+5,i+1,-21-i,BOARD);
				box(x+2,1,-33+i,x+5,i+1,-33+i,BOARD);
			}
			box(x+3,3,-30,x+4,3,-24,WOOD);
			for (int z=-39;z>=-51;z-=4) {
				box(x+1,1,z,x+6,1,z,OLIVE_STEEL);
				at(x+1,2,z,SAFETY_YELLOW);
				at(x+6,2,z,SAFETY_YELLOW);
			}
		}
		box(34,5,6,62,5,6,DARK);
		sign(COURSE,48,5,7,SOUTH);
		for (int z=2;z>=-56;z-=11) for (int x:new int[]{34,48,62}) lamp(x,z);
		for (int x=36;x<=60;x+=4) prop(WAITING_SEAT,x,1,-56,0);
		for (int x:new int[]{38,58}) planter(x,10);
	}

	private void flightLine() {
		if (!intersects(10,28,65,66)) return;
		int cx=37, cz=46;
		for (int x=-16;x<=16;x++) for (int z=-16;z<=16;z++) {
			double d=Math.hypot(x,z);
			Block finish=d>=14?CONCRETE:ASPHALT;
			if (d>=11 && d<12) finish=YELLOW_ROAD_PAINT;
			if (Math.abs(x)<=3 && (Math.abs(z)==3 || x==0 && Math.abs(z)<3)) finish=WHITE;
			if (Math.max(Math.abs(x),Math.abs(z))==15 && x%5==0 && z%5==0) finish=DEPOT_LIGHT;
			at(cx+x,0,cz+z,finish);
		}
		HelicopterBlock.place(this::put,cx,1,cz);
		for (int z=33;z<=59;z+=4) {
			at(55,1,z,HAZARD_BARRIER);
			if (Math.abs(z-46)>4) at(19,1,z,HAZARD_BARRIER);
		}
		// Air crew shelter and equipment.
		box(57,5,35,64,5,57,OLIVE_STEEL);
		box(64,1,35,64,4,57,BOARD);
		for (int z=35;z<=57;z++) {
			if (z==35 || z==57 || z==41 || z==51) box(57,1,z,57,4,z,DARK);
			if (z%4==0) at(60,5,z,DEPOT_LIGHT);
			prop(z%6<2?LOCKER:z%6<4?RACK:WORKBENCH,63,1,z,1);
		}
		sign(FLIGHT,56,5,46,WEST);
		RoadVehicle.VAN.place(this::put,59,1,41,true,true);
		prop(TOOL_CART,58,1,48,0);
		prop(PUMP,58,1,50,1);
	}

	private void freight() {
		if (!intersects(-63,28,-9,64)) return;
		box(-62,0,36,-31,0,57,ASPHALT);
		for (int x:new int[]{-58,-48,-38}) {
			container(x,1,31,OLIVE_STEEL);
			container(x,1,59,RUSTED_STEEL);
			if (x!=-48) container(x,4,59,RED_PANEL);
			lamp(x,35);
			lamp(x,57);
			for (int z=38;z<=54;z+=8) {
				box(x,0,z,x+5,0,z,YELLOW_ROAD_PAINT);
				if (z!=46) RoadVehicle.PICKUP.place(this::put,x+2,1,z+2,false,x==-48);
			}
		}
		for (int z=39;z<=59;z+=5) {
			box(-27,1,z,-27,5,z,DARK);
			box(-13,1,z,-13,5,z,DARK);
			box(-27,5,z,-13,5,z,OLIVE_STEEL);
			at(-20,5,z,DEPOT_LIGHT);
		}
		gable(-20,49,7,10,6,BRICK,"iron_roof");
		box(-27,1,39,-27,4,59,BRICK);
		for (int z=40;z<=58;z++) prop(z%3==0?WORKBENCH:RACK,-26,1,z,3);
		sign(STORAGE,-12,5,49,EAST);
		RoadVehicle.VAN.place(this::put,-17,1,44,false,false);
		RoadVehicle.AMBULANCE.place(this::put,-19,1,55,false,true);
	}

	private void gardens() {
		if (!intersects(-32,-65,32,-10)) return;
		for (int s:SIGNS) {
			for (int z:new int[]{-40,-57}) for (int x:new int[]{8,27}) planter(s*x,z);
			for (int z=-62;z<=-33;z+=10) lamp(s*14,z);
			for (int z=-29;z<=-10;z+=9) lamp(s*16,z);
		}
		box(-10,0,-63,10,0,-54,WOOD);
		box(-10,5,-63,10,5,-54,WOOD);
		for (int x=-10;x<=10;x+=5) {
			for (int z:new int[]{-63,-54}) box(x,1,z,x,4,z,OAK_LOG);
			at(x,5,-58,DEPOT_LIGHT);
			for (int s:SIGNS) {
				prop(TABLE,x,1,-58+s,0);
				prop(CHAIR,x+s,1,-58,s>0?1:3);
			}
		}
		sign(GARDEN,0,5,-53,SOUTH);
		box(-3,0,-53,3,0,-51,STONE);
	}

	private void lamp(int x,int z) {
		put(x,1,z,RoadPropBlock.cell(RoadPropBlock.LAMP,false));
		for (int y=2;y<=4;y++) put(x,y,z,RoadPropBlock.cell(RoadPropBlock.STEM,false));
		at(x,5,z,DEPOT_BEACON);
	}

	// Existing spawn chunks only. Keep raised yellow panels metallic and preserve custom builds.
	static void upgradeDepot(LevelChunk chunk) {
		recessOldLights(chunk);
		int left=chunk.getPos().getMinBlockX(), near=chunk.getPos().getMinBlockZ();
		if (left>CENTER+WALL || left+15<CENTER-WALL || near>WALL || near+15<-WALL) return;
		upgradeMetalwork(chunk,left-CENTER,near);
		var pos=new BlockPos.MutableBlockPos();
		for (int x=left;x<left+16;x++) for (int z=near;z<near+16;z++) {
			pos.set(x,FLOOR,z);
			if (chunk.getBlockState(pos).is(SAFETY_YELLOW))
				chunk.setBlockState(pos,YELLOW_ROAD_PAINT.defaultBlockState(),Block.UPDATE_CLIENTS);
		}

		// Each original beam and both landings fit within a single chunk.
		for (int lane=34;lane<62;lane+=7) {
			int x=CENTER+lane+4;
			var start=new BlockPos(x,FLOOR+3,-31);
			var end=new BlockPos(x,FLOOR+3,-23);
			if (!chunk.getPos().contains(start.west()) || !chunk.getPos().contains(end)) continue;
			if (!chunk.getBlockState(start).is(BOARD) || !chunk.getBlockState(end).is(BOARD)) continue;
			for (int z=-30;z<=-24;z++) {
				pos.set(x,FLOOR+3,z);
				if (chunk.getBlockState(pos).isAir() && chunk.getBlockState(pos.west()).is(WOOD)
						&& chunk.getBlockState(pos.below(3)).is(RUBBER_BLOCK))
					chunk.setBlockState(pos,WOOD.defaultBlockState(),Block.UPDATE_CLIENTS);
			}
		}
	}

	private static void upgradeMetalwork(LevelChunk chunk,int left,int near) {
		var fence=TIMBERS.getFirst().fence();
		int edge=WALL-1;
		for (int x=left;x<left+16;x++) for (int z=near;z<near+16;z++) {
			if (Math.max(Math.abs(x),Math.abs(z))!=edge) continue;
			var rail=new BlockPos(CENTER+x,FLOOR+9,z);
			if (!chunk.getBlockState(rail).is(fence)) continue;
			replaceOld(chunk,rail.below(),CAP,COPING.defaultBlockState());
			chunk.setBlockState(rail,perimeterRail(x,z,edge,edge),Block.UPDATE_CLIENTS);
		}
		for (int s:SIGNS) for (int t:SIGNS) {
			var mast=new BlockPos(CENTER+s*66-1,FLOOR+14,t*66);
			if (!chunk.getPos().contains(mast) || !chunk.getBlockState(mast).is(fence)) continue;
			replaceOld(chunk,mast.below(),CAP,OLIVE_STEEL.defaultBlockState());
			for (int i=0;i<5;i++) replaceOld(chunk,mast.above(i),fence,DepotFittingBlock.fitting(DepotFittingBlock.Part.MAST));
			replaceOld(chunk,mast.above(5),RED_PANEL,DepotFittingBlock.fitting(DepotFittingBlock.Part.MAST_LIGHT));
		}
		var pipe=new BlockPos(CENTER-24,FLOOR,11);
		if (chunk.getPos().contains(pipe))
			for (int y=1;y<=12;y++) replaceOld(chunk,pipe.above(y),VENT_GRILLE,DepotFittingBlock.pipe(y));

		// Door hardware on the original single and stacked containers.
		for (int x:new int[]{-58,-48,-38}) {
			upgradeLocks(chunk,x,31,3);
			upgradeLocks(chunk,x,59,x==-48?3:6);
		}
		upgradeLocks(chunk,-21,30,6);
		upgradeLocks(chunk,15,30,3);
	}

	private static void upgradeLocks(LevelChunk chunk,int x,int z,int rows) {
		var first=new BlockPos(CENTER+x+7,FLOOR+1,z+1);
		if (!chunk.getPos().contains(first)) return;
		for (int i=0;i<rows;i++) replaceOld(chunk,first.above(i),TIMBERS.getFirst().fence(),DepotFittingBlock.lock(i%3));
	}

	private static void replaceOld(LevelChunk chunk,BlockPos pos,Block expected,BlockState replacement) {
		if (chunk.getBlockState(pos).is(expected)) chunk.setBlockState(pos,replacement,Block.UPDATE_CLIENTS);
	}

	// Update the original suspended fixtures in previously saved depots. Match both
	// the old light and its support, and never read a neighbouring chunk on load.
	private static void recessOldLights(LevelChunk chunk) {
		for (int x:new int[]{22,52}) for (int z:new int[]{31,61}) {
			var base=new BlockPos(CENTER+x,FLOOR,z);
			if (chunk.getPos().contains(base) && chunk.getBlockState(base).is(DEPOT_LIGHT)
					&& chunk.getBlockState(base.above()).is(RED_PANEL) && chunk.getBlockState(base.above(2)).is(DEPOT_LIGHT)) {
				chunk.setBlockState(base.above(2),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
				chunk.setBlockState(base.above(),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
			}
		}
		for (int x=RANGE_LEFT+3;x<RANGE_RIGHT;x+=6) {
			recess(chunk,x,4,-4,OLIVE_STEEL);
			recess(chunk,x,4,2,OLIVE_STEEL);
		}
		for (int z=36;z<=56;z+=4) recess(chunk,60,4,z,OLIVE_STEEL);
		for (int z=39;z<=59;z+=5) recess(chunk,-20,4,z,OLIVE_STEEL);
		for (int x=-10;x<=10;x+=5) recess(chunk,x,4,-58,SHELF);
		for (int s:SIGNS) {
			for (int z=-29;z<=-11;z+=6) {
				recess(chunk,s*2,5,z,OLIVE_STEEL);
				recess(chunk,s*9,4,z,z==-29 || z==-11?WOOD:Blocks.AIR);
			}
			for (int z=-5;z<=5;z+=5) recess(chunk,s*24,4,z,OLIVE_STEEL);
			recess(chunk,s*4,4,-7,SHELF);
		}
	}

	private static void recess(LevelChunk chunk,int x,int y,int z,Block support) {
		var old=new BlockPos(CENTER+x,FLOOR+y,z);
		if (!chunk.getPos().contains(old) || !chunk.getBlockState(old).is(DEPOT_LIGHT)) return;
		var ceiling=old.above();
		if (!chunk.getBlockState(ceiling).is(support)) return;
		if (support==Blocks.AIR) {
			ceiling=ceiling.above();
			if (!chunk.getBlockState(ceiling).is(OLIVE_STEEL)) return;
		}
		chunk.setBlockState(ceiling,DEPOT_LIGHT.defaultBlockState(),Block.UPDATE_CLIENTS);
		chunk.setBlockState(old,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
	}

	private void lighting() {
		for (int s:SIGNS) {
			for (int z=-29;z<=-11;z+=6) {
				at(s*2,6,z,DEPOT_LIGHT);
				at(s*9,6,z,DEPOT_LIGHT);
			}
			for (int z=-5;z<=5;z+=5) {
				box(s*24-5,5,z,s*24+5,5,z,OLIVE_STEEL);
				at(s*24,5,z,DEPOT_LIGHT);
			}
			for (int x:new int[]{6,15,29,40,51,62}) {
				lamp(s*x,16);
				lamp(s*x,28);
			}
			for (int z=36;z<=60;z+=12) lamp(s*7,z);
			for (int z=-4;z<=8;z+=12) lamp(s*6,z);
			at(s*4,5,-6,DEPOT_LIGHT);
			at(s*10,4,-8,DEPOT_LIGHT);
		}
	}
}
