package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Static fixtures. Hulls rotate with the matching north-facing model. */
public final class StreetFixtureBlock extends Block {
	public static final EnumProperty<StreetPart> PART = EnumProperty.create("part",StreetPart.class);
	private static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final Direction[] DIRECTIONS = {Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
	private static final StreetPart[] PARTS = StreetPart.values();
	private final VoxelShape[][] shapes = new VoxelShape[PARTS.length][6];

	StreetFixtureBlock(Properties properties) {
		super(properties.noOcclusion().noLootTable().pushReaction(PushReaction.IMMOVEABLE));
		for (var f:PARTS) for (int turn=0;turn<4;turn++) {
			VoxelShape shape=Shapes.empty();
			double[] data=f.hulls;
			for (int i=0;i<data.length;i+=6) {
				double x=data[i], z=data[i+2], a=data[i+3], b=data[i+5];
				for (int t=0;t<turn;t++) {
					double low=x, high=a;
					x=16-b; a=16-z; z=low; b=high;
				}
				shape=Shapes.or(shape,box(x,data[i+1],z,a,data[i+4],b));
			}
			shapes[f.ordinal()][DIRECTIONS[turn].ordinal()]=shape;
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(PART,FACING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes[state.getValue(PART).ordinal()][state.getValue(FACING).ordinal()];
	}

	public static BlockState of(StreetPart part,Direction facing) {
		return ModBlocks.STREET_FIXTURE.defaultBlockState().setValue(PART,part).setValue(FACING,facing);
	}
}
