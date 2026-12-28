package com.ballistic.client.mixin;

import com.ballistic.client.render.GunRefs;
import com.ballistic.client.BatSwing;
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
		if (this.ballistic$holdingGun()) {
			cir.setReturnValue(false);
		} else if (BatSwing.holding(this.player)) {
			BatSwing.begin(this.player);
			cir.setReturnValue(true);
		}
	}

	/** 총을 들고 있으면 좌클릭을 누르고 있어도 블록을 캐지 않는다 (누르지 않은 것으로 처리). */
	@ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
	private boolean ballistic$gunBlocksMining(boolean down) {
		return down && !this.ballistic$holdingGun() && !BatSwing.holding(this.player);
	}

	/** 총을 주 손에 들고 있으면 우클릭은 정조준 전환에만 쓰고, 블록·아이템 사용은 하지 않는다. */
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void ballistic$gunBlocksUse(CallbackInfo ci) {
		if (this.ballistic$holdingGun()) {
			ci.cancel();
		}
	}
}
