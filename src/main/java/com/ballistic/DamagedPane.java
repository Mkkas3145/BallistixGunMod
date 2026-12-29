package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DamagedPane extends Block implements EntityBlock {
	public static final BooleanProperty REMNANT=BooleanProperty.create("remnant");

	DamagedPane(Properties properties) {
		super(properties.dynamicShape().noOcclusion().noLootTable());
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(BlockStateProperties.HORIZONTAL_AXIS,REMNANT);
	}

	@Override protected void tick(BlockState state,net.minecraft.server.level.ServerLevel level,BlockPos pos,
			net.minecraft.util.RandomSource random) {
		if (level.getBlockEntity(pos) instanceof PaneData data) data.tryRepair(level);
	}

	@Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
		return new PaneData(pos,state);
	}

	public static boolean remnant(BlockState state) {
		return state.is(ModBlocks.RUIN_DETAIL) && state.getValue(RuinDetailBlock.KIND)==RuinDetailBlock.Kind.BROKEN_PANE
				|| state.is(ModBlocks.DAMAGED_PANE) && state.getValue(REMNANT);
	}

	public static boolean window(BlockState state) {
		return state.is(ModBlocks.DUSTY_GLASS) || state.is(ModBlocks.DAMAGED_PANE) || remnant(state);
	}

	// 0 runs along X, 1 along Z. Junctions don't have a single plane.
	public static int axis(BlockState state) {
		if (state.getBlock() instanceof DamagedPane)
			return state.getValue(BlockStateProperties.HORIZONTAL_AXIS)==Direction.Axis.X?0:1;
		if (remnant(state)) return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis()==Direction.Axis.Z?0:1;
		if (!state.is(ModBlocks.DUSTY_GLASS)) return -1;
		boolean x=state.getValue(IronBarsBlock.EAST) || state.getValue(IronBarsBlock.WEST);
		boolean z=state.getValue(IronBarsBlock.NORTH) || state.getValue(IronBarsBlock.SOUTH);
		return x==z?-1:x?0:1;
	}

	public static double across(int axis,BlockPos pos,Vec3 point) {
		return axis==0?point.x-pos.getX():point.z-pos.getZ();
	}

	public static BlockState damage(int axis) {
		return ModBlocks.DAMAGED_PANE.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_AXIS,axis==0?Direction.Axis.X:Direction.Axis.Z);
	}

	@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		if (level.getBlockEntity(pos) instanceof PaneData pane) {
			VoxelShape glass=pane.fracture().shape();
			if (remnant(state)) return Shapes.or(glass,axis(state)==0?box(0,0,6.5,16,1.1,9.5):box(6.5,0,0,9.5,1.1,16));
			if (!glass.isEmpty()) return glass;
			return axis(state)==0?box(15.25,0,6.5,16,16,9.5):box(6.5,0,15.25,9.5,16,16);
		}
		return axis(state)==0?Shapes.box(0,0,.455,1,1,.545):Shapes.box(.455,0,0,.545,1,1);
	}
}
