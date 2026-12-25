package com.ballistic.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 합성 아이템 모델의 레이어(부품)별 변환을 바꾸기 위한 접근자. */
@Mixin(ItemStackRenderState.class)
public interface ItemStackRenderStateAccessor {
	@Accessor("layers")
	ItemStackRenderState.LayerRenderState[] ballistic$layers();

	@Accessor("activeLayerCount")
	int ballistic$activeLayerCount();
}
