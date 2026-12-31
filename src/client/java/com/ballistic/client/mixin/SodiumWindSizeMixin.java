package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(DynamicGpuDataStorageMapped.class)
abstract class SodiumWindSizeMixin {
	// Iris creates a separate shadow buffer for the same Sodium GlobalUniforms writer.
	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static int ballistic$windSize(int bytes, @Local(argsOnly = true) String label) {
		if ("Sodium terrain uniforms".equals(label) || "Sodium terrain uniforms (Shadow)".equals(label)) {
			return bytes + WindShader.WIND_BYTES;
		}
		return bytes;
	}
}
