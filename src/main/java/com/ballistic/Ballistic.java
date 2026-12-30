package com.ballistic;

import com.ballistic.gun.FirePayload;
import com.ballistic.gun.TracerPayload;
import com.ballistic.gun.BlastPayload;
import com.ballistic.gun.GunFire;
import com.ballistic.gun.WindowImpact;
import com.ballistic.gun.WindowPayload;
import com.ballistic.gun.GunReload;
import com.ballistic.gun.ReloadPayload;
import com.ballistic.item.ModItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Ballistic implements ModInitializer {
	public static final String MOD_ID = "ballistic";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModComponents.init();
		ModItems.init();
		ModBlocks.init();
		PaneData.init();
		GlassChip.init();
		com.ballistic.world.Highlands.init();
		PayloadTypeRegistry.clientboundPlay().register(com.ballistic.world.FlockPayload.TYPE, com.ballistic.world.FlockPayload.CODEC);
		com.ballistic.item.TransfusionItem.init();
		ModSounds.init();
		com.ballistic.gun.ThrowAction.init();
		PayloadTypeRegistry.serverboundPlay().register(WindowPayload.TYPE,WindowPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(WindowPayload.TYPE,(payload,context)->{
			if (payload.melee()) WindowImpact.swing(context.player());
			else GunFire.glass(context.player(),payload.shotId(),payload.step());
		});
		PayloadTypeRegistry.serverboundPlay().register(FirePayload.TYPE, FirePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ReloadPayload.TYPE, ReloadPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(com.ballistic.gun.AimPayload.TYPE, com.ballistic.gun.AimPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(com.ballistic.gun.OpenPartsPayload.TYPE, com.ballistic.gun.OpenPartsPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(com.ballistic.gun.FireModePayload.TYPE, com.ballistic.gun.FireModePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(com.ballistic.gun.FireModePayload.TYPE,
				(payload, context) -> com.ballistic.gun.FireMode.set(context.player(), payload.mode()));
		com.ballistic.gun.GunPartsMenu.init();
		PayloadTypeRegistry.clientboundPlay().register(com.ballistic.gun.PosePayload.TYPE, com.ballistic.gun.PosePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TracerPayload.TYPE, TracerPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BlastPayload.TYPE, BlastPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(com.ballistic.gun.BloodPayload.TYPE, com.ballistic.gun.BloodPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(com.ballistic.gun.HitPayload.TYPE, com.ballistic.gun.HitPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(com.ballistic.gun.HitPayload.TYPE,
				(payload, context) -> GunFire.hit(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(FirePayload.TYPE,
				(payload, context) -> GunFire.fire(context.player(), payload));
		com.ballistic.gun.PosePayload.initTracking();
		ServerPlayNetworking.registerGlobalReceiver(com.ballistic.gun.AimPayload.TYPE,
				(payload, context) -> com.ballistic.gun.PosePayload.broadcast(context.player(), com.ballistic.gun.PosePayload.AIM,
						payload.aiming() ? 1 : 0));
		ServerPlayNetworking.registerGlobalReceiver(com.ballistic.gun.OpenPartsPayload.TYPE,
				(payload, context) -> com.ballistic.gun.GunPartsMenu.open(context.player(), payload.slot()));
		PayloadTypeRegistry.serverboundPlay().register(com.ballistic.gun.ReloadStopPayload.TYPE, com.ballistic.gun.ReloadStopPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(com.ballistic.gun.ReloadStopPayload.TYPE,
				(payload, context) -> GunReload.stopEarly(context.player(), payload.rounds()));
		ServerPlayNetworking.registerGlobalReceiver(ReloadPayload.TYPE,
				(payload, context) -> GunReload.start(context.player()));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(GunReload::tick);
		PayloadTypeRegistry.clientboundPlay().register(com.ballistic.gun.FlamePayload.TYPE, com.ballistic.gun.FlamePayload.CODEC);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(com.ballistic.gun.Flamethrower::tick);
		LOGGER.info("BALLISTIC loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
