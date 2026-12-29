package com.ballistic.client.render;

import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.function.Predicate;

/** Select a 32px patch of a four-block sheet and join the recessed mortar along solid edges. */
public final class TileModel extends WrapperBlockStateModel {
	private static final Direction[] FACES = Direction.values();
	private final BlockStateModelPart part;

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			if (!ModBlocks.TILES.contains(ctx.state().getBlock())) return model;
			var parts = new ArrayList<BlockStateModelPart>();
			model.collectParts(RandomSource.create(0), parts);
			if (parts.size() != 1 || !parts.getFirst().getQuads(null).isEmpty()) return model;
			return new TileModel(model, parts.getFirst());
		}));
	}

	private TileModel(BlockStateModel model, BlockStateModelPart part) {
		super(model);
		this.part = part;
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		int hidden = 0, joints = 0;
		for (Direction face : FACES) {
			int bit = 1 << face.ordinal();
			if (cullTest.test(face)) hidden |= bit;
			else if (ModBlocks.TILES.contains(level.getBlockState(pos.relative(face)).getBlock())) joints |= bit;
		}
		// Touching tiles share a plane of mortar. Keep that backing at inside
		// corners, where the two recessed surfaces would otherwise leave a pinhole.
		int flush = hidden | joints;
		for (Direction face : FACES) {
			int bit = 1 << face.ordinal();
			if ((hidden & bit) != 0) continue;
			boolean joint = (joints & bit) != 0;
			// Follow the model's face UV axes. Returns use the same patch as their tile.
			int u = switch (face) {
				case WEST -> pos.getZ();
				case EAST -> -pos.getZ();
				case NORTH -> -pos.getX();
				default -> pos.getX();
			};
			int v = switch (face) {
				case UP -> pos.getZ();
				case DOWN -> -pos.getZ();
				default -> -pos.getY();
			};
			for (var q : part.getQuads(face)) {
				var sprite = q.materialInfo().sprite();
				boolean panel = sprite.contents().width() == 128 && sprite.contents().height() == 128;
				if (joint && panel) continue;
				out.fromBakedQuad(q).cullFace(face).nominalFace(q.direction());
				if (panel) {
					float du = (sprite.getU1() - sprite.getU0()) * (u & 3) * .25f;
					float dv = (sprite.getV1() - sprite.getV0()) * (v & 3) * .25f;
					for (int i = 0; i < 4; i++) {
						long uv = q.packedUV(i);
						out.uv(i, UVPair.unpackU(uv) + du, UVPair.unpackV(uv) + dv);
					}
				} else if (flush != 0 && q.direction() == face) {
					// Exposed corners meet at the inset. At a shared edge extend only the
					// mortar to the boundary, leaving exactly half a joint on either side.
					for (int i = 0; i < 4; i++) {
						var p = q.position(i);
						float x = !joint && face.getStepX() != 0 ? p.x() : edge(p.x(), flush, Direction.WEST, Direction.EAST);
						float y = !joint && face.getStepY() != 0 ? p.y() : edge(p.y(), flush, Direction.DOWN, Direction.UP);
						float z = !joint && face.getStepZ() != 0 ? p.z() : edge(p.z(), flush, Direction.NORTH, Direction.SOUTH);
						out.pos(i, x, y, z);
					}
				}
				out.emit();
			}
		}
	}

	private static float edge(float coord, int hidden, Direction low, Direction high) {
		Direction side = coord < .5f ? low : high;
		return (hidden & 1 << side.ordinal()) == 0 ? coord : (coord < .5f ? 0f : 1f);
	}
}
