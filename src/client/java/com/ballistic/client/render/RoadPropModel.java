package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModBlocks;
import com.ballistic.HelicopterBlock;
import com.ballistic.FurnitureBlock;
import com.ballistic.Fixture;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import com.ballistic.RoadPropBlock;
import com.ballistic.RoadVehicle;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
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

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Static meshes are clipped to unit cells offline, then baked into ordinary solid chunk geometry. */
public final class RoadPropModel extends WrapperBlockStateModel {
	private record Face(int color, float[] vertices) {}
	private final Face[] faces;

	public static void init() {
		register("road_props",RoadVehicle.CELL_COUNT,ModBlocks.ROAD_PROP);
		register("helicopter",HelicopterBlock.COUNT,ModBlocks.HELICOPTER);
		register("wheelchair",1,ModBlocks.FURNITURE);
	}

	private static void register(String mesh,int size,Block target) {
		PreparableModelLoadingPlugin.<Face[][]>register((state, executor) -> CompletableFuture.supplyAsync(() -> {
			try (var in = new DataInputStream(new BufferedInputStream(
					state.resourceManager().open(Ballistic.id("relief/"+mesh+".bin"))))) {
				Face[][] cells = new Face[size][];
				for (int i=0;i<cells.length;i++) {
					int count=in.readUnsignedShort();
					if (count==0 || count>4096) throw new IOException("Invalid road mesh size");
					cells[i]=new Face[count];
					for (int j=0;j<count;j++) {
						int color=in.readInt();
						float[] vertices=new float[20];
						for (int k=0;k<20;k++) vertices[k]=in.readFloat();
						cells[i][j]=new Face(color,vertices);
					}
				}
				return cells;
			} catch (IOException e) {
				Ballistic.LOGGER.warn("Missing mesh "+mesh,e);
				return null;
			}
		}, executor), (cells, context) -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			var state=ctx.state();
			if (cells==null || !state.is(target)) return model;
			int part,turn=0;
			String name="road_prop";
			if (target==ModBlocks.FURNITURE) {
				if (state.getValue(FurnitureBlock.PART)!=Fixture.WHEELCHAIR) return model;
				part=0;
				turn=switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
					case WEST -> 1;
					case NORTH -> 2;
					case EAST -> 3;
					default -> 0;
				};
			} else if (target==ModBlocks.HELICOPTER) {
				part=state.getValue(HelicopterBlock.CELL);
			} else {
				part=state.getValue(RoadPropBlock.PART);
				name=RoadVehicle.texture(part);
				if (state.getValue(RoadPropBlock.REVERSE)) turn=2;
				if (state.getValue(RoadPropBlock.ALONG_Z) && (part<16 || part>RoadPropBlock.HEAD)) turn++;
			}
			String texture=name;
			var sprite=ctx.baker().materials().get(new Material(Ballistic.id("block/"+texture)),()->texture).sprite();
			return new RoadPropModel(model,cells[part],sprite,turn>=2,(turn&1)!=0);
		}));
	}

	private RoadPropModel(BlockStateModel model, Face[] source, TextureAtlasSprite sprite, boolean reverse, boolean alongZ) {
		super(model);
		faces=new Face[source.length];
		for (int i=0;i<faces.length;i++) {
			var v=source[i].vertices.clone();
			for (int n=0;n<20;n+=5) {
				if (reverse) {
					v[n]=1-v[n];
					v[n+2]=1-v[n+2];
				}
				if (alongZ) {
					float x=v[n];
					v[n]=1-v[n+2];
					v[n+2]=x;
				}
				v[n+3]=sprite.getU(v[n+3]);
				v[n+4]=sprite.getV(v[n+4]);
			}
			faces[i]=new Face(source[i].color,v);
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return state;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		if (state.is(ModBlocks.FURNITURE)) wrapped.emitQuads(out,level,pos,state,random,cullTest);
		for (Face face:faces) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID);
			var v=face.vertices;
			for (int i=0;i<4;i++) {
				int n=i*5;
				out.pos(i,v[n],v[n+1],v[n+2]).uv(i,v[n+3],v[n+4]).color(i,face.color);
			}
			out.emit();
		}
	}
}
