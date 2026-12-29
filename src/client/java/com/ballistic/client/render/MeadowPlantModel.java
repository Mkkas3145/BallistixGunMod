package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.world.MeadowField;
import com.ballistic.ModBlocks;
import com.ballistic.ModBlocks.Plant;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/** The cutout parts in gen_meadow_plants.py are assembled once per atlas reload. */
public final class MeadowPlantModel extends WrapperBlockStateModel {
	private static final ModelBaker.SharedOperationKey<Map<Plant, Patch[]>> PATCHES = MeadowPlantModel::bake;
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static final int VARIANTS = 64;
	private final Patch[] patches;
	private final WildGrassModel.Tuft[] ground;
	private final boolean scattered;

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			var plant = ModBlocks.PLANTS.get(ctx.state().getBlock());
			if (plant == null) return model;
			var grass = plant==Plant.WHEAT || plant==Plant.TALL_WHEAT ? null : ctx.baker().compute(WildGrassModel.SHORT);
			return new MeadowPlantModel(model, ctx.baker().compute(PATCHES).get(plant),grass,plant);
		}));
	}

	private MeadowPlantModel(BlockStateModel base, Patch[] patches, WildGrassModel.Tuft[] ground, Plant plant) {
		super(base);
		this.patches = patches;
		this.ground = ground;
		this.scattered = switch(plant) {
			case DAISY, FIELD_POPPY, CORNFLOWER, COSMOS -> true;
			default -> false;
		};
	}

	private static Map<Plant, Patch[]> bake(ModelBaker baker) {
		var leaves = new Material(Ballistic.id("block/meadow_plants"));
		var sprite = baker.materials().get(leaves, () -> "Meadow plants").sprite();
		var result = new EnumMap<Plant, Patch[]>(Plant.class);
		for (Plant plant : Plant.values()) {
			var random = new Random(plant.name().hashCode());
			var variants = new Patch[VARIANTS];
			for (int i = 0; i < VARIANTS; i++) variants[i] = new Builder(sprite, random).grow(plant);
			result.put(plant, variants);
		}
		return result;
	}

	private record Patch(Panel[] lower, Panel[] upper) {}

	private record Panel(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1, int color) {
		private void vertex(QuadEmitter out, int i, Vec3 point, float u, float v, int tinted, Direction facing, float offset, MeadowField field, int half, float dx, float dz) {
			float x = (float) point.x, z = (float) point.z;
			switch (facing) {
				case NORTH -> { x = 1 - x; z = 1 - z; }
				case WEST -> { x = 1 - z; z = (float) point.x; }
				case EAST -> { x = z; z = 1 - (float) point.x; }
				default -> {}
			}
			float y=((float)point.y+half)*field.height();
			out.pos(i,x+dx+y*field.leanX(),y-half-offset,z+dz+y*field.leanZ()).uv(i,u,v).color(i,tinted);
		}

		void emit(QuadEmitter out, Direction facing, float offset, MeadowField field, int half, float dx, float dz) {
			int tinted = field.tint(color);
			for (int side = 0; side < 2; side++) {
				out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.CUTOUT)
						.shadeDirectionOverride(Direction.UP).ambientOcclusion(TriState.FALSE);
				vertex(out, 0, a, u0, v0, tinted, facing, offset, field, half, dx, dz);
				vertex(out, side == 0 ? 1 : 3, b, u1, v0, tinted, facing, offset, field, half, dx, dz);
				vertex(out, 2, c, u1, v1, tinted, facing, offset, field, half, dx, dz);
				vertex(out, side == 0 ? 3 : 1, d, u0, v1, tinted, facing, offset, field, half, dx, dz);
				out.emit();
			}
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		boolean upper = state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
		var root = upper ? pos.below() : pos;
		var facing = state.getValueOrElse(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
		var patch = patches[(int) RandomSupport.mixStafford13(root.asLong()) & (VARIANTS - 1)];
		float offset = level.getBlockState(root.below()).getBlock() instanceof net.minecraft.world.level.block.FarmlandBlock
				? 1 / 16f : 0;
		if (!upper && ground!=null && offset==0) {
			var flowers = new FlowerRoots(out,root,WildGrassModel.groundTint(level,root));
			MeadowField.scatter(root.getX(),root.getZ(),1,1,flowers);
			if (scattered) {
				// A player-placed flower always has at least one visible bloom.
				if (!flowers.bloomed) flowers.bloom(flowers.x,flowers.z,flowers.best,MeadowField.at(flowers.x,flowers.z));
				return;
			}
		}
		var field=MeadowField.at(root.getX()+.5,root.getZ()+.5);
		for (var panel : upper ? patch.upper : patch.lower) panel.emit(out, facing, offset, field, upper?1:0,0,0);
	}

	private final class FlowerRoots implements MeadowField.Roots {
		final QuadEmitter out;
		final BlockPos root;
		final int tint;
		int best=-1;
		double x,z;
		boolean bloomed;

		FlowerRoots(QuadEmitter out, BlockPos root, int tint) {
			this.out=out;
			this.root=root;
			this.tint=tint;
		}

		@Override public void accept(double x,double z,int id) {
			var field=WildGrassModel.emitRoot(out,ground,root,x,z,id,tint,0,.72f,0);
			if (!scattered) return;
			if (id>best) { best=id; this.x=x; this.z=z; }
			// Vary the fraction of flowering stems across the same grass cover.
			if (id*0x1p-31 > .60 + .30*field.warmth()) bloom(x,z,id,field);
		}

		void bloom(double x,double z,int id,MeadowField field) {
			var flower=patches[(id>>9)&(VARIANTS-1)];
			for (var panel:flower.lower)
				panel.emit(out,Direction.SOUTH,0,field,0,(float)(x-root.getX()),(float)(z-root.getZ()));
			bloomed=true;
		}
	}

	private static final class Builder {
		private final TextureAtlasSprite sprite;
		private final Random random;
		private final ArrayList<Panel> lower = new ArrayList<>(), upper = new ArrayList<>();
		private final Vec3 origin;
		private final double phase;

		Builder(TextureAtlasSprite sprite, Random random) {
			this.sprite = sprite;
			this.random = random;
			origin = new Vec3(random.nextDouble(.25, .75), 0, random.nextDouble(.25, .75));
			phase = random.nextDouble(Math.TAU);
		}

		Patch grow(Plant plant) {
			switch (plant) {
				case BRACKEN -> fern();
				case CLOVER -> clover();
				case FOXTAIL, SILVER_GRASS, WHEAT, TALL_WHEAT, LAVENDER -> sprays(plant);
				case DAISY -> blossoms(6, 14, .62, .12);
				case FIELD_POPPY -> blossoms(7, 15, .73, .15);
				case CORNFLOWER -> blossoms(8, 33, .76, .113);
				case COSMOS -> blossoms(9, 14, .82, .153);
				case SUNFLOWER -> sunflower();
			}
			return new Patch(lower.toArray(Panel[]::new), upper.toArray(Panel[]::new));
		}

		private static Vec3 radial(double a) {
			return new Vec3(Math.cos(a), 0, Math.sin(a));
		}

		// Width runs horizontally. Split crossing strips at the block plane, keeping UVs continuous.
		private void strip(int slot, Vec3 start, Vec3 end, Vec3 width, double from, double to, int light) {
			int height = slot >= 40 ? 96 : slot >= 16 && slot <= 21 ? 64 : 32;
			float u = sprite.getU((slot % 8 * 32 + .5f) / 256);
			float u2 = sprite.getU((slot % 8 * 32 + 31.5f) / 256);
			double base = slot / 8 * 32 + height - .5;
			float v = sprite.getV((float) (base - from * (height - 1)) / 256);
			float v2 = sprite.getV((float) (base - to * (height - 1)) / 256);
			int color = 0xff000000 | light * 0x010101;
			if (start.y < 1 && end.y > 1) {
				double t = (1 - start.y) / (end.y - start.y);
				Vec3 seam = new Vec3(start.x + t * (end.x - start.x), 1, start.z + t * (end.z - start.z));
				float cut = v + (float) t * (v2 - v);
				panel(start, seam, width, u, u2, v, cut, color);
				panel(seam, end, width, u, u2, cut, v2, color);
			} else {
				panel(start, end, width, u, u2, v, v2, color);
			}
		}

		private void panel(Vec3 start, Vec3 end, Vec3 width, float u, float u2, float v, float v2, int color) {
			boolean high = start.y >= 1 && end.y >= 1;
			if (high) {
				start = start.subtract(UP);
				end = end.subtract(UP);
			}
			(high ? upper : lower).add(new Panel(start.subtract(width), start.add(width), end.add(width),
					end.subtract(width), u, u2, v, v2, color));
		}

		private void stem(Vec3 base, Vec3 tip, double radius) {
			int slot = radius > .02 ? 12 : 0;
			strip(slot, base, tip, new Vec3(radius, 0, 0), 0, 1, 230);
			strip(slot, base, tip, new Vec3(0, 0, radius), 0, 1, 204);
		}

		private void leaf(int slot, Vec3 base, double yaw, double length, double rise, double width) {
			Vec3 dir = radial(yaw);
			Vec3 across = dir.cross(UP).scale(width);
			Vec3 mid = base.add(dir.scale(length * .43)).add(0, rise * .78, 0);
			Vec3 end = base.add(dir.scale(length)).add(0, rise, 0);
			int shade = random.nextInt(176, 229);
			strip(slot, base, mid, across, 0, .5, shade);
			strip(slot, mid, end, across, .5, 1, shade + 25);
		}

		private void fern() {
			for (int i = 0; i < 10; i++) {
				double yaw = phase + i * 2.4 + random.nextDouble(-.46,.46);
				Vec3 dir = radial(yaw);
				Vec3 width = dir.cross(UP).scale(random.nextDouble(.11, .17));
				double h = random.nextDouble(.33, .56);
				Vec3 mid = origin.add(dir.scale(.18)).add(0, h, 0);
				Vec3 end = origin.add(dir.scale(i < 3 ? .28 : .51)).add(0, h + (i < 3 ? .18 : -.1), 0);
				strip(2, origin, mid, width, 0, .57, 192);
				strip(2, mid, end, width, .57, 1, random.nextInt(205, 256));
			}
		}

		private void clover() {
			for (int i = 0; i < 18; i++) {
				Vec3 dir = radial(phase + i * 2.4);
				Vec3 base = origin.add(dir.scale(.08 * Math.sqrt(i)));
				Vec3 head = base.add(dir.scale(.1)).add(0, random.nextDouble(.095, .24), 0);
				strip(0, base, head, dir.cross(UP).scale(.009), 0, 1, 206);
				double r = random.nextDouble(.12, .17);
				Vec3 axis = dir.scale(r).add(0, .05, 0);
				strip(1, head.subtract(axis), head.add(axis), dir.cross(UP).scale(r), 0, 1, random.nextInt(193, 256));
			}
		}

		private void sprays(Plant plant) {
			boolean wheat = plant == Plant.WHEAT || plant == Plant.TALL_WHEAT;
			boolean silver = plant == Plant.SILVER_GRASS;
			double height = switch (plant) {
				case SILVER_GRASS -> 1.79;
				case TALL_WHEAT -> 1.89;
				case WHEAT -> .99;
				case FOXTAIL -> .9;
				default -> .85;
			};
			boolean grass = silver || plant == Plant.FOXTAIL;
			int count = wheat ? 5 : grass ? 7 : 5;
			int flowering = grass ? random.nextInt(1, 3) : count;
			height *= random.nextDouble(.79, 1);
			for (int i = 0; i < count; i++) {
				int tile = switch (plant) {
					case TALL_WHEAT -> 40 + random.nextInt(3);
					case WHEAT -> 16 + random.nextInt(3);
					case SILVER_GRASS -> 20;
					case LAVENDER -> 21;
					default -> 19;
				};
				Vec3 dir = radial(phase + i * 2.4);
				double spread = Math.sqrt((double) i / count);
				Vec3 base = origin.add(dir.scale((wheat ? .37 : .29) * spread));
				double h = height * (i == 0 ? 1 : random.nextDouble(.72, .99));
				double lean = random.nextDouble(.06, wheat ? .17 : .34) * spread;
				Vec3 width = radial(phase + i * 2.4 + random.nextDouble(.68, 2.46)).scale(random.nextDouble(.13, .21));
				Vec3 mid = base.add(dir.scale(lean * .21)).add(0, h * .52, 0);
				Vec3 end = base.add(dir.scale(lean)).add(0, h, 0);
				int light = random.nextInt(193, 256);
				if (i < flowering) {
					strip(tile, base, mid, width, 0, .52, light);
					strip(tile, mid, end, width, .52, 1, light);
				} else {
					Vec3 bladeWidth = width.scale(.28);
					strip(5, base, mid, bladeWidth, 0, .52, light);
					strip(5, mid, end, bladeWidth, .52, 1, light);
				}
				if (i > 1) {
					double length = random.nextDouble(.18, .36);
					double lift = Math.min(.78, h * random.nextDouble(.28, .64));
					Vec3 bend = base.add(dir.scale(length * .32)).add(0, lift, 0);
					Vec3 point = base.add(dir.scale(length)).add(0, lift * (silver ? 1.04 : 1.24), 0);
					Vec3 across = dir.cross(UP).scale(silver ? .044 : .025);
					int blade = wheat ? 34 : 5;
					strip(blade, base, bend, across, 0, .59, light);
					strip(blade, bend, point, across, .59, 1, light);
				}
			}
		}

		private void disk(int tile, Vec3 center, Vec3 up, Vec3 right, double radius, int light) {
			Vec3 axis = up.scale(radius);
			strip(tile, center.subtract(axis), center.add(axis), right.scale(radius), 0, 1, light);
		}

		// A shallow cup keeps the outer petals lifted around the pollen disk even edge-on.
		private void petals(int tile, Vec3 head, Vec3 normal, Vec3 up, Vec3 right, double radius, double lift) {
			float u = (tile % 8) * 32 + .5f, v = (tile / 8) * 32 + .5f;
			var layer = head.y > 1 ? upper : lower;
			if (head.y > 1) head = head.subtract(UP);
			for (int i = -1; i <= 0; i++) {
				for (int j = -1; j <= 0; j++) {
					Vec3 a = head.add(right.scale(i * radius)).add(up.scale(j * radius))
							.add(normal.scale(-(i + j) * lift));
					Vec3 du = right.scale(radius).add(normal.scale((2*i + 1) * lift));
					Vec3 dv = up.scale(radius).add(normal.scale((2*j + 1) * lift));
					int light = 234 + (i + 1) * 8 + (j + 1) * 13;
					layer.add(new Panel(a, a.add(du), a.add(du).add(dv), a.add(dv),
							sprite.getU((u + (i + 1) * 15.5f) / 256), sprite.getU((u + (i + 2) * 15.5f) / 256),
							sprite.getV((v - j * 15.5f + 15.5f) / 256), sprite.getV((v - j * 15.5f) / 256),
							0xff000000 | light * 0x010101));
				}
			}
		}

		private void blossoms(int petals, int pollen, double height, double radius) {
			height *= random.nextDouble(.67,1.03);
			double yaw = phase;
			Vec3 dir = radial(yaw);
			Vec3 base = new Vec3(0,0,0);
			Vec3 head = base.add(dir.scale(random.nextDouble(.04,.23))).add(0,height,0);
			stem(base, head, .012);
			leaf(4, base, yaw + .6, .24, .18, .049);
			for (int j = 0; j < 3; j++)
				leaf(petals == 8 ? 4 : 3, base.lerp(head, .09 + j * .19), yaw + j * 2.4, .17, .12, .049);
			var normal = dir.scale(random.nextDouble(.23, .93)).add(UP).normalize();
			var right = dir.cross(UP);
			var up = normal.cross(right);
			double r = radius * random.nextDouble(.8, 1.06);
			petals(petals, head, normal, up, right, r, r * (petals == 7 ? .33 : .19));
			disk(11, head.subtract(normal.scale(.009)), up, right, r * .42, 192);
			disk(pollen, head.add(normal.scale(.009)), up, right, r * .27, 255);
		}

		private void sunflower() {
			Vec3 head = origin.add(random.nextDouble(-.09, .09), random.nextDouble(1.49, 1.55), .09);
			stem(origin, head, .036);
			for (int i = 0; i < 7; i++) {
				double yaw = phase + i * 2.4 + random.nextDouble(-.46,.46);
				leaf(13, origin.lerp(head, .13 + i * .112), yaw, random.nextDouble(.31, .47), .18, .145);
			}
			double yaw = Math.PI / 2 + random.nextDouble(-.25, .25);
			Vec3 dir = radial(yaw);
			Vec3 right = dir.cross(UP);
			Vec3 normal = dir.add(0, random.nextDouble(.18, .45), 0).normalize();
			Vec3 up = normal.cross(right);
			double r = random.nextDouble(.35, .405);
			// Close the side of the seed head between the green receptacle and the front disk.
			for (int i = 0; i < 12; i++) {
				double angle = i * Math.TAU / 12;
				Vec3 edge = head.add(right.scale(Math.cos(angle) * r * .405)).add(up.scale(Math.sin(angle) * r * .405));
				Vec3 tangent = up.scale(Math.cos(angle)).subtract(right.scale(Math.sin(angle)));
				strip(35, edge, edge.add(normal.scale(.07)), tangent.scale(r * .109), 0, 1, 206);
			}
			disk(11, head, up, right, r * .8, 210);
			disk(10, head.add(normal.scale(.023)), up, right, r * .92, 208);
			petals(10, head.add(normal.scale(.048)), normal, up, right, r, .019);
			disk(32, head.add(normal.scale(.07)), up, right, r * .46, 249);
		}
	}
}
