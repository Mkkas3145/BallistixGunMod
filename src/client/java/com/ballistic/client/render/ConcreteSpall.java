package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModBlocks;
import com.ballistic.RuinDetailBlock;
import com.ballistic.world.Reclamation;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.RandomSupport;

import java.util.IdentityHashMap;
import java.util.Map;

/** Recess the original facade and let the concrete itself hide the embedded steel. */
final class ConcreteSpall {
	private final Map<Block,TextureAtlasSprite> skins = new IdentityHashMap<>();
	private final TextureAtlasSprite aggregate, steel;
	private static final int N=8, STRIDE=N+1;
	private static final float THRESHOLD=.545f, FRAY=.097f;
	private static final ThreadLocal<Patch> PATCH = ThreadLocal.withInitial(Patch::new);

	ConcreteSpall(ModelBaker baker) {
		for (var set : ModBlocks.BUILDINGS) {
			switch (set.id()) {
				case "fair_concrete", "board_concrete", "white_stucco" ->
						skins.put(set.block(),sprite(baker,"building/"+set.id()));
			}
		}
		aggregate=sprite(baker,"building/pebble_wash");
		steel=sprite(baker,"rusted_steel");
	}

	private static TextureAtlasSprite sprite(ModelBaker baker,String name) {
		return baker.materials().get(new Material(Ballistic.id("block/"+name)),()->name).sprite();
	}

	static boolean legacy(BlockState state) {
		return state.is(ModBlocks.RUIN_DETAIL) && state.getValue(RuinDetailBlock.KIND)==RuinDetailBlock.Kind.SPALL;
	}

	private TextureAtlasSprite skin(BlockState state) {
		return skins.get(legacy(state)?ModBlocks.CONCRETE:state.getBlock());
	}

	private static boolean exposed(BlockAndTintGetter level,BlockPos at) {
		var state=level.getBlockState(at);
		return (state.isAir() || state.is(ModBlocks.WILD_GRASS) || state.is(ModBlocks.TALL_WILD_GRASS)
				|| ModBlocks.PLANTS.containsKey(state.getBlock())) && level.getBrightness(LightLayer.SKY,at)>=7;
	}

	private boolean joins(BlockAndTintGetter level,BlockPos pos,Direction side) {
		return skin(level.getBlockState(pos))!=null && exposed(level,pos.relative(side));
	}

	private static long seed(BlockPos pos,Direction side) {
		int plane=pos.getX()*side.getStepX()+pos.getZ()*side.getStepZ();
		return RandomSupport.mixStafford13(0x5ca11L+plane*31L+side.ordinal());
	}

	private static int across(BlockPos pos,Direction side) {
		return pos.getX()*side.getStepZ()-pos.getZ()*side.getStepX();
	}

	// At a projecting corner the adjacent face belongs to this same block.
	// Only carry that turn vertically while the next course has the same profile.
	private int edges(BlockAndTintGetter level,BlockPos pos,Direction side,Direction right,int turns) {
		var l=pos.relative(right.getOpposite());
		var r=pos.relative(right);
		int mask=turns | (joins(level,l,side)?1:0) | (joins(level,r,side)?2:0)
				| (joins(level,pos.below(),side)?4:0) | (joins(level,pos.above(),side)?8:0);
		if ((mask&5)==5 && ((turns&1)!=0?exposed(level,l.below()):joins(level,l.below(),side))) mask|=16;
		if ((mask&6)==6 && ((turns&2)!=0?exposed(level,r.below()):joins(level,r.below(),side))) mask|=32;
		if ((mask&9)==9 && ((turns&1)!=0?exposed(level,l.above()):joins(level,l.above(),side))) mask|=64;
		if ((mask&10)==10 && ((turns&2)!=0?exposed(level,r.above()):joins(level,r.above(),side))) mask|=128;
		return mask;
	}

	boolean emit(QuadEmitter out,BlockAndTintGetter level,BlockPos pos,BlockState state,Direction side) {
		var skin=skin(state);
		if (skin==null) return false;
		var front=pos.relative(side);
		if (!exposed(level,front)) return false;
		Direction right=BuildingModel.uAxis(side,Direction.NORTH);
		int turns=(exposed(level,pos.relative(right.getOpposite()))?1:0)
				| (exposed(level,pos.relative(right))?2:0);
		long seed=seed(pos,side);
		int u=across(pos,side), y=pos.getY();
		var p=PATCH.get();
		boolean damaged=p.sample(seed,u,y);
		if (!damaged && turns==0) return false;
		int mask=edges(level,pos,side,right,turns);
		if ((turns&1)!=0) damaged|=p.turn(pos,seed,right.getOpposite(),0,mask);
		if ((turns&2)!=0) damaged|=p.turn(pos,seed,right,2,mask);
		if (!damaged || !p.carve(seed,u,y,mask,turns)) return false;
		int light=LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK,front),level.getBrightness(LightLayer.SKY,front));
		p.draw(out,pos,side,right,light,skin,aggregate);
		p.bars(out,side,light,steel,seed,u,y,turns);
		return true;
	}

	// Old saves contain an empty model where a full concrete block should stand.
	void intact(QuadEmitter out,BlockPos pos,Direction side) {
		var skin=skins.get(ModBlocks.CONCRETE);
		Direction u=BuildingModel.uAxis(side,Direction.NORTH), v=BuildingModel.vAxis(side,Direction.NORTH);
		out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID).square(side,0,0,1,1,0);
		for (int i=0;i<4;i++)
			out.uv(i,skin.getU(BuildingModel.uv(skin,pos,u,out.posByIndex(i,u.getAxis().ordinal()))),
					skin.getV(BuildingModel.uv(skin,pos,v,out.posByIndex(i,v.getAxis().ordinal())))).color(i,0xffffffff);
		out.emit();
	}

	private static final class Patch {
		private final float[] field=new float[9];
		private final long[] corners=new long[2];
		private final float[] profile=new float[6];
		private final float[] depth=new float[STRIDE*STRIDE], x=new float[depth.length], y=new float[depth.length];

		boolean sample(long seed,int u,int h) {
			float max=-2;
			for (int j=0;j<9;j++) {
				field[j]=(float)Reclamation.spall(seed,u+(j%3)*.5,h+(j/3)*.5);
				max=Math.max(max,field[j]);
			}
			return max>THRESHOLD-FRAY;
		}

		// The right end of one wall is the left end of the other. Take the
		// stronger erosion sample at their common edge, then fade it into each
		// wall's own field over half a block. Neither face depends on draw order.
		boolean turn(BlockPos pos,long seed,Direction other,int col,int mask) {
			long adjacent=seed(pos,other);
			corners[col/2]=seed^adjacent;
			int u=across(pos,other)+(col==0?1:0);
			boolean damaged=false;
			for (int row=0;row<3;row++) {
				int index=col/2*3+row;
				if (!connected(col*4,row*4,mask)) {
					profile[index]=0;
					continue;
				}
				int k=col+row*3;
				float sample=(float)Reclamation.spall(adjacent,u,pos.getY()+row*.5);
				profile[index]=field[k]=Math.max(field[k],sample);
				// Carry a deep break past the lip even if the return was pristine.
				int middle=row*3+1;
				field[middle]=Math.max(field[middle],field[k]-.26f);
				damaged|=field[k]>THRESHOLD-FRAY;
			}
			return damaged;
		}

		private static boolean connected(int i,int j,int mask) {
			int a=i==0?1:i==N?2:0, b=j==0?4:j==N?8:0;
			if (a!=0 && b!=0) return (mask&(a<<(b==4?4:6)))!=0;
			return ((a|b)&~mask)==0;
		}

		boolean carve(long seed,int u,int h,int mask,int turns) {
			boolean changed=false;
			for (int j=0;j<=N;j++) for (int i=0;i<=N;i++) {
				int n=j*STRIDE+i;
				x[n]=i/(float)N;
				y[n]=j/(float)N;
				depth[n]=0;
				if (!connected(i,j,mask)) continue;
				int col=Math.min(i/4,1),row=Math.min(j/4,1),k=row*3+col;
				float a=i*.25f-col,b=j*.25f-row;
				float value=(field[k]*(1-a)+field[k+1]*a)*(1-b)+(field[k+3]*(1-a)+field[k+4]*a)*b;
				boolean left=i==0 && (turns&1)!=0, right=i==N && (turns&2)!=0;
				if (left || right) {
					int base=(left?0:3)+row;
					value=profile[base]*(1-b)+profile[base+1]*b;
				}
				if (value<=THRESHOLD-FRAY) continue;
				long column=left?corners[0]:right?corners[1]:
						seed+((long)(u*N+i)<<32);
				long bits=RandomSupport.mixStafford13(column+(h*N+j));
				float d=value-THRESHOLD+((bits&255)-128)*(FRAY/128);
				if (d<=0) continue;
				changed=true;
				depth[n]=Math.min(.17f,d*d*4.6f)+((bits>>>8)&15)*.0009f;
				// Keep the two projections bit-identical after the 90 degree turn.
				if (left || right) depth[n]=Math.round(depth[n]*65536f)/65536f;
				if (i!=0 && i!=N) x[n]+=(((bits>>>12)&255)-128)*.00023f;
				if (j!=0 && j!=N) y[n]+=(((bits>>>20)&255)-128)*.00023f;
			}
			if (changed && turns!=0) for (int j=0;j<=N;j++) {
				if ((turns&1)!=0 && connected(0,j,mask)) miter(j*STRIDE,1);
				if ((turns&2)!=0 && connected(N,j,mask)) miter(j*STRIDE+N,-1);
			}
			return changed;
		}

		// Recess both coordinates of the shared vertex. Compress the adjacent
		// strip so its first row never folds back through the perpendicular face.
		private void miter(int edge,int step) {
			x[edge]=step>0?depth[edge]:1-depth[edge];
			float inset=Math.max(depth[edge],depth[edge+step]);
			for (int i=1;i<N/2;i++) {
				int k=edge+i*step;
				x[k]+=(1-2*x[k])*inset;
			}
		}

		private boolean flat(int n) {
			return depth[n]+depth[n+1]+depth[n+STRIDE]+depth[n+STRIDE+1]==0;
		}

		void draw(QuadEmitter out,BlockPos pos,Direction side,Direction right,int light,
				TextureAtlasSprite skin,TextureAtlasSprite aggregate) {
			for (int j=0;j<N;j++) for (int i=0;i<N;) {
				int n=j*STRIDE+i, end=++i;
				if (flat(n)) while (end<N && flat(j*STRIDE+end)) end++;
				int m=j*STRIDE+end;
				float mean=(depth[n]+depth[m]+depth[m+STRIDE]+depth[n+STRIDE])*.25f;
				boolean broken=mean>.064f;
				var sprite=broken?aggregate:skin;
				start(out,side,light);
				for (int v=0;v<4;v++) {
					int k=(v==1 || v==2?m:n)+(v>=2?STRIDE:0);
					point(out,side,v,x[k],y[k],depth[k]);
					float s=BuildingModel.uv(sprite,pos,right,out.posByIndex(v,right.getAxis().ordinal()));
					float t=BuildingModel.uv(sprite,pos,Direction.DOWN,y[k]);
					int shade=broken?Math.clamp((int)(245-depth[k]*515),125,222):
							Math.clamp((int)(255-depth[k]*570),135,255);
					// A thin oxide stain on the fractured lip fades into the original finish.
					int rust=broken?0:(int)(Math.min(1,depth[k]*12)*Math.min(1,mean*24)*36);
					out.uv(v,sprite.getU(s),sprite.getV(t)).color(v,0xff000000|shade*0x010101-rust*0x0102);
				}
				out.emit();
				i=end;
			}
		}

		private static void start(QuadEmitter out,Direction side,int light) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID)
					.shadeDirectionOverride(side).ambientOcclusion(TriState.FALSE).lightmap(light,light,light,light);
		}

		private static void point(QuadEmitter out,Direction side,int v,float u,float h,float d) {
			int nx=side.getStepX(),nz=side.getStepZ();
			out.pos(v,.5f+nx*(.5f-d)+nz*(u-.5f),h,.5f+nz*(.5f-d)-nx*(u-.5f));
		}

		// Each wall supplies two sides of a single square corner rod. This
		// keeps the return solid even when viewed almost parallel to the wall.
		private void cornerBar(QuadEmitter out,Direction side,int light,TextureAtlasSprite steel,int edge) {
			boolean visible=false;
			for (int j=0;j<=N;j++) if (depth[j*STRIDE+edge]>.025f) visible=true;
			if (!visible) return;
			for (int back=0;back<2;back++) {
				start(out,side,light);
				for (int v=0;v<4;v++) {
					boolean right=(v==1 || v==2) != (back==1);
					float offset=right?.09f:.044f;
					float u=edge==0?offset:right?.956f:.91f;
					float h=v>=2?1:0;
					point(out,side,v,u,h,back==0?.044f:.09f);
					out.uv(v,steel.getU(offset),steel.getV(1-h)).color(v,back==0?0xffffc088:0xff8c5639);
				}
				out.emit();
			}
		}

		// Two staggered layers of steel. A bar's pitch, bend and oxidation are
		// indexed along the entire wall, independently of the underlying blocks.
		void bars(QuadEmitter out,Direction side,int light,TextureAtlasSprite steel,long seed,int u,int h,int turns) {
			if ((turns&1)!=0) cornerBar(out,side,light,steel,0);
			if ((turns&2)!=0) cornerBar(out,side,light,steel,N);
			for (int axis=0;axis<2;axis++) {
				boolean vertical=axis==0;
				int across=vertical?u:h, along=vertical?h:u;
				int pitch=vertical?3:5;
				float radius=vertical?.023f:.016f, inset=vertical?.052f:.09f;
				// Ties follow a common elevation around every corner.
				int phase=vertical?(int)seed:2;
				for (int line=Math.floorMod(phase-across*N,pitch);line<N;line+=pitch) {
					float center=(line+.5f)/N;
					if (vertical && ((turns&1)!=0 && center<.21f || (turns&2)!=0 && center>.79f)) continue;
					long key=RandomSupport.mixStafford13(seed+31L*(across*N+line)+axis);
					for (int part=0;part<2;part++) {
						int from=part*4;
						boolean visible=false;
						for (int i=Math.max(0,line-1);i<=Math.min(N,line+2);i++)
							for (int j=Math.max(0,from-1);j<=Math.min(N,from+5);j++)
								if (depth[vertical?j*STRIDE+i:i*STRIDE+j]>inset-radius-.01f) visible=true;
						if (!visible) continue;
						long a=RandomSupport.mixStafford13(key+2L*along+part);
						long b=RandomSupport.mixStafford13(key+2L*along+part+1);
						for (int face=0;face<3;face++) {
							start(out,side,light);
							for (int v=0;v<4;v++) {
								boolean right=v==1 || v==2, top=v>=2;
								int step=(vertical?top:right)?1:0;
								int edge=face+((vertical?right:top)?1:0);
								long bits=step==0?a:b;
								float t=(part+step)*.5f;
								boolean bend=!vertical && (t==0 && (turns&1)!=0 || t==1 && (turns&2)!=0);
								float offset=center+(bend?0:((bits&255)-128)*.00014f);
								float cross=offset+radius*(edge==0?-1:edge==1?-.62f:edge==2?.62f:1);
								float d=inset+radius*(edge==0 || edge==3?1:-1)+(bend?0:(((bits>>>8)&255)-128)*.00007f);
								// Each half of a tie ends on the same diagonal as the wall.
								if (bend) {
									d=Math.round(d*65536f)/65536f;
									t=t==0?d:1-d;
								}
								point(out,side,v,vertical?cross:t,vertical?t:cross,d);
								float tex=((key>>>12)&15)*.05f;
								int tint=face==1?0xffffc088:face==0?0xff8c5639:0xffbc7953;
								out.uv(v,steel.getU(tex+edge*.033f),steel.getV(1-t)).color(v,tint);
							}
							out.emit();
						}
					}
				}
			}
		}
	}
}
