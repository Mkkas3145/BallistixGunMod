package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Store the span coordinate so even a single loaded section has exact wire geometry. */
public final class UtilityLineBlock extends Block {
	public static final BooleanProperty SHORT=BooleanProperty.create("short_span");
	public static final IntegerProperty POSITION=IntegerProperty.create("position",1,21);

	UtilityLineBlock(Properties properties) {
		super(properties.noCollision().noOcclusion());
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(BlockStateProperties.HORIZONTAL_AXIS,SHORT,POSITION);
	}

	@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		return Shapes.empty();
	}

	public static BlockState line(Direction.Axis axis,int length,int index) {
		return ModBlocks.UTILITY_LINE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,axis)
				.setValue(SHORT,length==18).setValue(POSITION,index);
	}
}
