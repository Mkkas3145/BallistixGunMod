package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = GlStateManager.class, remap = false)
abstract class WindShaderMixin {
	@ModifyVariable(method = "glShaderSource", at = @At("HEAD"), argsOnly = true)
	private String ballistic$vegetation(String source) {
		return WindShader.patch(source);
	}
}
