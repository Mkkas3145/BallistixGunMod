package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

final class RoadBarrierBlock extends HorizontalDirectionalBlock {
	// Approximate the sloping faces with steps, leaving both lifting slots open.
	private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Shapes.or(
			box(0,0,2,2.5,1.5,14), box(5,0,2,11,1.5,14), box(13.5,0,2,16,1.5,14),
			box(0,1.5,2,16,3,14), box(0,3,2.4,16,5,13.6),
			box(0,5,3.25,16,7,12.75), box(0,7,4,16,9,12), box(0,9,4.5,16,16,11.5)));

	RoadBarrierBlock(Properties properties) {
		super(properties.noOcclusion());
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		var face = context.getClickedFace();
		if (face.getAxis().isHorizontal()) {
			var beside = context.getLevel().getBlockState(context.getClickedPos().relative(face.getOpposite()));
			if (beside.is(this) && beside.getValue(FACING).getAxis() != face.getAxis()) return beside;
		}
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES.get(state.getValue(FACING));
	}
}
