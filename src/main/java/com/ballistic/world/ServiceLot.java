package com.ballistic.world;

import com.ballistic.Fixture;
import com.ballistic.RoofPanelBlock;
import com.ballistic.FurnitureBlock;
import com.ballistic.RoadVehicle;
import com.ballistic.StreetFixtureBlock;
import com.ballistic.StreetPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

import static com.ballistic.Fixture.*;
import static com.ballistic.ModBlocks.*;
import static com.ballistic.StreetPart.*;
import static com.ballistic.world.HighlandTerrain.random;
import static com.ballistic.world.RuinedTown.finish;

/** The public side is local north. All the shopfronts, driveways, fixtures
 * and signs share the same rotation, including multi-block furniture. */
final class ServiceLot {
	private static final Direction[] DIR={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
	private static final Block BRICK=finish("red_bricks").block(), WHITE=finish("white_stucco").block(),
			PLINTH=finish("basalt_ashlar").block(), PIER=finish("fair_concrete").block(),
			CAP=finish("fair_concrete").slab(), WOOD=finish("herringbone_parquet").block(),
			BLOCK=finish("cinder_blocks").block(), BUFF=finish("buff_bricks").block();
	private final ChunkAccess chunk;
	private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
	private final int x,y,z,side,limit,dx,dz;
	private final Facility type;
	private final long key;
	private int w,front,rear,height;

	ServiceLot(SettlementPlan.Town town,ChunkAccess chunk,Facility type,int x,int z,int side,long key) {
		this.chunk=chunk;
		this.type=type;
		this.key=key;
		this.x=x;
		this.z=z;
		y=town.y();
		limit=town.pitch()/2-4;
		// A fire apron or fuel forecourt should open on the widest frontage.
		if (type==Facility.FIRE || type==Facility.FUEL || type==Facility.PARKING || type==Facility.POLICE) {
			for (int k=0;k<4;k++) {
				int t=(side+k)&3;
				int a=x+DIR[t].getStepX()*town.pitch()/2,b=z+DIR[t].getStepZ()*town.pitch()/2;
				if (town.street(a,b)==0 && town.mainRoad(a,b)) { side=t; break; }
			}
		}
		this.side=side;
		dx=DIR[(side+1)&3].getStepX();
		dz=DIR[(side+1)&3].getStepZ();
	}

	private void set(int a,int h,int b,BlockState state) {
		if (chunk.getPos().contains(pos.set(a,y+h,b))) chunk.setBlockState(pos,state);
	}

	private void put(int u,int h,int v,BlockState state) {
		set(x+dx*u-dz*v,h,z+dz*u+dx*v,state);
	}

	private void box(int x1,int h,int z1,int x2,int top,int z2,Block block) {
		for (int u=x1;u<=x2;u++) for (int v=z1;v<=z2;v++) {
			int a=x+dx*u-dz*v,b=z+dz*u+dx*v;
			if (!chunk.getPos().contains(pos.set(a,y+h,b))) continue;
			for (int k=h;k<=top;k++) chunk.setBlockState(pos.setY(y+k),block.defaultBlockState());
		}
	}

	private void fit(StreetPart part,int u,int h,int v,int turn) {
		put(u,h,v,StreetFixtureBlock.of(part,DIR[(side+turn)&3]));
	}

	private void prop(Fixture part,int u,int v,int turn) {
		FurnitureBlock.place(this::put,side,part,u,1,v,(turn+2)&3);
	}

	// An old café used a reception desk with the controls facing the same way as the desk.
	// The new stand doubles as the migration marker, so revisiting cannot flip the machine.
	static void upgradeCoffeeMachine(LevelChunk chunk,long seed) {
		for (var section:chunk.getSections()) {
			if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(STREET_FIXTURE)
					&& s.getValue(StreetFixtureBlock.PART)==ESPRESSO)) continue;
			int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
			var town=SettlementPlan.at(seed,x,z).near(x+8,z+8,13);
			if (town==null) return;
			var facing=BlockStateProperties.HORIZONTAL_FACING;
			var at=new BlockPos.MutableBlockPos();
			for (int i=x;i<x+16;i++) for (int j=z;j<z+16;j++) {
				var machine=chunk.getBlockState(at.set(i,town.y()+2,j));
				if (!machine.is(STREET_FIXTURE) || machine.getValue(StreetFixtureBlock.PART)!=ESPRESSO) continue;
				var base=at.below();
				var desk=chunk.getBlockState(base);
				var front=machine.getValue(facing);
				if (desk.is(FURNITURE) && desk.getValue(FurnitureBlock.PART)==RECEPTION && desk.getValue(facing)==front) {
					chunk.setBlockState(base,StreetFixtureBlock.of(COFFEE_COUNTER,front.getOpposite()),Block.UPDATE_CLIENTS);
					chunk.setBlockState(at,machine.setValue(facing,front.getOpposite()),Block.UPDATE_CLIENTS);
				}
			}
			return;
		}
	}

	private void car(RoadVehicle vehicle,int u,int v,boolean reverse) {
		// The vehicle mesh occupies two columns. The anchor is the lower world coordinate.
		vehicle.place(this::set,x+dx*u-dz*v+Math.min(0,dx),1,z+dz*u+dx*v+Math.min(0,dz),
				dz==0,reverse^(side==1 || side==2));
	}

	void build() {
		var sign=StreetPart.valueOf("SIGN_"+type.name());
		if (type==Facility.PARKING) { parking(); return; }
		if (type==Facility.BAZAAR) { bazaar(); return; }
		boolean publicHall=switch(type) {
			case CIVIC, POLICE, LIBRARY, FIRE, CLINIC, HALL, REFUGE -> true;
			default -> false;
		};
		boolean upstairs=type==Facility.CIVIC || type==Facility.LIBRARY || type==Facility.POLICE;
		w=switch(type) {
			case WC -> 6;
			case FUEL,STATION -> 7;
			case FIRE -> 13;
			default -> publicHall?12:8+(int)(3*random(key,15,52));
		};
		int depth=publicHall?18:12+(int)(3*random(key,16,52));
		front=-limit+4+(int)(4*random(key,17,52));
		if (front+depth>limit-2) front=limit-depth-2;
		rear=front+depth;
		height=type==Facility.FIRE?7:5;
		if (type==Facility.FUEL) { front=3; rear=limit-2; }
		if (type==Facility.WC) rear=front+9;
		if (type==Facility.FIRE) { front=-5; rear=12; }
		Block skin=switch(type) {
			case FIRE,POST,RESTAURANT,LIBRARY -> BRICK;
			case CAFE,HALL,SENIOR,NURSERY -> BUFF;
			case REFUGE,WC -> BLOCK;
			case STATION,POLICE,BANK -> PIER;
			default -> WHITE;
		};
		Block trim=switch(type) {
			case FIRE,POST,FUEL,RESTAURANT -> RED_PANEL;
			case PHARMACY,CONVENIENCE,CLINIC,CIVIC -> OLIVE_STEEL;
			case REFUGE -> RUSTED_STEEL;
			default -> PLINTH;
		};
		boolean retail=switch(type) {
			case CONVENIENCE,CAFE,RESTAURANT,PHARMACY,SALON,LAUNDRY,BANK -> true;
			default -> false;
		};
		int top=upstairs?10:height;
		box(-w-1,0,-limit,w+1,0,rear+1,SIDEWALK);
		box(-w,0,front,w,0,rear,retail || type==Facility.HALL || type==Facility.SENIOR?WOOD:CONCRETE);
		for (int u=-w;u<=w;u++) for (int v=front;v<=rear;v++) {
			boolean end=v==front || v==rear;
			if (!end && Math.abs(u)!=w) continue;
			boolean bay=type==Facility.FIRE && v==front && (Math.abs(u+8)<=2 || Math.abs(u+2)<=2);
			boolean door=end && (Math.abs(u)<=1 && type!=Facility.FIRE || type==Facility.FIRE && (u==6 || u==7));
			boolean pier=end ? Math.abs(u)==w || u%5==0 : (v-front)%5==0;
			boolean glazed=type!=Facility.REFUGE && !pier && !bay && !door;
			for (int h=1;h<top;h++) {
				if (bay && h<=5) continue;
				if (door && h<=3) continue;
				int k=h%5;
				boolean glass=glazed && (k==3 || type!=Facility.WC && (k==2 || retail && v==front && k==1));
				if (glass) put(u,h,v,RuinedTown.window(DIR[(side+(end?0:1))&3]));
				else put(u,h,v,(h==height-1 || h==top-1 ? trim : pier?PIER:h==1?PLINTH:skin).defaultBlockState());
			}
		}
		box(-w,top,front,w,top,rear,PIER);
		boolean pitched=switch(type) {
			case HALL,SENIOR,RESTAURANT,NURSERY,WC -> true;
			default -> false;
		};
		if (pitched) {
			String roof=switch(type) {
				case HALL,RESTAURANT -> "black_giwa";
				case NURSERY -> "barrel_roof";
				default -> "slate_roof";
			};
			for (int u=-w-1;u<=w+1;u++) {
				int rise=w+1-Math.abs(u), h=top+rise/2;
				for (int v=front-1;v<=rear+1;v++) {
					if (v==front || v==rear) {
						box(u,top,v,u,h-1,v,skin);
						if (Math.abs(u)==1 && h-top>2) put(u,top+1,v,VENT_GRILLE.defaultBlockState());
					}
					put(u,h,v,RoofPanelBlock.panel(roof,side,u,rise,true,v<front || v>rear));
				}
			}
		} else {
			for (int e:new int[]{-1,1}) {
				box(e*w,top+1,front,e*w,top+1,rear,CAP);
				box(-w,top+1,e<0?front:rear,w,top+1,e<0?front:rear,CAP);
				box(4*e-1,top+1,rear-4,4*e+1,top+1,rear-3,VENT_GRILLE);
			}
		}
		for (int e:new int[]{-1,1}) for (int v=front+3;v<rear;v+=6) fitLight(e*4,height-1,v);
		int entry=type==Facility.FIRE?6:0;
		box(entry-3,4,front-2,entry+3,4,front-1,trim);
		fit(sign,entry,4,front-3,0);
		if (retail) {
			for (int u=-w+1;u<w;u++) if (Math.abs(u)>3)
				fit(type==Facility.RESTAURANT?STALL:type==Facility.CAFE?CANOPY:AWNING,u,4,front-1,0);
		} else {
			for (int e:new int[]{-1,1}) box(entry+e*3,1,front-2,entry+e*3,3,front-2,PIER);
		}
		features(trim);
		if (upstairs) upperStorey();
		interior();
		grounds();
	}

	private void features(Block trim) {
		switch(type) {
			case PHARMACY -> fit(RX_CROSS,-w+1,4,front-2,0);
			case CLINIC -> fit(AID_CROSS,0,5,front-1,0);
			case SALON -> fit(BARBER_POLE,-w+1,3,front-1,0);
			case BANK,CIVIC -> {
				box(-w,5,front-2,w,5,front-1,PIER);
				for (int u:new int[]{-w,-3,3,w}) {
					box(u,1,front-2,u,4,front-2,PIER);
					box(u,1,front-2,u,1,front-2,PLINTH);
				}
				if (type==Facility.BANK) box(-w,6,front-2,w,6,front-1,CAP);
			}
			case LIBRARY -> {
				for (int u=-w;u<=w;u+=3) if (Math.abs(u)>3)
					box(u,1,front-1,u,10,front-1,BRICK);
				box(-w,10,front-1,w,10,front-1,PIER);
			}
			case FIRE -> {
				// Hose-drying tower beside the rear equipment room.
				for (int u=8;u<=12;u++) for (int v=rear-5;v<=rear;v++) {
					if (u==8 || u==12 || v==rear-5 || v==rear)
						box(u,8,v,u,15,v,BRICK);
					if (v==rear-5 && u>=9 && u<=11) box(u,12,v,u,14,v,VENT_GRILLE);
				}
				box(7,16,rear-6,13,16,rear+1,CAP);
				box(7,11,rear-6,13,11,rear-6,trim);
				fit(HYDRANT,11,1,front-3,0);
			}
			case REFUGE -> {
				box(-w,5,front-1,w,5,front-1,BLOCK);
				for (int u=-w;u<=w;u+=4) if (Math.abs(u)>3)
					box(u,1,front-1,u,4,front-1,PIER);
			}
			case CONVENIENCE,LAUNDRY,POST -> {
				box(-w,4,front-1,w,4,front-1,trim);
				box(-w,5,front-1,w,5,front-1,CAP);
			}
			case STATION,POLICE -> {
				box(-4,5,front-2,4,5,front-1,PLINTH);
				for (int u:new int[]{-4,4}) box(u,1,front-2,u,4,front-2,PIER);
			}
			default -> {}
		}
	}

	private void fitLight(int u,int h,int v) {
		FurnitureBlock.place(this::put,side,STRIP_LIGHT,u,h,v,1);
	}

	private void upperStorey() {
		box(-w,5,front,w,5,rear,PIER);
		for (int u=-w+1;u<=-w+2;u++) for (int k=0;k<5;k++) {
			int v=front+6+k;
			put(u,5,v,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			put(u,1+k,v,finish("fair_concrete").stairs().defaultBlockState().setValue(StairBlock.FACING,DIR[(side+2)&3]));
		}
		for (int u=-6;u<=9;u+=5) {
			for (int v=front+3;v<rear-1;v+=4) {
				var fixture=type==Facility.LIBRARY?BOOKCASE:DESK;
				FurnitureBlock.place(this::put,side,fixture,u,6,v,0);
				FurnitureBlock.place(this::put,side,fixture==BOOKCASE?BOOKCASE:OFFICE_CHAIR,u,6,v+1,2);
			}
			fitLight(u,9,front+8);
		}
		if (type==Facility.POLICE) for (int i=0;i<8;i++)
			FurnitureBlock.place(this::put,side,LOCKER,i,6,rear-1,2);
		if (type==Facility.CIVIC) for (int i=-6;i<=6;i++)
			FurnitureBlock.place(this::put,side,FILING_CABINET,i,6,rear-1,2);
	}

	// Keep a three-wide through passage and cross-aisles to the rear exit.
	private void interior() {
		int a=front+3,b=rear-1,m=(front+rear)/2;
		switch(type) {
			case CONVENIENCE -> {
				for (int u=-w+2;u<w;u+=2) if (Math.abs(u)>1) prop(FRIDGE,u,b,0);
				for (int u:new int[]{-5,-3,4}) for (int v=m-1;v<=m+2;v++) prop(MARKET_SHELF,u,v,1);
				prop(CHECKOUT,4,a,0);
				machine(ATM,-w+1,front+1,1);
				fit(LOAVES,6,1,a,0);
			}
			case RESTAURANT,CAFE -> {
				boolean cafe=type==Facility.CAFE;
				for (int u=-w+2;u<-1;u++) prop(u%3==0?STOVE:u==-2?SINK:KITCHEN_UNIT,u,b,0);
				if (cafe) {
					for (int u=2;u<w-1;u++) fit(COFFEE_COUNTER,u,1,b-3,2);
					// The service aisle is behind the counter, towards local south.
					fit(ESPRESSO,4,2,b-3,2);
					fit(LOAVES,6,1,b-4,0);
				} else {
					for (int u=2;u<w-1;u++) prop(RECEPTION,u,b-3,0);
					prop(FRIDGE,w-1,b,0);
					prop(CHECKOUT,2,b-4,0);
				}
				for (int u:new int[]{-5,4}) for (int v=a;v<=m+1;v+=4) {
					if (u>0 && v>b-6) continue;
					prop(TABLE,u,v,0);
					prop(cafe?SOFA:CHAIR,u-1,v,1);
					prop(CHAIR,u+1,v,3);
				}
				if (cafe) for (int u:new int[]{-5,5}) {
					prop(COFFEE_TABLE,u,front-2,0);
					prop(CHAIR,u-1,front-2,1);
					prop(CHAIR,u+1,front-2,3);
				}
			}
			case PHARMACY -> {
				for (int u=-w+1;u<w;u++) if (Math.abs(u)>1) {
					fit(MEDICINE,u,1,b,0); fit(MEDICINE,u,2,b,0);
					prop(u==2?CHECKOUT:RECEPTION,u,m+1,0);
				}
				for (int u=-6;u<=-3;u++) prop(WAITING_SEAT,u,a,2);
				prop(SINK,w-1,b-2,3);
			}
			case LAUNDRY -> {
				for (int e:new int[]{-1,1}) for (int v=a;v<=b-1;v+=2) {
					fit(WASHER,e*(w-1),1,v,e<0?1:3);
					if (v>m) fit(WASHER,e*(w-1),2,v,e<0?1:3);
				}
				for (int v=m-1;v<=m+1;v++) prop(TABLE,3,v,0);
				prop(WAITING_SEAT,-4,a,2);
			}
			case SALON -> {
				for (int e:new int[]{-1,1}) for (int v=a;v<b;v+=3) {
					fit(VANITY,e*(w-1),1,v,e<0?1:3);
					fit(BARBER_CHAIR,e*(w-3),1,v,e<0?3:1);
				}
				prop(SINK,-4,b,0); prop(SINK,4,b,0); prop(CHECKOUT,2,a,0);
			}
			case BANK,POST,CIVIC -> {
				int depth=type==Facility.CIVIC?m+2:m;
				for (int u=-w+3;u<=w-3;u++) if (Math.abs(u)>1) {
					prop(u%3==0?NURSE_STATION:RECEPTION,u,depth,0);
					if (u%3==0) prop(OFFICE_CHAIR,u,depth+1,0);
					if (type==Facility.CIVIC) prop(FILING_CABINET,u,b,0);
					else if (type==Facility.POST) fit(LOCKER_GRID,u,1,b,0);
					else { fit(SAFE,u,1,b,0); fit(SAFE,u,2,b,0); }
				}
				for (int i=2;i<=5;i++) prop(WAITING_SEAT,-i,a,2);
				if (type==Facility.POST) fit(PARCEL_BOX,-4,1,front-2,0);
				else for (int i=3;i<=5;i++) machine(type==Facility.BANK?ATM:KIOSK,i,front-1,0);
			}
			case POLICE,STATION -> {
				for (int i=2;i<=5;i++) prop(RECEPTION,i,a,0);
				for (int i=-6;i<=-3;i++) prop(LOCKER,i,b,0);
				for (int i:new int[]{-4,4}) {
					prop(DESK,i,m,0); prop(OFFICE_CHAIR,i,m+1,0);
					prop(FILING_CABINET,i+1,m,0);
				}
				if (type==Facility.POLICE) {
					for (int u=3;u<w;u++) if (u!=5) for (int h=1;h<=4;h++) fit(CELL_BARS,u,h,b-4,0);
					box(3,1,b-3,3,4,b,BLOCK);
					prop(BED,8,b,0);
				}
			}
			case FIRE -> {
				for (int u:new int[]{-8,-2}) {
					for (int k=-2;k<=2;k++) fit(SHUTTER,u+k,5,front,0);
					box(u-2,0,-limit,u+2,0,rear-2,ASPHALT);
					box(u-3,1,front+1,u-3,6,rear-1,PIER);
					prop(TOOL_CART,u,b-1,0);
				}
				car(RoadVehicle.AMBULANCE,-9,m,false);
				for (int u=3;u<w;u++) prop(LOCKER,u,b-2,0);
				prop(WORKBENCH,5,m,0);
				prop(PUMP,8,m,0);
			}
			case CLINIC -> {
				for (int e:new int[]{-1,1}) {
					for (int v=a;v<=b;v++) if (v!=m && v!=m+1) box(e*5,1,v,e*5,4,v,WHITE);
					for (int v=a+1;v<b;v+=5) {
						prop(WARD_BED,e*9,v,e<0?1:3); prop(IV_POLE,e*9,v+1,0);
						prop(SCREEN,e*7,v+1,0);
					}
					prop(MEDICINE_CART,e*3,b,0);
				}
				prop(NURSE_STATION,3,a,0); prop(WHEELCHAIR,-3,a,2);
			}
			case LIBRARY -> {
				for (int u:new int[]{-7,-4,5,8}) for (int v=a;v<b;v++)
					if (Math.abs(m-v)>1) prop(BOOKCASE,u,v,1);
				for (int u=-6;u<=6;u+=4) {
					prop(TABLE,u,m,0); prop(CHAIR,u,m+1,0);
				}
				prop(RECEPTION,2,a,0);
			}
			case HALL,SENIOR -> {
				boolean hall=type==Facility.HALL;
				if (hall) {
					// Centre the dais on the seating aisle and leave two rows clear behind it.
					var timber=TIMBERS.get(1);
					box(-5,1,b-4,5,1,b-2,timber.planks());
					fit(LECTERN,0,2,b-4,0);
					for (int e:new int[]{-1,1}) {
						fit(PA_SPEAKER,e*5,2,b-4,0);
						for (int u=3;u<=4;u++)
							put(e*u,1,b-5,timber.stairs().defaultBlockState().setValue(StairBlock.FACING,DIR[(side+2)&3]));
					}
					for (int v=a;v<=m+2;v+=3) for (int u=-7;u<=7;u++)
						if (Math.abs(u)>1) prop(CHAIR,u,v,2);
				} else {
					for (int u:new int[]{-4,4}) {
						prop(COFFEE_TABLE,u,m,0);
						for (int k=-1;k<=1;k++) prop(SOFA,u+k,m+2,0);
						prop(RADIATOR,u,b,0);
					}
					prop(KITCHEN_UNIT,-6,b,0); prop(SINK,-5,b,0);
				}
			}
			case NURSERY -> {
				for (int u=-w+1;u<w;u++) if (Math.abs(u)>1) fit(TOY_SHELF,u,1,b,0);
				for (int u=3;u<=6;u++) for (int v=m-1;v<=m+1;v++) fit(MAT,u,1,v,0);
				for (int v=a;v<b;v+=3) { prop(TABLE,-5,v,0); prop(CHAIR,-4,v,3); }
				for (int u=-w;u<=w;u++) if (Math.abs(u)>2) fit(u%3==0?RAIL_POST:RAIL,u,1,front-3,0);
			}
			case WC -> {
				for (int e:new int[]{-1,1}) {
					for (int v=front+2;v<=b;v+=3) {
						prop(TOILET,e*(w-1),v,e<0?1:3);
						box(Math.min(3*e,5*e),1,v-1,Math.max(3*e,5*e),3,v-1,WHITE);
						if (v<b-2) prop(SINK,e,v+1,e<0?3:1);
					}
				}
				box(0,1,a,0,3,b-2,WHITE);
			}
			case REFUGE -> {
				for (int e:new int[]{-1,1}) {
					box(e*2,1,front-1,e*2,3,front,PIER);
					for (int h=1;h<=3;h++) fit(BLAST_DOOR,e*2,h,front-2,0);
					for (int v=a;v<b;v+=3) {
						prop(BED,e*9,v,e<0?1:3);
						prop(SUPPLY_CABINET,e*4,v,0);
					}
				}
				box(-4,1,front+4,4,4,front+4,BLOCK);
				prop(PUMP,6,b,0);
			}
			case FUEL -> {
				prop(CHECKOUT,-3,a,0); prop(FRIDGE,4,b,0);
				box(-11,0,-limit,11,0,front-1,ASPHALT);
				box(-10,6,-13,10,6,-4,WHITE);
				box(-10,6,-13,10,6,-13,RED_PANEL);
				for (int u:new int[]{-6,0,6}) {
					box(u,1,-9,u,5,-9,PIER);
					for (int v:new int[]{-11,-7}) {
						fit(PUMP_BASE,u,1,v,3);
						fit(DISPENSER,u,2,v,3);
						fitLight(u+1,5,v);
					}
				}
				car(RoadVehicle.PICKUP,2,-9,false);
			}
			default -> throw new IllegalStateException(type.name());
		}
	}

	private void machine(StreetPart part,int u,int v,int turn) {
		fit(MACHINE_BASE,u,1,v,turn);
		fit(part,u,2,v,turn);
	}

	private void grounds() {
		if (type==Facility.FUEL || type==Facility.FIRE) return;
		int lane=w+2;
		if (limit-lane>=3) {
			box(lane,0,-limit,lane+3,0,rear,ASPHALT);
			for (int v=front+1;v<=rear-4;v+=6) {
				box(lane,0,v,lane+3,0,v,dx==0?STRIPE_Z:STRIPE_X);
				if (v==front+1 && (type==Facility.STATION || type==Facility.POLICE))
					car(RoadVehicle.PATROL,lane+1,v+3,false);
				else if (random(key,v,186)>.64) car(RoadVehicle.SEDAN,lane+1,v+3,true);
			}
		}
		// Maintenance strip along the blank side, not across the entrance.
		for (int v=front+1;v<rear;v+=3) {
			put(-w-1,1,v,com.ballistic.RuinDetailBlock.detail(com.ballistic.RuinDetailBlock.Kind.WEEDS,DIR[side]));
		}
	}

	private void parking() {
		box(-limit+1,0,-limit+1,limit-1,0,limit-1,ASPHALT);
		box(-2,0,-limit,2,0,-limit,ASPHALT);
		box(4,1,-limit+2,4,2,-limit+2,PIER);
		box(3,3,-limit+2,5,3,-limit+2,PIER);
		fit(SIGN_PARKING,4,3,-limit+1,0);
		machine(KIOSK,3,-limit+2,0);
		for (int e:new int[]{-1,1}) for (int u=-limit+3;u<=limit-3;u+=3) {
			if (Math.abs(u)<3) continue;
			int v=e*(limit-5);
			if (!(e<0 && u==3)) box(u,0,v-3,u,0,v+3,dx==0?STRIPE_X:STRIPE_Z);
			if (u+3>limit-3 || u<0 && u+3>-3 || random(key,u,e)<.52 || e<0 && u<6 && u>0) continue;
			var vehicle=random(key+1,u,e)<.7?RoadVehicle.SEDAN:RoadVehicle.SUV;
			car(vehicle,u+1,v,e>0);
		}
		for (int u=-limit+2;u<=limit-2;u++) fit(u%3==0?RAIL_POST:RAIL,u,1,limit-1,0);
	}

	private static final StreetPart[][] TENTS={
			{TENT_VERMILION_0,TENT_VERMILION_1,TENT_VERMILION_2},
			{TENT_JADE_0,TENT_JADE_1,TENT_JADE_2},
			{TENT_NAVY_0,TENT_NAVY_1,TENT_NAVY_2},
			{TENT_AMBER_0,TENT_AMBER_1,TENT_AMBER_2}
	};
	private static final StreetPart[] BOARDS={BOARD_FRUIT,BOARD_VEGETABLES,BOARD_FISH,BOARD_LOAVES};
	private static final StreetPart[] DISPLAYS={FRUIT,VEGETABLES,FISH,LOAVES};

	private void bazaar() {
		box(-limit+1,0,-limit,limit-1,0,limit-1,SIDEWALK);
		box(-2,0,-limit,2,0,limit-1,finish("flagstone").block());
		for (int e:new int[]{-1,1}) {
			box(e*5,1,-limit+2,e*5,4,-limit+2,PIER);
			box(e*5-1,4,-limit+2,e*5+1,4,-limit+2,PLINTH);
			int turn=e<0?1:3;
			int index=(int)(random(key,71,e)*4);
			for (int v=-limit+6;v<=limit-4;v+=7) {
				int goods=index++%4;
				int start=3+(random(key,v,e)<.35?1:0);
				for (int k=-2;k<=2;k++) for (int i=0;i<6;i++) {
					int u=e*(start+i);
					fit(TENTS[goods][Math.min(i,5-i)],u,4,v+k,i<3?turn:turn+2);
					if ((i==0 || i==5) && Math.abs(k)==2) {
						fit(TENT_FOOT,u,1,v+k,0);
						fit(TENT_POST,u,2,v+k,0);
						fit(TENT_COLLAR,u,3,v+k,0);
					}
				}
				fit(BOARDS[goods],start*e,3,v,turn);
				for (int k=-1;k<=1;k++) fit(DISPLAYS[goods],start*e,1,v+k,turn);
				for (int i=1;i<=3;i++) fit(DISPLAYS[goods],(start+i)*e,1,v-2,2);
				prop(RACK,(start+5)*e,v-1,turn);
				prop(CHECKOUT,(start+2)*e,v+1,turn);
				fit(EMPTY_CRATE,(start+5)*e,1,v+1,turn);
			}
		}
		box(-5,5,-limit+2,5,5,-limit+2,RED_PANEL);
		box(-6,6,-limit+2,6,6,-limit+2,CAP);
		fit(SIGN_BAZAAR,0,5,-limit+1,0);
	}
}
