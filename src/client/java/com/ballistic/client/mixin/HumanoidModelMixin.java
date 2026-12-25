package com.ballistic.client.mixin;

import com.ballistic.client.render.ThirdPersonPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {
	/** 총을 든 플레이어의 3인칭 자세. 몸 모델과 갑옷 모델이 같은 곳을 거치므로 갑옷의 팔도 함께 움직인다. */
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void ballistic$gunPose(HumanoidRenderState state, CallbackInfo ci) {
		if (state instanceof AvatarRenderState avatar) {
			ThirdPersonPose.apply((HumanoidModel<?>) (Object) this, avatar);
		}
	}
}
