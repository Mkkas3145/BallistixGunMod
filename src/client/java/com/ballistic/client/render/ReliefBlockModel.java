package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** A continuous height field on each exposed plane. See gen_relief_stone.py and gen_terrain.py. */
public final class ReliefBlockModel extends WrapperBlockStateModel {
	// Shared boundary samples occupy half of a shelf on either side of a join.
	private static final int[] EDGE = {0,4,7,11,14,18,21,25,28,32};
	private static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;
	private static final int ALL_EDGES = LEFT | RIGHT | TOP | BOTTOM;
	private static final int CELLS = EDGE.length - 1;
	private static final int PERIOD = 8, STEPS = 8, TILE = 32, PAD = 16;
	private static final int SIZE = PERIOD * STEPS, SPAN = PERIOD * TILE + 2 * PAD;
	private static final Direction[] SIDES = Direction.values();
	private static final Direction.Axis[] AXES = Direction.Axis.values();
	private final BakedQuad[] faces = new BakedQuad[6];
	private final Field field;

	private static final int SHEET = PERIOD * TILE;
	private static final float PEBBLE = -.75f / TILE; // inset is negative for a raised stone
	private static final Field FLAT = new Field(null, true);

	private static final class Field {
		final byte[] heights;
		final boolean terrain;
		final Piece[][] patches;

		Field(byte[] data, boolean terrain) {
			this.terrain = terrain;
			this.heights = data;
			this.patches = terrain && data != null ? gravelPatches(data) : null;
		}
	}

	// The mask comes from the exact same pebble field as the colour atlas.
	// Merge it once at resource load, not on every chunk rebuild.
	private record Piece(int x0, int y0, int x1, int y1, float a, float b, int seam) {}

	private static Piece[][] gravelPatches(byte[] data) {
		var patches = new Piece[PERIOD * PERIOD][];
		int[] pixels = new int[TILE + 1];
		for (int i = 0; i <= TILE; i++) pixels[i] = i;
		for (int v = 0; v < PERIOD; v++) {
			for (int u = 0; u < PERIOD; u++) {
				var pieces = new ArrayList<Piece>();
				var grid = new Grid(pixels, (x0,y0,x1,y1,a,b) -> pieces.add(new Piece(x0,y0,x1,y1,a,b,0)));
				int x = u*TILE, y = v*TILE;
				for (int j = 0; j < TILE; j++)
					for (int i = 0; i < TILE; i++)
						if (data[(y+j)*SHEET+x+i] != 0) grid.depth[j*TILE+i] = PEBBLE;
				grid.build();
				for (int edge = LEFT; edge <= BOTTOM; edge <<= 1) {
					boolean vertical = edge == LEFT || edge == RIGHT;
					boolean low = edge == LEFT || edge == TOP;
					int border = low ? 0 : TILE;
					int start = (low ? 0 : TILE-1) + (vertical ? x : y);
					int across = Math.floorMod(start + (low ? -1 : 1), SHEET);
					int previous = 0, begin = 0;
					for (int i = 0; i <= TILE; i++) {
						int at = vertical ? (y+i)*SHEET+start : start*SHEET+x+i;
						int next = vertical ? (y+i)*SHEET+across : across*SHEET+x+i;
						// A raised pixel across the seam needs a wall only on an isolated block.
						int state = i == TILE || data[at] == 0 ? 0 : data[next] == 0 ? 1 : 2;
						if (state == previous) continue;
						if (previous != 0) {
							int seam = previous == 2 ? edge : 0;
							float a = low ? 0 : PEBBLE, b = low ? PEBBLE : 0;
							pieces.add(vertical ? new Piece(border,begin,border,i,a,b,seam)
									: new Piece(begin,border,i,border,a,b,seam));
						}
						begin = i;
						previous = state;
					}
				}
				patches[v*PERIOD+u] = pieces.toArray(Piece[]::new);
			}
		}
		return patches;
	}

	public static void init() {
		register("stone", List.of(ModBlocks.RELIEF_STONE), false);
		var terrain = new ArrayList<>(ModBlocks.TERRAIN);
		terrain.add(ModBlocks.CRACKED_ASPHALT);
		register("terrain", terrain, true);
	}

	private static void register(String fieldName, List<Block> blocks, boolean terrain) {
		var models = blocks.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).withPrefix("block/"))
				.collect(Collectors.toUnmodifiableSet());
		PreparableModelLoadingPlugin.<Field>register((state, executor) -> CompletableFuture.supplyAsync(() -> {
			try (var in = state.resourceManager().open(Ballistic.id("relief/" + fieldName + ".bin"))) {
				byte[] data = in.readAllBytes();
				int expected = terrain ? SHEET * SHEET : 3 * PERIOD * SIZE * SIZE;
				if (data.length != expected) throw new IOException("Unexpected height field size");
				return new Field(data, terrain);
			} catch (IOException ex) {
				Ballistic.LOGGER.warn("Using flat {} fallback", fieldName, ex);
				return FLAT;
			}
		}, executor), (relief, context) -> {
			if (relief == FLAT && !terrain) return;
			var gravel = BuiltInRegistries.BLOCK.getKey(ModBlocks.RIVER_GRAVEL).withPrefix("block/");
			context.modifyModelOnLoad().register((model, ctx) -> {
				if (!models.contains(ctx.id()) || !(model instanceof CuboidModel cube)
						|| cube.geometry() == null) return model;
				var field = terrain && !ctx.id().equals(gravel) ? FLAT : relief;
				return new CuboidModel((slots, baker, state, name) -> {
					var original = cube.geometry().bake(slots, baker, state, name);
					var result = new QuadCollection.Builder();
					for (Direction side : SIDES) {
						var quads = original.getQuads(side);
						if (quads.size() != 1) return original;
						// Inventory and non-terrain draws use the isolated block at the origin.
						surface(field, quads.getFirst(), side, BlockPos.ZERO, 0, ALL_EDGES, true, null, result);
					}
					return result.build();
				}, cube.guiLight(), cube.ambientOcclusion(), cube.transforms(), cube.textureSlots(), cube.parent());
			});
			context.modifyBlockModelAfterBake().register((model, ctx) -> {
				if (!blocks.contains(ctx.state().getBlock())) return model;
				var parts = new ArrayList<BlockStateModelPart>();
				model.collectParts(RandomSource.create(0), parts);
				if (parts.size() != 1) return model;
				var field = terrain && !ctx.state().is(ModBlocks.RIVER_GRAVEL) ? FLAT : relief;
				for (Direction side : SIDES) {
					int count = parts.getFirst().getQuads(side).size();
					if (field == FLAT ? count != 1 : count < 2) return model;
				}
				return new ReliefBlockModel(model, parts.getFirst(), field);
			});
		});
	}

	private ReliefBlockModel(BlockStateModel base, BlockStateModelPart part, Field field) {
		super(base);
		this.field = field;
		for (Direction side : SIDES) faces[side.ordinal()] = part.getQuads(side).getFirst();
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		// Mesh depends on the position and all eight neighbours in each visible plane.
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		// Cracks share the plain asphalt colour. Only the texture supplies wear.
		boolean weathered = !state.is(ModBlocks.CRACKED_ASPHALT);
		int visible = 0;
		for (Direction side : SIDES) {
			if (!cullTest.test(side)) visible |= 1 << side.ordinal();
		}
		if (visible == 0) return;
		// Some render paths never cull. A solid neighbour still needs a flush joint.
		int exposed = visible;
		for (Direction side : SIDES) {
			if (field.terrain && side != Direction.UP) continue;
			if ((visible & 1 << side.ordinal()) != 0 && level.getBlockState(pos.relative(side)).isSolidRender())
				exposed &= ~(1 << side.ordinal());
		}
		for (Direction side : SIDES) {
			if ((visible & 1 << side.ordinal()) == 0) continue;
			int axis = side.getAxis().ordinal();
			int edges = field.terrain || (exposed & 1 << side.ordinal()) == 0 ? 0 : openEdges(exposed, axis);
			// A buried turf block exposes continuous subsoil on the sides.
			boolean buried = field.terrain && side.getAxis().isHorizontal()
					&& (exposed & (1 << Direction.UP.ordinal())) == 0;
			var face = faces[buried ? Direction.DOWN.ordinal() : side.ordinal()];
			int mask = 0;
			if (field.patches != null) mask = gravelJoints(level, pos, axis);
			else if (!field.terrain) mask = connections(level, pos, side, axis);
			surface(field, face, side, pos, mask, edges, weathered, out, null);
		}
	}

	private static int openEdges(int exposed, int axis) {
		Direction.Axis u = AXES[(axis+1)%3], v = AXES[(axis+2)%3];
		int edges = 0;
		for (Direction side : SIDES) {
			if ((exposed & 1 << side.ordinal()) == 0) continue;
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			if (side.getAxis() == u) edges |= positive ? RIGHT : LEFT;
			if (side.getAxis() == v) edges |= positive ? BOTTOM : TOP;
		}
		return edges;
	}

	private static int gravelJoints(BlockAndTintGetter level, BlockPos pos, int axis) {
		// Index in texture order. On X faces the image is transposed.
		var u = AXES[axis == 0 ? 2 : (axis+1)%3];
		var v = AXES[axis == 0 ? 1 : (axis+2)%3];
		int joints = 0;
		if (level.getBlockState(pos.relative(u, -1)).is(ModBlocks.RIVER_GRAVEL)) joints |= LEFT;
		if (level.getBlockState(pos.relative(u,  1)).is(ModBlocks.RIVER_GRAVEL)) joints |= RIGHT;
		if (level.getBlockState(pos.relative(v, -1)).is(ModBlocks.RIVER_GRAVEL)) joints |= TOP;
		if (level.getBlockState(pos.relative(v,  1)).is(ModBlocks.RIVER_GRAVEL)) joints |= BOTTOM;
		return joints;
	}

	// At corners all four coplanar blocks must agree. Keep the outer silhouette watertight.
	private static int connections(BlockAndTintGetter level, BlockPos pos, Direction face, int axis) {
		int mask = 0;
		for (int y = -1; y <= 1; y++) {
			for (int x = -1; x <= 1; x++) {
				if (x == 0 && y == 0) continue;
				BlockPos p = pos.relative(AXES[(axis+1)%3], x).relative(AXES[(axis+2)%3], y);
				var neighbor = level.getBlockState(p);
				int bit = 1 << (4+x+3*y);
				if (neighbor.is(ModBlocks.RELIEF_STONE) && !level.getBlockState(p.relative(face)).isSolidRender())
					mask |= bit;
				if (x != 0 && y != 0 && !neighbor.isSolidRender()) mask |= bit << 9;
			}
		}
		return mask;
	}

	private static boolean canCarve(int mask, int edges, int i, int j) {
		int x = i == 0 ? -1 : i == STEPS ? 1 : 0;
		int y = j == 0 ? -3 : j == STEPS ? 3 : 0;
		if (x == 0 && y == 0) return true;
		boolean openX = x != 0 && (edges & (x < 0 ? LEFT : RIGHT)) != 0;
		boolean openY = y != 0 && (edges & (y < 0 ? TOP : BOTTOM)) != 0;
		if (x != 0 && !openX && (mask & 1 << (4+x)) == 0) return false;
		if (y != 0 && !openY && (mask & 1 << (4+y)) == 0) return false;
		if (x == 0 || y == 0 || (openX && openY)) return true;
		// At a straight outside edge the neighbouring block must also be exposed
		// on its other face. The upper nine bits record non-solid diagonals.
		int diagonal = 1 << (4+x+y);
		return (mask & (openX || openY ? diagonal << 9 : diagonal)) != 0;
	}

	// World-space value noise gives successive atlas periods different weathering.
	// Corner seeds use the actual 3D vertex, independent of the block sampling it.
	private static float weather(BlockPos p) {
		return (net.minecraft.world.level.levelgen.RandomSupport.mixStafford13(p.asLong()) & 255) / 255f;
	}

	private static float smooth(int i) {
		float t = i / (float) STEPS;
		return t*t*(3-2*t);
	}

	private static void surface(Field field, BakedQuad source, Direction face, BlockPos pos, int mask, int edges,
			boolean weathered, QuadEmitter emitter, QuadCollection.Builder baked) {
		int axis = face.getAxis().ordinal();
		boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int plane = Math.floorMod(pos.get(AXES[axis]) + (positive ? 1 : 0), PERIOD);
		int a = Math.floorMod(pos.get(AXES[(axis+1)%3]), PERIOD);
		int b = Math.floorMod(pos.get(AXES[(axis+2)%3]), PERIOD);
		int offset = (axis * PERIOD + plane) * SIZE * SIZE;
		float w00 = 0, w10 = 0, w01 = 0, w11 = 0;
		if (weathered) {
			var axisU = AXES[(axis+1)%3];
			var axisV = AXES[(axis+2)%3];
			BlockPos origin = positive ? pos.relative(face) : pos;
			w00 = weather(origin);
			w10 = weather(origin.relative(axisU, 1));
			w01 = weather(origin.relative(axisV, 1));
			w11 = weather(origin.relative(axisU, 1).relative(axisV, 1));
		}
		int startU = (field.terrain ? 0 : plane%4 * SPAN) + PAD + a*TILE;
		int startV = (field.terrain ? 0 : plane/4 * SPAN) + PAD + b*TILE;
		Surface mesh = new Surface(source, face, field.terrain ? 0 : edges, field.terrain, emitter, baked, startU, startV, w00,w10,w01,w11);
		if (field.terrain) {
			if (field.patches == null) {
				mesh.quad(0, 0, TILE, TILE, 0, 0);
				return;
			}
			for (Piece piece : field.patches[axis == 0 ? a*PERIOD+b : b*PERIOD+a]) {
				if ((piece.seam & mask) != 0) continue;
				if (axis == 0) mesh.quad(piece.y0, piece.x0, piece.y1, piece.x1, piece.a, piece.b);
				else mesh.quad(piece.x0, piece.y0, piece.x1, piece.y1, piece.a, piece.b);
			}
			return;
		}
		var grid = new Grid(EDGE, mesh::quad);
		for (int j = 0; j < CELLS; j++) {
			for (int i = 0; i < CELLS; i++) {
				// The two (or three) exposed planes share the same 3D noise sample.
				if (!canCarve(mask,edges,i,j)) continue;
				int at = offset + (b*STEPS+j)%SIZE*SIZE + (a*STEPS+i)%SIZE;
				float w = Mth.lerp2(smooth(i), smooth(j), w00, w10, w01, w11);
				float d = Byte.toUnsignedInt(field.heights[at]) * (.77f + .46f*w);
				float cut = d < 58 ? 0 : d < 124 ? .75f : 1.625f;
				grid.depth[j*CELLS+i] = cut / 16f;
			}
		}
		grid.build();
	}

	@FunctionalInterface
	private interface QuadSink {
		void quad(int x0, int y0, int x1, int y1, float a, float b);
	}

	private static final class Grid {
		final int cells;
		final int[] edge;
		final float[] depth;
		final QuadSink sink;

		Grid(int[] edge, QuadSink sink) {
			this.edge = edge;
			this.cells = edge.length-1;
			this.depth = new float[cells*cells];
			this.sink = sink;
		}

		void build() {
			// Join uninterrupted runs of identical height transitions into single walls.
			for (int split = 1; split < cells; split++) {
				walls(split, 1, cells);
				walls(split, cells, 1);
			}
			// Greedy rectangles on the exposed surface. NaN entries have been consumed.
			for (int j = 0; j < cells; j++) {
				for (int i = 0; i < cells; i++) {
					float d = depth[j*cells+i];
					if (Float.isNaN(d)) continue;
					int x = i+1, y = j+1;
					while (x < cells && depth[j*cells+x] == d) x++;
					rows: while (y < cells) {
						for (int k = i; k < x; k++) if (depth[y*cells+k] != d) break rows;
						y++;
					}
					for (int k = j; k < y; k++) java.util.Arrays.fill(depth,k*cells+i,k*cells+x,Float.NaN);
					sink.quad(edge[i], edge[j], edge[x], edge[y], d, d);
				}
			}
		}

		void walls(int split, int across, int along) {
			for (int i = 0; i < cells;) {
				int p = split*across+i*along;
				float a = depth[p-across], b = depth[p];
				int end = i+1;
				while (end < cells && depth[p+along-across] == a && depth[p+along] == b) {
					end++;
					p += along;
				}
				if (a != b) {
					if (across == 1) sink.quad(edge[split],edge[i],edge[split],edge[end],a,b);
					else sink.quad(edge[i],edge[split],edge[end],edge[split],a,b);
				}
				i = end;
			}
		}

	}

	private static final class Surface {
		final BakedQuad source;
		final Direction face;
		final QuadEmitter emitter;
		final boolean terrain;
		final QuadCollection.Builder baked;
		final int startU, startV, edges;
		final float w00,w10,w01,w11;

		Surface(BakedQuad source, Direction face, int edges, boolean terrain, QuadEmitter emitter, QuadCollection.Builder baked,
				int startU, int startV, float w00, float w10, float w01, float w11) {
			this.source = source;
			this.face = face;
			this.edges = edges;
			this.terrain = terrain;
			this.emitter = emitter;
			this.baked = baked;
			this.startU = startU;
			this.startV = startV;
			this.w00 = w00;
			this.w10 = w10;
			this.w01 = w01;
			this.w11 = w11;
		}

		void quad(int x0, int y0, int x1, int y1, float a, float b) {
			int axis = face.getAxis().ordinal();
			boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			Direction normal = face;
			if (a != b) normal = Direction.fromAxisAndDirection(AXES[(axis+(x0==x1 ? 1 : 2))%3],
					a < b ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
			if (emitter != null) emitter.fromBakedQuad(source).cullFace(face).nominalFace(normal);
			var sprite = source.materialInfo().sprite();
			Vector3f[] points = baked == null ? null : new Vector3f[4];
			long[] uv = baked == null ? null : new long[4];
			for (int k = 0; k < 4; k++) {
				int corner = positive ? k : (4-k)%4;
				boolean right = corner == 1 || corner == 2, bottom = corner >= 2;
				int x = right ? x1 : x0, y = bottom ? y1 : y0;
				float s = x/(float)TILE, t = y/(float)TILE;
				float inset = (x0 == x1 ? right : bottom) ? b : a;
				// Miter the step walls: each face ends at the other face's depth.
				// The deepest cut is narrower than the 4-texel border cell.
				if (x == 0 && (edges & LEFT) != 0) s += inset;
				if (x == TILE && (edges & RIGHT) != 0) s -= inset;
				if (y == 0 && (edges & TOP) != 0) t += inset;
				if (y == TILE && (edges & BOTTOM) != 0) t -= inset;
				float d = positive ? 1-inset : inset;
				float px = axis == 0 ? d : axis == 1 ? t : s;
				float py = axis == 0 ? s : axis == 1 ? d : t;
				float pz = axis == 0 ? t : axis == 1 ? s : d;
				// Fold the texture down the step, with no stretched zero-area UVs.
				float lip = (inset-Math.min(a,b))*TILE;
				// Sample the pebble's own border pixel down its exposed edge.
				if (terrain && a != b) lip = Math.copySign(lip + .125f, a-b);
				float uTexel = startU + s*TILE + (x0 == x1 ? lip : 0);
				float vTexel = startV + t*TILE + (y0 == y1 ? lip : 0);
				// The local U axis on west/east faces is vertical. Keep grass at +Y.
				boolean transpose = terrain && axis == 0;
				float u = sprite.getU((transpose ? vTexel : uTexel) / (terrain ? SPAN : SPAN*4f));
				float v = sprite.getV((transpose ? uTexel : vTexel) / (terrain ? SPAN : SPAN*2f));
				if (emitter != null) {
					int shade = (a == b ? 255 : 201) - Math.round(30*Mth.lerp2(s,t,w00,w10,w01,w11));
					emitter.pos(k,px,py,pz).uv(k,u,v).color(k,0xff000000 | shade*0x010101);
				} else {
					points[k] = new Vector3f(px,py,pz);
					uv[k] = UVPair.pack(u,v);
				}
			}
			if (emitter != null) emitter.emit();
			else baked.addCulledFace(face,new BakedQuad(points[0],points[1],points[2],points[3],
					uv[0],uv[1],uv[2],uv[3],normal,source.materialInfo()));
		}
	}
}
