package com.ballistic.client.mixin;

import com.ballistic.client.render.GunRefs;
import com.ballistic.client.render.ThrowAnim;
import com.ballistic.client.BatSwing;
import com.ballistic.client.render.MedicalAnim;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Shadow
	public @Nullable LocalPlayer player;

	@Unique
	private boolean ballistic$holdingGun() {
		return this.player != null && GunRefs.get(this.player.getMainHandItem()).isPresent();
	}

	/** 총을 들고 있으면 좌클릭은 사격에만 쓴다: 근접 공격과 팔 휘두르기를 막는다. */
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void ballistic$gunBlocksAttack(CallbackInfoReturnable<Boolean> cir) {
		if (ThrowAnim.holding(player)) {
			ThrowAnim.click();
			cir.setReturnValue(false);
		} else if (this.ballistic$holdingGun()) {
			cir.setReturnValue(false);
		} else if (BatSwing.holding(this.player)) {
			BatSwing.begin(this.player);
			cir.setReturnValue(true);
		}
	}

	/** 총을 들고 있으면 좌클릭을 누르고 있어도 블록을 캐지 않는다 (누르지 않은 것으로 처리). */
	@ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
	private boolean ballistic$gunBlocksMining(boolean down) {
		return down && !ThrowAnim.holding(player) && !this.ballistic$holdingGun() && !BatSwing.holding(this.player);
	}

	@Unique
	private boolean ballistic$ignoreHeldUse;

	@Unique
	private boolean ballistic$usingMedical() {
		return player != null && player.isUsingItem() && MedicalAnim.isMedical(player.getUseItem().getItem());
	}

	// 사용 중에는 새 클릭만 바닐라의 사용 중단 경로로 보낸다.
	// 완료하거나 취소한 뒤에도 누르고 있으면 자동으로 다음 아이템을 쓰지 않는다.
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
	private boolean ballistic$toggleMedical(KeyMapping key, Operation<Boolean> original) {
		boolean down = original.call(key);
		if (key != Minecraft.getInstance().options.keyUse) return down;
		if (!down) ballistic$ignoreHeldUse = false;
		if (ballistic$usingMedical()) {
			ballistic$ignoreHeldUse = down;
			return !key.consumeClick();
		}
		return down && !ballistic$ignoreHeldUse;
	}

	/** 총을 주 손에 들고 있으면 우클릭은 정조준 전환에만 쓰고, 블록·아이템 사용은 하지 않는다. */
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void ballistic$gunBlocksUse(CallbackInfo ci) {
		if (player!=null && ThrowAnim.active(player.getId())) {
			ci.cancel();
			return;
		}
		if (ballistic$usingMedical()) {
			// 한 틱에 두 클릭이 들어오면 두 번째도 취소로 처리한다.
			Minecraft mc = Minecraft.getInstance();
			ballistic$ignoreHeldUse = mc.options.keyUse.isDown();
			mc.gameMode.releaseUsingItem(player);
			ci.cancel();
		} else if (this.ballistic$holdingGun()) {
			ci.cancel();
		}
	}
}
