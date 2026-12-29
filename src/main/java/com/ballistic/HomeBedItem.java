package com.ballistic;

import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Map;

/** Place the same linked, decorative furniture used in houses, starting at the foot. */
final class HomeBedItem extends BlockItem {
	HomeBedItem(Block furniture, Properties properties) {
		super(furniture, properties);
	}

	@Override
	public void registerBlocks(Map<Block, Item> map, Item item) {
		// All fixtures share a block. Picking a chair must not yield a bed.
	}

	@Override
	protected BlockState getPlacementState(BlockPlaceContext context) {
		var level = context.getLevel();
		var foot = context.getClickedPos();
		var direction = context.getHorizontalDirection();
		var head = foot.relative(direction);
		if (!level.isInWorldBounds(head) || !level.getWorldBorder().isWithinBounds(head)
				|| !level.getBlockState(foot.below()).isFaceSturdy(level, foot.below(), Direction.UP)
				|| !level.getBlockState(head.below()).isFaceSturdy(level, head.below(), Direction.UP)) return null;
		var player = context.getPlayer();
		if (player != null && (!level.mayInteract(player, head)
				|| !player.mayUseItemAt(head, Direction.UP, context.getItemInHand()))) return null;

		var state = getBlock().defaultBlockState().setValue(FurnitureBlock.PART, Fixture.BED_FOOT)
				.setValue(BlockStateProperties.HORIZONTAL_FACING, direction.getOpposite());
		var other = BlockPlaceContext.at(context, head, Direction.UP);
		if (!other.replacingClickedOnBlock() || !canPlace(other, state.setValue(FurnitureBlock.PART, Fixture.BED))) return null;
		return canPlace(context, state) ? state : null;
	}

	@Override
	protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
		var level = context.getLevel();
		var foot = context.getClickedPos();
		var head = foot.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
		var previous = level.getBlockState(foot);
		if (!super.placeBlock(context, state)) return false;
		var other = BlockPlaceContext.at(context, head, Direction.UP);
		if (other.replacingClickedOnBlock() && super.placeBlock(other, state.setValue(FurnitureBlock.PART, Fixture.BED))) return true;
		if (level.getBlockState(foot) == state) level.setBlockAndUpdate(foot, previous);
		return false;
	}
}
