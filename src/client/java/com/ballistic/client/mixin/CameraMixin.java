package com.ballistic.client.mixin;

import com.ballistic.client.AimState;
import com.ballistic.client.CameraShake;
import com.ballistic.client.FireControl;
import com.ballistic.client.render.AimAnim;
import com.ballistic.client.render.InspectAnim;
import com.ballistic.client.render.ReloadAnim;
import com.ballistic.client.render.SwapAnim;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.ballistic.client.render.Suppression;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.Minecraft;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class CameraMixin {
	// Only remove the camera tilt. The hurt sound, damage flash and death camera stay vanilla.
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void ballistic$bulletTilt(CameraRenderState state, DeltaTracker delta, CallbackInfo ci) {
		var entity = ((Camera) (Object) this).entity();
		if (state.isFirstPerson && entity == Minecraft.getInstance().player
				&& entity instanceof Suppression.HurtSource damage && damage.ballistic$bulletHit()) {
			state.entityRenderState.hurtTime = -1;
		}
	}

	@Shadow
	@Final
	private Quaternionf rotation;

	/** 정조준 중에는 월드 시야각을 좁혀 확대한다. 손(총) 시야각은 따로 고정이라 조준 정렬에는 영향이 없다. */
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float ballistic$aimZoom(float fov, float partialTicks) {
		return AimState.zoomFov(fov, partialTicks) * FireControl.fovPunch();
	}

	/** 재장전·사격·무기 전환·조준 모션 중 화면 흔들림 {피치, 요, 롤}. 1인칭이 아니거나 움직임이 없으면 null. 조준 방향(탄이 나가는 곳)은 바뀌지 않는다. */
	@Unique
	private static final float[] ballistic$combined = new float[3];

	@Unique
	private static float[] ballistic$shake() {
		var mc = Minecraft.getInstance();
		if (mc.player==null || !mc.player.isAlive() || !mc.options.getCameraType().isFirstPerson()) {
			CameraShake.action(null,-1,null,null,0);
			CameraShake.set(null);
			return null;
		}
		float[] reload = ReloadAnim.cameraShake();
		float[] blast = com.ballistic.client.render.GrenadeEffects.shake();
		float[] punch = FireControl.viewPunch();
		float[] flinch = Suppression.shake(mc);
		float[] swap = SwapAnim.cameraShake();
		float[] medical = com.ballistic.client.render.MedicalAnim.cameraShake();
		float[] bat = com.ballistic.client.render.BatAnim.cameraShake();
		if (bat==null) bat=com.ballistic.client.render.ThrowAnim.shake(mc.player.getId(),mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		float[] action = CameraShake.action(mc.player, mc.player.getInventory().getSelectedSlot(), bat, medical, System.nanoTime());
		float[] inspect = InspectAnim.cameraShake();
		float[] aim = AimAnim.cameraShake();
		float[] mode = com.ballistic.client.render.FireModeAnim.cameraShake();
		if (flinch == null && blast == null && reload == null && punch == null && swap == null && inspect == null && aim == null && mode == null && action == null) {
			CameraShake.set(null);
			return null;
		}
		for (int i = 0; i < 3; i++) {
			ballistic$combined[i] = (flinch == null ? 0 : flinch[i]) + (blast == null ? 0 : blast[i]) + (reload == null ? 0.0F : reload[i]) + (punch == null ? 0.0F : punch[i])
					+ (swap == null ? 0.0F : swap[i]) + (inspect == null ? 0.0F : inspect[i]) + (aim == null ? 0.0F : aim[i])
					+ (mode == null ? 0.0F : mode[i]) + (action == null ? 0.0F : action[i]);
		}
		CameraShake.set(ballistic$combined);
		return ballistic$combined;
	}

	@ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private float ballistic$shakeYaw(float yRot) {
		float[] shake = ballistic$shake();
		return shake == null ? yRot : yRot + shake[1];
	}

	@ModifyVariable(method = "setRotation", at = @At("HEAD"), ordinal = 1, argsOnly = true)
	private float ballistic$shakePitch(float xRot) {
		float[] shake = ballistic$shake();
		return shake == null ? xRot : xRot + shake[0];
	}

	@Inject(method = "setRotation", at = @At(value = "INVOKE",
			target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;", shift = At.Shift.AFTER, remap = false))
	private void ballistic$shakeRoll(float yRot, float xRot, CallbackInfo ci) {
		float[] shake = ballistic$shake();
		if (shake != null) {
			this.rotation.rotateZ((float) Math.toRadians(shake[2]));
		}
	}
}
