package com.ballistic.client.mixin;

import com.ballistic.client.AimState;
import com.ballistic.client.SprintState;
import com.ballistic.client.render.GunAnim;
import com.ballistic.client.render.GunHandRenderer;
import com.ballistic.client.render.GunRefs;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class FirstPersonHandsAndItemsRendererMixin {
	/** 일반 아이템을 그리기 직전(두 번째 submit 호출)에, 총이면 양팔을 함께 그린다. */
	@Inject(
			method = "submitArmWithItem",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
					ordinal = 1))
	private void ballistic$submitGunHands(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state,
			float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack,
			float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
			CallbackInfo ci) {
		GunRefs refs = GunRefs.get(itemStack).orElse(null);
		if (refs == null) {
			return;
		}
		boolean mainHand = hand == InteractionHand.MAIN_HAND;
		// 노리쇠·탄피·총구 화염 (보조 손의 총은 탄피와 화염을 숨기기만 한다)
		GunAnim.apply(mainHand ? state.mainHandRenderState : state.offHandRenderState, refs, mainHand,
				mainHand ? refs.sight(itemStack) : null, AimState.progress(partialTicks),
				mainHand ? refs.sightOffset(itemStack) : null, itemStack);
		if (!mainHand) {
			return;
		}
		AvatarRenderState avatar = playerState.avatarRenderState;
		if (avatar == null || avatar.isInvisible) {
			return;
		}
		{
			GunHandRenderer.applyPose(poseStack, refs, refs.aim(itemStack), avatar.mainArm == HumanoidArm.LEFT, AimState.progress(partialTicks),
					SprintState.progress(partialTicks), SprintState.stride(partialTicks), inverseArmHeight);
			GunHandRenderer.submit(poseStack, submitNodeCollector, lightCoords, avatar, avatar.mainArm, refs,
					refs.leftHand(itemStack));
		}
	}

	/** 총을 들고 있으면 시점을 돌릴 때 손이 뒤따라오는 흔들림을 줄인다. */
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"))
	private void ballistic$reduceTurnSway(float partialTicks, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
			PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		GunHandRenderer.captureBase(poseStack);
		if (GunRefs.get(state.mainHandItem).isPresent()) {
			float scale = AimState.swayScale(partialTicks);
			state.xBob = state.viewXRot - (state.viewXRot - state.xBob) * scale;
			state.yBob = state.viewYRot - (state.viewYRot - state.yBob) * scale;
		}
	}
}
