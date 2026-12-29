package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.Locale;

/** Five enamel panels make up one wall-mounted sign. No block entity or light source. */
public final class DepotSignBlock extends Block {
	public enum Board implements StringRepresentable {
		MARKET, ARMORY, FOOD, CLINIC, TOOLS, LODGING, REPAIR, SEALED, BASE, HQ, BARRACKS, HANGAR, STORAGE, RANGE, COURSE, FLIGHT, GARDEN, SHORT_LANE, MID_LANE, LONG_LANE;
		public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
	}
	private static final EnumProperty<Board> BOARD = EnumProperty.create("board",Board.class);
	private static final IntegerProperty PANEL = IntegerProperty.create("panel",0,4);
	private static final EnumProperty<Direction> FACE = BlockStateProperties.HORIZONTAL_FACING;
	private static final VoxelShape NORTH=box(0,0,14,16,16,16), SOUTH=box(0,0,0,16,16,2),
			WEST=box(14,0,0,16,16,16), EAST=box(0,0,0,2,16,16);

	DepotSignBlock(Properties p) { super(p.noOcclusion().noLootTable()); }

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
		b.add(BOARD,PANEL,FACE);
	}

	public static BlockState panel(Board board,int index,Direction face) {
		return ModBlocks.DEPOT_SIGN.defaultBlockState().setValue(BOARD,board).setValue(PANEL,index).setValue(FACE,face);
	}

	@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		return switch (state.getValue(FACE)) {
			case NORTH -> NORTH;
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			default -> EAST;
		};
	}
}
