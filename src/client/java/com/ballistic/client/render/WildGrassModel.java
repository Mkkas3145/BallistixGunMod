package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.world.MeadowField;
import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.Random;
import java.util.function.Predicate;

/** Tufts of leaves curved out from several independent crowns. */
public final class WildGrassModel extends WrapperBlockStateModel {
	private static final int MEADOW = 0xff8da67c;
	// Both block states share the exact same cuts, including the interpolated UVs.
	static final ModelBaker.SharedOperationKey<Tuft[]> SHORT = baker -> bake(baker, false);
	private static final ModelBaker.SharedOperationKey<Tuft[]> TALL = baker -> bake(baker, true);
	private final Tuft[] variants;

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			if (ctx.state().is(ModBlocks.TALL_WILD_GRASS))
				return new WildGrassModel(model, ctx.baker().compute(TALL));
			if (ctx.state().is(ModBlocks.WILD_GRASS))
				return new WildGrassModel(model, ctx.baker().compute(SHORT));
			return model;
		}));
	}

	private WildGrassModel(BlockStateModel base, Tuft[] variants) {
		super(base);
		this.variants = variants;
	}

	private static Tuft[] bake(ModelBaker baker, boolean tall) {
		var leaves = new Material(Ballistic.id(tall ? "block/tall_wild_grass_blades" : "block/wild_grass_blades"));
		var sprite = baker.materials().get(leaves, () -> "Wild grass").sprite();
		var variants = new Tuft[128];
		var random = new Random(tall ? 0x7A11 : 0xFE5C0E);
		for (int i = 0; i < variants.length; i++) variants[i] = grow(random, sprite, tall);
		return variants;
	}

	record Tuft(Panel[] lower, Panel[] upper) {}

	private record Section(float x, float y, float z, float dx, float dz, float v) {
		Section above() {
			return new Section(x, y - 1, z, dx, dz, v);
		}

	}

	private record Panel(Section base, Section tip, float u0, float u1, float light, float warmth) {
		void emit(QuadEmitter out, int tint, MeadowField field, int half, float x, float z, float scale, float floor) {
			int red = Math.min(255, (int) ((tint >> 16 & 255) * light * warmth));
			int color = 0xff000000 | red << 16
					| (int) ((tint >> 8 & 255) * light) << 8 | (int) ((tint & 255) * light);
			for (int side = 0; side < 2; side++) {
				out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.CUTOUT)
						.shadeDirectionOverride(Direction.UP).ambientOcclusion(TriState.FALSE);
				for (int i = 0; i < 4; i++) {
					var row = i < 2 ? base : tip;
					boolean right = (i == 1 || i == 2) == (side == 0);
					float sign = right ? 1 : -1;
					float y=(row.y+half)*field.height()*scale;
					out.pos(i, x + row.x + sign * row.dx + field.leanX()*y, y-half+floor, z + row.z + sign * row.dz + field.leanZ()*y)
							.uv(i, right ? u1 : u0, row.v).color(i, color);
				}
				out.emit();
			}
		}
	}

	private static Tuft grow(Random random, TextureAtlasSprite sprite, boolean tall) {
		var lower = new ArrayList<Panel>();
		var upper = new ArrayList<Panel>();
		int tileHeight = tall ? 128 : 64;
		float size = tall ? random.nextFloat(1.29f, 1.83f) : random.nextFloat(.53f, .90f);
		double phase = random.nextDouble() * Math.TAU;
		// One root prototype, not a block-sized bunch. Each gets a separate
		// position, yaw, hue and sway from the continuous field.
		for (int j=0; j<2; j++) {
			double yaw = phase + j * random.nextDouble(1.05,2.30);
			boolean skirt = j==1 && random.nextBoolean();
			int tile = random.nextInt(8);
			float h = size * (skirt ? .43f : random.nextFloat(.76f, 1f));
			float reach = random.nextFloat(.20f, .39f) * (tall ? 1.22f : 1f);
			float width = random.nextFloat(.27f, .37f);
			float light = random.nextFloat(.76f, 1f);
			float warmth = .89f + .23f * (float) Math.abs(Math.sin(yaw));
			// 4 columns, 2 rows in gen_wild_grass.py. Avoid sampling adjacent tiles.
			float u0 = sprite.getU(((tile % 4) * 32 + .5f) / 128);
			float u1 = sprite.getU(((tile % 4) * 32 + 31.5f) / 128);
			if (random.nextBoolean()) {
				float swap = u0;
				u0 = u1;
				u1 = swap;
			}
			float dx = (float) Math.cos(yaw), dz = (float) Math.sin(yaw);
			Section last = null;
			// A single textured fan suffices below the seam. Tall fans bend at the
			// shared row so both halves reuse the same positions and UVs.
			int segments = h > 1 ? 2 : 1;
			for (int k = 0; k <= segments; k++) {
				boolean seam = k == 1 && segments == 2;
				float t = seam ? 1 / h : k == 0 ? 0 : 1;
				float bend = reach * t * (.25f + .75f * t);
				float pixel = (tile / 4 + 1) * tileHeight - 2.5f - t * (tileHeight - 4);
				float v = sprite.getV(pixel / (2 * tileHeight));
				var row = new Section(dx * bend, seam ? 1 : h * t, dz * bend, -dz * width, dx * width, v);
				if (last != null) {
					if (row.y > 1)
						upper.add(new Panel(last.above(), row.above(), u0, u1, light, warmth));
					else
						lower.add(new Panel(last, row, u0, u1, light, warmth));
				}
				last = row;
			}
		}
		return new Tuft(lower.toArray(Panel[]::new), upper.toArray(Panel[]::new));
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		boolean upper = state.is(ModBlocks.TALL_WILD_GRASS) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
		BlockPos root = upper ? pos.below() : pos;
		int tint = groundTint(level, root);
		boolean tall = state.is(ModBlocks.TALL_WILD_GRASS);
		boolean west = tall && lowPlant(level,root.west());
		boolean east = tall && lowPlant(level,root.east());
		boolean north = tall && lowPlant(level,root.north());
		boolean south = tall && lowPlant(level,root.south());
		MeadowField.scatter(root.getX(),root.getZ(),1,1,(x,z,id) -> {
			// Only soften transitions to low vegetation. Joined tall blocks and
			// the outside of a hand-placed patch keep the full continuous canopy.
			float u=(float)(x-root.getX()), v=(float)(z-root.getZ());
			float scale=edgeHeight(u,v,west,east,north,south);
			emitRoot(out,variants,root,x,z,id,tint,upper?1:0,scale,0);
		});
	}

	private static boolean lowPlant(BlockAndTintGetter level,BlockPos at) {
		var b=level.getBlockState(at).getBlock();
		return b==ModBlocks.WILD_GRASS || !(b instanceof DoublePlantBlock) && ModBlocks.PLANTS.containsKey(b);
	}

	static float edgeHeight(float u,float v,boolean west,boolean east,boolean north,boolean south) {
		float dx=Math.min(west?u:1,east?1-u:1);
		float dz=Math.min(north?v:1,south?1-v:1);
		float t=Math.min(1,Math.min(dx,dz)*2);
		return .58f+.42f*t*t*(3-2*t);
	}

	static int groundTint(BlockAndTintGetter level, BlockPos root) {
		var ground = BuiltInRegistries.BLOCK.getKey(level.getBlockState(root.below()).getBlock());
		return ground.getNamespace().equals(Ballistic.MOD_ID) ? switch (ground.getPath()) {
			case "dry_grass" -> 0xffa5a382;
			case "forest_floor", "mossy_soil" -> 0xff728e81;
			default -> MEADOW;
		} : MEADOW;
	}

	static MeadowField emitRoot(QuadEmitter out, Tuft[] variants, BlockPos root, double x, double z,
			int id, int tint, int half, float scale, float floor) {
		var tuft = variants[id & (variants.length - 1)];
		var field = MeadowField.at(x,z);
		int color = field.tint(tint);
		for (var panel : half==1 ? tuft.upper : tuft.lower)
			panel.emit(out,color,field,half,(float)(x-root.getX()),(float)(z-root.getZ()),scale,floor);
		return field;
	}
}
