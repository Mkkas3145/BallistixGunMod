package com.ballistic.world;

import com.ballistic.DepotSignBlock;
import com.ballistic.DepotFittingBlock;
import static com.ballistic.DepotFittingBlock.Part.*;
import com.ballistic.Fixture;
import com.ballistic.FurnitureBlock;
import com.ballistic.RoofPanelBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.Fixture.*;
import static com.ballistic.world.RuinedTown.finish;
import static net.minecraft.core.Direction.*;

/** Local coordinates with an inclusive ground plane at y=0. Clip before iterating volumes. */
abstract class CompoundBuilder {
	static final Block BRICK=finish("red_bricks").block(), PATCH=finish("reclaimed_bricks").block(),
			BOARD=finish("board_concrete").block(), CAP=finish("fair_concrete").slab(),
			WHITE=finish("white_stucco").block(), WOOD=TIMBERS.getFirst().planks(),
			SHELF=TIMBERS.getFirst().slab(), DARK=finish("basalt_ashlar").block();
	static final int[] SIGNS={-1,1};
	final int left,right,near,far;
	private final ChunkAccess chunk;
	private final int cx,cy,cz;
	private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();

	CompoundBuilder(ChunkAccess chunk,int x,int y,int z) {
		this.chunk=chunk;
		cx=x; cy=y; cz=z;
		left=chunk.getPos().getMinBlockX()-x;
		near=chunk.getPos().getMinBlockZ()-z;
		right=left+15; far=near+15;
	}

	boolean intersects(int x,int z,int a,int b) {
		return x<=right && a>=left && z<=far && b>=near;
	}

	void put(int x,int y,int z,BlockState state) {
		if (x>=left && x<=right && z>=near && z<=far)
			chunk.setBlockState(pos.set(cx+x,cy+y,cz+z),state);
	}

	void at(int x,int y,int z,Block block) { put(x,y,z,block.defaultBlockState()); }

	void box(int x,int y,int z,int a,int h,int b,Block block) {
		if (!intersects(x,z,a,b)) return;
		var state=block.defaultBlockState();
		for (int i=Math.max(left,x);i<=Math.min(right,a);i++)
			for (int j=Math.max(near,z);j<=Math.min(far,b);j++)
				for (int k=y;k<=h;k++) put(i,k,j,state);
	}

	void prop(Fixture item,int x,int y,int z,int turn) {
		FurnitureBlock.place(this::put,0,item,x,y,z,turn);
	}

	void sign(DepotSignBlock.Board board,int x,int y,int z,Direction face) {
		var across=face.getCounterClockWise();
		for (int i=-2;i<=2;i++) put(x+i*across.getStepX(),y,z+i*across.getStepZ(),
				DepotSignBlock.panel(board,i+2,face));
	}

	Block ladder() { return Blocks.LADDER; }

	// Chunk generation skips neighbour updates. Both walls must agree on the corner.
	static BlockState perimeterRail(int x,int z,int width,int depth) {
		boolean across=Math.abs(z)==depth, along=Math.abs(x)==width;
		return STEEL_BARS.defaultBlockState()
				.setValue(BlockStateProperties.EAST,across && x<width)
				.setValue(BlockStateProperties.WEST,across && x>-width)
				.setValue(BlockStateProperties.NORTH,along && z>-depth)
				.setValue(BlockStateProperties.SOUTH,along && z<depth);
	}

	void gable(int x,int z,int w,int d,int eaves,Block wall,String finish) {
		if (!intersects(x-w-1,z-d-1,x+w+1,z+d+1)) return;
		for (int u=-w-1;u<=w+1;u++) {
			int rise=w+1-Math.abs(u), top=eaves+rise/2;
			for (int v=-d-1;v<=d+1;v++) {
				if (Math.abs(v)==d) box(x+u,eaves,z+v,x+u,top-1,z+v,wall);
				put(x+u,top,z+v,RoofPanelBlock.panel(finish,0,u,rise,true,Math.abs(v)>d));
			}
		}
	}

	void tower(int x,int z,int height) {
		if (!intersects(x-4,z-4,x+4,z+4)) return;
		for (int i:SIGNS) for (int j:SIGNS) {
			box(x+2*i,1,z+2*j,x+2*i,height-1,z+2*j,BOARD);
			box(x+3*i,height+1,z+3*j,x+3*i,height+4,z+3*j,OLIVE_STEEL);
		}
		for (int i:SIGNS) {
			box(x-2,4,z+2*i,x+2,4,z+2*i,OLIVE_STEEL);
			box(x+2*i,4,z-2,x+2*i,4,z+2,OLIVE_STEEL);
			box(x-3,height+1,z+3*i,x+3,height+1,z+3*i,OLIVE_STEEL);
			box(x+3*i,height+1,z-3,x+3*i,height+1,z+3,OLIVE_STEEL);
			for (int j=-2;j<=2;j++) {
				put(x+j,height+2,z+3*i,RuinedTown.window(NORTH));
				put(x+3*i,height+2,z+j,RuinedTown.window(EAST));
			}
		}
		box(x-3,height,z-3,x+3,height,z+3,CONCRETE);
		box(x-4,height+4,z-4,x+4,height+4,z+4,CAP);
		at(x-1,height+4,z,OLIVE_STEEL);
		for (int i=5;i<=9;i++) put(x-1,height+i,z,DepotFittingBlock.fitting(MAST));
		put(x-1,height+10,z,DepotFittingBlock.fitting(MAST_LIGHT));
		box(x-2,1,z-2,x-2,height,z+2,BOARD);
		for (int y=1;y<=height;y++)
			put(x-1,y,z,ladder().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
		prop(CHAIR,x+1,height+1,z,1);
	}

	void container(int x,int y,int z,Block steel) {
		box(x,y,z,x+6,y+2,z+2,steel);
		for (int i=0;i<=6;i+=6) for (int j=0;j<=2;j+=2)
			box(x+i,y,z+j,x+i,y+2,z+j,RUSTED_STEEL);
		for (int i=1;i<6;i+=2) at(x+i,y+1,z+2,VENT_GRILLE);
		for (int i=0;i<3;i++) put(x+7,y+i,z+1,DepotFittingBlock.lock(i));
	}

	void tree(int x,int z,int h) {
		for (int i=-3;i<=3;i++) for (int j=-3;j<=3;j++) for (int y=-2;y<=2;y++) {
			if (i*i+j*j+2*y*y<11+HighlandTerrain.random(15+y,x+i,z+j)*4)
				at(x+i,h+y,z+j,OAK_LEAVES);
		}
		box(x,Math.max(1,h-11),z,x,h,z,OAK_LOG);
	}
}
