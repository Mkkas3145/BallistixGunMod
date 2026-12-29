package com.ballistic.client.mixin;

import com.ballistic.client.render.GunParts;
import com.ballistic.client.render.RoundItemMesh;
import com.ballistic.item.PillItem;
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
		if (item.getItem() instanceof com.ballistic.item.GrenadeItem grenade) {
			com.ballistic.client.render.GrenadeMesh.apply(output,grenade);
			return;
		}
		if (item.is(com.ballistic.item.ModItems.BANDAGE)) {
			RoundItemMesh.BANDAGE.apply(output);
			return;
		}
		if (item.is(com.ballistic.item.ModItems.TRANSFUSION_KIT)
				|| item.getItem() instanceof com.ballistic.item.MedicalSupplyItem supply && supply.kind.injection()) {
			RoundItemMesh.SYRINGE.apply(output);
			return;
		}
		if (item.getItem() instanceof com.ballistic.item.DrinkItem drink) {
			// 페트병은 몸통과 뚜껑, 캔은 몸통만 둥글다. 우유팩은 각진 그대로다.
			int round = switch (drink.kind.container) {
				case PET -> 2;
				case CAN -> 1;
				case CARTON -> 0;
			};
			RoundItemMesh.drink(output, drink.kind.id, round, switch (drink.kind.container) {
				case PET -> RoundItemMesh.PET;
				case CAN -> RoundItemMesh.CAN;
				case CARTON -> null;
			});
			com.ballistic.client.render.DrinkAnim.seal(output, drink.kind.container);
			return;
		}
		if (item.getItem() instanceof com.ballistic.item.FoodItem food) {
			// 통조림만 둥글다 (통, 뚜껑, 내용물. 고리는 각진 그대로다).
			if (food.kind.pack == com.ballistic.item.FoodItem.Pack.TIN) RoundItemMesh.drink(output, food.kind.id, 3, null);
			com.ballistic.client.render.FoodAnim.seal(output, food.kind.pack);
			return;
		}
		if (item.getItem() instanceof PillItem) {
			RoundItemMesh.BOTTLE.apply(output);
			return;
		}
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
