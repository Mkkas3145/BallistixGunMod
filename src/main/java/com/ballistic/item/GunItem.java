package com.ballistic.item;

import java.util.function.Consumer;

import com.ballistic.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public class GunItem extends Item {
	public GunItem(Properties properties) {
		super(properties);
	}

	/** 쏠 때마다 장탄수가 바뀌어도 손에 다시 드는 동작이 나오지 않게 한다. */
	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}

	/** 파츠 화면을 열어 달라고 서버에 요청하는 방법 (인벤토리 칸 번호를 받는다). 클라이언트가 채운다. */
	public static java.util.function.IntConsumer openParts = slot -> { };

	/** 그 자리에 장착된 파츠 아이템. 없으면 빈 ItemStack. */
	public static ItemStack part(ItemStack gun, DataComponentType<Identifier> slot) {
		Identifier id = gun.get(slot);
		if (id == null) {
			return ItemStack.EMPTY;
		}
		return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}

	/** 장착된 조준기 아이템. 없으면 빈 ItemStack. */
	public static ItemStack sight(ItemStack gun) {
		return part(gun, ModComponents.SIGHT);
	}

	/** 이 총에 그 자리의 파츠를 달 수 있는가. */
	public static boolean accepts(ItemStack gun, DataComponentType<Identifier> slot) {
		return com.ballistic.gun.GunStats.get(gun).map(stats -> stats.slots().contains(slot)).orElse(false);
	}

	/** 소음기가 달려 있는가. */
	public static boolean suppressed(ItemStack gun) {
		return part(gun, ModComponents.MUZZLE).getItem() instanceof MuzzleItem muzzle && muzzle.suppressor();
	}

	/** 약실에 한 발을 따로 품지 못하는 총 (회전식 권총): 탄이 남은 채 재장전해도 용량보다 한 발 더 차지 않는다. */
	private static final java.util.Set<net.minecraft.world.item.Item> NO_CHAMBER = new java.util.HashSet<>();

	public static void registerNoChamber(net.minecraft.world.item.Item gun) {
		NO_CHAMBER.add(gun);
	}

	/** 지금 끼운 탄창의 용량. 탄창 파츠가 없으면 총의 기본 용량. */
	public static int magazineSize(ItemStack gun, com.ballistic.gun.GunStats stats) {
		return part(gun, ModComponents.MAGAZINE).getItem() instanceof MagazineItem magazine ? magazine.capacity(gun.getItem(), stats.magazineSize()) : stats.magazineSize();
	}

	/**
	 * 재장전으로 채울 수 있는 탄 수. 탄이 남은 채로 재장전하면 약실에 한 발이 그대로 있어서, 새 탄창의 탄에 그 한 발이 더해진다
	 * (30발 탄창이면 31발). 다 쏘고 재장전하면 약실이 비어 있으므로 탄창 용량만큼만 찬다.
	 * loaded 는 재장전하기 전에 장전되어 있던 탄 수.
	 */
	public static int reloadCapacity(ItemStack gun, com.ballistic.gun.GunStats stats, int loaded) {
		return magazineSize(gun, stats) + (loaded > 0 && !NO_CHAMBER.contains(gun.getItem()) ? 1 : 0);
	}

	/**
	 * 파츠를 바꾼 뒤의 뒷정리 (서버). 탄창을 작은 것으로 바꿔서 장전된 탄이 용량을 넘으면, 넘는 만큼을 인벤토리로 돌려준다.
	 */
	public static void afterPartsChanged(ItemStack gun, Player player) {
		com.ballistic.gun.GunStats stats = com.ballistic.gun.GunStats.get(gun).orElse(null);
		if (stats == null || player.level().isClientSide()) {
			return;
		}
		int loaded = gun.getOrDefault(ModComponents.AMMO, 0);
		// 약실의 한 발은 탄창을 바꿔도 그대로 남는다
		int capacity = magazineSize(gun, stats) + (NO_CHAMBER.contains(gun.getItem()) ? 0 : 1);
		if (loaded > capacity) {
			gun.set(ModComponents.AMMO, capacity);
			if (!player.hasInfiniteMaterials()) {
				player.getInventory().placeItemBackInInventory(new ItemStack(stats.ammo(), loaded - capacity),
						net.minecraft.util.Prediction.PREDICTED);
			}
		}
	}

	/** 장착된 파츠(손잡이, 총구)에 따른 반동 배율 {위로 튀는 양, 좌우로 튀는 양}. 여러 파츠의 효과는 곱해진다. */
	public static float[] recoilScale(ItemStack gun) {
		float[] scale = {1.0F, 1.0F};
		if (part(gun, ModComponents.GRIP).getItem() instanceof GripItem grip) {
			scale[0] *= grip.verticalRecoil();
			scale[1] *= grip.horizontalRecoil();
		}
		if (part(gun, ModComponents.MUZZLE).getItem() instanceof MuzzleItem muzzle) {
			scale[0] *= muzzle.verticalRecoil();
			scale[1] *= muzzle.horizontalRecoil();
		}
		if (part(gun, ModComponents.STOCK).getItem() instanceof StockItem stock) {
			scale[0] *= stock.verticalRecoil();
			scale[1] *= stock.horizontalRecoil();
		}
		return scale;
	}

	/** 장착된 파츠(개머리판)에 따른 정조준 시간 배율. */
	public static float aimTimeScale(ItemStack gun) {
		return part(gun, ModComponents.STOCK).getItem() instanceof StockItem stock ? stock.aimTime() : 1.0F;
	}

	/** 장착된 파츠(개머리판)에 따른 탄퍼짐 배율. */
	public static float spreadScale(ItemStack gun) {
		return part(gun, ModComponents.STOCK).getItem() instanceof StockItem stock ? stock.spread() : 1.0F;
	}

	/**
	 * 인벤토리에서 총을 우클릭했을 때의 파츠 장착·해제 (꾸러미에 물건을 넣고 빼는 것과 같은 방식).
	 * <ul>
	 * <li>파츠를 집은 채 총을 우클릭: 그 파츠의 자리에 장착한다. 그 자리에 이미 다른 파츠가 있으면 서로 바꾼다.</li>
	 * <li>빈 손으로 총을 우클릭: 파츠 화면이 열린다 (GunPartsMenu). 총의 옆모습을 보면서 자리마다 파츠를 넣고 뺀다.</li>
	 * </ul>
	 */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player,
			SlotAccess carriedItem) {
		if (clickAction != ClickAction.SECONDARY || !slot.allowModification(player)) {
			return false;
		}
		if (other.getItem() instanceof PartItem part) {
			DataComponentType<Identifier> place = part.slot();
			if (!accepts(self, place) || !part.fits(self)) {
				return false;
			}
			ItemStack attached = part(self, place);
			Identifier id = BuiltInRegistries.ITEM.getKey(other.getItem());
			if (id.equals(self.get(place))) {
				return true;
			}
			other.shrink(1);
			self.set(place, id);
			if (!attached.isEmpty()) {
				// 빼낸 파츠는 손에 집거나, 손에 다른 것이 남아 있으면 인벤토리로 보낸다
				if (other.isEmpty()) {
					carriedItem.set(attached);
				} else {
					player.getInventory().placeItemBackInInventory(attached, net.minecraft.util.Prediction.PREDICTED);
				}
			}
			afterPartsChanged(self, player);
			player.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.7F, 1.5F);
			return true;
		}
		// 빈 손: 파츠 화면을 연다. 여는 것은 서버가 하므로 클라이언트가 요청을 보낸다
		// (크리에이티브 인벤토리는 클릭을 클라이언트에서만 처리해서, 서버 쪽의 이 코드가 불리지 않는다)
		// 파츠를 달 자리가 없는 것 (화염 방사기) 은 파츠 화면도 없다
		if (com.ballistic.gun.GunStats.get(self).map(stats -> stats.slots().isEmpty()).orElse(true)) {
			return false;
		}
		if (other.isEmpty() && slot.container instanceof net.minecraft.world.entity.player.Inventory) {
			if (player.level().isClientSide()) {
				openParts.accept(slot.getContainerSlot());
			}
			return true;
		}
		return false;
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		ItemStack sight = sight(itemStack);
		ItemStack grip = part(itemStack, ModComponents.GRIP);
		// 이 총이 쓰는 탄약
		com.ballistic.gun.GunStats.get(itemStack).ifPresent(stats -> builder.accept(
				Component.translatable("tooltip.ballistic.ammo", new ItemStack(stats.ammo()).getHoverName()).withStyle(ChatFormatting.GRAY)));
		// 파츠를 달 자리가 하나도 없는 것 (화염 방사기) 은 파츠 이야기를 하지 않는다
		if (com.ballistic.gun.GunStats.get(itemStack).map(stats -> stats.slots().isEmpty()).orElse(false)) {
			return;
		}
		if (sight.isEmpty()) {
			builder.accept(Component.translatable("tooltip.ballistic.sight.none").withStyle(ChatFormatting.GRAY));
		} else {
			builder.accept(Component.translatable("tooltip.ballistic.sight", sight.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		if (!grip.isEmpty()) {
			builder.accept(Component.translatable("tooltip.ballistic.grip", grip.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		ItemStack muzzle = part(itemStack, ModComponents.MUZZLE);
		if (!muzzle.isEmpty()) {
			builder.accept(Component.translatable("tooltip.ballistic.muzzle", muzzle.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		ItemStack stock = part(itemStack, ModComponents.STOCK);
		if (!stock.isEmpty()) {
			builder.accept(Component.translatable("tooltip.ballistic.stock", stock.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		ItemStack magazine = part(itemStack, ModComponents.MAGAZINE);
		if (!magazine.isEmpty()) {
			builder.accept(Component.translatable("tooltip.ballistic.magazine", magazine.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		builder.accept(Component.translatable("tooltip.ballistic.detach_hint").withStyle(ChatFormatting.DARK_GRAY));
	}
}
