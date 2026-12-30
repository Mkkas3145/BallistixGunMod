package com.ballistic.world;

import com.ballistic.Ballistic;
import com.ballistic.Fixture;
import com.ballistic.FurnitureBlock;
import com.ballistic.ModBlocks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

public final class Highlands {
	static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, Ballistic.id("highlands"));
	private static final AttachmentType<GlobalPos> RETURN = AttachmentRegistry.createPersistent(
			Ballistic.id("highlands_return"), GlobalPos.CODEC);

	private Highlands() {}

	private static boolean oldFixture(BlockState state) {
		if (!state.is(ModBlocks.FURNITURE)) return false;
		var part=state.getValue(FurnitureBlock.PART);
		return part==Fixture.STRIP_LIGHT || part==Fixture.SURGICAL_LIGHT;
	}

	// Old saves can retain block light even after the source stops emitting.
	// Skip dark sections and only queue the old emitters, preserving player lights.
	private static void clearStoredLight(ServerLevel level,LevelChunk chunk,boolean generated) {
		if (!level.dimension().equals(WORLD)) return;
		var engine=level.getChunkSource().getLightEngine();
		var light=engine.getLayerListener(LightLayer.BLOCK);
		var sections=chunk.getSections();
		for (int i=0;i<sections.length;i++) {
			var section=sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(Highlands::oldFixture)) continue;
			var origin=SectionPos.of(chunk.getPos(),chunk.getSectionYFromSectionIndex(i));
			var data=light.getDataLayerData(origin);
			if (data==null || data.isEmpty()) continue;
			for (int y=0;y<16;y++) for (int z=0;z<16;z++) for (int x=0;x<16;x++)
				if (data.get(x,y,z)>=10 && oldFixture(section.getBlockState(x,y,z)))
					engine.checkBlock(origin.origin().offset(x,y,z));
		}
	}

	public static void init() {
		SpawnZone.init();
		CrowFlocks.init();
		ServerChunkEvents.CHUNK_LOAD.register(Highlands::clearStoredLight);
		ServerChunkEvents.CHUNK_LOAD.register((level,chunk,generated) -> {
			if (!generated && level.dimension().equals(WORLD)) {
				long seed=level.getChunkSource().randomState().seed();
				RuinedTown.repairDepotPosters(chunk,seed);
				GarrisonBuilder.upgradeLadders(chunk,seed);
				ServiceLot.upgradeCoffeeMachine(chunk,seed);
			}
		});
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, WORLD.identifier(), HighlandGenerator.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
				dispatcher.register(Commands.literal("ballistic")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("bot").executes(ctx -> com.ballistic.gun.ShootingBot.summon(ctx.getSource())))
						.then(Commands.literal("spawn").executes(ctx -> SpawnZone.enter(ctx.getSource())))
						.then(Commands.literal("highlands")
								.executes(ctx -> travel(ctx.getSource(), false, 0, false))
								.then(Commands.argument("island", IntegerArgument.integer(-1000, 1000))
										.executes(ctx -> travel(ctx.getSource(), false, IntegerArgument.getInteger(ctx, "island"),false))))
						.then(Commands.literal("base").executes(ctx -> travel(ctx.getSource(),false,0,true)))
						.then(Commands.literal("clearaisle").executes(ctx -> clearAisle(ctx.getSource())))
						.then(Commands.literal("settlements").executes(ctx -> locate(ctx.getSource(),false)))
						.then(Commands.literal("outposts").executes(ctx -> locate(ctx.getSource(),true)))
						.then(Commands.literal("back").executes(ctx -> travel(ctx.getSource(), true, 0,false)))));
	}

	private static int clearAisle(CommandSourceStack source) throws CommandSyntaxException {
		var player=source.getPlayerOrException();
		var level=player.level();
		int count=level.dimension().equals(WORLD) ? RuinedTown.clearShopPassages(level,player.blockPosition()) : -1;
		if (count<0) {
			source.sendFailure(Component.translatable("ballistic.highlands.market_required"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable(count==0 ?
				"ballistic.highlands.aisle_clear" : "ballistic.highlands.aisle_repaired"),false);
		return count;
	}

	private static int locate(CommandSourceStack source, boolean outposts) throws CommandSyntaxException {
		var player = source.getPlayerOrException();
		var level = player.level();
		if (!level.dimension().equals(WORLD)) {
			source.sendFailure(Component.translatable("ballistic.highlands.outside"));
			return 0;
		}
		var pos = player.blockPosition();
		var plan = SettlementPlan.at(level.getChunkSource().randomState().seed(), pos.getX(), pos.getZ());
		if (outposts) {
			var base=plan.base();
			if (base!=null) source.sendSuccess(() -> Component.translatable("ballistic.highlands.base",base.x(),base.z()),false);
			var sites=plan.outposts().sites;
			for (var kind:OutpostPlan.Kind.values()) {
				sites.stream().filter(site -> site.kind()==kind)
						.min(java.util.Comparator.comparingDouble(site -> Math.hypot(site.x()-pos.getX(),site.z()-pos.getZ())))
						.ifPresent(site -> source.sendSuccess(() -> Component.translatable(
								"ballistic.highlands."+kind.name().toLowerCase(java.util.Locale.ROOT),site.x(),site.z()),false));
			}
			return sites.size()+(base==null?0:1);
		}
		for (boolean city : new boolean[]{true, false}) {
			var coordinates = plan.towns().stream().filter(t -> t.city() == city)
					.sorted(java.util.Comparator.comparingDouble(t -> Math.hypot(t.x()-pos.getX(),t.z()-pos.getZ())))
					.map(t -> "(" + t.x() + ", " + t.z() + ")")
					.collect(java.util.stream.Collectors.joining("  "));
			source.sendSuccess(() -> Component.translatable(city ? "ballistic.highlands.cities" :
					"ballistic.highlands.villages", coordinates), false);
		}
		return plan.towns().size();
	}

	private static int travel(CommandSourceStack source, boolean back, int island,boolean toBase) throws CommandSyntaxException {
		var player = source.getPlayerOrException();
		var server = source.getServer();
		var origin = GlobalPos.of(player.level().dimension(), player.blockPosition());
		if (back && SpawnZone.contains(player.level())) return SpawnZone.leave(source);
		boolean inside = origin.dimension().equals(WORLD);
		if (back && !inside) {
			source.sendFailure(Component.translatable("ballistic.highlands.outside"));
			return 0;
		}
		var data = (AttachmentTarget)player;
		GlobalPos saved = back ? data.getAttached(RETURN) : null;
		ServerLevel level = back ? (saved == null ? server.overworld() : server.getLevel(saved.dimension()))
				: server.getLevel(WORLD);
		if (level == null) {
			source.sendFailure(Component.translatable("ballistic.highlands.unavailable"));
			return 0;
		}
		BlockPos target = !back ? new BlockPos(island * HighlandTerrain.REGION, 81, 0) : saved == null ? level.getRespawnData().pos() : saved.pos();
		if (toBase) {
			var pos=inside?origin.pos():BlockPos.ZERO;
			var base=SettlementPlan.at(level.getChunkSource().randomState().seed(),pos.getX(),pos.getZ()).base();
			if (base==null) {
				source.sendFailure(Component.translatable("ballistic.highlands.no_base"));
				return 0;
			}
			target=new BlockPos(base.x(),base.y()+1,base.z()+GarrisonPlan.D+5);
		}
		BlockPos landing = safeLanding(level,target);
		if (landing == null || !player.teleportTo(level,landing.getX()+.5,landing.getY(),landing.getZ()+.5,
				Set.of(), toBase?180:player.getYRot(),toBase?0:player.getXRot(),true)) {
			source.sendFailure(Component.translatable("ballistic.highlands.unsafe"));
			return 0;
		}
		player.resetFallDistance();
		if (back) data.removeAttached(RETURN);
		else if (!inside && !(origin.dimension().equals(SpawnZone.WORLD) && data.getAttached(RETURN)!=null))
			data.setAttached(RETURN,origin);
		return 1;
	}

	static BlockPos safeLanding(ServerLevel level, BlockPos target) {
		for (BlockPos nearby : BlockPos.withinBoxByManhattanDistance(target, 5, 3, 5))
			if (clear(level, nearby)) return nearby.immutable();
		for (BlockPos nearby : BlockPos.withinBoxByManhattanDistance(target, 8, 0, 8)) {
			if (!level.getWorldBorder().isWithinBounds(nearby)) continue;
			BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,nearby);
			if (clear(level,surface)) return surface;
		}
		return null;
	}

	private static boolean clear(ServerLevel level, BlockPos pos) {
		if (!level.isInWorldBounds(pos.below()) || !level.isInWorldBounds(pos.above())
				|| !level.getWorldBorder().isWithinBounds(pos)) return false;
		var below = level.getBlockState(pos.below());
		return below.isFaceSturdy(level,pos.below(),Direction.UP) && !below.is(Blocks.MAGMA_BLOCK)
				&& level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above());
	}
}
