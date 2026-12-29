package com.ballistic.client;

import com.ballistic.client.impact.BlockImpactEffects;
import com.ballistic.client.impact.BloodEffects;
import com.ballistic.gun.BloodPayload;
import com.ballistic.client.render.BloodMist;
import com.ballistic.client.render.MuzzleLight;
import com.ballistic.gun.TracerPayload;
import com.ballistic.gun.BlastPayload;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

public class BallisticClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		net.minecraft.client.renderer.entity.EntityRenderers.register(
				net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
				com.ballistic.GlassChip.TYPE,com.ballistic.client.render.ChipRenderer::new);
		net.minecraft.client.renderer.entity.EntityRenderers.register(
				net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
				com.ballistic.gun.Grenade.TYPE,com.ballistic.client.render.GrenadeRenderer::new);
		com.ballistic.client.render.ReliefBlockModel.init();
		com.ballistic.client.render.TileModel.init();
		com.ballistic.client.render.TimberModel.init();
		com.ballistic.client.render.WildGrassModel.init();
		com.ballistic.client.render.MeadowPlantModel.init();
		com.ballistic.client.render.RoadPropModel.init();
		com.ballistic.client.render.CanopyModel.init();
		com.ballistic.client.render.BuildingModel.init();
		com.ballistic.client.render.RoofPanelModel.init();
		com.ballistic.client.render.MaterialBlendModel.init();
		ClientTickEvents.END_CLIENT_TICK.register(com.ballistic.client.render.HighlandAir::tick);
		ClientTickEvents.END_CLIENT_TICK.register(AimState::tick);
		ClientTickEvents.END_CLIENT_TICK.register(BatSwing::tick);
		ClientTickEvents.END_CLIENT_TICK.register(com.ballistic.client.sound.MedicalSounds::tick);
		ClientTickEvents.END_CLIENT_TICK.register(SprintState::tick);
		// 파츠 화면
		net.minecraft.client.gui.screens.MenuScreens.register(
				(net.minecraft.core.WritableRegistry<net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<?, ?>>)
						net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
				com.ballistic.gun.GunPartsMenu.TYPE, com.ballistic.client.gui.GunPartsScreen::new);
		com.ballistic.item.GunItem.openParts = slot -> {
			if (ClientPlayNetworking.canSend(com.ballistic.gun.OpenPartsPayload.TYPE)) {
				ClientPlayNetworking.send(new com.ballistic.gun.OpenPartsPayload(slot));
			}
		};
		AmmoState.init();
		InspectState.init();
		FireModeState.init();
		BloodMist.init();
		MuzzleLight.init();
		com.ballistic.client.render.GrenadeEffects.init();
		com.ballistic.client.render.FlameStream.init();
		ClientTickEvents.END_CLIENT_TICK.register(com.ballistic.client.render.FlameStream::tick);
		// 남이 뿜는 불줄기: 서버가 알려 오는 동안 그 사람의 분사구에서 내 화면의 불줄기를 잇는다 (내 것은 방아쇠로 직접 잇는다)
		ClientPlayNetworking.registerGlobalReceiver(com.ballistic.gun.FlamePayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			if (client.level != null && (client.player == null || client.player.getId() != payload.shooterId())) {
				com.ballistic.client.render.FlameStream.hold(client.level, payload.shooterId(), false);
			}
		});
		com.ballistic.client.render.ScopeLens.init();
		ClientTickEvents.END_CLIENT_TICK.register(com.ballistic.client.render.SwapAnim::tick);
		ClientTickEvents.END_CLIENT_TICK.register(BloodMist::tick);
		ClientTickEvents.END_CLIENT_TICK.register(AmmoState::tick);
		ClientTickEvents.END_CLIENT_TICK.register(InspectState::tick);
		ClientTickEvents.END_CLIENT_TICK.register(FireModeState::tick);
		ClientPlayNetworking.registerGlobalReceiver(BlastPayload.TYPE,
				(payload, context) -> {
					DistantGunshot.blast(context.client(), payload.origin());
					com.ballistic.client.render.GrenadeEffects.disperse(context.client().level, payload.origin());
				});
		ClientPlayNetworking.registerGlobalReceiver(TracerPayload.TYPE,
				(payload, context) -> {
					// 남이 쏜 탄: 내 화면에서도 같은 탄도로 날린다 (예광탄, 탄착 효과, 스치는 소리는 BulletFlight 가 낸다)
					com.ballistic.client.render.BulletFlight.spawn(context.client(), payload.shooterId(), -1, payload.from(),
							payload.velocity(), payload.drag());
					if (payload.extra()) {
						return;         // 산탄총의 둘째 알부터: 총성·자세·불빛은 첫 알이 이미 냈다
					}
					// 소식은 서버의 틱에 묶여 온다. 총성, 쏘는 자세, 불빛은 그 총의 연사 간격에 맞춰 다시 벌려서 낸다 (DistantGunshot)
					com.ballistic.client.render.GrenadeEffects.muzzle(payload.eye(), payload.from());
					long shot = DistantGunshot.shotNanos(payload.shooterId(), payload.gun());
					DistantGunshot.play(context.client(), payload.from(), payload.gun(), payload.suppressed(), shot);
					DistantGunshot.at(shot, () -> {
						Minecraft client = context.client();
						if (client.level == null) {
							return;
						}
						com.ballistic.client.render.ThirdPersonPose.onShot(payload.shooterId());
						// 내 사격의 불빛은 쏘는 순간 이미 켰다
						// 소음기를 단 총은 불빛이 없다 (쏜 사람이 든 총에 적혀 있다)
						boolean suppressed = client.level.getEntity(payload.shooterId()) instanceof net.minecraft.world.entity.LivingEntity shooter
								&& com.ballistic.item.GunItem.suppressed(shooter.getMainHandItem());
						if (!suppressed && (client.player == null || client.player.getId() != payload.shooterId())) {
							MuzzleLight.shot(client.level, payload.from());
						}
					});
				});
		ClientPlayNetworking.registerGlobalReceiver(com.ballistic.gun.PosePayload.TYPE,
				(payload, context) -> com.ballistic.client.render.ThirdPersonPose.onPose(payload));
		ClientPlayNetworking.registerGlobalReceiver(BloodPayload.TYPE, (payload, context) -> {
			if (context.client().level != null) {
				BloodEffects.bulletHit(context.client().level, payload.hit(), payload.outward(), payload.seed(),
						payload.targetId() == context.player().getId());
			}
		});
		// 사격은 프레임마다 실제 시간으로 처리한다 (예광탄 그리기보다 먼저 등록)
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> FireControl.frame(Minecraft.getInstance()));
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> DistantGunshot.frame(Minecraft.getInstance()));
		LevelRenderEvents.COLLECT_SUBMITS.register(com.ballistic.client.render.BulletFlight::submit);
	}
}
