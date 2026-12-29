package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

/** Worldgen-only mesh cells. Collision and selection use the same local coordinates as the renderer. */
public final class RoadPropBlock extends Block {
	public static final IntegerProperty PART = IntegerProperty.create("part",0,RoadVehicle.CELL_COUNT-1);
	public static final BooleanProperty REVERSE = BooleanProperty.create("reverse");
	public static final BooleanProperty ALONG_Z = BooleanProperty.create("along_z");
	private final VoxelShape[][] vehicleShapes=new VoxelShape[RoadVehicle.CELL_COUNT][4];
	public static final int FOOT = 16, COLUMN = 17, CAP = 18, LAMP = 19, STEM = 20, ARM = 21, HEAD = 22;
	// Lower shell is 5 x 2. The greenhouse occupies only the middle 3 x 2.
	public static int carPart(int x, int y, int z) { return y==0 ? x+5*z : 10+x-1+3*z; }

	public static BlockState pillar(int h, int height) {
		return cell(h==1?FOOT:h==height?CAP:COLUMN,false);
	}

	public static BlockState cell(int part, boolean reverse) {
		return ModBlocks.ROAD_PROP.defaultBlockState().setValue(PART,part).setValue(REVERSE,reverse);
	}

	RoadPropBlock(Properties properties) {
		super(properties.noOcclusion().noLootTable().pushReaction(PushReaction.IMMOVEABLE));
		registerDefaultState(defaultBlockState().setValue(PART,COLUMN).setValue(REVERSE,false).setValue(ALONG_Z,false));
		for (int i=0;i<vehicleShapes.length;i++) {
			var part=RoadVehicle.part(i);
			if (part!=null) for (int turn=0;turn<4;turn++)
				vehicleShapes[i][turn]=part.shape((turn&1)!=0,turn>=2);
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(PART,REVERSE,ALONG_Z);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int part=state.getValue(PART);
		boolean reverse=state.getValue(REVERSE);
		if (RoadVehicle.part(part)!=null)
			return vehicleShapes[part][(state.getValue(ALONG_Z)?1:0)+(reverse?2:0)];
		return switch (part) {
			case FOOT -> Shapes.or(box(1,0,1,15,4,15),box(3,4,3,13,16,13));
			case CAP -> Shapes.or(box(1,12,1,15,16,15),box(3,0,3,13,12,13));
			case COLUMN -> box(3,0,3,13,16,13);
			case LAMP -> box(5,0,5,11,16,11);
			case STEM -> box(6.5,0,6.5,9.5,16,9.5);
			case ARM -> box(reverse?0:6,0,6,reverse?10:16,13,10);
			default -> box(0,8,5,16,15,11);
		};
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(state,level,pos,moved);
		if (level.getBlockState(pos).is(this)) return;
		int part=state.getValue(PART);
		boolean reverse=state.getValue(REVERSE);
		int sign=reverse?-1:1;
		// Only remove matching cells of this particular wreck, including across a chunk boundary.
		var vehicle=RoadVehicle.part(part);
		if (vehicle!=null) {
			vehicle.removeNeighbors(level,pos,state.getValue(ALONG_Z),reverse);
		} else if (part>=LAMP) {
			if (part==HEAD) remove(level,pos.offset(-sign,0,0),ARM,reverse);
			if (part==ARM) remove(level,pos.offset(sign,0,0),HEAD,reverse);
			if (part==ARM || part==STEM) {
				remove(level,pos.below(),STEM,reverse);
				remove(level,pos.below(),LAMP,reverse);
			}
			if (part==LAMP || part==STEM) {
				remove(level,pos.above(),STEM,reverse);
				remove(level,pos.above(),ARM,reverse);
			}
		}
	}

	private static void remove(ServerLevel level, BlockPos at, int part, boolean reverse) {
		if (level.getBlockState(at)==cell(part,reverse)) level.removeBlock(at,false);
	}
}
