package com.ballistic;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

import java.util.List;
import java.util.function.Consumer;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/** A finish and its matching building shapes, kept together in Three Blocks. */
public record BuildingSet(String id, Profile profile, Block block, Block stairs, Block slab, Block wall, Block base) {
	public enum Profile {
		PAN, FLUTE, LAP, SEAM, MASONRY, PLAIN;

		public boolean roof() {
			return this != MASONRY && this != PLAIN;
		}
	}

	public void forEach(Consumer<Block> consumer) {
		consumer.accept(block);
		consumer.accept(stairs);
		consumer.accept(slab);
		if (wall != null) consumer.accept(wall);
	}

	static List<BuildingSet> registerAll() {
		return List.of(
				set("black_giwa", Profile.PAN, Blocks.BRICKS),
				set("blue_giwa", Profile.PAN, Blocks.BRICKS),
				set("barrel_roof", Profile.PAN, Blocks.BRICKS),
				set("french_roof", Profile.FLUTE, Blocks.BRICKS),
				set("scallop_roof", Profile.LAP, Blocks.BRICKS),
				set("slate_roof", Profile.LAP, Blocks.DEEPSLATE),
				set("asphalt_roof", Profile.LAP, Blocks.STONE),
				set("cedar_roof", Profile.LAP, Blocks.OAK_PLANKS),
				set("thatch_roof", Profile.LAP, Blocks.HAY_BLOCK),
				set("zinc_roof", Profile.SEAM, Blocks.IRON_BLOCK),
				set("patina_roof", Profile.SEAM, Blocks.IRON_BLOCK),
				set("iron_roof", Profile.FLUTE, Blocks.IRON_BLOCK),
				set("red_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("reclaimed_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("buff_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("clinker_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("limewashed_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("roman_bricks", Profile.MASONRY, Blocks.BRICKS),
				set("limestone_ashlar", Profile.MASONRY, Blocks.STONE),
				set("basalt_ashlar", Profile.MASONRY, Blocks.DEEPSLATE),
				set("sandstone_ashlar", Profile.MASONRY, Blocks.SANDSTONE),
				set("fieldstone", Profile.MASONRY, Blocks.COBBLESTONE),
				set("stacked_schist", Profile.MASONRY, Blocks.STONE),
				set("granite_rubble", Profile.MASONRY, Blocks.STONE),
				set("fair_concrete", Profile.PLAIN, Blocks.STONE),
				set("board_concrete", Profile.PLAIN, Blocks.STONE),
				set("cinder_blocks", Profile.PLAIN, Blocks.STONE),
				set("white_stucco", Profile.PLAIN, Blocks.STONE),
				set("earthen_render", Profile.PLAIN, Blocks.MUD_BRICKS),
				set("half_timber", Profile.PLAIN, Blocks.OAK_PLANKS),
				set("fan_pavers", Profile.PLAIN, Blocks.COBBLESTONE),
				set("flagstone", Profile.PLAIN, Blocks.STONE),
				set("basketweave_pavers", Profile.PLAIN, Blocks.BRICKS),
				set("pebble_wash", Profile.PLAIN, Blocks.STONE),
				set("herringbone_parquet", Profile.PLAIN, Blocks.OAK_PLANKS),
				set("tread_plate", Profile.PLAIN, Blocks.IRON_BLOCK));
	}

	private static BuildingSet set(String id, Profile profile, Block base) {
		Block block = ModBlocks.register(id, base, profile.roof() ? RoofBlock::new : Block::new);
		Block stairs = ModBlocks.register(id + "_stairs", base, p -> new StairBlock(block.defaultBlockState(), p));
		Block slab = ModBlocks.register(id + "_slab", base, profile.roof() ? RoofSlab::new : SlabBlock::new);
		Block wall = profile == Profile.MASONRY ? ModBlocks.register(id + "_wall", base, WallBlock::new) : null;
		return new BuildingSet(id, profile, block, stairs, slab, wall, base);
	}

	// Match the direction of ascent used by vanilla stairs, including on flat roof sections.
	private static final class RoofBlock extends HorizontalDirectionalBlock {
		RoofBlock(Properties properties) {
			super(properties);
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(FACING);
		}

		@Override
		public BlockState getStateForPlacement(BlockPlaceContext context) {
			return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
		}
	}

	private static final class RoofSlab extends SlabBlock {
		RoofSlab(Properties properties) {
			super(properties);
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			super.createBlockStateDefinition(builder);
			builder.add(HORIZONTAL_FACING);
		}

		@Override
		public BlockState getStateForPlacement(BlockPlaceContext context) {
			BlockState state = super.getStateForPlacement(context);
			if (state == null || context.getLevel().getBlockState(context.getClickedPos()).is(this)) return state;
			return state.setValue(HORIZONTAL_FACING, context.getHorizontalDirection());
		}

		@Override
		protected BlockState rotate(BlockState state, Rotation rotation) {
			return state.setValue(HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)));
		}

		@Override
		protected BlockState mirror(BlockState state, Mirror mirror) {
			return rotate(state, mirror.getRotation(state.getValue(HORIZONTAL_FACING)));
		}
	}
}
