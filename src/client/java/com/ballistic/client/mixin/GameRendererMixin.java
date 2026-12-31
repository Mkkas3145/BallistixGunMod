package com.ballistic.client.mixin;

import com.ballistic.client.AimState;
import com.ballistic.client.render.BarrelEffects;
import com.ballistic.client.render.BloodMist;
import com.ballistic.client.render.GunRefs;
import com.ballistic.client.render.MuzzleLight;
import com.ballistic.item.BatItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void ballistic$beginOpticalGlare(CallbackInfo ci) {
		com.ballistic.client.render.CityWind.frame();
		com.ballistic.client.render.OpticalGlare.begin();
		BarrelEffects.begin();
	}

	/** 손을 그리지 않는 프레임에도 발사 입력을 잃지 않는다. */
	@Inject(method = "renderLevel", at = @At("RETURN"))
	private void ballistic$finishShots(CallbackInfo ci) {
		com.ballistic.client.FireControl.finishShots(null, null);
		BarrelEffects.finish();
		com.ballistic.client.render.Suppression.render();
		com.ballistic.client.render.FlashExposure.refocus();
		com.ballistic.client.render.GunHandRenderer.shotView(null);
	}

	/** 월드를 다 그린 뒤, 손을 그리기 전에 피 안개를 그린다 (월드의 깊이를 읽어 벽 뒤는 가려지게 한다). */
	@Inject(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
	private void ballistic$renderBloodMist(CallbackInfo ci, @Local(ordinal = 0) Matrix4f projection) {
		CameraRenderState camera = ((GameRenderer) (Object) this).gameRenderState().levelRenderState.cameraRenderState;
		Matrix4f viewProjection = new Matrix4f(projection).mul(camera.viewRotationMatrix);
		if (com.ballistic.client.FireControl.awaitingMuzzle()) {
			com.ballistic.client.render.GunHandRenderer.shotView(viewProjection);
		}
		// 불빛을 먼저: 안개는 자기 자리의 밝기로 따로 그려진다
		MuzzleLight.render(camera, viewProjection);
		com.ballistic.client.render.OpticalGlare.render(camera, viewProjection);
		BarrelEffects.world(camera, viewProjection);
		BloodMist.render(camera, viewProjection);
		com.ballistic.client.render.FlameStream.render(camera, viewProjection);
		com.ballistic.client.render.GrenadeEffects.render(camera,viewProjection);
	}

	/** 총을 다 그린 직후: 스코프 렌즈 안에 확대된 장면을 덧그린다. */
	@Inject(method = "render3dHud", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
	private void ballistic$renderScopeLens(CameraRenderState cameraState, PlayerRenderState playerState,
			net.minecraft.client.renderer.state.OptionsRenderState optionsState, boolean consistentDepthRequired, CallbackInfo ci) {
		com.ballistic.client.render.ScopeLens.render(cameraState);
	}

	/** 월드 카메라용 bobView 호출 중인지. 이때는 흔들림을 건드리지 않는다. */
	@Unique
	private static boolean ballistic$worldBob;
	@Unique
	private float ballistic$savedBob = Float.NaN;

	/** 월드 카메라의 걷기 흔들림은 그대로 둔다. */
	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private void ballistic$keepWorldBob(GameRenderer instance, CameraRenderState cameraState, PoseStack poseStack,
			Operation<Void> original) {
		ballistic$worldBob = true;
		try {
			original.call(instance, cameraState, poseStack);
		} finally {
			ballistic$worldBob = false;
		}
	}

	/**
	 * 손(1인칭 아이템)에 적용되는 걷기 흔들림만 줄인다.
	 * bobView 의 모든 항이 bob 값에 비례하므로 호출 동안만 bob 을 줄였다가 되돌린다.
	 * 손을 직접 그리는 모드(셰이더 로더 등)는 renderItemInHand 를 거치지 않고 bobView 를 부르므로,
	 * 호출하는 쪽이 아니라 bobView 안에서 처리한다.
	 */
	@Inject(method = "bobView", at = @At("HEAD"))
	private void ballistic$reduceHandBob(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
		if (ballistic$worldBob) {
			return;
		}
		PlayerRenderState playerState = ((GameRenderer) (Object) this).gameRenderState().levelRenderState.playerRenderState;
		var hands = playerState.firstPersonHandsAndItems;
		if (hands == null) return;
		float scale;
		if (hands.mainHandItem.getItem() instanceof BatItem) {
			scale = .30F;
		} else if (GunRefs.get(hands.mainHandItem).isPresent()) {
			scale = AimState.swayScale(cameraState.cameraEntityPartialTicks);
		} else {
			return;
		}
		ballistic$savedBob = cameraState.entityRenderState.bob;
		cameraState.entityRenderState.bob = ballistic$savedBob * scale;
	}

	@Inject(method = "bobView", at = @At("RETURN"))
	private void ballistic$restoreHandBob(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
		if (!ballistic$worldBob) {
			com.ballistic.client.render.GunHandRenderer.onHandBob(poseStack);
		}
		if (!Float.isNaN(ballistic$savedBob)) {
			cameraState.entityRenderState.bob = ballistic$savedBob;
			ballistic$savedBob = Float.NaN;
		}
	}
}
