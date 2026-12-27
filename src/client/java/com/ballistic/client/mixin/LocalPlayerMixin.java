package com.ballistic.client.mixin;

import com.ballistic.client.AimState;
import com.ballistic.client.AmmoState;
import com.ballistic.client.SprintState;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	/** 정조준 중이거나 재장전 중, 쏘는 중에는 달릴 수 없다. 달리던 중이면 바닐라가 다음 틱에 달리기를 풀어 걷기로 바뀐다. */
	@ModifyReturnValue(method = "isSprintingPossible", at = @At("RETURN"))
	private boolean ballistic$noSprintWhileAiming(boolean original) {
		LocalPlayer self = (LocalPlayer) (Object) this;
		return original && !((AimState.isAiming() || AmmoState.isReloading() || SprintState.firing()) && !self.isSwimming());
	}
}
