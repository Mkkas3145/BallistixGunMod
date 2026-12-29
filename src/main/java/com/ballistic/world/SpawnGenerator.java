package com.ballistic.world;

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
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import static com.ballistic.world.HighlandTerrain.*;

/** A separate dimension, independent of the default respawn location. */
public final class SpawnGenerator extends ChunkGenerator {
	public static final MapCodec<SpawnGenerator> CODEC = Biome.CODEC.fieldOf("biome")
			.xmap(SpawnGenerator::new, generator -> generator.biome);
	private final Holder<Biome> biome;

	public SpawnGenerator(Holder<Biome> biome) {
		super(new FixedBiomeSource(biome), ignored -> BiomeGenerationSettings.EMPTY);
		this.biome = biome;
	}

	@Override protected MapCodec<SpawnGenerator> codec() { return CODEC; }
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
	public void addDebugScreenInfo(BiConsumer<String,String> text, RandomState state, BlockPos pos, SamplerContext context) {
		text.accept("Spawn", "Depot 07");
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState state) {
		var result = new NoiseColumn(height.getMinY(), height.getHeight());
		int radius=Math.max(Math.abs(x-DepotBuilder.CENTER),Math.abs(z));
		if (radius<=DepotBuilder.EXTENT) {
			boolean outside=radius>DepotBuilder.WALL;
			int top=outside?DepotBuilder.hillside(x-DepotBuilder.CENTER,z):0;
			for (int i=outside?-3:-2;i<=top;i++) result.setSolid(DepotBuilder.FLOOR+i);
		}
		return result;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState state,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		new DepotBuilder(chunk).build();
		return CompletableFuture.completedFuture(chunk);
	}
}
