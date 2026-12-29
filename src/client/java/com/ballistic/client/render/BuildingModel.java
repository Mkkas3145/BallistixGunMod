package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.BuildingSet;
import com.ballistic.BuildingSet.Profile;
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
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.function.Predicate;

/** World-space UVs keep stair corners, double slabs and connecting walls on the same courses. */
public final class BuildingModel extends WrapperBlockStateModel {
	private final TextureAtlasSprite sprite;
	private final Direction uphill;
	private final Rib[] ribs;

	public static void init() {
		var sets = new IdentityHashMap<Block, BuildingSet>();
		for (var set : ModBlocks.BUILDINGS) set.forEach(block -> sets.put(block, set));
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			if (ctx.state().is(ModBlocks.SIDEWALK)) {
				var mat=new Material(Ballistic.id("block/building/sidewalk"));
				return new BuildingModel(model,ctx.baker().materials().get(mat,()->"sidewalk").sprite(),ctx.state(),Profile.MASONRY);
			}
			var set = sets.get(ctx.state().getBlock());
			if (set == null) return model;
			var material = new Material(Ballistic.id("block/building/" + set.id()));
			var sprite = ctx.baker().materials().get(material, set::id).sprite();
			return new BuildingModel(model, sprite, ctx.state(), set.profile());
		}));
	}

	private BuildingModel(BlockStateModel model, TextureAtlasSprite sprite, BlockState state, Profile profile) {
		super(model);
		this.sprite = sprite;
		uphill = profile.roof() ? facing(state) : Direction.NORTH;
		ribs = profile.roof() ? roof(state, profile) : null;
	}

	static Direction facing(BlockState state) {
		return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
	}

	static Direction uAxis(Direction face, Direction uphill) {
		return switch (face) {
			case UP -> uphill.getClockWise();
			case DOWN, SOUTH -> Direction.EAST;
			case NORTH -> Direction.WEST;
			case EAST -> Direction.NORTH;
			case WEST -> Direction.SOUTH;
		};
	}

	static Direction vAxis(Direction face, Direction uphill) {
		return face == Direction.UP ? uphill.getOpposite() : face == Direction.DOWN ? Direction.NORTH : Direction.DOWN;
	}

	static float uv(TextureAtlasSprite sprite, BlockPos pos, Direction dir, float local) {
		int sign = dir.getAxisDirection().getStep();
		int tiles = Math.max(1, sprite.contents().width() / 32);
		return (Math.floorMod(pos.get(dir.getAxis()) * sign, tiles) + (sign > 0 ? local : 1-local)) / tiles;
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		out.pushTransform(q -> {
			Direction face = q.lightFace();
			Direction u = uAxis(face, uphill), v = vAxis(face, uphill);
			for (int i = 0; i < 4; i++)
				q.uv(i, sprite.getU(uv(sprite, pos, u, q.posByIndex(i, u.getAxis().ordinal()))),
						sprite.getV(uv(sprite, pos, v, q.posByIndex(i, v.getAxis().ordinal()))));
			return true;
		});
		try {
			wrapped.emitQuads(out, level, pos, state, random, cullTest);
		} finally {
			out.popTransform();
		}
		if (ribs == null) return;
		boolean covered = cullTest.test(Direction.UP) || !level.getBlockState(pos.above()).isAir();
		for (Rib rib : ribs) {
			if (!covered || rib.y < 1) rib.emit(out, pos, sprite, uphill);
		}
	}

	// Sample all four half-block quadrants once at bake time. Vanilla already resolves
	// the corners and upside-down variants. A rib ends wherever the tread height changes.
	private Rib[] roof(BlockState state, Profile profile) {
		var boxes = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
		var result = new ArrayList<Rib>();
		boolean lap = profile == Profile.LAP;
		int count = profile == Profile.SEAM ? 2 : 4;
		float width = switch (profile) {
			case PAN -> .096f;
			case SEAM -> .038f;
			case FLUTE -> .087f;
			default -> .047f;
		};
		float rise = switch (profile) {
			case PAN -> .063f;
			case SEAM -> .046f;
			case FLUTE -> .033f;
			default -> .017f;
		};
		for (int i = 0; i < count; i++) {
			float mid = (i + .5f)/count + (lap ? .07f : 0);
			float previous = 0, start = 0;
			for (int j = 0; j <= 2; j++) {
				float height = 0;
				if (j < 2) {
					float s = j * .5f + .25f;
					float u = lap ? 1-s : mid, v = lap ? mid : s;
					float x = worldX(uphill,u,v), z = worldZ(uphill,u,v);
					for (var box : boxes)
						if (x > box.minX && x < box.maxX && z > box.minZ && z < box.maxZ)
							height = Math.max(height, (float)box.maxY);
				}
				if (j > 0 && height != previous) {
					result.add(new Rib(mid, width, rise, previous, start, j*.5f, lap));
					start = j*.5f;
				}
				previous = height;
			}
		}
		return result.toArray(Rib[]::new);
	}

	private static float worldX(Direction uphill, float u, float v) {
		return .5f + (u-.5f)*uphill.getClockWise().getStepX() - (v-.5f)*uphill.getStepX();
	}

	private static float worldZ(Direction uphill, float u, float v) {
		return .5f + (u-.5f)*uphill.getClockWise().getStepZ() - (v-.5f)*uphill.getStepZ();
	}

	// Trapezoidal cover, including the two exposed ends. The base face stays intact.
	private record Rib(float center, float width, float rise, float y, float from, float to, boolean lap) {
		private static final int[][] FACES = {{0,4,5,1},{1,5,6,2},{2,6,7,3},{0,1,2,3},{7,6,5,4}};
		void emit(QuadEmitter out, BlockPos pos, TextureAtlasSprite sprite, Direction uphill) {
			Direction right = uphill.getClockWise(), down = uphill.getOpposite();
			float u = (pos.get(right.getAxis()) * right.getAxisDirection().getStep() & 3) * .25f;
			float v = (pos.get(down.getAxis()) * down.getAxisDirection().getStep() & 3) * .25f;
			for (int[] face : FACES) {
				out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID);
				for (int i = 0; i < 4; i++) {
					int k = face[i] & 3;
					boolean raised = k == 1 || k == 2;
					float a = center + (k < 2 ? -width : width) * (raised ? .41f : 1);
					float b = face[i] < 4 ? from+.0005f : to-.0005f;
					float x = worldX(uphill, lap ? 1-b : a, lap ? a : b);
					float z = worldZ(uphill, lap ? 1-b : a, lap ? a : b);
					// End caps borrow a strip of texels just inside the end.
					if (raised && (face == FACES[3] || face == FACES[4])) b += face[i] < 4 ? rise : -rise;

					out.pos(i, x, raised ? y+rise : y, z)
							.uv(i, sprite.getU(u + (lap ? 1-b : a)*.25f), sprite.getV(v + (lap ? a : b)*.25f))
							.color(i, 0xffffffff);
				}
				out.emit();
			}
		}
	}
}
