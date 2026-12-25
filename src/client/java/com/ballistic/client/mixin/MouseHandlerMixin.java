package com.ballistic.client.mixin;

import com.ballistic.client.AimState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	/** 배율 스코프로 조준하는 동안에는 화면이 확대된 만큼 시점 회전을 줄인다 (마우스 감도 보정). */
	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void ballistic$scopeSensitivity(LocalPlayer player, double xo, double yo, Operation<Void> original) {
		double scale = AimState.sensitivityScale();
		original.call(player, xo * scale, yo * scale);
	}

	/** 가변 배율 스코프로 조준하는 동안에는 마우스 휠이 핫바 대신 배율을 바꾼다. */
	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void ballistic$scopeZoom(Inventory inventory, int slot, Operation<Void> original, @Local(ordinal = 0) int wheel) {
		if (!AimState.scroll(Minecraft.getInstance(), wheel)) {
			original.call(inventory, slot);
		}
	}
}
