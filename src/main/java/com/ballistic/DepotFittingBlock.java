package com.ballistic;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Fixed metalwork generated with the structures. Container doors face east. */
public final class DepotFittingBlock extends Block {
	public enum Part implements StringRepresentable {
		PIPE(box(5,0,5,11,16,11)),
		FLANGE(box(4,0,4,12,16,12)),
		VALVE(Shapes.or(box(4,0,4,12,16,12),box(3,3,12,13,13,16))),
		LOCK_BOTTOM(box(0,0,1,3,16,15)),
		LOCK_HANDLE(box(0,0,1,4,16,15)),
		LOCK_TOP(box(0,0,1,3,16,15)),
		MAST(box(7,0,7,9,16,9)),
		MAST_LIGHT(box(5,0,5,11,10,11));

		private final VoxelShape shape;
		Part(VoxelShape shape) { this.shape=shape; }
		public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
	}

	private static final EnumProperty<Part> PART=EnumProperty.create("part",Part.class);

	DepotFittingBlock(Properties p) {
		super(p.noOcclusion().lightLevel(state -> state.getValue(PART)==Part.MAST_LIGHT ? 7 : 0));
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(PART);
	}

	@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		return state.getValue(PART).shape;
	}

	public static BlockState fitting(Part part) {
		return ModBlocks.DEPOT_FITTING.defaultBlockState().setValue(PART,part);
	}

	public static BlockState pipe(int y) {
		return fitting(y==2 ? Part.VALVE : y==1 || y%3==0 ? Part.FLANGE : Part.PIPE);
	}

	public static BlockState lock(int row) {
		return fitting(switch (row) {
			case 0 -> Part.LOCK_BOTTOM;
			case 1 -> Part.LOCK_HANDLE;
			default -> Part.LOCK_TOP;
		});
	}
}
