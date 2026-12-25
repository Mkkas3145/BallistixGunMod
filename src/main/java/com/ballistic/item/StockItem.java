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
 * 개머리판 파츠: 기본 개머리판 대신 완충관에 끼운다. 배율로 적는다 (1 이면 그대로):
 * spread 는 탄퍼짐, verticalRecoil / horizontalRecoil 은 시점이 위로·좌우로 튀는 양, aimTime 은 정조준에 걸리는 시간.
 */
public class StockItem extends PartItem {
	private final float spread;
	private final float verticalRecoil;
	private final float horizontalRecoil;
	private final float aimTime;

	public StockItem(Properties properties, float spread, float verticalRecoil, float horizontalRecoil, float aimTime) {
		super(properties);
		this.spread = spread;
		this.verticalRecoil = verticalRecoil;
		this.horizontalRecoil = horizontalRecoil;
		this.aimTime = aimTime;
	}

	@Override
	public DataComponentType<Identifier> slot() {
		return ModComponents.STOCK;
	}

	public float spread() {
		return this.spread;
	}

	public float verticalRecoil() {
		return this.verticalRecoil;
	}

	public float horizontalRecoil() {
		return this.horizontalRecoil;
	}

	public float aimTime() {
		return this.aimTime;
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		GripItem.recoilLine(builder, "tooltip.ballistic.spread", this.spread);
		GripItem.recoilLine(builder, "tooltip.ballistic.recoil.vertical", this.verticalRecoil);
		GripItem.recoilLine(builder, "tooltip.ballistic.recoil.horizontal", this.horizontalRecoil);
		GripItem.recoilLine(builder, "tooltip.ballistic.aim_time", this.aimTime);
		super.appendHoverText(itemStack, context, display, builder, tooltipFlag);
	}
}
