package com.ballistic.world;

import com.ballistic.ModBlocks.Plant;
import com.ballistic.Fixture;
import com.ballistic.FurnitureBlock;
import com.ballistic.RoofPanelBlock;
import static com.ballistic.Fixture.*;
import com.ballistic.RoadPropBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

import static com.ballistic.ModBlocks.*;
import static com.ballistic.world.HighlandTerrain.random;
import static com.ballistic.world.RuinedTown.finish;
import static com.ballistic.world.RuinedTown.window;

/** Standalone, unstocked landmarks. All geometry is in local coordinates facing -v. */
final class OutpostBuilder {
	private static final Block WOOD=TIMBERS.getFirst().planks();
	private static final Block STONE=finish("fieldstone").block();
	private static final Block BRICK=finish("reclaimed_bricks").block();
	private static final Block SLAB=finish("fair_concrete").slab();
	private static final Block WHEAT=PLANTS.entrySet().stream().filter(e->e.getValue()==Plant.WHEAT)
			.findFirst().orElseThrow().getKey();
	private final ChunkAccess chunk;
	private final OutpostPlan.Site site;
	private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
	private final Direction forward;

	OutpostBuilder(ChunkAccess chunk,OutpostPlan.Site site) {
		this.chunk=chunk;
		this.site=site;
		forward=switch(site.side()) {
			case 0 -> Direction.NORTH;
			case 1 -> Direction.EAST;
			case 2 -> Direction.SOUTH;
			default -> Direction.WEST;
		};
	}

	private void put(int u,int y,int v,BlockState state) {
		int x=site.worldX(u,v), z=site.worldZ(u,v);
		if ((x>>4)==chunk.getPos().x() && (z>>4)==chunk.getPos().z())
			chunk.setBlockState(pos.set(x,site.y()+y,z),state);
	}

	private void box(int u,int y,int v,int a,int b,int c,Block block) {
		var state=block.defaultBlockState();
		for (int i=u;i<=a;i++) for (int j=v;j<=c;j++) for (int h=y;h<=b;h++) put(i,h,j,state);
	}

	private void prop(Fixture piece,int u,int v,int turn) {
		FurnitureBlock.place(this::put,site.side(),piece,u,1,v,turn);
	}

	void build() {
		switch (site.kind()) {
			case GARAGE -> garage();
			case FARM -> farm();
			case LODGE -> lodge();
			case RELAY -> relay();
		}
	}

	// The short sides have solid corners. Two windows flank the entrance,
	// the rear exit is offset to leave a clear route around the central screen.
	private void hut(int x,int z,int w,int d,Block wall,Block post,String roof) {
		box(x-w,0,z-d,x+w,0,z+d,site.kind()==OutpostPlan.Kind.LODGE?WOOD:CONCRETE);
		for (int u=-w;u<=w;u++) for (int v=-d;v<=d;v++) {
			boolean end=Math.abs(v)==d, side=Math.abs(u)==w;
			if (!end && !side) continue;
			boolean door=v==-d && Math.abs(u)<=1 || v==d && (u==2 || u==3);
			boolean glass=end ? v==-d && (Math.abs(u)==w-2 || Math.abs(u)==w-1)
					: v==0 || v==1;
			for (int y=door?4:1;y<=4;y++) {
				if (glass && (y==2 || y==3)) put(x+u,y,z+v,window(end?forward:forward.getClockWise()));
				else put(x+u,y,z+v,(end && side || y==4 ? post : y==1 ? STONE : wall).defaultBlockState());
			}
		}
		box(x-2,1,z,x,4,z,wall);
		if (site.kind()==OutpostPlan.Kind.RELAY) {
			for (int i=1;i<=4;i++) prop(RACK,x-w+i,z+d-1,2);
			prop(DESK,x+3,z-2,0);
			prop(OFFICE_CHAIR,x+3,z-1,2);
			prop(FILING_CABINET,x+4,z-2,0);
			prop(LOCKER,x-w+1,z-2,3);
			prop(WORKBENCH,x+w-1,z+2,1);
		} else {
			prop(SINK,x-w+1,z-2,3);
			prop(STOVE,x-w+1,z-1,3);
			prop(KITCHEN_UNIT,x-w+1,z,3);
			prop(FRIDGE,x-w+1,z+1,3);
			prop(TABLE,x+3,z-1,0);
			prop(CHAIR,x+2,z-1,3);
			prop(CHAIR,x+4,z-1,1);
			prop(BED,x-w+1,z+d-1,2);
			prop(NIGHTSTAND,x-w+2,z+d-1,2);
			prop(WARDROBE,x-1,z+d-1,2);
			prop(SOFA,x+w-1,z+2,1);
			prop(COFFEE_TABLE,x+w-3,z+2,1);
		}
		if (roof==null) {
			box(x-w-1,5,z-d-1,x+w+1,5,z+d+1,SLAB);
			return;
		}
		for (int u=-w-1;u<=w+1;u++) {
			int rise=w+1-Math.abs(u), top=5+rise/2;
			for (int v=-d-1;v<=d+1;v++) {
				if (Math.abs(v)==d) box(x+u,5,z+v,x+u,top-1,z+v,wall);
				put(x+u,top,z+v,RoofPanelBlock.panel(roof,site.side(),u,rise,true,Math.abs(v)>d));
			}
		}
	}

	private void lodge() {
		hut(0,2,8,6,BRICK,CONCRETE,(site.salt()&1)==0?"cedar_roof":"slate_roof");
		box(-8,0,-7,8,0,-5,WOOD);
		box(-8,4,-7,8,4,-5,TIMBERS.getFirst().slab());
		for (int u : new int[]{-8,-3,3,8}) box(u,1,-7,u,3,-7,PINE_LOG);
		for (int s:new int[]{-1,1}) {
			prop(CHAIR,s*4,-6,2);
			prop(COFFEE_TABLE,s*5,-6,0);
			prop(CHAIR,s*6,-6,2);
		}
		box(-3,1,5,-2,9,5,BRICK);
		box(-11,1,-1,-10,2,4,STONE);
		box(10,1,-6,11,1,-2,PINE_LOG);
		box(10,2,-5,11,2,-3,PINE_LOG);
	}

	private void farm() {
		hut(-5,3,6,5,finish("half_timber").block(),PINE_LOG,"barrel_roof");
		box(-5,0,-5,0,0,-3,SOIL);
		// Open-front equipment shed with a second way out next to the rear posts.
		box(5,0,1,12,0,9,SOIL);
		for (int u : new int[]{5,12}) for (int v : new int[]{1,5,9})
			box(u,1,v,u,4,v,PINE_LOG);
		box(12,1,2,12,3,8,WOOD);
		box(6,1,9,9,4,9,WOOD);
		box(4,5,0,13,5,10,finish("iron_roof").slab());
		prop(WORKBENCH,11,4,1);
		prop(TOOL_CART,11,5,1);
		for (int i=6;i<=8;i++) prop(RACK,i,8,2);
		for (int u=3;u<=12;u++) for (int v=-10;v<=-3;v++) {
			box(u,0,v,u,0,v,DRY_GRASS);
			if (u%3!=0 && random(site.salt(),u,v)>.22) put(u,1,v,WHEAT.defaultBlockState());
		}
		box(-12,1,-8,-8,2,-8,STONE);
		box(-7,1,-8,-3,1,-8,STONE);
	}

	private void relay() {
		hut(-5,3,6,5,finish("cinder_blocks").block(),OLIVE_STEEL,null);
		box(-5,0,-5,0,0,-3,CONCRETE);
		box(4,0,-1,12,0,7,CONCRETE);
		for (int u : new int[]{6,10}) for (int v : new int[]{1,5}) pillar(u,v,7);
		box(6,8,1,10,8,5,OLIVE_STEEL);
		for (int y=9;y<=21;y++) box(8,y,3,8,y,3,y%6<3?RED_PANEL:CONCRETE);
		for (int y : new int[]{12,17}) {
			box(6,y,3,10,y,3,RUSTED_STEEL);
			box(6,y,3,6,y+2,3,VENT_GRILLE);
			box(10,y,3,10,y+2,3,VENT_GRILLE);
		}
		box(5,1,-7,10,2,-5,VENT_GRILLE);
		box(5,3,-7,10,3,-5,SLAB);
		for (int u=-10;u<=-4;u++)
			put(u,1,-8,HAZARD_BARRIER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING,forward));
	}

	private void pillar(int u,int v,int height) {
		for (int h=1;h<=height;h++) {
			put(u,h,v,RoadPropBlock.pillar(h,height));
		}
	}

	private void garage() {
		box(-12,0,-10,12,0,9,CRACKED_ASPHALT);
		box(-10,0,-3,10,0,8,CONCRETE);
		for (int u : new int[]{-10,0,10}) pillar(u,-3,4);
		for (int u : new int[]{-10,10}) box(u,1,-2,u,5,7,BRICK);
		box(-10,1,8,3,5,8,BRICK);
		box(7,1,8,10,5,8,BRICK);
		box(4,4,8,6,5,8,BRICK);
		box(-10,5,-3,10,5,-3,RED_PANEL);
		box(-11,6,-5,11,6,9,finish("iron_roof").slab());
		for (int i=1;i<=4;i++) prop(LOCKER,0,i,3);
		for (int u=-9;u<=-5;u++) prop(WORKBENCH,u,7,2);
		prop(TOOL_CART,-8,4,3);
		for (int u : new int[]{-7,-3}) box(u,1,0,u,3,0,RED_PANEL);
		for (int i=2;i<=4;i++) prop(RACK,9,i,1);
		prop(TOOL_CART,7,5,1);
		for (int u : new int[]{-9,9}) {
			pillar(u,-8,4);
			box(u-1,5,-9,u+1,5,-4,RED_PANEL);
		}
		box(-10,5,-9,10,5,-8,RED_PANEL);
		for (int s:new int[]{-1,1}) prop(PUMP,s*7,-8,2);
	}
}
