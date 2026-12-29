package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Parked aircraft. Each chunk owns only the visible mesh cells within its bounds. */
public final class HelicopterBlock extends Block {
	public static final int COUNT = HelicopterGeometry.CELLS.length;
	public static final IntegerProperty CELL = IntegerProperty.create("cell",0,COUNT-1);
	private static final VoxelShape[] SHAPES = new VoxelShape[COUNT];
	static {
		for (int i=0;i<COUNT;i++) {
			double[] v=HelicopterGeometry.CELLS[i];
			SHAPES[i]=Shapes.box(v[3],v[4],v[5],v[6],v[7],v[8]);
		}
	}

	HelicopterBlock(Properties properties) { super(properties.noOcclusion()); }

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(CELL);
	}

	@Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(CELL)];
	}

	public static void place(RoadVehicle.Writer writer,int x,int y,int z) {
		for (int i=0;i<COUNT;i++) {
			double[] v=HelicopterGeometry.CELLS[i];
			writer.put(x+(int)v[0],y+(int)v[1],z+(int)v[2],ModBlocks.HELICOPTER.defaultBlockState().setValue(CELL,i));
		}
	}
}
