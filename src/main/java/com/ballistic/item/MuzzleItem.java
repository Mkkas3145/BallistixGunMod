package com.ballistic.item;

import java.util.function.Consumer;

import com.ballistic.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 총구 파츠: 총구에 단다. suppressor 면 소음기다: 총성이 작고 짧아지며 멀리 들리지 않고, 총구 화염과 그 불빛이 사라진다.
 * verticalRecoil / horizontalRecoil 은 시점이 위로·좌우로 튀는 양의 배율이다 (1 이면 그대로). 보정기가 이것을 줄인다.
 */
public class MuzzleItem extends PartItem {
	private final boolean suppressor;
	private final float verticalRecoil;
	private final float horizontalRecoil;

	public MuzzleItem(Properties properties, boolean suppressor, float verticalRecoil, float horizontalRecoil) {
		super(properties);
		this.suppressor = suppressor;
		this.verticalRecoil = verticalRecoil;
		this.horizontalRecoil = horizontalRecoil;
	}

	public float verticalRecoil() {
		return this.verticalRecoil;
	}

	public float horizontalRecoil() {
		return this.horizontalRecoil;
	}

	@Override
	public DataComponentType<Identifier> slot() {
		return ModComponents.MUZZLE;
	}

	public boolean suppressor() {
		return this.suppressor;
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		if (this.suppressor) {
			builder.accept(Component.translatable("tooltip.ballistic.suppressor.sound").withStyle(ChatFormatting.GREEN));
			builder.accept(Component.translatable("tooltip.ballistic.suppressor.flash").withStyle(ChatFormatting.GREEN));
		}
		GripItem.recoilLine(builder, "tooltip.ballistic.recoil.vertical", this.verticalRecoil);
		GripItem.recoilLine(builder, "tooltip.ballistic.recoil.horizontal", this.horizontalRecoil);
		super.appendHoverText(itemStack, context, display, builder, tooltipFlag);
	}
}
