package com.ballistic.client.mixin;

import com.ballistic.client.render.BatAnim;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.ballistic.client.render.MedicalAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItems.class)
public class FirstPersonHandsAndItemsMixin {
	// 치료 아이템은 들고 있던 위치에서 바로 감는다. 실제 슬롯 교체 시의 높이 보간은 유지한다.
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void ballistic$keepBandageHeight(InteractionHand hand, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null && player.isUsingItem() && player.getUsedItemHand() == hand
				&& MedicalAnim.isMedical(player.getUseItem().getItem())) {
			ci.cancel();
		}
	}

	// 바닐라가 먼저 아이템을 바꿔도 넣기 마지막 프레임까지 렌더링에만 방망이를 쓴다.
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/player/FirstPersonHandsAndItems;mainHandItem:Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack ballistic$finishBatStow(ItemStack visible) {
		return BatAnim.visibleStack(visible);
	}
}
