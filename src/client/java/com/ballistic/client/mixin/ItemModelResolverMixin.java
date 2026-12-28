package com.ballistic.client.mixin;

import com.ballistic.client.render.GunParts;
import com.ballistic.item.BatItem;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin {
	/** 총의 레이어를 다 만든 뒤, 장착된 파츠의 레이어를 덧붙인다. */
	@Inject(method = "appendItemLayers", at = @At("TAIL"))
	private void ballistic$appendParts(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext, Level level,
			ItemOwner owner, int seed, CallbackInfo ci) {
		if (item.getItem() instanceof BatItem bat && (bat.timing == BatItem.Timing.WOOD
				|| bat.timing == BatItem.Timing.IRON || bat.timing == BatItem.Timing.KNIFE || bat.timing == BatItem.Timing.KATANA
				|| bat.timing == BatItem.Timing.FIELD_SHOVEL || bat.timing == BatItem.Timing.STEEL_PIPE
				|| bat.timing == BatItem.Timing.FIRE_AXE || bat.timing == BatItem.Timing.SLEDGEHAMMER)) {
			com.ballistic.client.render.BatMesh.apply(output, bat);
			return;
		}
		GunParts.append((ItemModelResolver) (Object) this, output, item, displayContext, level, owner, seed);
	}
}
