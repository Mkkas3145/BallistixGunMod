package com.ballistic.item;

import java.util.function.Consumer;

import com.ballistic.ModComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 탄창 파츠: 기본 탄창 대신 끼운다. capacities 는 총마다 이 탄창을 끼웠을 때의 탄창 용량이다 (같은 탄창이라도 총에 따라 다르다).
 * 총에서는 기본 탄창 모델 대신 이 탄창의 모델이 그려진다 (items/hk416.json 의 탄창 레이어).
 * 탄창은 탄의 규격을 탄다: capacities 에 든 총에만 끼울 수 있다 (소총용과 기관단총용이 따로 있다).
 */
public class MagazineItem extends PartItem {
	private final java.util.Map<net.minecraft.world.item.Item, Integer> capacities;

	public MagazineItem(Properties properties, java.util.Map<net.minecraft.world.item.Item, Integer> capacities) {
		super(properties);
		this.capacities = capacities;
	}

	/** 모든 총에서 용량이 같은 탄창. */
	public MagazineItem(Properties properties, int capacity, java.util.Set<net.minecraft.world.item.Item> guns) {
		this(properties, guns.stream().collect(java.util.stream.Collectors.toMap(gun -> gun, gun -> capacity)));
	}

	@Override
	public boolean fits(ItemStack gun) {
		return this.capacities.containsKey(gun.getItem());
	}

	@Override
	public DataComponentType<Identifier> slot() {
		return ModComponents.MAGAZINE;
	}

	/** 이 탄창을 그 총에 끼웠을 때의 용량. 맞지 않는 총이면 fallback. */
	public int capacity(net.minecraft.world.item.Item gun, int fallback) {
		return this.capacities.getOrDefault(gun, fallback);
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		// 용량은 적지 않는다 (같은 탄창이라도 총마다 다르다)
		super.appendHoverText(itemStack, context, display, builder, tooltipFlag);
	}
}
