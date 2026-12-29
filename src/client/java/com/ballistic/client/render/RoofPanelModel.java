package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;
import com.ballistic.RoofPanelBlock;

/** A continuous pitched skin, with a closed fascia and a narrow raised ridge cap. */
public final class RoofPanelModel extends WrapperBlockStateModel {
	private final TextureAtlasSprite sprite;

	private RoofPanelModel(BlockStateModel model, TextureAtlasSprite sprite) {
		super(model);
		this.sprite = sprite;
	}

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			var state=ctx.state();
			if (!state.is(ModBlocks.ROOF_PANEL)) return model;
			String name=RoofPanelBlock.FINISHES.get(state.getValue(RoofPanelBlock.FINISH));
			var material=new Material(Ballistic.id("block/building/"+name));
			return new RoofPanelModel(model,ctx.baker().materials().get(material,()->name).sprite());
		}));
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		var up=BuildingModel.facing(state);
		int p=state.getValue(RoofPanelBlock.PROFILE);
		boolean lip=state.getValue(RoofPanelBlock.VERGE);
		int nx=up.getStepX(), nz=up.getStepZ();
		int u=(pos.getX()*nz-pos.getZ()*nx)&3;
		int v=(-pos.getX()*nx-pos.getZ()*nz)&3;
		boolean left=level.getBlockState(pos.relative(up.getClockWise()))!=state;
		boolean right=level.getBlockState(pos.relative(up.getCounterClockWise()))!=state;
		var below=pos.relative(up.getOpposite());
		if (p%3!=1) below=below.below();
		boolean start=!level.getBlockState(below).is(ModBlocks.ROOF_PANEL);
		var next=pos.relative(up);
		if (p<3 && p%3!=0) next=next.above();
		if (p>=3 && p%3!=1) next=next.below();
		boolean end=!level.getBlockState(next).is(ModBlocks.ROOF_PANEL);

		float[] cuts=p<3 ? SLOPE : RIDGE;
		for (int k=1;k<cuts.length;k++) {
			float a=cuts[k-1], b=cuts[k];
			float lo=RoofPanelBlock.height(p,a), hi=RoofPanelBlock.height(p,b);
			// Vertices encode across, up-slope, and top in bits 0,1,2.
			float[] y={lip?lo:0,lip?hi:0,lo+cap(p,a),hi+cap(p,b)};
			face(out,nx,nz,u,v,a,b,y,TOP,lip?0xffbdc0ba:0xffffffff);
			face(out,nx,nz,u,v,a,b,y,SOFFIT,0xff84837c);
			if (left) face(out,nx,nz,u,v,a,b,y,LEFT,0xff979791);
			if (right) face(out,nx,nz,u,v,a,b,y,RIGHT,0xff979791);
			if (k==1 && start) face(out,nx,nz,u,v,a,b,y,FRONT,0xff87877f);
			if (k==cuts.length-1) {
				if (end) face(out,nx,nz,u,v,a,b,y,BACK,0xff87877f);
				else if (!lip && p<3 && p%3!=0) {
					// Close the exposed rise under a step to the next course.
					y[3]=1;
					face(out,nx,nz,u,v,a,b,y,BACK,0xff84837c);
				}
			}
		}
	}

	private static final float[] SLOPE={0,1}, RIDGE={0,.32f,.5f,.68f,1};
	private static final int[] TOP={4,6,7,5}, SOFFIT={0,1,3,2}, LEFT={0,2,6,4},
			RIGHT={1,5,7,3}, FRONT={0,4,5,1}, BACK={2,3,7,6};

	private static float cap(int profile,float t) {
		return profile>=3 && t==.5f ? .21f : .14f;
	}

	private void face(QuadEmitter out,int nx,int nz,int u,int v,float a,float b,float[] y,int[] corners,int color) {
		out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID);
		for (int i=0;i<4;i++) {
			int c=corners[i];
			float s=c&1, t=(c&2)==0?a:b, h=y[c>>1];
			float texX=corners==LEFT || corners==RIGHT ? t : s;
			float texY=corners==TOP || corners==SOFFIT ? 1-t : 1-h*.8f;
			out.pos(i,.5f+nz*(s-.5f)+nx*(t-.5f),h,.5f-nx*(s-.5f)+nz*(t-.5f))
					.uv(i,sprite.getU((u+texX)/4),sprite.getV((v+texY)/4)).color(i,color);
		}
		out.emit();
	}
}
