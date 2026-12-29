package com.ballistic.world;

import com.ballistic.Ballistic;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.Level;
import java.util.Set;

public final class SpawnZone {
	static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION,Ballistic.id("spawn"));
	private static final BlockPos ARRIVAL = new BlockPos(DepotBuilder.CENTER,DepotBuilder.FLOOR+1,11);
	private static final AttachmentType<GlobalPos> RETURN = AttachmentRegistry.createPersistent(
			Ballistic.id("spawn_return"), GlobalPos.CODEC);

	private SpawnZone() {}

	public static boolean contains(Level level) { return level.dimension().equals(WORLD); }

	static void init() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR,WORLD.identifier(),SpawnGenerator.CODEC);
		ServerChunkEvents.CHUNK_LOAD.register((level,chunk,generated) -> {
			if (!generated && contains(level)) DepotBuilder.upgradeDepot(chunk);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount) ->
				!contains(entity.level()) || source.is(DamageTypes.GENERIC_KILL));
		PlayerBlockBreakEvents.BEFORE.register((level,player,pos,state,entity) -> !contains(level) || player.isCreative());
		UseBlockCallback.EVENT.register((player,level,hand,hit) -> {
			if (!contains(level) || player.isCreative() || player.isSpectator()) return InteractionResult.PASS;
			var item=player.getItemInHand(hand).getItem();
			return item instanceof BlockItem || item instanceof BucketItem || item==Items.FLINT_AND_STEEL || item==Items.FIRE_CHARGE
					? InteractionResult.FAIL : InteractionResult.PASS;
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (!contains(level)) return;
			for (var player : level.players()) {
				// A second boundary catches pearls, vehicles and spectator flight through the shell.
				double distance=Math.max(Math.abs(player.getX()-DepotBuilder.CENTER-.5),Math.abs(player.getZ()-.5));
				if (distance>=DepotBuilder.WALL+.5 || player.getY()<DepotBuilder.FLOOR-1
						|| player.getY()>=DepotBuilder.FLOOR+DepotBuilder.CEILING) {
					player.stopRiding();
					player.setDeltaMovement(0,0,0);
					land(player,level,ARRIVAL);
				}
			}
		});
	}

	private static boolean land(ServerPlayer player,ServerLevel level,BlockPos pos) {
		if (level==null) return false;
		var at=Highlands.safeLanding(level,pos);
		if (at==null || !player.teleportTo(level,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),
				contains(level)?180:player.getYRot(),0,true)) return false;
		player.resetFallDistance();
		return true;
	}

	static int enter(CommandSourceStack source) throws CommandSyntaxException {
		var player=source.getPlayerOrException();
		var origin=GlobalPos.of(player.level().dimension(),player.blockPosition());
		if (!land(player,source.getServer().getLevel(WORLD),ARRIVAL)) {
			source.sendFailure(Component.translatable("ballistic.highlands.unsafe"));
			return 0;
		}
		if (!origin.dimension().equals(WORLD)) ((AttachmentTarget)player).setAttached(RETURN,origin);
		return 1;
	}

	static int leave(CommandSourceStack source) throws CommandSyntaxException {
		var player=source.getPlayerOrException();
		var data=(AttachmentTarget)player;
		var saved=data.getAttached(RETURN);
		var level=saved==null?source.getServer().overworld():source.getServer().getLevel(saved.dimension());
		if (!land(player,level,saved==null?level.getRespawnData().pos():saved.pos())) {
			source.sendFailure(Component.translatable("ballistic.highlands.unsafe"));
			return 0;
		}
		data.removeAttached(RETURN);
		return 1;
	}
}
