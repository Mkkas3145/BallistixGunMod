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
import java.util.List;

public final class RoofPanelBlock extends Block {
	public static final List<String> FINISHES=List.of("slate_roof","barrel_roof","black_giwa","iron_roof","cedar_roof");
	public static final IntegerProperty FINISH=IntegerProperty.create("finish",0,FINISHES.size()-1);
	public static final IntegerProperty PROFILE=IntegerProperty.create("profile",0,5);
	public static final BooleanProperty VERGE=BooleanProperty.create("verge");

	RoofPanelBlock(Properties p) { super(p.noOcclusion().noLootTable()); }

	public static BlockState panel(String name,int side,int u,int rise,boolean low,boolean verge) {
		var up=u<0 ? Direction.EAST : Direction.WEST;
		for (int i=0;i<side;i++) up=up.getClockWise();
		int profile=(low?rise%2:2)+(u==0?3:0);
		return ModBlocks.ROOF_PANEL.defaultBlockState().setValue(FINISH,FINISHES.indexOf(name))
				.setValue(BlockStateProperties.HORIZONTAL_FACING,up).setValue(PROFILE,profile).setValue(VERGE,verge);
	}

	public static float height(int profile,float t) {
		float distance=profile>=3 ? Math.min(t,1-t) : t;
		return profile%3==2 ? distance : .5f*(profile%3+distance);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
		builder.add(BlockStateProperties.HORIZONTAL_FACING,FINISH,PROFILE,VERGE);
	}

	@Override
	protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		var dir=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
		int p=state.getValue(PROFILE);
		var shape=Shapes.empty();
		for (int i=0;i<4;i++) {
			float h=height(p,(i+.5f)/4);
			double a=dir.getAxisDirection()==Direction.AxisDirection.POSITIVE ? i*4 : 12-i*4;
			double low=state.getValue(VERGE)?Math.max(0,h*16-2):0;
			double top=Math.min(16,h*16+2);
			shape=Shapes.or(shape, dir.getAxis()==Direction.Axis.X ? box(a,low,0,a+4,top,16) : box(0,low,a,16,top,a+4));
		}
		return shape;
	}
}
