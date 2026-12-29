package com.ballistic;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class ModBlocks {
	public static final Block RELIEF_STONE = register("relief_stone", Blocks.STONE, Block::new);

	// Building blocks keep their chosen finish, even in the shade or without support.
	public static final Block RIVER_GRAVEL = register("river_gravel", Blocks.GRAVEL, Block::new);
	public static final Block SOIL = register("soil", Blocks.DIRT, Block::new);
	public static final Block FARMLAND = register("farmland", Blocks.FARMLAND, p -> new FarmlandBlock(SOIL, p));
	public static final Block DEEP_ROCK = register("deep_rock", Blocks.DEEPSLATE, Block::new);
	public static final Block BEDROCK = register("bedrock", Blocks.BEDROCK, Block::new);
	public static final Block ASPHALT = register("asphalt", Blocks.STONE, Block::new);
	public static final Block CRACKED_ASPHALT = register("cracked_asphalt", Blocks.STONE, Block::new);
	// Scenery only. These blocks have no inventory form.
	private static Block scenery(String name, Block base, Function<BlockBehaviour.Properties, Block> factory) {
		var key=ResourceKey.create(Registries.BLOCK,Ballistic.id(name));
		return Registry.register(BuiltInRegistries.BLOCK,key,
				factory.apply(BlockBehaviour.Properties.ofFullCopy(base).setId(key).noLootTable()));
	}
	public static final Block DEPOT_BOUNDARY = scenery("depot_boundary",Blocks.BARRIER,BarrierBlock::new);
	public static final Block DEPOT_LADDER = scenery("depot_ladder",Blocks.IRON_BARS,
			p -> new LadderBlock(p.sound(BlockSoundSets.IRON).strength(2.5f,6f)));
	public static final Block STEEL_BARS = scenery("steel_bars",Blocks.IRON_BARS,IronBarsBlock::new);
	public static final Block DEPOT_FITTING = scenery("depot_fitting",Blocks.IRON_BLOCK,DepotFittingBlock::new);
	public static final Block DEPOT_SKYLIGHT = scenery("depot_skylight",Blocks.GLASS,Block::new);
	public static final Block SAFETY_YELLOW = scenery("safety_yellow",Blocks.IRON_BLOCK,Block::new);
	public static final Block YELLOW_ROAD_PAINT = scenery("yellow_road_paint",ASPHALT,Block::new);
	public static final Block DEPOT_BEACON = scenery("depot_beacon",Blocks.IRON_BLOCK,p -> new Block(p.noOcclusion().lightLevel(state -> 15)) {
		@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
			return box(2,0,2,14,13,14);
		}
	});
	public static final Block DEPOT_LIGHT = scenery("depot_light",Blocks.IRON_BLOCK,p -> new Block(p.lightLevel(state -> 15)));
	public static final Block RANGE_TARGET = scenery("range_target",Blocks.IRON_BLOCK,Block::new);
	public static final Block HELICOPTER = scenery("helicopter",Blocks.IRON_BLOCK,HelicopterBlock::new);
	public static final Block DEPOT_SIGN = depotSign();
	private static Block depotSign() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("depot_sign"));
		return Registry.register(BuiltInRegistries.BLOCK,key,
				new DepotSignBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).setId(key)));
	}
	public static final Block ROOF_PANEL = roofPanel();
	private static Block roofPanel() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("roof_panel"));
		return Registry.register(BuiltInRegistries.BLOCK,key,
				new RoofPanelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BRICKS).setId(key)));
	}
	public static final Block STREET_FIXTURE = scenery("street_fixture", Blocks.IRON_BLOCK, StreetFixtureBlock::new);
	public static final Block UTILITY_LINE = scenery("utility_line", Blocks.IRON_BLOCK, UtilityLineBlock::new);
	public static final Block SIDEWALK = register("sidewalk", Blocks.STONE, Block::new);
	public static final Block WARNING_TILE = register("warning_tile", Blocks.STONE, Block::new);
	public static final Block MANHOLE = register("manhole", Blocks.IRON_BLOCK, Block::new);
	public static final Block STRIPE_X = scenery("stripe_x", ASPHALT, Block::new);
	public static final Block STRIPE_Z = scenery("stripe_z", ASPHALT, Block::new);
	public static final Block RUIN_DETAIL = ruinDetail();
	private static Block ruinDetail() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("ruin_detail"));
		return Registry.register(BuiltInRegistries.BLOCK, key,
				new RuinDetailBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
						.instrument(NoteBlockInstrument.BASS).ignitedByLava().setId(key)));
	}

	public static final Block FURNITURE = furniture();
	public static final Item HOME_BED = homeBed();

	private static Item homeBed() {
		var key = ResourceKey.create(Registries.ITEM, Ballistic.id("home_bed"));
		return Registry.register(BuiltInRegistries.ITEM, key, new HomeBedItem(FURNITURE, new Item.Properties().setId(key)));
	}

	private static Block furniture() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("furniture"));
		return Registry.register(BuiltInRegistries.BLOCK, key,
				new FurnitureBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).setId(key)));
	}

	public static final Block ROAD_PROP = roadProp();
	private static Block roadProp() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("road_prop"));
		return Registry.register(BuiltInRegistries.BLOCK, key,
				new RoadPropBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).setId(key)));
	}

	public static final Block ROAD_PAINT = register("road_paint", Blocks.STONE, RoadPaintBlock::new);
	public static final Block RUSTED_STEEL = register("rusted_steel", Blocks.IRON_BLOCK, Block::new);
	public static final Block OLIVE_STEEL = register("olive_steel", Blocks.IRON_BLOCK, Block::new);
	public static final Block RED_PANEL = register("red_panel", Blocks.IRON_BLOCK, Block::new);
	public static final Block VENT_GRILLE = register("vent_grille", Blocks.IRON_BLOCK, Block::new);
	public static final Block HAZARD_BARRIER = register("hazard_barrier", Blocks.STONE, RoadBarrierBlock::new);
	public static final Block DUSTY_GLASS = register("dusty_glass", Blocks.GLASS_PANE, IronBarsBlock::new);
	public static final Block DAMAGED_PANE = damagedPane();
	private static Block damagedPane() {
		var key=ResourceKey.create(Registries.BLOCK,Ballistic.id("damaged_pane"));
		return Registry.register(BuiltInRegistries.BLOCK,key,
				new DamagedPane(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS_PANE).setId(key)));
	}
	public static final Block RUBBER_BLOCK = register("rubber_block", Blocks.BLACKSTONE, Block::new);
	public static final List<Block> URBAN = List.of(SIDEWALK, WARNING_TILE, MANHOLE, CRACKED_ASPHALT, ROAD_PAINT, RUSTED_STEEL, OLIVE_STEEL,
			RED_PANEL, VENT_GRILLE, HAZARD_BARRIER, DUSTY_GLASS, RUBBER_BLOCK);
	public static final Block ALPINE_SNOW = register("alpine_snow", Blocks.SNOW_BLOCK, Block::new);
	public static final Block PINE_NEEDLES = register("pine_needles", Blocks.OAK_LEAVES, Block::new);
	public static final Block OAK_LEAVES = register("oak_leaves", Blocks.OAK_LEAVES, Block::new);
	public static final Block SPRING_WATER = registerWater();

	private static Block registerWater() {
		var key = ResourceKey.create(Registries.BLOCK, Ballistic.id("spring_water"));
		return Registry.register(BuiltInRegistries.BLOCK, key, new LiquidBlock(Fluids.WATER,
				BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).setId(key)));
	}

	public static final Block MEADOW_GRASS = register("meadow_grass", Blocks.DIRT, p -> new Block(p.mapColor(MapColor.GRASS).sound(BlockSoundSets.GRASS)));
	public static final Block DRY_GRASS = register("dry_grass", Blocks.DIRT, p -> new Block(p.mapColor(MapColor.SAND).sound(BlockSoundSets.GRASS)));
	public static final Block MOSSY_SOIL = register("mossy_soil", Blocks.DIRT, p -> new Block(p.mapColor(MapColor.COLOR_GREEN).sound(BlockSoundSets.MOSS)));
	public static final Block FOREST_FLOOR = register("forest_floor", Blocks.DIRT, p -> new Block(p.sound(BlockSoundSets.GRASS)));
	public static final Block WET_MUD = register("wet_mud", Blocks.MUD, Block::new);
	public static final Block FINE_SAND = register("fine_sand", Blocks.SAND, Block::new);
	public static final List<Block> TERRAIN = List.of(
			MEADOW_GRASS,
			DRY_GRASS,
			MOSSY_SOIL,
			FOREST_FLOOR,
			SOIL,
			WET_MUD,
			FINE_SAND,
			RIVER_GRAVEL);

	public static final Block WILD_GRASS = register("wild_grass", Blocks.SHORT_GRASS, WildGrassBlock::new);
	public static final Block TALL_WILD_GRASS = register("tall_wild_grass", Blocks.TALL_GRASS, TallWildGrassBlock::new);

	public enum Plant {
		CLOVER(5),
		BRACKEN(11),
		FOXTAIL(13),
		SILVER_GRASS(27),
		DAISY(10),
		FIELD_POPPY(12),
		CORNFLOWER(12),
		COSMOS(14),
		LAVENDER(13),
		WHEAT(15),
		TALL_WHEAT(28),
		SUNFLOWER(31);

		private final int height;

		Plant(int height) {
			this.height = height;
		}
	}

	public static final Map<Block, Plant> PLANTS = plants();

	private static Map<Block, Plant> plants() {
		var plants = new LinkedHashMap<Block, Plant>();
		for (Plant plant : Plant.values()) {
			String name = plant.name().toLowerCase(java.util.Locale.ROOT);
			Block block;
			if (plant == Plant.SUNFLOWER)
				block = register(name, Blocks.SUNFLOWER, Sunflower::new);
			else if (plant.height > 16)
				block = register(name, Blocks.TALL_GRASS, p -> new TallWildGrassBlock(p, plant.height - 16));
			else
				block = register(name, Blocks.SHORT_GRASS, p -> new WildGrassBlock(p, plant.height));
			plants.put(block, plant);
		}
		return Collections.unmodifiableMap(plants);
	}

	public static final List<Block> TILES = List.of(
			register("white_porcelain_tiles", Blocks.STONE, TileBlock::new),
			register("charcoal_porcelain_tiles", Blocks.STONE, TileBlock::new),
			register("white_marble_tiles", Blocks.STONE, TileBlock::new),
			register("black_marble_tiles", Blocks.STONE, TileBlock::new),
			register("travertine_tiles", Blocks.STONE, TileBlock::new),
			register("slate_tiles", Blocks.STONE, TileBlock::new),
			register("terracotta_tiles", Blocks.STONE, TileBlock::new),
			register("terrazzo_tiles", Blocks.STONE, TileBlock::new),
			register("white_subway_tiles", Blocks.STONE, TileBlock::new),
			register("jade_weave_tiles", Blocks.STONE, TileBlock::new),
			register("pool_mosaic_tiles", Blocks.STONE, TileBlock::new),
			register("azulejo_tiles", Blocks.STONE, TileBlock::new));

	public record Timber(Block log, Block wood, Block strippedLog, Block strippedWood, Block planks,
			Block stairs, Block slab, Block fence, Block gate, Block door, Block trapdoor) {
		List<Block> blocks() {
			return List.of(log, wood, strippedLog, strippedWood, planks, stairs, slab, fence, gate, door, trapdoor);
		}
	}

	private static final Timber PINE = timber("pine", Blocks.OAK_LOG, Blocks.OAK_PLANKS);
	public static final Block PINE_LOG = PINE.log();
	private static final Timber WHITE_OAK = timber("white_oak", Blocks.OAK_LOG, Blocks.OAK_PLANKS);
	public static final Block OAK_LOG = WHITE_OAK.log();
	public static final List<Timber> TIMBERS = List.of(
			PINE,
			timber("spruce", Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS),
			timber("douglas_fir", Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS),
			timber("larch", Blocks.OAK_LOG, Blocks.OAK_PLANKS),
			timber("sugi", Blocks.JUNGLE_LOG, Blocks.JUNGLE_PLANKS),
			timber("hinoki", Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS),
			WHITE_OAK,
			timber("birch", Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS),
			timber("maple", Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS),
			timber("beech", Blocks.OAK_LOG, Blocks.OAK_PLANKS),
			timber("ash", Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS),
			timber("walnut", Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS));

	public static final List<BuildingSet> BUILDINGS = BuildingSet.registerAll();
	public static final Block CONCRETE = BUILDINGS.stream().filter(set -> set.id().equals("fair_concrete"))
			.findFirst().orElseThrow().block();

	private ModBlocks() {}

	private static Timber timber(String name, Block log, Block planks) {
		Block boards = register(name + "_planks", planks, GroovedPlanks::new);
		var type = BlockSetType.DEFAULT_WOOD;
		return new Timber(
				register(name + "_log", log, BarkPillar::new),
				register(name + "_wood", log, BarkPillar::new),
				register("stripped_" + name + "_log", log, RotatedPillarBlock::new),
				register("stripped_" + name + "_wood", log, RotatedPillarBlock::new),
				boards,
				register(name + "_stairs", planks, p -> new StairBlock(boards.defaultBlockState(), p.noOcclusion())),
				register(name + "_slab", Blocks.OAK_SLAB, GroovedSlab::new),
				register(name + "_fence", Blocks.OAK_FENCE, FenceBlock::new),
				register(name + "_fence_gate", Blocks.OAK_FENCE_GATE, p -> new FenceGateBlock(WoodType.OAK, p)),
				register(name + "_door", Blocks.OAK_DOOR, p -> new DoorBlock(type, p)),
				register(name + "_trapdoor", Blocks.OAK_TRAPDOOR, p -> new TrapDoorBlock(type, p)));
	}

	private static final class WildGrassBlock extends VegetationBlock {
		private final VoxelShape outline;

		WildGrassBlock(Properties properties) {
			this(properties, 11);
		}

		WildGrassBlock(Properties properties, int height) {
			// The mesh varies the roots in X/Z. Vanilla short grass also offsets Y.
			super(properties.offsetType(BlockBehaviour.OffsetType.NONE));
			outline = Block.column(14, 0, height);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return outline;
		}
	}

	private static class TallWildGrassBlock extends DoublePlantBlock {
		private static final VoxelShape BASE = Block.column(14, 0, 16);
		private final VoxelShape top;

		TallWildGrassBlock(Properties properties) {
			this(properties, 13);
		}

		TallWildGrassBlock(Properties properties, int height) {
			super(properties.offsetType(BlockBehaviour.OffsetType.NONE));
			top = Block.column(12, 0, height);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return state.getValue(HALF) == DoubleBlockHalf.UPPER ? top : BASE;
		}
	}

	private static final class Sunflower extends TallWildGrassBlock {
		Sunflower(Properties properties) {
			super(properties, 15);
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			super.createBlockStateDefinition(builder);
			builder.add(BlockStateProperties.HORIZONTAL_FACING);
		}

		@Override
		public BlockState getStateForPlacement(BlockPlaceContext context) {
			BlockState state = super.getStateForPlacement(context);
			return state == null ? null : state.setValue(BlockStateProperties.HORIZONTAL_FACING,
					context.getHorizontalDirection().getOpposite());
		}

		@Override
		public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
			// DoublePlantBlock normally resets all other properties on the upper half.
			level.setBlockAndUpdate(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER));
		}

		@Override
		protected BlockState rotate(BlockState state, Rotation rotation) {
			var facing = BlockStateProperties.HORIZONTAL_FACING;
			return state.setValue(facing, rotation.rotate(state.getValue(facing)));
		}

		@Override
		protected BlockState mirror(BlockState state, Mirror mirror) {
			return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
		}
	}

	// The mortar sits below the tile tops. Keep the backing block visible in the gap.
	private static final class TileBlock extends Block {
		TileBlock(Properties properties) {
			super(properties.noOcclusion());
		}

		@Override
		protected int getLightDampening(BlockState state) {
			return 15;
		}
	}

	// Corners and seams reveal the block behind the wood. Keep the normal collision
	// and light blocking of full blocks even though they no longer hide adjacent faces.
	private static final class BarkPillar extends RotatedPillarBlock {
		BarkPillar(Properties properties) {
			super(properties.noOcclusion());
		}

		@Override
		protected int getLightDampening(BlockState state) {
			return 15;
		}
	}

	private static final class GroovedPlanks extends Block {
		GroovedPlanks(Properties properties) {
			super(properties.noOcclusion());
		}

		@Override
		protected int getLightDampening(BlockState state) {
			return 15;
		}

		@Override
		protected boolean skipRendering(BlockState state, BlockState neighbor, Direction side) {
			// Only the side profiles match across a join. Floor and ceiling seams are offset.
			return side.getAxis().isHorizontal() && neighbor.getBlock() instanceof GroovedPlanks;
		}
	}

	private static final class GroovedSlab extends SlabBlock {
		GroovedSlab(Properties properties) {
			super(properties.noOcclusion());
		}

		@Override
		protected int getLightDampening(BlockState state) {
			return state.getValue(TYPE) == SlabType.DOUBLE ? 15 : super.getLightDampening(state);
		}
	}

	static Block register(String name, Block base, Function<BlockBehaviour.Properties, Block> factory) {
		var id = Ballistic.id(name);
		var blockKey = ResourceKey.create(Registries.BLOCK, id);
		var itemKey = ResourceKey.create(Registries.ITEM, id);
		Block block = Registry.register(BuiltInRegistries.BLOCK, blockKey,
				factory.apply(BlockBehaviour.Properties.ofFullCopy(base).setId(blockKey)));
		var item = new Item.Properties().setId(itemKey).useBlockDescriptionPrefix();
		Registry.register(BuiltInRegistries.ITEM, itemKey,
				block instanceof DoorBlock || block instanceof DoublePlantBlock
						? new DoubleHighBlockItem(block, item) : new BlockItem(block, item));
		return block;
	}

	public static void init() {
		var fire = FlammableBlockRegistry.getDefaultInstance();
		fire.add(PINE_NEEDLES, 30, 60);
		fire.add(OAK_LEAVES, 30, 60);
		fire.add(WILD_GRASS, 60, 100);
		fire.add(TALL_WILD_GRASS, 60, 100);
		PLANTS.keySet().forEach(block -> fire.add(block, 60, 100));
		for (Timber wood : TIMBERS) {
			for (Block b : List.of(wood.log(), wood.wood(), wood.strippedLog(), wood.strippedWood())) fire.add(b, 5, 5);
			for (Block b : List.of(wood.planks(), wood.stairs(), wood.slab(), wood.fence(), wood.gate())) fire.add(b, 5, 20);
		}
		for (var set : BUILDINGS) {
			if (set.base() == Blocks.OAK_PLANKS) set.forEach(block -> fire.add(block, 5, 20));
			if (set.base() == Blocks.HAY_BLOCK) set.forEach(block -> fire.add(block, 60, 60));
		}
		// Extend hoe tilling and axe stripping without replacing the vanilla transformer or other mods' rules.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			var transformer = player.getItemInHand(hand).get(DataComponents.BLOCK_TRANSFORMER);
			if (transformer == null || player.isSpectator() || !player.getAbilities().mayBuild) return InteractionResult.PASS;
			if (transformer.is(BlockTransformers.HOE) && TERRAIN.contains(level.getBlockState(hit.getBlockPos()).getBlock())) {
				var hoe = level.registryAccess().lookupOrThrow(Registries.BLOCK_TRANSFORMER)
						.getValue(Ballistic.id("till_soil"));
				return hoe == null ? InteractionResult.PASS : hoe.transformBlock(new UseOnContext(player, hand, hit));
			}
			if (!transformer.is(BlockTransformers.AXE))
				return InteractionResult.PASS;
			Block block = level.getBlockState(hit.getBlockPos()).getBlock();
			for (Timber wood : TIMBERS) {
				if (block == wood.log() || block == wood.wood()) {
					var strip = level.registryAccess().lookupOrThrow(Registries.BLOCK_TRANSFORMER)
							.getValue(Ballistic.id("strip_timber"));
					if (strip != null) return strip.transformBlock(new UseOnContext(player, hand, hit));
				}
			}
			return InteractionResult.PASS;
		});
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Ballistic.id("three_blocks"), FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.ballistic.three_blocks"))
				.icon(() -> new ItemStack(RELIEF_STONE))
				.displayItems((parameters, output) -> {
					output.accept(RELIEF_STONE);
					TERRAIN.forEach(output::accept);
					output.accept(FARMLAND);
					output.accept(DEEP_ROCK);
					output.accept(BEDROCK);
					output.accept(ALPINE_SNOW);
					output.accept(ASPHALT);
					URBAN.forEach(output::accept);
					output.accept(HOME_BED);
					output.accept(PINE_NEEDLES);
					output.accept(OAK_LEAVES);
					output.accept(WILD_GRASS);
					output.accept(TALL_WILD_GRASS);
					PLANTS.keySet().forEach(output::accept);
					TILES.forEach(output::accept);
					for (var set : BUILDINGS) set.forEach(output::accept);
					for (Timber wood : TIMBERS) wood.blocks().forEach(output::accept);
				}).build());
	}
}
