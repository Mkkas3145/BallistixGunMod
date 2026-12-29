package com.ballistic.world;

import com.ballistic.BuildingSet;
import com.ballistic.Fixture;
import com.ballistic.RuinDetailBlock;
import com.ballistic.RuinDetailBlock.Kind;
import static com.ballistic.RuinDetailBlock.detail;
import com.ballistic.RoofPanelBlock;
import com.ballistic.FurnitureBlock;

import static com.ballistic.Fixture.*;
import com.ballistic.ModBlocks;
import com.ballistic.RoadPaintBlock;
import com.ballistic.RoadPropBlock;
import com.ballistic.RoadVehicle;
import com.ballistic.StreetFixtureBlock;
import com.ballistic.StreetPart;
import com.ballistic.world.SettlementPlan.Town;
import com.ballistic.world.SettlementPlan.Use;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.BitSet;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.world.HighlandTerrain.random;

/** Every lot has its own coordinate frame and random stream. Only writes to the requested chunk. */
final class RuinedTown {
	private static final Map<String, BuildingSet> MATERIALS = ModBlocks.BUILDINGS.stream()
			.collect(Collectors.toUnmodifiableMap(BuildingSet::id, Function.identity()));
	private static final Direction[] FACING = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
	private static final int DEPOT_POSTER_U = 5;
	private static final Block PAVERS = material("flagstone");
	private static final Block BRICK = material("red_bricks");
	private static final Block PALE = material("white_stucco");
	private static final Block DARK = material("basalt_ashlar");
	private static final Block FLOOR = material("herringbone_parquet");
	private static final Block BEAM = material("fair_concrete");
	private static final Block STEEL = material("tread_plate");
	private static final Block MASONRY = material("cinder_blocks");
	private static final Block HALF = MATERIALS.get("fair_concrete").slab();
	private static final Block[] WALLS = {BRICK, material("limewashed_bricks"), material("buff_bricks"),
			PALE, material("reclaimed_bricks"), material("board_concrete")};
	private static final String[] ROOFS = {"slate_roof","barrel_roof","black_giwa","iron_roof","cedar_roof"};
	private static final Block[] TRIM = {RED_PANEL, OLIVE_STEEL, RUSTED_STEEL, DARK};
	private final Town town;
	private final ChunkAccess chunk;
	private final int x0,z0;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	static BuildingSet finish(String name) { return MATERIALS.get(name); }
	private static Block material(String name) { return finish(name).block(); }

	RuinedTown(ChunkAccess chunk, Town town) {
		this.chunk = chunk;
		this.town = town;
		x0 = chunk.getPos().getMinBlockX();
		z0 = chunk.getPos().getMinBlockZ();
	}

	private boolean local(int x,int z) {
		return x>=x0 && x<x0+16 && z>=z0 && z<z0+16;
	}

	private void set(int x,int h,int z,BlockState state) {
		if (local(x,z)) chunk.setBlockState(pos.set(x,town.y()+h,z),state);
	}

	// Explicit repair for an already generated shop. Use the same local axes
	// as generation and only remove matching parts of the original layout.
	static int clearShopPassages(ServerLevel level, BlockPos at) {
		var plan=SettlementPlan.at(level.getChunkSource().randomState().seed(),at.getX(),at.getZ());
		Town town=plan.near(at.getX(),at.getZ(),0);
		if (town==null || Math.abs(at.getY()-town.y())>5) return -1;
		int p=town.pitch();
		int i=Math.floorDiv(at.getX()-town.x(),p)*p, j=Math.floorDiv(at.getZ()-town.z(),p)*p;
		if (!town.contains(i,j) || town.use(i,j)!=Use.MARKET) return -1;
		var builder=new RuinedTown(level.getChunkAt(at),town);
		var lot=builder.new Lot(i,j,true);
		return lot.clearPassages(level);
	}

	// Old depots used the narrow doorway layout. Only touch the generated poster
	// at its exact old position, without requesting neighbouring chunks on load.
	static void repairDepotPosters(ChunkAccess chunk,long seed) {
		for (var section:chunk.getSections()) {
			if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(RUIN_DETAIL) && s.getValue(RuinDetailBlock.KIND)==Kind.POSTER)) continue;
			int x=chunk.getPos().getMinBlockX(), z=chunk.getPos().getMinBlockZ();
			Town town=SettlementPlan.at(seed,x,z).near(x+8,z+8,13);
			if (town==null) return;
			var builder=new RuinedTown(chunk,town);
			int p=town.pitch(), dx=x-town.x(), dz=z-town.z();
			for (int i=Math.floorDiv(dx,p)*p;i<=dx+15;i+=p) for (int j=Math.floorDiv(dz,p)*p;j<=dz+15;j+=p) {
				if (town.contains(i,j) && town.use(i,j)==Use.DEPOT)
					builder.new Lot(i,j,true).repairPoster();
			}
			return;
		}
	}

	static boolean inOldAttic(ChunkAccess chunk, BlockPos at) {
		if (!chunk.getBlockState(at.below()).is(CONCRETE)) return false;
		var scan = at.mutable();
		for (int i=0; i<12; i++,scan.move(Direction.UP)) {
			var state=chunk.getBlockState(scan);
			if (state.isAir()) continue;
			if (state.is(ROOF_PANEL)) return true;
			for (String roof : ROOFS) {
				var set=MATERIALS.get(roof);
				if (state.is(set.stairs()) || state.is(set.block()) || state.is(set.slab())) return true;
			}
			break;
		}
		return false;
	}

	// Chunk writes skip neighbour updates. Derive pane arms in lot coordinates
	// so windows spanning a chunk edge do not depend on generation order.
	private static BlockState pane(Direction a, Direction b) {
		return DUSTY_GLASS.defaultBlockState().setValue(IronBarsBlock.PROPERTY_BY_DIRECTION.get(a),true)
				.setValue(IronBarsBlock.PROPERTY_BY_DIRECTION.get(b),true);
	}

	static BlockState window(Direction normal) {
		return pane(normal.getClockWise(),normal.getCounterClockWise());
	}

	void generate() {
		int p = town.pitch();
		for (int x=x0;x<x0+16;x++) for (int z=z0;z<z0+16;z++) {
			int edge=town.margin(x,z);
			if (edge>0) continue;
			int dx=Math.abs(x-town.x()), dz=Math.abs(z-town.z());
			int u=Math.min(dx%p,p-dx%p), v=Math.min(dz%p,p-dz%p);
			int across=town.street(x,z), along=Math.max(u,v);
			// Terrain has already resolved the highway/street union. Never paint over it.
			var ground=chunk.getBlockState(pos.set(x,town.y(),z));
			double wear=random(town.salt(),x,z);
			// Evaluate both cells independently so a lamp can straddle a chunk seam.
			int rx=Math.floorMod(x-town.x(),p);
			if ((rx==3 || rx==4) && Math.floorMod(z-town.z(),p)==4) {
				int pole=x+4-rx;
				if (!Streets.hasSignals(town,pole-4,z-4) && town.street(pole,z)==4 && town.margin(pole,z)<0 && town.margin(pole-1,z)<0 && town.street(pole-4,z)==0) {
					if (random(town.salt()+97,pole,z)<.43*Reclamation.wear(pole,z)) {
						if (rx==4) set(x,1,z,detail(Kind.LAMP,Direction.NORTH));
						continue;
					}
					if (rx==4) {
						set(x,1,z,RoadPropBlock.cell(RoadPropBlock.LAMP,true));
						for (int h=2;h<=4;h++) set(x,h,z,RoadPropBlock.cell(RoadPropBlock.STEM,true));
					}
					set(x,5,z,RoadPropBlock.cell(rx==4?RoadPropBlock.ARM:RoadPropBlock.HEAD,true));
				}
			}
			Block surface;
			if (ground.is(ASPHALT) || ground.is(CRACKED_ASPHALT)) {
				// Both halves of a 44 m street share one dash phase. Leave the junction clear.
				if (town.mainRoad(x,z) && across<=2 && along>=5 && across==Math.min(u,v)) {
					boolean crossing = along<=6 && town.crossing(x,z,u>v);
					if (crossing || (across==0 && along>=9 && (along-9)%6<3)) {
						set(x,0,z,ROAD_PAINT.defaultBlockState()
								.setValue(RoadPaintBlock.AXIS,u>v ? Direction.Axis.X : Direction.Axis.Z)
								.setValue(RoadPaintBlock.CROSSWALK,crossing));
					}
				}
				continue;
			} else if (town.city() && across>=3 && across<=5 && edge<0) {
				surface=SIDEWALK;
			} else if (across>=5 && edge<0 && edge>=-5 && Math.min(u,v)<across && town.sharedEdge(x,z,u>v)) {
				// A worn footpath down the shared garden. Feather the verge
				// into the paving rather than leaving a straight strip of lawn.
				double meander=HighlandTerrain.noise(town.salt()+840,x,z,10);
				int offset=Math.floorMod((u<v?x-town.x():z-town.z())+p/2,p)-p/2;
				if (Math.abs(offset-meander*1.6)<1.35) surface=wear<.3?RIVER_GRAVEL:PAVERS;
				else if (town.city() && -edge>3+meander*2+wear) surface=PAVERS;
				else surface=wear<.42?MOSSY_SOIL:MEADOW_GRASS;
			} else if (town.city() && edge<-3) {
				// Only break the outer paving. Lot entrances are paved afterwards.
				double erosion = HighlandTerrain.noise(town.salt()+813,x,z,5.5);
				if (across>=5 && across<=9 && erosion+.32*wear+.74*Reclamation.wear(x,z)>.49) {
					surface = wear<.16 ? RIVER_GRAVEL : wear<.69 ? MOSSY_SOIL : MEADOW_GRASS;
				} else surface = wear<.06 ? RIVER_GRAVEL : PAVERS;
			} else {
				surface = ground.is(RIVER_GRAVEL) ? RIVER_GRAVEL : wear<.10 ? SOIL : wear<.27 ? MOSSY_SOIL : MEADOW_GRASS;
			}
			set(x,0,z,surface.defaultBlockState());
		}
		// Include the four-block roadside apron of the neighboring lot.
		int dx=x0-town.x(), dz=z0-town.z();
		int left=Math.floorDiv(dx-5,p)*p, top=Math.floorDiv(dz-5,p)*p;
		for (int i=left;i<=dx+19;i+=p) for (int j=top;j<=dz+19;j+=p) {
			if (!town.contains(i,j) || town.hospital(i,j)) continue;
			new Lot(i,j,false).build();
		}
		if (town.city() && Math.abs(x0+8-town.x()-p)<=48 && Math.abs(z0+8-town.z()-p)<=48)
			new HospitalBuilder(town,chunk).build();
		new Streets(town,this::set).build(x0,z0);
	}



	private final class Lot {
		final int x,z,side,limit,du,dv,left,right,fore,back;
		final long key;
		final Random rng;
		final Use use;
		final Facility facility;
		final Block wall, trim;
		final int w,d,floors;
		final boolean collapsed;
		final float wear;

		Lot(int i,int j,boolean legacy) {
			x=town.x()+i+town.pitch()/2;
			z=town.z()+j+town.pitch()/2;
			key=town.salt() ^ i*0x9e3779b97f4a7c15L ^ j*0x632be59bd9b4e019L;
			rng=new Random(key);
			limit=town.pitch()/2-4;
			facility=legacy?null:town.facility(i,j);
			use=facility==Facility.VILLA?Use.FLATS:town.use(i,j);
			var plot=BuildingPlot.plan(town,i,j,use,rng,legacy);
			side=plot.side();
			w=plot.w();
			d=plot.d();
			du=plot.du();
			dv=plot.dv();
			left=plot.left();
			right=plot.right();
			fore=-limit-dv;
			back=plot.back();
			floors=facility==Facility.VILLA?3:town.storeys(i,j,use);
			wear=Reclamation.wear(x,z);
			collapsed=rng.nextInt(3)==0 && serviceDoors();
			wall=WALLS[rng.nextInt(WALLS.length)];
			trim=TRIM[rng.nextInt(TRIM.length)];
		}

		int worldX(int u,int v) {u+=du; v+=dv; return x + switch (side) {case 0->u;case 1->-v;case 2->-u;default->v;};}
		int worldZ(int u,int v) {u+=du; v+=dv; return z + switch (side) {case 0->v;case 1->u;case 2->-v;default->-u;};}
		void put(int u,int h,int v,Block b) {put(u,h,v,b.defaultBlockState());}
		// Keep the complete plan at window height, including the neighbouring
		// chunk's partitions. Only actual block writes are clipped to this chunk.
		final BitSet obstructions=new BitSet();
		boolean planning;
		int index(int u,int v,int floor) {
			int width=limit*2+1;
			return (floor*width+v+limit)*width+u+limit;
		}
		void recordInterior(int u,int h,int v,int top) {
			if (!planning) return;
			for (int y=h;y<=top;y++) {
				if (use==Use.DEPOT) {
					if (y==7 || y==8) obstructions.set(index(u,v,0));
				} else if (y%5==2 || y%5==3) obstructions.set(index(u,v,y/5));
			}
		}
		void put(int u,int h,int v,BlockState b) {
			recordInterior(u,h,v,h);
			set(worldX(u,v),h,worldZ(u,v),b);
		}
		void box(int a,int h,int b,int c,int k,int e,Block block) {
			for (int u=a;u<=c;u++) for (int v=b;v<=e;v++) {
				recordInterior(u,h,v,k);
				int wx=worldX(u,v),wz=worldZ(u,v);
				if (!local(wx,wz)) continue;
				for (int y=h;y<=k;y++) set(wx,y,wz,block.defaultBlockState());
			}
		}
		BlockState stair(String mat,int direction) {
			return MATERIALS.get(mat).stairs().defaultBlockState()
					.setValue(StairBlock.FACING,FACING[(side+direction)&3]);
		}

		void stairRun(int u,int floor,int start,int step,String material) {
			var tread=stair(material,step>0?0:2);
			var underside=tread.setValue(StairBlock.HALF,Half.TOP)
					.setValue(StairBlock.FACING,tread.getValue(StairBlock.FACING).getOpposite());
			for (int n=0;n<5;n++) {
				int v=start+n*step;
				put(u,floor+n+1,v,tread);
				// The first tread sits on the floor. Each higher one interlocks
				// with the previous tread without filling the space below the run.
				if (n>0) put(u,floor+n,v,underside);
			}
		}

		void build() {
			int extent=town.pitch()/2-1;
			boolean buildingHere=x+extent>=x0 && x-extent<x0+16 && z+extent>=z0 && z-extent<z0+16;
			boolean service=facility!=null && facility!=Facility.VILLA;
			if (buildingHere && service)
				new ServiceLot(town,chunk,facility,x,z,side,key).build();
			else if (buildingHere) switch (use) {
				case CHECKPOINT -> checkpoint();
				case YARD -> yard();
				case PARK -> park();
				default -> building();
			}
			if (!service && use==Use.HOUSE && town.city()) garden();
			if (!service && (use==Use.HOUSE || use==Use.FLATS || use==Use.MARKET)) {
				// Evaluate the crown even when its trunk lies across a chunk boundary.
				for (int corner=0;corner<4;corner++) {
					if (random(key,corner,801)<(town.city()?.44:.55)) streetTree(corner);
				}
			}
			// Each lot owns the north and west road segments, never the junction itself.
			double wreck=random(key,9,17);
			int north=z-town.pitch()/2, west=x-town.pitch()/2;
			boolean onX=town.street(x,north)==0, onZ=town.street(west,z)==0;
			if (wreck<.48 && (onX || onZ)) {
				boolean alongZ=onZ && (!onX || random(key,42,15)<.5);
				boolean reverse=random(key,13,27)<.5;
				int lane=reverse?-2:1;
				double choice=random(key,97,41);
				RoadVehicle type=switch (use) {
					case DEPOT, MARKET -> choice<.62 ? RoadVehicle.VAN : RoadVehicle.PICKUP;
					case CHECKPOINT -> choice<.78 ? RoadVehicle.PATROL : RoadVehicle.SUV;
					case YARD -> choice<.55 ? RoadVehicle.SUV : RoadVehicle.PICKUP;
					default -> choice<.36 ? RoadVehicle.SEDAN : choice<.69 ? RoadVehicle.SUV :
							choice<.85 ? RoadVehicle.PICKUP : choice<.95 ? RoadVehicle.VAN : RoadVehicle.PATROL;
				};
				int cx=alongZ?west+lane:x, cz=alongZ?z:north+lane;
				type.place(RuinedTown.this::set,cx,1,cz,alongZ,reverse);
				// A tailback stays within the owned segment and clear of intersections.
				if (random(key,92,16)<.13+.35*wear) {
					int gap=reverse?-5:5;
					RoadVehicle.SEDAN.place(RuinedTown.this::set,cx+(alongZ?0:gap),1,cz+(alongZ?gap:0),alongZ,reverse);
					set(cx+(alongZ?0:-gap),1,cz+(alongZ?-gap:0),detail(Kind.CASE,FACING[side]));
					if (wear>.62) RoadVehicle.SUV.place(RuinedTown.this::set,
							alongZ?west-1-lane:x+2,1,alongZ?z+2:north-1-lane,alongZ,!reverse);
				}
			} else if (wreck>=.48 && wreck<.55 && onZ) {
				for (int a=-2;a<2;a++) set(west+1+a,1,z,HAZARD_BARRIER.defaultBlockState());
			}
		}

		// The old residential plots have garden space on the deep side,
		// not a paved square filling the entire block around a small house.
		void garden() {
			for (int u=left+1;u<right;u++) for (int v=fore+1;v<back;v++) {
				int gap=Math.max(Math.abs(u)-w,Math.abs(v)-d);
				if (gap<3 || v<0 && Math.abs(u)<=3 || v>0 && u>=0 && u<=3) continue;
				int a=worldX(u,v),b=worldZ(u,v);
				if (!local(a,b) || town.street(a,b)<6 || Math.min(u-left,right-u)<2) continue;
				double edge=HighlandTerrain.noise(key+812,a,b,5);
				if (gap>3.4+edge*2.3)
					put(u,0,v,edge<-.22?MOSSY_SOIL:MEADOW_GRASS);
			}
			for (int sign:new int[]{-1,1}) {
				int room=(sign<0?-left:right)-w;
				if (room<9) continue;
				int u=sign*(w+room/2);
				int v=(int)(random(key,sign,814)*9)-4;
				tree(u,v,sign+6);
				if (room>=13) tree(u+sign*2,v+(v>0?-8:8),sign+9);
			}
		}

		// Tree pits sit outside the building and away from the paths, lamps and cover.
		void streetTree(int corner) {
			int u=(corner&1)==0?right-1:left+1;
			int v=(corner&2)==0?back-1:fore+1;
			if (Math.abs(v)>d+1) tree(u,v,corner);
		}

		void tree(int u,int v,int id) {
			int cx=worldX(u,v), cz=worldZ(u,v);
			if (cx+3<x0 || cz+3<z0 || cx-3>x0+15 || cz-3>z0+15) return;
			int height=6+(int)(random(key,id,802)*4);
			put(u,0,v,MOSSY_SOIL);
			box(u,1,v,u,height,v,OAK_LOG);
			scatter(u-Integer.signum(u),1,v,Kind.ROOTS,1);
			scatter(u,1,v-Integer.signum(v),Kind.ROOTS,0);
			for (int a=-3;a<=3;a++) for (int b=-3;b<=3;b++) {
				if (Math.abs(v+b)<=d+1 && Math.abs(u+a)<=w+1) continue;
				int wx=worldX(u+a,v+b), wz=worldZ(u+a,v+b);
				if (!local(wx,wz)) continue;
				for (int h=-2;h<=2;h++) {
					double radius=2.46+.86*random(key+804+h,wx,wz);
					if (a*a+b*b+1.53*h*h>radius*radius) continue;
					if (chunk.getBlockState(pos.set(wx,town.y()+height+h,wz)).isAir())
						set(wx,height+h,wz,OAK_LEAVES.defaultBlockState());
				}
			}
		}

		// Local +v runs from street to rear. Recesses are part of the floor plan,
		// so the returns, floors, balconies and roof follow the same outline.
		int front(int u) {
			return -d + switch (use) {
				case FLATS -> u>=w-5 ? Math.min(4,d-9) : 0;
				case MARKET -> Math.abs(u)<=3 ? 2 : 0;
				default -> 0;
			};
		}

		boolean terrace() { return use==Use.FLATS; }

		boolean stairwell(int u,int v) {
			return (u<0 || terrace()) && Math.abs(u)>=w-3 && Math.abs(u)<=w-2 && Math.abs(v)<=2;
		}

		void building() {
			boolean depot=use==Use.DEPOT;
			int height=depot?10:5;
			int roof=floors*height;
			planning=true;
			for (int f=0;f<floors;f++) {
				int h=f*height;
				switch (use) {
					case DEPOT -> hangar();
					case MARKET -> shop();
					case SCHOOL -> school(h);
					case HOUSE -> residence(h);
					default -> suites(h);
				}
				if (terrace() || f+1<floors) {
					flight(h,-1);
					if (terrace()) flight(h,1);
				}
			}
			planning=false;
			for (int u=-w;u<=w;u++) for (int v=front(u);v<=d;v++) {
				// Evaluate the perimeter in a one-cell halo so projecting columns
				// are still written when their parent wall is in the adjacent chunk.
				int wx=worldX(u,v),wz=worldZ(u,v);
				if (!local(wx,wz) && (wx<x0-1 || wx>x0+16 || wz<z0-1 || wz>z0+16
						|| Math.abs(u)!=w && v!=front(u) && v!=d)) continue;
				boolean end=v==front(u) || v==d;
				boolean outer=Math.abs(u)==w;
				boolean returns=!outer && (v<front(u-1) || v<front(u+1));
				boolean boundary=end || outer || returns;
				for (int f=0;f<floors;f++) {
					int h=f*height;
					// The next flight starts over the lowest tread below. Keep
					// its landing intact with three blocks of headroom underneath.
					boolean landing=v==2*Integer.signum(u);
					if (f==0 || landing || !stairwell(u,v))
						put(u,h,v,boundary || depot ? CONCRETE : FLOOR);
					if (boundary) facade(u,v,f,height,end,outer,returns);
				}
				// No sealed, spawnable loft. The depot remains open to its trusses.
				if (depot) continue;
				if (use==Use.HOUSE) put(u,roof,v,boundary?wall:HALF);
				else if (!terrace() || !stairwell(u,v)) put(u,roof,v,CONCRETE);
				if (boundary && use!=Use.HOUSE) {
					if (!outer && Math.abs(u)>4 && random(key,u,v)<wear*.19)
						put(u,roof+1,v,detail(Kind.REBAR,FACING[side]));
					else put(u,roof+1,v,terrace()?MASONRY:HALF);
				} else if (!boundary && use!=Use.HOUSE && Math.abs(v)>6 && Math.abs(u)<w-2) {
					double pocket=HighlandTerrain.noise(key,u,v,4.7)+wear;
					if (pocket>.9 && random(key+107,u,v)<.67) {
						put(u,roof,v,MOSSY_SOIL);
						scatter(u,roof+1,v,pocket>1.42 && random(key+22,u,v)<.14 ? Kind.SAPLING :
								pocket>1.15 ? Kind.SCRUB : Kind.WEEDS,0);
					}
				}
			}
			if (depot || use==Use.HOUSE) gable(roof,depot?"iron_roof":ROOFS[rng.nextInt(ROOFS.length)]);
			else flatRoof(roof);
			entrance();
			StreetPart sign=facility==Facility.VILLA?StreetPart.SIGN_VILLA:switch(use) {
				case MARKET -> StreetPart.SIGN_SUPERMARKET;
				case DEPOT -> StreetPart.SIGN_DEPOT;
				case SCHOOL -> StreetPart.SIGN_SCHOOL;
				default -> null;
			};
			if (sign!=null) put(0,depot?6:4,-d-3,StreetFixtureBlock.of(sign,FACING[(side+2)&3]));
			if (use==Use.FLATS) balconies();
			remnants();
			if (collapsed) {
				// A breach with rubble under it, leaving the corner post and beams intact.
				for (int u=w-4;u<w;u++) {
					if (use==Use.MARKET && opening(u,d,0)>0) continue;
					put(u,1,d+1,random(key,u,13)<.4?BRICK:HALF);
					if (random(key,u,6)<.6) put(u,1,d+2,HALF);
				}
			}
		}

		// Decorations cannot overwrite doors, props or the other half of linked furniture.
		void scatter(int u,int h,int v,Kind kind,int turn) {
			int wx=worldX(u,v), wz=worldZ(u,v);
			if (local(wx,wz) && chunk.getBlockState(pos.set(wx,town.y()+h,wz)).isAir())
				put(u,h,v,detail(kind,FACING[(side+turn)&3]));
		}

		boolean hasPoster() { return random(key,74,16)<.59; }

		void repairPoster() {
			if (!hasPoster()) return;
			int v=front(2)-1;
			var old=new BlockPos(worldX(2,v),town.y()+2,worldZ(2,v));
			Direction facing=FACING[(side+2)&3];
			var poster=detail(Kind.POSTER,facing);
			if (!chunk.getPos().contains(old) || chunk.getBlockState(old)!=poster) return;
			var behind=old.relative(facing.getOpposite());
			if (chunk.getPos().contains(behind) && chunk.getBlockState(behind).isSolidRender()) return;
			var moved=new BlockPos(worldX(DEPOT_POSTER_U,v),old.getY(),worldZ(DEPOT_POSTER_U,v));
			var wall=moved.relative(facing.getOpposite());
			if (chunk.getPos().contains(moved) && chunk.getPos().contains(wall)
					&& chunk.getBlockState(moved).isAir() && chunk.getBlockState(wall).is(MASONRY))
				chunk.setBlockState(moved,poster,Block.UPDATE_CLIENTS);
			chunk.setBlockState(old,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
		}

		void remnants() {
			int sign=random(key,78,61)<.5?1:-1;
			if (serviceDoors() && (collapsed || wear>.63)) {
				scatter(-w-1,1,1,Kind.DEBRIS,2);
				scatter(-w-2,1,0,Kind.ROOTS,1);
				scatter(-w-1,1,2,Kind.WEEDS,1);
			}
			if (use==Use.MARKET) {
				scatter(sign*6,1,-d-2,Kind.CART,1);
				scatter(-sign*6,1,-d-1,Kind.REFUSE,2);
				scatter(-sign*7,1,-d-2,Kind.CASE,3);
				scatter(sign*6,1,-2,Kind.CHAIR_DOWN,2);
			} else if (use==Use.SCHOOL) {
				// Bedding against one classroom wall, away from the crossing and desks.
				for (int i=6;i<d-2;i+=2) scatter(sign*3,1,i,Kind.BEDROLL,i&3);
				scatter(sign*3,1,d-2,Kind.CASE,2);
				scatter(-sign*5,1,5,Kind.CHAIR_DOWN,1);
			} else if (use==Use.HOUSE || use==Use.FLATS) {
				if (wear>.44) scatter(-2,1,-d+2,Kind.CASE,1);
				if (use==Use.HOUSE && wear>.52) scatter(-5,1,4,Kind.CHAIR_DOWN,3);
			}
			if (random(key,73,15)<.57) scatter(-5,1,fore+2,Kind.SIGN,2);
			// The depot opening spans -3..3 and the canopy posts stand at ±4.
			// Use the first clear masonry face even when it lies across a chunk seam.
			if (hasPoster()) {
				int u=use==Use.DEPOT ? DEPOT_POSTER_U : 2;
				scatter(u,2,front(u)-1,Kind.POSTER,2);
			}
			if (use==Use.DEPOT || use==Use.SCHOOL) {
				for (int u=-w;u<=-6;u++) if (random(key,u,77)>.19)
					scatter(u,1,fore,Kind.FENCE,2);
			}

		}

		boolean serviceDoors() { return use==Use.MARKET || use==Use.DEPOT; }

		int rearStart() { return use==Use.FLATS || use==Use.SCHOOL ? -1 : 1; }

		int opening(int u,int v,int floor) {
			if (floor>0) return use==Use.FLATS && v==-d && u==-w+4 ? 3 : 0;
			if (v==front(u) && Math.abs(u)<=(use==Use.DEPOT?3:1)) return use==Use.DEPOT?5:3;
			if (v==d && u>=rearStart() && u<=rearStart()+1) return 3;
			if (!serviceDoors()) return 0;
			if (v==d && collapsed && u>=w-4 && u<=w-2) return 3;
			if (u==w && (v==d-3 || v==d-2) || u==-w && (v==-d+3 || v==-d+2)) return 3;
			return 0;
		}

		boolean windowFits(int u,int v,int floor,boolean end,int start) {
			for (int a=start-1;a<=start+2;a++) {
				int x=end?a:u, z=end?v:a;
				if (end) {
					if (Math.abs(x)>=w || z!=d && z!=front(x)) return false;
				} else if (Math.abs(x)!=w || z<=front(x) || z>=d) return false;
				if (opening(x,z,floor)>0) return false;
				// Keep the house's rear wet wall solid behind the toilet and sink.
				if (use==Use.HOUSE && z==d && x>=4 && x<=6) return false;
				if (a<start || a>start+1) continue;
				if (Math.abs(a)%6==3) return false;
				int insideX=end?x:x-Integer.signum(x);
				int insideZ=end?z-Integer.signum(z):z;
				if (obstructions.get(index(insideX,insideZ,floor))) return false;
			}
			return true;
		}

		void facade(int u,int v,int f,int height,boolean end,boolean outer,boolean returns) {
			int h=f*height;
			boolean depot=use==Use.DEPOT;
			int along=end?u:v;
			boolean post=outer && end || returns || Math.abs(along)%6==3;
			int start=Math.floorDiv(along+2,6)*6;
			if (!end && start<0) start--;
			boolean bay=!post && (along==start || along==start+1) && windowFits(u,v,f,end,start);
			double damage=random(key+f,start,end?v+34:u);
			int clear=opening(u,v,f);
			int turn=end?(v<0?2:0):(u<0?1:3);
			Direction outward=FACING[(side+turn)&3];
			// Breaches are confined to non-residential bays. Preserve corner posts,
			// structural beams and all planned entrances, even at chunk seams.
			boolean breach=serviceDoors() && !end && u==-w && v>=0 && v<=2 && (collapsed || wear>.63);
			boolean broken=serviceDoors() && damage<.11+.28*wear;
			for (int i=clear+1;i<height;i++) {
				if (breach && i<5) {
					if (i==1) put(u,h+i,v,detail(Kind.REBAR,outward));
					else if (i==4) put(u,h+i,v,detail(Kind.SLAB,outward));
					continue;
				}
				boolean beam=i==height-1;
				if (bay && clear==0 && (depot ? i==7 || i==8 : i==2 || i==3)) {
					if (broken) {
						if (i==(depot?7:2)) put(u,h+i,v,detail(Kind.BROKEN_PANE,outward));
						continue;
					}
					if (damage<.19 && i==2) put(u,h+i,v,VENT_GRILLE);
					else put(u,h+i,v,window(FACING[(side+(end?0:1))&3]));
				} else {
					Block infill=depot ? (i<4?MASONRY:OLIVE_STEEL) : wall;
					put(u,h+i,v,post || beam ? (depot?RUSTED_STEEL:CONCRETE)
							: i==1 && f==0 ? DARK : infill);
				}
			}
			if (broken && bay && clear==0 && !depot && f==0 && !end && u==w && Math.abs(v)>2 && v<d-5)
				scatter(w-1,1,v,Kind.WEEDS,1);
			// Project the frame beyond the infill, with uninterrupted jambs at each corner.
			if (post && clear==0 && !returns && (outer || end && Math.abs(u)>4)) {
				int a=outer?u+Integer.signum(u):u;
				int b=outer?v:v+Integer.signum(v);
				if (v==d || outer || v==-d) {
					box(a,h+1,b,a,h+height,b,depot?RUSTED_STEEL:use==Use.HOUSE?BEAM:material("board_concrete"));
				}
			}
		}

		// Two parallel stairs per flight. Repeated flights sit five blocks apart;
		// leave a bypass at the side and an opening above the upper steps.
		void flight(int h,int sign) {
			for (int a=w-3;a<=w-2;a++) stairRun(sign*a,h,2*sign,-sign,"fair_concrete");
			int r=sign*(w-1);
			box(r,h+1,-2,r,h+5,2,CONCRETE);
		}

		void flatRoof(int roof) {
			if (terrace()) for (int sign : new int[]{-1,1}) {
				int u=sign*(w-4);
				for (int n=0;n<4;n++) {
					int a=u+sign*n;
					box(a,roof+1,3*sign,a,roof+3,3*sign,MASONRY);
					if (n==0 || n==3) box(a,roof+1,-3,a,roof+3,3,MASONRY);
					box(a,roof+4,-3,a,roof+4,3,HALF);
				}
				box(u,roof+2,3*sign,u,roof+2,3*sign,trim);
			}
			// Stagger rooftop plant so neither stair exit commands the other.
			for (int sign : new int[]{-1,1}) {
				int u=sign*4, v=sign*3;
				box(u-1,roof+1,v-1,u+1,roof+2,v+1,VENT_GRILLE);
				box(u-1,roof+3,v-1,u+1,roof+3,v+1,HALF);
				box(u-1,roof+1,v+2,u+1,roof+1,v+2,STEEL);
			}
		}

		void balconies() {
			for (int f=1;f<floors;f++) {
				int h=5*f;
				box(-w+2,h,-d-2,-w+7,h,-d-1,CONCRETE);
				for (int u=-w+2;u<=-w+7;u++) {
					put(u,h+1,-d-2,random(key,u,f)<.2?HALF:trim);
					if (u==-w+2 || u==-w+7) put(u,h+1,-d-1,trim);
				}
			}
		}

		void entrance() {
			int aw=use==Use.DEPOT?4:use==Use.HOUSE?2:4;
			box(-aw,0,fore,aw,0,front(0),PAVERS);
			box(rearStart(),0,d,rearStart()+1,0,back,PAVERS);
			if (serviceDoors()) {
				box(left,0,-d+2,-w,0,-d+3,PAVERS);
				box(w,0,d-3,right,0,d-2,PAVERS);
			}
			int h=use==Use.DEPOT?6:4;
			box(-aw,h,-d-2,aw,h,-d-1,trim);
			if (front(0)>-d) box(-aw+1,h,-d,aw-1,h,front(0)-1,trim);
			for (int sign : new int[]{-1,1}) {
				column(sign*aw,-d-2,h-1);
				int u=sign*(w-4);
				box(u-1,1,fore+1,u+1,1,fore+1,MASONRY);
				put(u,2,fore+1,HALF);
			}
			if (use==Use.MARKET) {
				for (int u=-aw;u<=aw;u+=2) put(u,h,-d-2,PALE);
			}
		}

		void prop(Fixture piece,int u,int h,int v,int facing) {
			FurnitureBlock.place(this::put,side,piece,u,h,v,facing);
		}

		// Four dwellings per landing. The two stairs share a cross hall with the street entrance.
		void suites(int h) {
			for (int s : new int[]{-1,1}) {
				int inward=s>0?1:3;
				for (int e : new int[]{-1,1}) {
					int turn=e>0?2:0;
					int end=e<0 && s>0 ? -front(w) : d;
					for (int i=5;i<d;i++) {
						if (e<0 && i>=-front(2*s)) break;
						box(2*s,h+(i==6 || i==7?4:1),e*i,2*s,h+4,e*i,MASONRY);
					}
					// Close the cross-hall wall. The entrance is in the side wall at 6..7.
					for (int i=2;i<w;i++) box(s*i,h+1,e*5,s*i,h+4,e*5,PALE);
					// Only full-depth units have an ensuite. Keep a separate bedroom door.
					boolean bath=end>=12;
					for (int i=6;i<end;i++) {
						boolean door=i==7 || bath && i==10;
						box(8*s,h+(door?4:1),e*i,8*s,h+4,e*i,PALE);
					}
					int rear=e*(end-1);
					prop(BED,s*(w-3),h+1,rear,turn);
					prop(NIGHTSTAND,s*(w-2),h+1,rear,turn);
					prop(WARDROBE,s*9,h+1,rear,inward);
					prop(SOFA,4*s,h+1,e*8,4-inward);
					if (d>10) prop(SOFA,4*s,h+1,e*9,4-inward);
					prop(COFFEE_TABLE,6*s,h+1,8*e,turn);
					prop(FRIDGE,3*s,h+1,e*(d-1),turn);
					prop(SINK,4*s,h+1,e*(d-1),turn);
					prop(KITCHEN_UNIT,5*s,h+1,e*(d-1),turn);
					prop(STOVE,6*s,h+1,e*(d-1),turn);
					if (bath) {
						for (int i=9;i<=11;i++) box(i*s,h+1,e*9,i*s,h+4,e*9,PALE);
						for (int i=6;i<=8;i++) box(11*s,h+1,e*i,11*s,h+4,e*i,PALE);
						prop(TOILET,10*s,h+1,e*6,2-turn);
					}
					if (random(key+h,s,e)>.45) prop(STRIP_LIGHT,6*s,h+4,8*e,0);
				}
				box(5*s,h+1,0,5*s,h+4,0,CONCRETE);
				box(Math.min(0,s*(w-4)),h+4,0,Math.max(0,s*(w-4)),h+4,0,CONCRETE);
				prop(RADIATOR,s*3,h+1,4,2);
				prop(CHAIR,s*4,h+1,4,2);
			}
		}

		void residence(int h) {
			for (int v=-d+1;v<d;v++) {
				boolean door=v==-d+3 || v==-d+4 || v==2 || v==3;
				box(3,h+(door?4:1),v,3,h+4,v,wall);
				if (h>0 && Math.abs(v)>=4) box(-3,h+1,v,-3,h+4,v,PALE);
			}
			for (int u=-w+1;u<w;u++) {
				if (!stairwell(u,0)) put(u,h+4,0,BEAM);
				if (u>=4 && (h>0 || u!=w-4 && u!=w-5)) box(u,h+1,0,u,h+3,0,wall);
			}
			box(-2,h+1,0,0,h+4,0,h==0?BRICK:PALE);
			// Wet wall shared by the kitchen and the upstairs bathroom.
			box(4,h+1,d-4,5,h+4,d-4,PALE);
			put(6,h+4,d-4,PALE);
			box(7,h+1,d-4,7,h+4,d-1,PALE);
			prop(TOILET,4,h+1,d-1,2);
			prop(SINK,6,h+1,d-1,2);
			if (h==0) {
				for (int i=0;i<3;i++) prop(SOFA,-6+i,1,-d+2,0);
				prop(COFFEE_TABLE,-4,1,-d+4,0);
				prop(BOOKCASE,-1,1,-1,2);
				prop(FRIDGE,-w+2,1,d-1,2);
				prop(KITCHEN_UNIT,-w+3,1,d-1,2);
				prop(SINK,-w+4,1,d-1,2);
				prop(STOVE,-w+5,1,d-1,2);
				prop(TABLE,-4,1,4,0);
				prop(TABLE,-3,1,4,0);
				prop(CHAIR,-3,1,3,0);
				prop(CHAIR,-4,1,5,2);
				// A ground-floor bedroom beside the entry, with the desk on the side wall.
				prop(BED,5,1,-d+1,0);
				if (floors==1) prop(BED,6,1,-d+1,0);
				prop(NIGHTSTAND,floors==1?7:6,1,-d+1,0);
				prop(WARDROBE,w-1,1,-d+1,1);
				if (floors>1) {
					prop(DESK,w-1,1,-3,1);
					prop(OFFICE_CHAIR,w-2,1,-3,3);
				}
				// The opening at w-5..w-4 shifts with the width of the house.
				prop(BOOKCASE,w-2,1,-1,2);
			} else {
				for (int e:new int[]{-1,1}) {
					// Keep both landings open at v=+/-3, then enclose each bedroom.
					for (int u=-w+1;u<-3;u++)
						box(u,h+(u==-4?4:1),e*4,u,h+4,e*4,PALE);
					int rear=e*(d-1),turn=e>0?2:0;
					prop(BED,-5,h+1,rear,turn);
					prop(NIGHTSTAND,-6,h+1,rear,turn);
					prop(WARDROBE,-w+1,h+1,e*5,3);
				}
				prop(BED,6,h+1,-d+1,0);
				prop(BED,7,h+1,-d+1,0);
				prop(WARDROBE,4,h+1,-2,3);
			}
			if (random(key,h,404)>.45) prop(STRIP_LIGHT,-4,h+4,h==0?4:6,1);
		}

		void park() {
			for (int u=-limit;u<=limit;u++) for (int v=-limit;v<=limit;v++) {
				if (!local(worldX(u,v),worldZ(u,v))) continue;
				boolean path=Math.abs(u)<=1 || Math.abs(v)<=1 || u*u+v*v<=20;
				put(u,0,v,path?PAVERS:random(key,u,v)<.23?MOSSY_SOIL:MEADOW_GRASS);
			}
			for (int a:new int[]{-1,1}) for (int b:new int[]{-1,1}) {
				for (int i=5;i<=7;i++) prop(WAITING_SEAT,a*i,1,b*2,b>0?2:0);
				int x=a*(limit-6),z=b*(limit-6);
				box(x,1,z,x,6,z,OAK_LOG);
				for (int u=-3;u<=3;u++) for (int v=-3;v<=3;v++)
					for (int h=-2;h<=2;h++)
						if ((u!=0 || v!=0 || h>0) && u*u+v*v+h*h<8+4*random(key+h,u,v))
							put(x+u,6+h,z+v,OAK_LEAVES);
			}
		}

		// Four classrooms per floor. A cross hall connects both entrances and stairs.
		void school(int h) {
			for (int s:new int[]{-1,1}) for (int e:new int[]{-1,1}) {
				for (int j=3;j<d;j++)
					box(s*2,h+(j==4 || j==5?4:1),e*j,s*2,h+4,e*j,PALE);
				for (int i=3;i<w;i++) box(s*i,h+1,e*3,s*i,h+4,e*3,PALE);
				for (int i=4;i<w-1;i+=2) for (int j=6;j<d-1;j+=2) {
					prop(TABLE,s*i,h+1,e*j,e>0?2:0);
					prop(CHAIR,s*i,h+1,e*(j+1),e>0?2:0);
				}
				prop(DESK,s*6,h+1,e*4,e>0?0:2);
				prop(BOOKCASE,s*(w-1),h+1,e*5,s>0?1:3);
				for (int i=5;i<w-2;i++) put(s*i,h+2,e*3,OLIVE_STEEL);
				prop(STRIP_LIGHT,s*6,h+4,e*6,0);
			}
		}

		// Carry the full width of each rear opening through the stockroom.
		// Keep a two-block turn in front of the side entrance as well.
		boolean shopPassage(int u) {
			return opening(u,d,0)>0 || u>=w-2;
		}

		int clearPassages(ServerLevel level) {
			int changed=0;
			var rack=FURNITURE.defaultBlockState().setValue(FurnitureBlock.PART,RACK)
					.setValue(HorizontalDirectionalBlock.FACING,FACING[(side+2)&3]);
			for (int u=1;u<w;u++) {
				if (!shopPassage(u)) continue;
				if (u>=4 && u<w-1) {
					var base=new BlockPos(worldX(u,d-1),town.y()+1,worldZ(u,d-1));
					if (level.getBlockState(base)==rack && level.getBlockState(base.above())==rack.setValue(FurnitureBlock.PART,RACK_UPPER)
							&& level.removeBlock(base,false)) changed++;
				}
				if (u!=5 && u!=6) {
					var wallBase=new BlockPos(worldX(u,d-3),town.y()+1,worldZ(u,d-3));
					boolean original=true;
					for (int k=0;k<4;k++) original &= level.getBlockState(wallBase.above(k)).is(MASONRY);
					if (original) for (int k=0;k<3;k++) if (level.removeBlock(wallBase.above(k),false)) changed++;
				}
				if (collapsed && u>=w-4 && u<=w-2) {
					for (int v=d+1;v<=d+2;v++) {
						if (v==d+2 && random(key,u,6)>=.6) continue;
						var rubble=new BlockPos(worldX(u,v),town.y()+1,worldZ(u,v));
						var expected=v==d+1 && random(key,u,13)<.4 ? BRICK : HALF;
						if (level.getBlockState(rubble)==expected.defaultBlockState() && level.removeBlock(rubble,false)) changed++;
					}
				}
			}
			return changed;
		}

		void shop() {
			for (int sign : new int[]{-1,1}) {
				for (int a=4;a<=w-3;a+=4) {
					int u=sign*a;
					for (int row : new int[]{-1,1}) {
						int v=row*(d-5);
						for (int i=2;i<d-5;i++) prop(MARKET_SHELF,u,1,row*i,sign>0?1:3);
						box(u,1,v,u,4,v,CONCRETE);
						box(Math.min(u,0),4,v,Math.max(u,0),4,v,CONCRETE);
					}
				}
				prop(CHECKOUT,sign*2,1,-d+5,0);
				prop(OFFICE_CHAIR,sign*2,1,-d+6,2);
				prop(STRIP_LIGHT,sign*2,4,-2,1);
			}
			for (int u=-w+1;u<w;u++) {
				if (shopPassage(u)) continue;
				if (Math.abs(u)>=4 && Math.abs(u)<w-1) prop(RACK,u,1,d-1,2);
				if (Math.abs(u)==5 || Math.abs(u)==6) continue;
				box(u,1,d-3,u,4,d-3,MASONRY);
			}
		}

		void hangar() {
			// Raised loading gallery. The two stair runs meet it from the open floor.
			box(-w+1,5,d-3,w-1,5,d-1,STEEL);
			for (int u=-w+1;u<w;u++) {
				if (Math.abs(u)==w-3 || Math.abs(u)==w-2) continue;
				put(u,6,d-3,HALF);
			}
			for (int v : new int[]{-d+2,0,d-3}) box(-w+1,9,v,w-1,9,v,HALF);
			for (int sign : new int[]{-1,1}) {
				for (int a=w-3;a<=w-2;a++) stairRun(sign*a,0,d-8,1,"tread_plate");
				for (int a=5;a<=w-3;a+=5) {
					int u=sign*a;
					for (int row=0;row<2;row++) {
						int v=row==0?-d+3:0;
						for (int i=0;i<=3;i++) {
							prop(RACK,u,1,v+i,1);
							prop(RACK,u+1,1,v+i,3);
						}
					}
				}
				for (int v : new int[]{-d+2,0,d-3}) {
					box(sign*4,1,v,sign*4,9,v,RUSTED_STEEL);
				}
			}
			for (int i=-3;i<=-1;i++) prop(WORKBENCH,i,1,-3,0);
			prop(TOOL_CART,0,1,-3,0);
			for (int i=1;i<=3;i++) prop(LOCKER,i,1,5,2);
			prop(STRIP_LIGHT,0,8,0,0);
			if (collapsed || wear>.63) {
				for (int i=0;i<6;i++) scatter(-w+1+i%3,1,i/3, i%2==0?Kind.DEBRIS:Kind.WEEDS,i&3);
			}
		}

		void gable(int base,String roof) {
			boolean low=use==Use.DEPOT || (key&1)==0;
			for (int u=-w-1;u<=w+1;u++) {
				int rise=w+1-Math.abs(u);
				int h=base+(low?rise/2:rise);
				for (int v=-d-1;v<=d+1;v++) {
					if (!local(worldX(u,v),worldZ(u,v))) continue;
					if (Math.abs(v)==d && rise>0) {
						box(u,base,v,u,h-1,v,wall);
						if (use==Use.HOUSE && h>base) {
							if (u==0 || Math.abs(u)%5==0) box(u,base,v,u,h-1,v,BEAM);
							else put(u,base,v,material("board_concrete"));
							if (Math.abs(u)==1 && h>=base+4)
								box(u,base+1,v,u,base+2,v,VENT_GRILLE);
						}
					}
					if (use==Use.DEPOT && (collapsed || wear>.63) && Math.abs(u+w-4)<=1 && Math.abs(v)<=2) {
						if (Math.abs(v)==2 || u==-w+3) put(u,h,v,detail(Kind.SLAB,FACING[side]));
						continue;
					}
					put(u,h,v,RoofPanelBlock.panel(roof,side,u,rise,low,Math.abs(v)>d));
				}
			}
			if (use==Use.HOUSE) box(-4,base,1,-4,base+(low?w/2+1:w),1,BRICK);
		}

		void column(int u,int v,int height) {
			for (int h=1;h<=height;h++) {
				put(u,h,v,RoadPropBlock.pillar(h,height));
			}
		}

		void checkpoint() {
			box(-limit+1,0,-limit+1,limit-1,0,limit-1,CRACKED_ASPHALT);
			// Two drive-through lanes beside a guard office. A broken perimeter
			// lets players bypass the barriers through either side of the compound.
			for (int u : new int[]{-3,3,9}) for (int v : new int[]{-5,5})
				column(u,v,5);
			for (int v : new int[]{-5,5}) box(-4,6,v,10,6,v,RUSTED_STEEL);
			box(-4,7,-6,10,7,6,MATERIALS.get("iron_roof").slab());
			for (int u=-12;u<=-4;u++) for (int v=-6;v<=6;v++) {
				put(u,0,v,STEEL);
				put(u,5,v,CONCRETE);
				boolean end=Math.abs(v)==6;
				if (!end && u!=-12 && u!=-4) continue;
				boolean door=(u==-4 && Math.abs(v)<=1) || (v==6 && (u==-10 || u==-9));
				boolean view=end ? (v<0 ? Math.abs(u+8)<=1 : u==-7 || u==-6) : u==-4 && Math.abs(v)==4;
				for (int y=door?4:1;y<=4;y++) {
					if (view && (y==2 || y==3)) put(u,y,v,window(FACING[(side+(end?0:1))&3]));
					else put(u,y,v,y==4?RED_PANEL:MASONRY);
				}
			}
			prop(DESK,-9,1,-3,0);
			prop(OFFICE_CHAIR,-9,1,-2,2);
			prop(FILING_CABINET,-10,1,-3,0);
			scatter(-7,2,-7,Kind.PENNANT,2);
			scatter(-9,1,-8,Kind.CASE,0);
			scatter(-8,1,-8,Kind.REFUSE,0);
			prop(LOCKER,-11,1,1,3);
			prop(LOCKER,-11,1,2,3);
			prop(STRIP_LIGHT,-8,4,0,0);
			var barrier=HAZARD_BARRIER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING,FACING[side]);
			for (int sign : new int[]{-1,1}) {
				for (int u=0;u<10;u++) put(3+sign*(u-2),1,-sign*9,barrier);
				int a=sign*(limit-1);
				for (int v=-limit+2;v<=limit-2;v++) if (Math.abs(v)>2)
					box(a,1,v,a,Math.abs(v)%5==0?3:2,v,CONCRETE);
				box(1,1,sign*3,2,2,sign*3,RUSTED_STEEL);
			}
		}

		void yard() {
			for (int u : new int[]{-2,2}) for (int v : new int[]{-2,2})
				box(u,1,v,u,7,v,RUSTED_STEEL);
			for (int u=-3;u<=3;u++) for (int v=-3;v<=3;v++) {
				if (u*u+v*v>12) continue;
				box(u,8,v,u,11,v,OLIVE_STEEL);
				put(u,12,v,HALF);
			}
			// Pump units and staggered masonry screens around the tower.
			for (int sign : new int[]{-1,1}) {
				int u=sign*(limit-5);
				box(u-1,1,-3,u+1,2,3,VENT_GRILLE);
				box(u-1,3,-3,u+1,3,3,HALF);
				int v=sign*(limit-4);
				box(sign*4-5,1,v,sign*4+5,2,v,MASONRY);
				box(sign*4-5,3,v,sign*4+5,3,v,HALF);
			}
			for (int i=0;i<14;i++) {
				int u=rng.nextInt(-limit+1,limit);
				int v=rng.nextInt(-limit+1,limit);
				if (Math.abs(u)>3 && Math.abs(v)>4 && Math.abs(v)!=limit-4) put(u,1,v,rng.nextBoolean()?HALF:RIVER_GRAVEL);
			}
		}
	}
}
