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
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.function.Predicate;

/** Foliage is baked once per atlas. Only the exposed perimeter of a tree grows sprays. */
public final class CanopyModel extends WrapperBlockStateModel {
	private static final Direction[] SIDES = Direction.values();
	private static final Vec3 CENTER = new Vec3(.5, .5, .5);
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private final Crown[] variants = new Crown[32];

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			var block = ctx.state().getBlock();
			boolean pine = block == ModBlocks.PINE_NEEDLES;
			if (!pine && block != ModBlocks.OAK_LEAVES) return model;
			String name = pine ? "pine_needles" : "oak_leaves";
			var atlas = ctx.baker().materials();
			var twigs = atlas.get(new Material(Ballistic.id("block/" + name + "_branches")), () -> name).sprite();
			var sprays = atlas.get(new Material(Ballistic.id("block/" + name + "_sprays")), () -> name).sprite();
			return new CanopyModel(model, sprays, twigs, pine);
		}));
	}

	private CanopyModel(BlockStateModel base, TextureAtlasSprite sprays, TextureAtlasSprite twigs, boolean pine) {
		super(base);
		Random rng = new Random(pine ? 224 : 612);
		for (int k=0; k<variants.length; k++) {
			// Three irregular, intersecting leaf masses share a centre, never a cube face.
			var heart = new Card[3];
			double yaw = rng.nextDouble(Math.PI);
			for (int i=0; i<3; i++) {
				double a = yaw + i*Math.PI/3;
				Vec3 axis = new Vec3(Math.cos(a),0,Math.sin(a));
				Vec3 rise = i==2 ? UP.scale(.32).add(axis.cross(UP)) :
						UP.add(axis.cross(UP).scale(rng.nextDouble(-.52,.52)));
				Vec3 width = axis.scale(rng.nextDouble(1.57,1.83));
				Vec3 down = rise.normalize().scale(pine ? -1.42 : -1.64);
				heart[i] = new Card(CENTER.subtract(width.add(down).scale(.5)), width, down,
						sprays, rng.nextInt(4), 2, 0,1, 0xffcbd2c0);
			}

			var branches = new Card[SIDES.length][];
			for (Direction side : SIDES) {
				Vec3 n = new Vec3(side.getStepX(), side.getStepY(), side.getStepZ());
				boolean cap = side.getAxis() == Direction.Axis.Y;
				Vec3 v = cap ? new Vec3(0, 0, -side.getStepY()) : UP;
				Vec3 u = v.cross(n);
				double tilt = pine && !cap ? rng.nextDouble(-.53,-.25) : rng.nextDouble(-.35,.38);
				double roll = pine && !cap ? rng.nextDouble(-.42,.42) : rng.nextDouble(Math.PI);
				Vec3 direction = n.add(v.scale(tilt)).add(u.scale(rng.nextDouble(-.38,.38))).normalize();
				Vec3 root = CENTER.add(u.scale(rng.nextDouble(-.14,.14))).add(v.scale(rng.nextDouble(-.13,.13)));
				Vec3 tip = root.add(direction.scale(rng.nextDouble(.84,1.09)));
				Vec3 axis = u.scale(Math.cos(roll)).add(v.scale(Math.sin(roll)));
				Vec3 lift = direction.cross(axis).normalize();
				Vec3 span = lift.cross(direction);
				int slot = rng.nextInt(16);
				// Both wings meet at the midrib. Their different slopes catch light independently.
				Card[] pair = new Card[2];
				for (int i=0;i<2;i++) {
					Vec3 wing = span.scale((2*i-1)*rng.nextDouble(.38,.54))
							.subtract(lift.scale(rng.nextDouble(.15,.36)));
					pair[i] = new Card(tip, wing, root.subtract(tip), twigs, slot,4,
							.5f,i, i==0 ? 0xffe2e8d8 : 0xffffffff);
				}
				branches[side.ordinal()] = pair;
			}
			variants[k] = new Crown(heart,branches);
		}
	}

	private record Crown(Card[] heart, Card[][] branches) {}

	private static final class Card {
		final Vec3[] points;
		final float u0, u1, v0, v1;
		final int color;

		Card(Vec3 start, Vec3 across, Vec3 down, TextureAtlasSprite sprite, int slot,
				int columns, float from, float to, int color) {
			points = new Vec3[]{start, start.add(down), start.add(down).add(across), start.add(across)};
			this.color = color;
			float u = slot % columns, v = slot / columns;
			float inset = .5f/sprite.contents().width();
			u0 = sprite.getU((u+from)/columns + (from==0 ? inset : 0));
			u1 = sprite.getU((u+to)/columns + (to==0 ? inset : -inset));
			v0 = sprite.getV(v/columns+inset);
			v1 = sprite.getV((v+1)/columns-inset);
		}

		void emit(QuadEmitter out) {
			emit(out, false);
			emit(out, true);
		}

		private void emit(QuadEmitter out, boolean reverse) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.CUTOUT);
			for (int i = 0; i < 4; i++) {
				int j = reverse ? 3 - i : i;
				Vec3 p = points[j];
				out.pos(i, (float)p.x, (float)p.y, (float)p.z)
						.uv(i, j < 2 ? u0 : u1, j == 0 || j == 3 ? v0 : v1).color(i, color);
			}
			out.emit();
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		var variant = variants[(int)RandomSupport.mixStafford13(pos.asLong()) & (variants.length - 1)];
		boolean visible = false;
		for (Direction side : SIDES) {
			if (cullTest.test(side)) continue;
			var neighbor = level.getBlockState(pos.relative(side));
			if (neighbor.is(ModBlocks.OAK_LEAVES) || neighbor.is(ModBlocks.PINE_NEEDLES)) continue;
			visible = true;
			for (Card wing : variant.branches[side.ordinal()]) wing.emit(out);
		}
		if (visible) for (Card mass : variant.heart) mass.emit(out);
	}
}
