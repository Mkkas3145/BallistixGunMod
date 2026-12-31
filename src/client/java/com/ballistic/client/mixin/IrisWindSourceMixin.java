package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher", remap = false)
abstract class IrisWindSourceMixin {
	@ModifyReturnValue(method = "patchSodium", at = @At("RETURN"))
	private static Map<?, String> ballistic$wind(Map<?, String> shaders) {
		var patched = new HashMap<>(shaders);
		patched.replaceAll((stage, source) -> WindShader.irisTerrain(source));
		return patched;
	}
}
