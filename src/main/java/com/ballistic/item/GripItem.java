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
 * 손잡이 파츠: 핸드가드 아랫레일에 단다. 반동을 줄인다.
 * verticalRecoil 은 시점이 위로 튀는 양의 배율, horizontalRecoil 은 좌우로 튀는 양의 배율이다 (1 이면 그대로).
 */
public class GripItem extends PartItem {
	private final float verticalRecoil;
	private final float horizontalRecoil;

	public GripItem(Properties properties, float verticalRecoil, float horizontalRecoil) {
		super(properties);
		this.verticalRecoil = verticalRecoil;
		this.horizontalRecoil = horizontalRecoil;
	}

	@Override
	public DataComponentType<Identifier> slot() {
		return ModComponents.GRIP;
	}

	public float verticalRecoil() {
		return this.verticalRecoil;
	}

	public float horizontalRecoil() {
		return this.horizontalRecoil;
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder,
			TooltipFlag tooltipFlag) {
		recoilLine(builder, "tooltip.ballistic.recoil.vertical", this.verticalRecoil);
		recoilLine(builder, "tooltip.ballistic.recoil.horizontal", this.horizontalRecoil);
		super.appendHoverText(itemStack, context, display, builder, tooltipFlag);
	}

	/** 반동 배율을 "수직 반동 -15%" 같은 한 줄로 쓴다. 그대로(1)면 쓰지 않는다. */
	static void recoilLine(Consumer<Component> builder, String key, float scale) {
		int percent = Math.round((scale - 1.0F) * 100.0F);
		if (percent != 0) {
			builder.accept(Component.translatable(key, (percent > 0 ? "+" : "") + percent + "%")
					.withStyle(percent < 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
	}
}
