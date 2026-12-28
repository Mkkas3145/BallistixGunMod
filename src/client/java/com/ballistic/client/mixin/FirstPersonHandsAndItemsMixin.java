package com.ballistic.client.mixin;

import com.ballistic.client.render.BatAnim;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItems.class)
public class FirstPersonHandsAndItemsMixin {
	// 바닐라가 먼저 아이템을 바꿔도 넣기 마지막 프레임까지 렌더링에만 방망이를 쓴다.
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/player/FirstPersonHandsAndItems;mainHandItem:Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ballistic$finishBatStow(ItemStack visible) {
		return BatAnim.visibleStack(visible);
	}
}
