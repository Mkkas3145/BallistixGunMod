package com.ballistic.client.render;

import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.function.Predicate;

/** Project the grain in the pillar's frame, including across chunk and negative coordinate boundaries. */
public final class TimberModel extends WrapperBlockStateModel {
	private static final Direction[] FACES = Direction.values();
	private final BlockStateModelPart part;
	private final ModBlocks.Timber bark;
	private final Frame[] frames = new Frame[6];
	private final int bevel;

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			var state = ctx.state();
			for (var timber : ModBlocks.TIMBERS) {
				boolean bark = state.is(timber.log()) || state.is(timber.wood());
				boolean pillar = bark || state.is(timber.strippedLog()) || state.is(timber.strippedWood());
				if (!pillar && !state.is(timber.planks())) continue;
				var parts = new ArrayList<BlockStateModelPart>();
				model.collectParts(RandomSource.create(0), parts);
				if (parts.size() != 1) break;
				Direction growth = pillar ? switch (state.getValue(RotatedPillarBlock.AXIS)) {
					case X -> Direction.EAST;
					case Y -> Direction.UP;
					case Z -> Direction.NORTH;
				} : Direction.UP;
				return new TimberModel(model, parts.getFirst(), growth, bark ? timber : null);
			}
			return model;
		}));
	}

	private TimberModel(BlockStateModel model, BlockStateModelPart part, Direction growth, ModBlocks.Timber bark) {
		super(model);
		this.part = part;
		this.bark = bark;
		float margin = 1;
		for (Direction face : FACES) {
			boolean end = face.getAxis() == growth.getAxis();
			Direction up = !end ? growth : switch (face) {
				case UP -> Direction.NORTH;
				case DOWN -> Direction.SOUTH;
				default -> Direction.UP;
			};
			Direction right = Direction.getNearest(up.getStep().cross(face.getStep()), Direction.EAST);
			frames[face.ordinal()] = new Frame(face, right, up.getOpposite(), end);
			// Measure the bevel from the baked side profile once per model, in texels.
			if (bark != null && !end) {
				for (var q : part.getQuads(face)) {
					for (int i = 0; i < 4; i++) {
						float x = q.position(i).get(right.getAxis().ordinal());
						margin = Math.min(margin, Math.min(x, 1-x));
					}
				}
			}
		}
		bevel = margin < .5f ? Math.round(32*margin) : 0;
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	private static int bit(Direction d) {
		return 1 << d.ordinal();
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		int joins = 0, matchingEnds = 0;
		if (bark != null) {
			for (Direction face : FACES) {
				var neighbor = level.getBlockState(pos.relative(face));
				if (neighbor.is(bark.log()) || neighbor.is(bark.wood())) {
					if (!frames[face.ordinal()].end) joins |= bit(face);
					else if (neighbor.getValue(RotatedPillarBlock.AXIS) == face.getAxis()) matchingEnds |= bit(face);
				} else if (neighbor.is(bark.strippedLog()) || neighbor.is(bark.strippedWood())) {
					joins |= bit(face);
				}
			}
		}
		for (Frame frame : frames) {
			Direction face = frame.face;
			if (cullTest.test(face)) continue;
			var quads = part.getQuads(face);
			if ((matchingEnds & bit(face)) == 0) {
				for (var q : quads) frame.emit(out, pos, q, face);
			}
			if (joins != 0 && bevel > 0 && !quads.isEmpty())
				frame.join(out, pos, quads.getFirst(), joins, bevel);
		}
		for (var q : part.getQuads(null)) frames[q.direction().ordinal()].emit(out, pos, q, null);
	}

	private record Frame(Direction face, Direction right, Direction down, boolean end) {
		void emit(QuadEmitter out, BlockPos pos, BakedQuad q, Direction cull) {
			out.fromBakedQuad(q).cullFace(cull).nominalFace(face);
			texture(out, pos, q);
			out.emit();
		}

		// Use the actual vertex, not the rotation or UV range of a particular model variant.
		private void texture(QuadEmitter out, BlockPos pos, BakedQuad q) {
			var sprite = q.materialInfo().sprite();
			if (sprite.contents().width() != 128 || sprite.contents().height() != 128) return;
			int u = pos.get(right.getAxis()) * right.getAxisDirection().getStep() & 3;
			int v = pos.get(down.getAxis()) * down.getAxisDirection().getStep() & 3;
			for (int i=0; i<4; i++) {
				float x = out.posByIndex(i, right.getAxis().ordinal());
				float y = out.posByIndex(i, down.getAxis().ordinal());
				if (right.getAxisDirection() == Direction.AxisDirection.NEGATIVE) x = 1-x;
				if (down.getAxisDirection() == Direction.AxisDirection.NEGATIVE) y = 1-y;
				out.uv(i, sprite.getU((u+x)*.25f), sprite.getV((v+y)*.25f));
			}
		}

		// Complete only the stepped corners in contact with another timber. End patches
		// also close the ledge where a beam joins just one block of a longer post.
		void join(QuadEmitter out, BlockPos pos, BakedQuad source, int joins, int width) {
			for (int x=0; x<2; x++) {
				int side = bit(x == 0 ? right.getOpposite() : right);
				if (!end) {
					if ((joins & (side | bit(face))) != 0)
						patch(out, pos, source, x*(32-width), 0, width, 32);
				} else {
					for (int y=0; y<2; y++) {
						int edge = bit(y == 0 ? down.getOpposite() : down);
						if ((joins & (side | edge)) == 0) continue;
						for (int i=0; i<width; i++)
							patch(out, pos, source, x*(32-width+i), y==0 ? i : 31-i, width-i, 1);
					}
				}
			}
		}

		private void patch(QuadEmitter out, BlockPos pos, BakedQuad source, int x, int y, int w, int h) {
			out.fromBakedQuad(source).cullFace(face).nominalFace(face);
			var sprite = source.materialInfo().sprite();
			for (int i=0; i<4; i++) {
				float u = (x + (i >= 2 ? w : 0))/32f;
				float v = (y + (i == 1 || i == 2 ? h : 0))/32f;
				float a = u-.5f, b = v-.5f;
				out.pos(i, .5f + .5f*face.getStepX() + a*right.getStepX() + b*down.getStepX(),
						.5f + .5f*face.getStepY() + a*right.getStepY() + b*down.getStepY(),
						.5f + .5f*face.getStepZ() + a*right.getStepZ() + b*down.getStepZ());
				out.uv(i,sprite.getU(u),sprite.getV(v));
			}
			texture(out, pos, source);
			out.emit();
		}
	}
}
