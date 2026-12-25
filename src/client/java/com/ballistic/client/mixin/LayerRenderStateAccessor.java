package com.ballistic.client.mixin;

import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface LayerRenderStateAccessor {
	@Accessor("itemTransform")
	ItemTransform ballistic$itemTransform();

	@Accessor("quads")
	net.minecraft.client.resources.model.geometry.ItemQuads ballistic$quads();
}
