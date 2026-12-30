package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModBlocks;
import com.ballistic.RoadPaintBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Project adjacent materials onto the actual visible quads of a block.
 * Edge opacity is baked by blockbench/gen_material_blends.py. */
public final class MaterialBlendModel extends WrapperBlockStateModel {
	private static final Direction[] SIDES = Direction.values();
	private static final Direction.Axis[] AXES = Direction.Axis.values();
	private static final Direction[] POSITIVE = {Direction.EAST, Direction.UP, Direction.SOUTH};
	private static final ModelBaker.SharedOperationKey<Map<Block, Finish>> PALETTE = MaterialBlendModel::palette;
	private final Map<Block, Finish> finishes;
	private final Finish own;

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register(
				ModelModifier.WRAP_LAST_PHASE, (model, ctx) -> {
					var block = ctx.state().getBlock();
					if (block == net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
						return RuinsModel.wrap(model,ctx.baker(),block);
					if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Ballistic.MOD_ID)) return model;
					var finishes = ctx.baker().compute(PALETTE);
					var own = finishes.get(block);
					var base = own == null ? model : new MaterialBlendModel(model, finishes, own);
					return RuinsModel.wrap(base, ctx.baker(), block);
				}));
	}

	private MaterialBlendModel(BlockStateModel base, Map<Block, Finish> finishes, Finish own) {
		super(base);
		this.finishes = finishes;
		this.own = own;
	}

	private enum Kind { GROUND, STONE, TILE, TIMBER, BOARD, ROOF, BUILDING, PLOT, SURFACE, INSET }

	private static TextureAtlasSprite texture(ModelBaker baker, String name) {
		var material = new Material(Ballistic.id("block/blend/" + name));
		return baker.materials().get(material, () -> "Three Blocks " + name).sprite();
	}

	// The model baker owns this map so a resource reload can't reuse stale atlas UVs.
	private static Map<Block, Finish> palette(ModelBaker baker) {
		var map = new IdentityHashMap<Block, Finish>();
		var soil = texture(baker, "soil");
		var terrain = new ArrayList<>(ModBlocks.TERRAIN);
		terrain.add(ModBlocks.CRACKED_ASPHALT);
		for (Block block : terrain) {
			String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
			var top = texture(baker, name);
			boolean turf = switch (name) {
				case "meadow_grass", "dry_grass", "forest_floor", "mossy_soil" -> true;
				default -> false;
			};
			map.put(block, new Finish(Kind.GROUND, turf ? texture(baker, name + "_side") : top,
					top, turf ? soil : top, true));
		}
		// Opaque single-block textures use ordinary cube UVs, including on road shoulders.
		for (Block block : List.of(ModBlocks.ASPHALT, ModBlocks.ALPINE_SNOW,
				ModBlocks.DEEP_ROCK, ModBlocks.BEDROCK, ModBlocks.RUSTED_STEEL, ModBlocks.OLIVE_STEEL,
				ModBlocks.RED_PANEL, ModBlocks.RUBBER_BLOCK, ModBlocks.SAFETY_YELLOW)) {
			var sprite = texture(baker, BuiltInRegistries.BLOCK.getKey(block).getPath());
			map.put(block, new Finish(Kind.SURFACE, sprite, sprite, sprite, true));
		}
		// Road markings and manhole covers have separate faces inside an asphalt surround.
		for (var road : List.of(ModBlocks.ROAD_PAINT, ModBlocks.STRIPE_X, ModBlocks.STRIPE_Z, ModBlocks.MANHOLE))
			map.put(road, map.get(ModBlocks.ASPHALT));
		map.put(ModBlocks.YELLOW_ROAD_PAINT, map.get(ModBlocks.SAFETY_YELLOW));
		for (Block inset : List.of(ModBlocks.DEPOT_LIGHT,ModBlocks.RANGE_TARGET,ModBlocks.VENT_GRILLE)) {
			var frame=texture(baker,BuiltInRegistries.BLOCK.getKey(inset).getPath());
			map.put(inset,new Finish(Kind.INSET,frame,frame,frame,true));
		}
		var cement=texture(baker,"hazard_barrier_cement");
		map.put(ModBlocks.HAZARD_BARRIER,new Finish(Kind.INSET,cement,cement,cement,false));
		var metal=texture(baker,"olive_steel");
		map.put(ModBlocks.DEPOT_SIGN,new Finish(Kind.INSET,metal,metal,metal,false));
		map.put(ModBlocks.FARMLAND, new Finish(Kind.PLOT, texture(baker,"farmland_side"),
				texture(baker,"farmland"), texture(baker,"farmland_wet"), false));
		map.put(ModBlocks.RELIEF_STONE, new Finish(Kind.STONE, texture(baker,"relief_stone_x"),
				texture(baker,"relief_stone_y"), texture(baker,"relief_stone_z"), true));
		for (Block tile : ModBlocks.TILES) {
			var sprite = texture(baker, BuiltInRegistries.BLOCK.getKey(tile).getPath());
			map.put(tile, new Finish(Kind.TILE, sprite, sprite, sprite, true));
		}
		for (var wood : ModBlocks.TIMBERS) {
			String name = BuiltInRegistries.BLOCK.getKey(wood.planks()).getPath().replace("_planks", "");
			var bark = texture(baker, name+"_bark");
			var peeled = texture(baker, name+"_peeled");
			var planks = texture(baker, name+"_planks");
			var board = texture(baker, name+"_board");
			map.put(wood.log(), new Finish(Kind.TIMBER, bark, texture(baker, name+"_end"), bark, true));
			map.put(wood.wood(), new Finish(Kind.TIMBER, bark, bark, bark, true));
			map.put(wood.strippedLog(), new Finish(Kind.TIMBER, peeled, texture(baker, name+"_stripped_end"), peeled, true));
			map.put(wood.strippedWood(), new Finish(Kind.TIMBER, peeled, peeled, peeled, true));
			map.put(wood.planks(), new Finish(Kind.TIMBER, planks, planks, planks, true));
			var cut = new Finish(Kind.BOARD, board, board, board, false);
			for (Block block : List.of(wood.stairs(), wood.slab(), wood.fence(), wood.gate(), wood.door(), wood.trapdoor()))
				map.put(block, cut);
		}
		var pavers=texture(baker,"building/sidewalk");
		map.put(ModBlocks.SIDEWALK,new Finish(Kind.BUILDING,pavers,pavers,pavers,true));
		for (var set : ModBlocks.BUILDINGS) {
			var sheet = texture(baker, "building/" + set.id());
			var kind = set.profile().roof() ? Kind.ROOF : Kind.BUILDING;
			var shaped = new Finish(kind, sheet, sheet, sheet, false);
			set.forEach(block -> map.put(block, block == set.block()
					? new Finish(kind, sheet, sheet, sheet, true) : shaped));
		}
		return map;
	}

	private record Finish(Kind kind, TextureAtlasSprite side, TextureAtlasSprite top,
			TextureAtlasSprite bottom, boolean full) {
		// Match the generators' texture axes, including horizontal logs and buried turf.
		Projection project(BlockState state, Direction face, boolean buried, BlockPos pos) {
			int axis = face.getAxis().ordinal();
			if (kind == Kind.PLOT && face == Direction.UP)
				return new Projection(state.getValue(FarmlandBlock.MOISTURE) > 0 ? bottom : top,
						Direction.EAST, Direction.SOUTH, -1);
			if (kind == Kind.BUILDING || kind == Kind.ROOF) {
				Direction forward = kind == Kind.ROOF ? BuildingModel.facing(state) : Direction.NORTH;
				return new Projection(side, BuildingModel.uAxis(face, forward), BuildingModel.vAxis(face, forward), -1);
			}
			if (kind == Kind.STONE) {
				int plane = (pos.get(face.getAxis()) + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) & 7;
				var sprite = axis == 0 ? side : axis == 1 ? top : bottom;
				return new Projection(sprite, POSITIVE[(axis+1)%3], POSITIVE[(axis+2)%3], plane);
			}
			if (kind == Kind.GROUND) {
				var sprite = face == Direction.UP ? top : face == Direction.DOWN || buried ? bottom : side;
				return new Projection(sprite, axis == 2 ? Direction.EAST : Direction.SOUTH,
						axis == 1 ? Direction.EAST : Direction.UP, -1);
			}
			Direction growth = Direction.UP;
			if (state.hasProperty(RotatedPillarBlock.AXIS)) {
				growth = switch (state.getValue(RotatedPillarBlock.AXIS)) {
					case X -> Direction.EAST;
					case Y -> Direction.UP;
					case Z -> Direction.NORTH;
				};
			}
			boolean end = face.getAxis() == growth.getAxis();
			Direction up = !end ? growth : switch (face) {
				case UP -> Direction.NORTH;
				case DOWN -> Direction.SOUTH;
				default -> Direction.UP;
			};
			var right = Direction.getNearest(up.getStep().cross(face.getStep()), Direction.EAST);
			return new Projection(end ? top : side, right, up.getOpposite(), -1);
		}
	}

	private record Projection(TextureAtlasSprite sprite, Direction u, Direction v, int plane) {
		private float coord(Direction dir, BlockPos pos, float[] vertex, boolean horizontal) {
			int sign = dir.getAxisDirection().getStep();
			int tiles = horizontal ? sprite.contents().width()/64 : sprite.contents().height()/32;
			int period = plane < 0 ? tiles : 8;
			int patch = Math.floorMod(pos.get(dir.getAxis()) * sign, period);
			if (plane >= 0) patch += (horizontal ? plane%4 : plane/4) * 8;
			float t = vertex[dir.getAxis().ordinal()];
			return (patch + (sign > 0 ? t : 1-t)) / tiles;
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public int materialFlags() {
		return super.materialFlags() | BakedQuad.FLAG_TRANSLUCENT;
	}

	@Override
	public boolean hasMaterialFlag(int flag) {
		return (materialFlags() & flag) != 0;
	}

	@Override
	public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return materialFlags();
	}

	@Override
	public boolean hasMaterialFlag(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, int flag) {
		return hasMaterialFlag(flag);
	}

	private static boolean reachesEdge(QuadView quad, int axis) {
		for (int i=0;i<4;i++) {
			float v=quad.posByIndex(i,axis);
			if (v<.001f || v>.999f) return true;
		}
		return false;
	}

	private boolean covered(BlockState state) {
		var finish = finishes.get(state.getBlock());
		return state.isSolidRender() || finish != null && finish.full;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		// Don't touch the original quads. Clip each overlay to its actual panel, stone
		// or tread so the blend follows the relief without spanning empty spaces.
		Joint[] byFace = null;
		for (Direction edge : SIDES) {
			var at = pos.relative(edge);
			var neighbor = level.getBlockState(at);
			var other = finishes.get(neighbor.getBlock());
			if (other == null || other == own && own.kind != Kind.PLOT) continue;
			var here = own.full ? null : state.getShape(level, pos).toAabbs();
			var there = other.full ? null : neighbor.getShape(level, at).toAabbs();
			float reach = switch (other.kind) {
				case GROUND, STONE, PLOT, SURFACE -> .5f;
				default -> 7f/32;
			};
			if (own.kind==Kind.INSET || other.kind==Kind.INSET) reach=2f/32;
			for (Direction face : SIDES) {
				// Don't extend a metal backing across adjoining letters.
				if (state.is(ModBlocks.DEPOT_SIGN) && state.getValue(BlockStateProperties.HORIZONTAL_FACING)==face) continue;
				if (face.getAxis() == edge.getAxis() || (own.full && cullTest.test(face))) continue;
				if (own.full && covered(level.getBlockState(pos.relative(face)))) continue;
				if (other.full && covered(level.getBlockState(at.relative(face)))) continue;
				boolean buried = face.getAxis().isHorizontal();
				var src = other.project(neighbor, face, buried && level.getBlockState(at.above()).isSolidRender(), pos);
				var dst = own.project(state, face, buried && level.getBlockState(pos.above()).isSolidRender(), pos);
				if (src.sprite == dst.sprite || src.sprite.contents().width() < 64) continue;
				if (byFace == null) byFace = new Joint[6];
				int i = face.ordinal();
				byFace[i] = new Joint(edge, src, reach, here, there, byFace[i]);
			}
		}
		if (byFace == null) {
			wrapped.emitQuads(out, level, pos, state, random, cullTest);
			return;
		}
		Joint[] joints = byFace;
		var strips = new ArrayList<Strip>();
		out.pushTransform(q -> {
			Direction face = q.lightFace();
			if (q.cullFace() != null && q.cullFace() != face) return true;
			if (face==Direction.UP && state.is(ModBlocks.MANHOLE)) {
				// Only asphalt strips reach the perimeter. Keep the cast iron clear of edge blends.
				if (!reachesEdge(q,0) && !reachesEdge(q,2)) return true;
			}
			if (face==Direction.UP && (state.is(ModBlocks.ROAD_PAINT) || state.is(ModBlocks.STRIPE_X) || state.is(ModBlocks.STRIPE_Z))) {
				boolean alongX=state.is(ModBlocks.STRIPE_X) || state.is(ModBlocks.ROAD_PAINT)
						&& state.getValue(RoadPaintBlock.AXIS)==Direction.Axis.X;
				if (!reachesEdge(q,alongX?2:0)) return true;
			}
			for (Joint joint = joints[face.ordinal()]; joint != null; joint = joint.next)
				joint.clip(q, face, strips);
			return true;
		});
		try {
			wrapped.emitQuads(out, level, pos, state, random, cullTest);
		} finally {
			out.popTransform();
		}
		float[] vertex = new float[3];
		for (Strip strip : strips) strip.emit(out, pos, vertex);
	}

	private record Joint(Direction edge, Projection texture, float reach,
			List<AABB> here, List<AABB> there, Joint next) {
		private static boolean touches(AABB box, Direction edge, Direction face, float depth) {
			boolean positive = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			if (positive ? box.max(edge.getAxis()) < .999 : box.min(edge.getAxis()) > .001) return false;
			double plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
					? box.max(face.getAxis()) : box.min(face.getAxis());
			return Math.abs(plane - depth) < .04 || face == Direction.UP && plane == 15/16.0 && depth == 1;
		}

		void clip(QuadView q, Direction face, List<Strip> strips) {
			int axis = face.getAxis().ordinal();
			int cross = edge.getAxis().ordinal();
			int along = 3-axis-cross;
			float depth = q.posByIndex(0, axis);
			float u0 = Float.POSITIVE_INFINITY, u1 = Float.NEGATIVE_INFINITY;
			float v0 = Float.POSITIVE_INFINITY, v1 = Float.NEGATIVE_INFINITY;
			for (int i=0; i<4; i++) {
				if (Math.abs(q.posByIndex(i, axis) - depth) > .0001f) return;
				float u = q.posByIndex(i, cross), v = q.posByIndex(i, along);
				u0 = Math.min(u0, u);
				u1 = Math.max(u1, u);
				v0 = Math.min(v0, v);
				v1 = Math.max(v1, v);
			}
			boolean high = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			if (high) u0 = Math.max(u0, 1-reach);
			else u1 = Math.min(u1, reach);
			if (u0 >= u1 || v0 >= v1) return;
			if (here == null) {
				clipNeighbor(face, depth, u0,u1,v0,v1, along, q.color(0), strips);
				return;
			}
			for (var box : here) {
				if (!touches(box, edge, face, depth)) continue;
				float lo = Math.max(v0, (float)box.min(AXES[along]));
				float hi = Math.min(v1, (float)box.max(AXES[along]));
				if (lo < hi) clipNeighbor(face, depth, u0,u1,lo,hi, along, q.color(0), strips);
			}
		}

		private void clipNeighbor(Direction face, float depth, float u0, float u1, float v0, float v1,
				int along, int shade, List<Strip> strips) {
			if (there == null) {
				boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
				if (Math.abs(depth - (positive ? 1 : 0)) > .11f) return;
				strips.add(new Strip(face, this, depth, u0,u1,v0,v1, shade));
				return;
			}
			for (var box : there) {
				if (!touches(box, edge.getOpposite(), face, depth)) continue;
				float lo = Math.max(v0, (float)box.min(AXES[along]));
				float hi = Math.min(v1, (float)box.max(AXES[along]));
				if (lo < hi) strips.add(new Strip(face, this, depth, u0,u1,lo,hi, shade));
			}
		}
	}

	private record Strip(Direction face, Joint joint, float depth, float u0, float u1, float v0, float v1, int shade) {
		void emit(QuadEmitter out, BlockPos pos, float[] vertex) {
			int axis = face.getAxis().ordinal(), cross = joint.edge.getAxis().ordinal();
			int along = 3-axis-cross;
			var tex = joint.texture;
			boolean forward = (cross == (axis+1)%3) == (face.getAxisDirection() == Direction.AxisDirection.POSITIVE);
			float layer = cross == (axis+1)%3 ? .001f : .0015f;
			vertex[axis] = depth + face.getAxisDirection().getStep()*layer;
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.TRANSLUCENT).nominalFace(face);
			for (int i=0; i<4; i++) {
				int corner = forward ? i : (4-i)%4;
				vertex[cross] = corner == 1 || corner == 2 ? u1 : u0;
				vertex[along] = corner >= 2 ? v1 : v0;
				float u = tex.coord(tex.u, pos, vertex, true);
				float v = tex.coord(tex.v, pos, vertex, false);
				float half = joint.edge.getAxis() == tex.u.getAxis() ? 0 : 1;
				out.pos(i, vertex[0], vertex[1], vertex[2]).color(i, shade)
						.uv(i, tex.sprite.getU((half + u)*.5f), tex.sprite.getV(v));
			}
			out.emit();
		}
	}
}
