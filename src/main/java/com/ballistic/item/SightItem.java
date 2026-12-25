package com.ballistic.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.ballistic.ModComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 조준기 파츠: 윗레일에 올린다.
 * 권총에는 레일이 없어서 아무 조준기나 올릴 수 없다. 권총마다 달 수 있는 조준기가 정해져 있다 (레드도트, 홀로그램 사이트).
 * 그 조준기는 권총에 달면 권총용의 모델로 보인다 (gun/<총>.json 의 part_alias).
 */
public class SightItem extends PartItem {
	/** 권총 -> 그 권총에 달 수 있는 조준기들. ModItems 에서 넣는다. */
	private static final Map<Item, Set<Item>> PISTOLS = new HashMap<>();

	public SightItem(Properties properties) {
		super(properties);
	}

	public static void registerPistol(Item gun, Item... sights) {
		PISTOLS.put(gun, Set.of(sights));
	}

	@Override
	public DataComponentType<Identifier> slot() {
		return ModComponents.SIGHT;
	}

	@Override
	public boolean fits(ItemStack gun) {
		Set<Item> allowed = PISTOLS.get(gun.getItem());
		return allowed == null || allowed.contains(this);
	}
}
