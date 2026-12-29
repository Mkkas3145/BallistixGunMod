package com.ballistic.client.mixin;

import com.ballistic.client.render.PuddleMaterials;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
abstract class PuddleRendererMixin {
	// Iris has filled all four vertices. Sodium has yet to copy them into the sorting buffer.
	@Inject(method = "bufferQuad", at = @At(value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;bits()I"), require = 0)
	private void ballistic$puddle(@Coerce Object quad, float[] brightness, @Coerce Object material, CallbackInfo ci) {
		PuddleMaterials.encode(this, quad);
	}
}
