package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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

/** Static props with no inventory. Positive links extend up (1) or towards the foot (2). */
public final class FurnitureBlock extends Block {
	public static final EnumProperty<Fixture> PART = EnumProperty.create("part",Fixture.class);
	private static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final Direction[] DIRECTIONS = {Direction.SOUTH,Direction.WEST,Direction.NORTH,Direction.EAST};
	private static final Fixture[] PARTS = Fixture.values();
	private final VoxelShape[][] shapes = new VoxelShape[PARTS.length][6];

	FurnitureBlock(Properties properties) {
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

	@FunctionalInterface
	public interface Writer {
		void put(int u,int h,int v,BlockState state);
	}

	/** Apply the room rotation to both cells even when one belongs to another chunk. */
	public static void place(Writer writer,int rotation,Fixture piece,int u,int h,int v,int turn) {
		if (piece.link<0) throw new IllegalArgumentException("Expected root furniture part");
		var facing=DIRECTIONS[(rotation+turn)&3];
		var state=ModBlocks.FURNITURE.defaultBlockState().setValue(FACING,facing).setValue(PART,piece);
		writer.put(u,h,v,state);
		if (piece.link==0) return;
		var step=piece.link==1 ? Direction.UP : DIRECTIONS[turn&3];
		writer.put(u+step.getStepX(),h+step.getStepY(),v+step.getStepZ(),state.setValue(PART,PARTS[piece.ordinal()+1]));
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state,level,pos,moved);
		var piece=state.getValue(PART);
		if (piece.link==0 || level.getBlockState(pos).is(this)) return;
		var facing=state.getValue(FACING);
		var dir=Math.abs(piece.link)==1 ? Direction.UP : facing;
		var at=pos.relative(dir,Integer.signum(piece.link));
		var companion=PARTS[piece.ordinal()+Integer.signum(piece.link)];
		if (level.getBlockState(at)==state.setValue(PART,companion)) level.removeBlock(at,false);
	}
}
