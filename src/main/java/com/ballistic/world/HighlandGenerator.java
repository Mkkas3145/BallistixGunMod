package com.ballistic.world;

import com.ballistic.ModBlocks;
import com.ballistic.RuinDetailBlock;
import com.ballistic.RuinDetailBlock.Kind;
import net.minecraft.core.Direction;
import com.ballistic.ModBlocks.Plant;
import com.ballistic.world.HighlandTerrain.Column;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import net.minecraft.world.level.Level;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.util.random.WeightedList;

import java.util.EnumMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import static com.ballistic.world.HighlandTerrain.*;

/** Highland terrain has its own rock, hydrology and vegetation passes. */
public final class HighlandGenerator extends ChunkGenerator {
	public static final MapCodec<HighlandGenerator> CODEC = Biome.CODEC.fieldOf("biome")
			.xmap(HighlandGenerator::new, generator -> generator.biome);
	private final Holder<Biome> biome;
	private final EnumMap<Plant, Block> plants = new EnumMap<>(Plant.class);

	public HighlandGenerator(Holder<Biome> biome) {
		super(new FixedBiomeSource(biome), ignored -> BiomeGenerationSettings.EMPTY);
		this.biome = biome;
		ModBlocks.PLANTS.forEach((block, plant) -> plants.put(plant, block));
	}

	@Override protected MapCodec<HighlandGenerator> codec() { return CODEC; }
	@Override public int getMinY() { return BOTTOM; }
	@Override public int getGenDepth() { return 384; }
	@Override public int getSeaLevel() { return SEA; }

	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState state, long seed) {
		return ChunkGeneratorStructureState.createForFlat(state, seed, getOrigin(state), biomeSource, Stream.empty());
	}

	@Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
	@Override public void spawnOriginalMobs(WorldGenRegion region) {}

	@Override
	public WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(Level level, StructureManager structures,
			MobCategory category, BlockPos pos) {
		if (category == MobCategory.MONSTER) {
			// Older settlements have a solid, spawnable ceiling under a sealed pitched roof.
			var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
			if (chunk != null && RuinedTown.inOldAttic(chunk, pos)) return WeightedList.of();
		}
		return super.getMobsAt(level, structures, category, pos);
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String,String> text, RandomState state, BlockPos pos, SamplerContext context) {
		text.accept("Highlands", "Elevation " + (int)elevation(state.seed(),pos.getX(),pos.getZ()));
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState state) {
		var c = column(state.seed(),x,z);
		var result = new NoiseColumn(height.getMinY(), height.getHeight());
		for (int y = height.getMinY(); y <= Math.min(height.getMaxY(), c.land().bridge() ? c.land().deckTop() : Math.max(SEA,c.y())); y++) {
			if (c.land().deckSolid(y) || y <= c.y()) result.setSolid(y);
			else if (y > c.y() && y <= SEA) result.setFluid(y, ModBlocks.SPRING_WATER.defaultBlockState());
		}
		return result;
	}

	// Road wear forms seeded patches spanning multiple blocks and chunk boundaries.
	private static Block pavement(long seed, int x, int z) {
		double wear = .66*noise(seed+101,x,z,5.7) + .34*noise(seed+107,x,z,2.3);
		return wear + .64*Reclamation.wear(x,z) > .47 ? ModBlocks.CRACKED_ASPHALT : ModBlocks.ASPHALT;
	}

	private static Block surface(Column c, long seed, int x, int z) {
		Land land = c.land();
		if (!land.bridge()) {
			if (land.road() <= 3.5) return pavement(seed,x,z);
			if (land.road() <= 4.7) return ModBlocks.RIVER_GRAVEL;
			if (land.track() < 1.7) return c.variation() < .22 ? ModBlocks.RIVER_GRAVEL : ModBlocks.SOIL;
			if (land.field()) return ModBlocks.DRY_GRASS;
		}
		double band = c.y() + c.patch()*6 + c.variation()*2;
		if (c.slope() >= 3 || c.slope() >= 2 && band > 99) return ModBlocks.RELIEF_STONE;
		if (band > 143) return c.slope() > 0 ? ModBlocks.RELIEF_STONE : ModBlocks.RIVER_GRAVEL;
		if (c.y() <= SEA + 1) {
			if (c.patch() > .28) return ModBlocks.RIVER_GRAVEL;
			if (c.moisture() > .19) return ModBlocks.WET_MUD;
			return ModBlocks.FINE_SAND;
		}
		if (c.moisture() > .17) return c.patch() < -.23 ? ModBlocks.MOSSY_SOIL : ModBlocks.FOREST_FLOOR;
		if (c.moisture() + c.patch() * .21 < -.28) return ModBlocks.DRY_GRASS;
		return ModBlocks.MEADOW_GRASS;
	}

	private static Block rock(Column c, int y, Block surface) {
		if (y <= BOTTOM + (int)(c.variation()*3)) return ModBlocks.BEDROCK;
		if (y < c.deep()) return ModBlocks.DEEP_ROCK;
		if (y == c.y()) return surface;
		if (c.y()-y > c.soil() || surface == ModBlocks.RELIEF_STONE || surface == ModBlocks.ALPINE_SNOW)
			return ModBlocks.RELIEF_STONE;
		if (surface == ModBlocks.FINE_SAND || surface == ModBlocks.RIVER_GRAVEL) return surface;
		return ModBlocks.SOIL;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState state,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		fill(chunk, state.seed());
		return CompletableFuture.completedFuture(chunk);
	}

	// Only batch fully buried layers in a fresh, unlit chunk. Surface, water
	// and structures go through ChunkAccess so they still drive the heightmaps.
	private static int fillBuried(ChunkAccess chunk, Column[] columns, int minHeight) {
		if (!(chunk instanceof ProtoChunk) || !chunk.getPersistedStatus().isBefore(ChunkStatus.TERRAIN)
				|| chunk.getHighestFilledSectionIndex()!=ChunkAccess.NO_FILLED_SECTION) return BOTTOM;
		int base=BOTTOM;
		for (; base+16<=minHeight; base+=16) {
			var section=chunk.getSection(chunk.getSectionIndex(base));
			section.acquire();
			try {
				for (int i=0; i<columns.length; i++) {
					Column c=columns[i];
					for (int h=0; h<16; h++) {
						var rock=rock(c,base+h,ModBlocks.RELIEF_STONE);
						section.setBlockState(i>>4,h,i&15,rock.defaultBlockState(),false);
					}
				}
			} finally {
				section.release();
			}
		}
		return base;
	}

	void fill(ChunkAccess chunk, long seed) {
		int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
		var p = new BlockPos.MutableBlockPos();
		Column[] borders = null;
		// The slope stencil needs one extra row and column, excluding the far corner.
		Land[] terrain = new Land[17*17-1];
		for (int i=0; i<terrain.length; i++) terrain[i]=land(seed,x0+i/17,z0+i%17);
		Column[] columns = new Column[256];
		int buriedTop=Integer.MAX_VALUE;
		for (int i=0; i<columns.length; i++) {
			int sample=i/16*17+i%16;
			Column c=column(seed,x0+i/16,z0+i%16,terrain[sample],terrain[sample+17].height(),terrain[sample+1].height());
			columns[i]=c;
			buriedTop=Math.min(buriedTop,c.y()-c.soil());
		}
		int start=fillBuried(chunk,columns,buriedTop);
		for (int x=x0; x<x0+16; x++) for (int z=z0; z<z0+16; z++) {
			Column c = columns[(x-x0)*16+z-z0];
			Block top = surface(c,seed,x,z);
			for (int y=start; y<=c.y(); y++) {
				chunk.setBlockState(p.set(x,y,z), rock(c,y,top).defaultBlockState());
			}
			for (int y=c.y()+1; y<=SEA; y++)
				chunk.setBlockState(p.set(x,y,z), ModBlocks.SPRING_WATER.defaultBlockState());
			if (c.land().bridge()) {
				for (int y = c.y()+1; y <= c.land().deckTop(); y++) {
					if (c.land().deckSolid(y))
						chunk.setBlockState(p.set(x,y,z), (y == 69 ? pavement(seed,x,z) : ModBlocks.CONCRETE).defaultBlockState());
				}
				continue;
			}
			if (c.y() <= SEA+1 || c.y() >= 140 || nearLanding(x,z,3)) continue;
			if (c.land().developed() || c.land().road()<=4.7) {
				if (borders==null) borders=new Column[256];
				borders[(x-x0)*16+z-z0]=c;
				continue;
			}
			if (c.land().road() < 5 || c.land().track() < 2) continue;
			int stones = boulderHeight(seed,x,z,c);
			if (stones > 0) {
				for (int h = 1; h <= stones; h++)
					chunk.setBlockState(p.set(x,c.y()+h,z),ModBlocks.RELIEF_STONE.defaultBlockState());
				continue;
			}
			regrow(chunk,p,x,c.y(),z,seed,c,top);
		}
		trees(chunk,seed,x0,z0,p);
		var plan = SettlementPlan.at(seed,x0,z0);
		var town = plan.near(x0+8,z0+8,13);
		if (town != null) new RuinedTown(chunk,town).generate();
		var site = plan.outposts().at(x0,z0);
		if (site != null && Math.abs(site.x()-x0-8)<=22 && Math.abs(site.z()-z0-8)<=22)
			new OutpostBuilder(chunk,site).build();
		var base=plan.base();
		if (base!=null && base.margin(x0+8,z0+8)<=8) new GarrisonBuilder(chunk,base).build();
		// Resolve protected pads after buildings. Restrict the exclusion to occupied cells,
		// not the rectangular setback used to grade roads and suppress boulders.
		if (borders!=null) for (int i=0;i<256;i++) {
			Column c=borders[i];
			if (c==null) continue;
			int x=x0+i/16,z=z0+i%16,y=c.y();
			if (base!=null && base.margin(x,z)<=0) continue;
			Block soil=chunk.getBlockState(p.set(x,y,z)).getBlock();
			if (!chunk.getBlockState(p.set(x,y+1,z)).isAir()
					|| !chunk.getBlockState(p.set(x,y+2,z)).isAir()) continue;
			regrow(chunk,p,x,y,z,seed,c,soil);
		}
	}

	private void regrow(ChunkAccess chunk,BlockPos.MutableBlockPos pos,int x,int y,int z,long seed,Column c,Block soil) {
		boolean asphalt=soil==ModBlocks.ASPHALT || soil==ModBlocks.CRACKED_ASPHALT || soil==ModBlocks.ROAD_PAINT;
		boolean shoulder=soil==ModBlocks.RIVER_GRAVEL && c.land().road()<5;
		boolean earth=soil==ModBlocks.DRY_GRASS || soil==ModBlocks.MEADOW_GRASS ||
				soil==ModBlocks.MOSSY_SOIL || soil==ModBlocks.FOREST_FLOOR;
		if (!asphalt && !shoulder && !earth) return;
		double age=Reclamation.wear(x,z);
		double pocket=noise(seed+8131,x+.31*z,z-.31*x,4.2);
		double growth=age+.27*pocket;
		double roll=random(seed+8132,x,z);
		Kind kind=null;
		if (asphalt || shoulder) {
			// Keep the pavement as support, including painted junctions. Colonies
			// begin on the shoulders and reach the centre only on lost streets.
			double edge=Math.clamp(c.land().road()/3.5,0,1);
			double chance=growth+.33*edge+(shoulder?.16:soil==ModBlocks.CRACKED_ASPHALT?.055:0)-.57;
			if (roll<chance) {
				kind=growth>.90 && edge>.56 && roll<.16 ? Kind.BRAMBLE : growth>.68 && roll<.23 ? Kind.SCRUB : Kind.WEEDS;
			} else if (random(seed+8134,x,z)<.009+.029*age) kind=Kind.DEBRIS;
		} else if (!c.land().field() || c.land().developed()) {
			if (growth>.69 && roll<.023 && chunk.getBlockState(pos.set(x,y+3,z)).isAir()) kind=Kind.SAPLING;
			else if (growth>.66 && roll<Math.min(.46,(growth-.59)*.9))
				kind=pocket>.18 && roll<.22 ? Kind.BRAMBLE : Kind.SCRUB;
		}
		if (kind!=null) {
			var face=Direction.from2DDataValue((int)(4*random(seed+8133,x,z)));
			chunk.setBlockState(pos.set(x,y+1,z),RuinDetailBlock.detail(kind,face));
		} else if (earth) plant(chunk,pos,x,y,z,groundCover(seed,x,z,c,soil));
	}

	private static void plant(ChunkAccess chunk,BlockPos.MutableBlockPos p,int x,int y,int z,Block plant) {
		if (plant==null) return;
		var lower=plant.defaultBlockState();
		chunk.setBlockState(p.set(x,y+1,z),lower);
		if (plant instanceof DoublePlantBlock)
			chunk.setBlockState(p.set(x,y+2,z),lower.setValue(DoublePlantBlock.HALF,DoubleBlockHalf.UPPER));
	}

	// Sample one rounded outcrop per jittered cell. Clip each column to the terrain
	// so a rock straddling two chunks is grounded even on a slope.
	private static int boulderHeight(long seed, int x, int z, Column c) {
		if (c.land().field()) return 0;
		int i = Math.floorDiv(x, 25), j = Math.floorDiv(z, 25);
		if (random(seed+175,i,j) > (c.y() > 98 ? .68 : .32)) return 0;
		double dx = Math.floorMod(x,25) - 5 - 15*random(seed+177,i,j);
		double dz = Math.floorMod(z,25) - 5 - 15*random(seed+179,i,j);
		double scale = .52 + random(seed+181,i,j)*.65;
		double d = 1 - (.089*dx*dx + .16*dz*dz + .06*dx*dz)/(scale*scale);
		if (d <= 0) return 0;
		return (int)(Math.sqrt(d)*3.1*scale + c.variation()*.66);
	}

	private Block groundCover(long seed, int x, int z, Column c, Block top) {
		if (c.land().field() && !c.land().developed()) {
			// Feral crops survive in pockets. Use the same meadow in the gaps.
			double remnant=.6*noise(seed+113,x,z,11)+.4*noise(seed+114,x,z,3.8);
			if (remnant>.17 && c.variation()<.35)
				return plants.get(remnant>.49 && c.patch()>.12 ? Plant.TALL_WHEAT : Plant.WHEAT);
		}
		boolean forest = top == ModBlocks.FOREST_FLOOR || top == ModBlocks.MOSSY_SOIL;
		boolean dry = top == ModBlocks.DRY_GRASS;
		if (!forest && !dry && top != ModBlocks.MEADOW_GRASS) return null;
		// Warp the sampling plane before layering colony, tuft and soil scales.
		// The small jitter only softens the transitions between neighbouring populations.
		double u=x+6.2*noise(seed+992,x,z,17), v=z+5.8*noise(seed+993,x,z,15);
		double clump=.56*noise(seed+995,u,v,7.3)+.32*noise(seed+996,u,v,3.1)+.12*noise(seed+997,u,v,1.6);
		double habitat=.58*clump+.24*c.patch()+2.6*(MeadowField.at(x,z).height()-.945);
		double coverage=Math.clamp((forest?.84:.94)+.39*habitat,.58,.998);
		if (c.variation()>coverage) return null;
		double edge=(random(seed+149,x,z)-.5)*.29;
		double tall=habitat+edge+.31*(Reclamation.wear(x,z)-.35);
		double bloom=.62*noise(seed+150,u,v,8.4)+.38*noise(seed+155,u,v,2.9)+edge;
		if (forest && bloom>.06) return plants.get(Plant.BRACKEN);
		// Isolated panicles in the grass, with a shared transition to wildflowers.
		double panicles=Math.clamp((bloom-.12)*.55+(dry?.06:0),0,.20);
		if (!forest && random(seed+162,x,z)<panicles)
			return plants.get(tall>0 && dry ? Plant.SILVER_GRASS : Plant.FOXTAIL);
		if (forest || bloom < (dry?.44:.29) || random(seed+165,x,z)<.27) {
			return tall>-.04 ? ModBlocks.TALL_WILD_GRASS : ModBlocks.WILD_GRASS;
		}
		double flowers=.82*noise(seed+151,u,v,19)+.42*noise(seed+157,u,v,5.6)
				+.22*(random(seed+159,x,z)-.5);
		if (flowers > .66) return plants.get(Plant.SUNFLOWER);
		if (flowers > .38) return plants.get(Plant.LAVENDER);
		if (flowers > .15) return plants.get(Plant.DAISY);
		if (flowers > -.09) return plants.get(Plant.CLOVER);
		if (flowers > -.35) return plants.get(Plant.FIELD_POPPY);
		return plants.get(flowers > -.55 ? Plant.CORNFLOWER : Plant.COSMOS);
	}

	// Re-evaluate roots in a halo and only write the part inside this chunk.
	// The same tree is obtained on either side of a border in any generation order.
	private static void trees(ChunkAccess chunk, long seed, int x0, int z0, BlockPos.MutableBlockPos p) {
		for (int i=Math.floorDiv(x0-4,6); i<=Math.floorDiv(x0+19,6); i++)
			for (int j=Math.floorDiv(z0-4,6); j<=Math.floorDiv(z0+19,6); j++) {
				int x = i*6 + 1 + (int)(4*random(seed+161,i,j));
				int z = j*6 + 1 + (int)(4*random(seed+163,i,j));
				if (nearLanding(x,z,15)) continue;
				Column c = column(seed,x,z);
				if (c.slope() > 1 || c.y() <= SEA+2 || c.y() > 138 || c.land().cleared() || boulderHeight(seed,x,z,c) > 0) continue;
				boolean forest = c.moisture() > .17;
				if (random(seed+167,i,j) > (forest ? .65 : c.moisture() < -.28 ? .014 : .07)) continue;
				boolean pine = c.y() > 98 || random(seed+169,i,j) < .34;
				int height = (pine ? 8 : 5) + (int)(random(seed+173,i,j)*4);
				int crown = c.y() + height;
				var trunk = (pine ? ModBlocks.PINE_LOG : ModBlocks.OAK_LOG).defaultBlockState();
				var leaves = (pine ? ModBlocks.PINE_NEEDLES : ModBlocks.OAK_LEAVES).defaultBlockState();
				if (x>=x0 && x<x0+16 && z>=z0 && z<z0+16) {
					for (int y=c.y()+1; y<=crown; y++) chunk.setBlockState(p.set(x,y,z),trunk);
				}
				// Give each crown its own lean and uneven lobes while keeping the trunk covered.
				double angle = random(seed+174,x,z)*Math.PI*2;
				double leanX = Math.cos(angle)*.55, leanZ = Math.sin(angle)*.55;
				for (int dy=pine ? -height+4 : -2; dy<=2; dy++) {
					double r = pine ? (dy == 2 ? .5 : 1.16 + (1-dy)*.24 + (dy%2==0 ? .27 : -.17))
							: Math.sqrt(10.7 - (dy+.32)*(dy+.32)*1.6);
					for (int a=Math.max(x0,x-4); a<=Math.min(x0+15,x+4); a++)
						for (int b=Math.max(z0,z-4); b<=Math.min(z0+15,z+4); b++) {
							double t = pine ? .33 : .46*dy;
							double dx = x-a+t*leanX, dz = z-b+t*leanZ;
							double lobe = noise(seed+175,a,b,2.4);
							double radius = r + .86*(random(seed+dy*347,a,b)-.5) + .53*lobe;
							if ((a!=x || b!=z) && dx*dx+dz*dz>radius*radius) continue;
							p.set(a,crown+dy,b);
							if (chunk.getBlockState(p).isAir()) chunk.setBlockState(p,leaves);
						}
				}
			}
	}
}
