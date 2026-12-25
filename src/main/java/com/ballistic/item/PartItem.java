package com.ballistic.item;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 총에 장착하는 파츠. 인벤토리에서 집어 총 위에 우클릭하면 장착된다 (GunItem 참고).
 * 파츠마다 끼우는 자리가 하나 있고, 총은 그 자리의 컴포넌트에 파츠의 아이템 ID 를 적어 둔다.
 */
public abstract class PartItem extends Item {
	protected PartItem(Properties properties) {
		super(properties);
	}

	/** 이 파츠가 끼워지는 자리 (총의 컴포넌트). */
	public abstract DataComponentType<Identifier> slot();

	/** 이 파츠가 그 총의 규격에 맞는가 (그 자리가 있는 총이라는 것은 따로 본다: GunItem.accepts). 대부분의 파츠는 어느 총에나 맞는다. */
	public boolean fits(ItemStack gun) {
		return true;
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		builder.accept(Component.translatable("tooltip.ballistic.attach_hint").withStyle(ChatFormatting.DARK_GRAY));
	}
}
