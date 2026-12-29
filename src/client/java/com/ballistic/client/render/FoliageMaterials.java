package com.ballistic.client.render;

import com.ballistic.ModBlocks;
import com.ballistic.RuinDetailBlock;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Reuse the active shader pack's own wind, shadow and translucency rules. */
public final class FoliageMaterials {
	private FoliageMaterials() {}

	public static void apply(Object2IntMap<BlockState> ids) {
		alias(ids, ModBlocks.OAK_LEAVES, Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES);
		alias(ids, ModBlocks.PINE_NEEDLES, Blocks.SPRUCE_LEAVES, Blocks.OAK_LEAVES);
		alias(ids, ModBlocks.WILD_GRASS, Blocks.SHORT_GRASS, Blocks.FERN);
		alias(ids, ModBlocks.TALL_WILD_GRASS, Blocks.TALL_GRASS, Blocks.LARGE_FERN);
		for (var state : ModBlocks.RUIN_DETAIL.getStateDefinition().getPossibleStates()) {
			var reference = switch (state.getValue(RuinDetailBlock.KIND)) {
				case SCRUB, BRAMBLE, SAPLING -> ModBlocks.OAK_LEAVES;
				case WEEDS -> ModBlocks.WILD_GRASS;
				default -> null;
			};
			if (reference != null && !ids.containsKey(state) && ids.containsKey(reference.defaultBlockState()))
				ids.put(state,ids.getInt(reference.defaultBlockState()));
		}
		ModBlocks.PLANTS.forEach((block, plant) -> {
			Block reference = switch (plant) {
				case BRACKEN -> Blocks.FERN;
				case DAISY -> Blocks.OXEYE_DAISY;
				case FIELD_POPPY -> Blocks.POPPY;
				case CORNFLOWER -> Blocks.CORNFLOWER;
				case COSMOS -> Blocks.AZURE_BLUET;
				case LAVENDER -> Blocks.ALLIUM;
				case WHEAT -> Blocks.WHEAT;
				case SUNFLOWER -> Blocks.SUNFLOWER;
				case SILVER_GRASS, TALL_WHEAT -> Blocks.TALL_GRASS;
				case CLOVER, FOXTAIL -> Blocks.SHORT_GRASS;
			};
			alias(ids, block, reference, block instanceof DoublePlantBlock ? Blocks.TALL_GRASS : Blocks.SHORT_GRASS);
		});
	}

	private static void alias(Object2IntMap<BlockState> ids, Block block, Block reference, Block fallback) {
		for (var state : block.getStateDefinition().getPossibleStates()) {
			if (ids.containsKey(state)) continue;
			var source = matchingHalf(reference, state);
			if (!ids.containsKey(source)) source = matchingHalf(fallback, state);
			if (ids.containsKey(source)) ids.put(state, ids.getInt(source));
		}
	}

	// Wind shaders pin the bottoms of lower quads and move both ends of upper quads.
	private static BlockState matchingHalf(Block block, BlockState plant) {
		var base = block.defaultBlockState();
		var half = DoublePlantBlock.HALF;
		return plant.hasProperty(half) && base.hasProperty(half) ? base.setValue(half, plant.getValue(half)) : base;
	}
}
