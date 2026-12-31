package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GlProgram.class, remap = false)
abstract class WindProgramMixin {
	@Inject(method = "link", at = @At("RETURN"))
	private static void ballistic$link(CallbackInfoReturnable<GlProgram> info) {
		WindShader.register(info.getReturnValue().getProgramId());
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void ballistic$remove(CallbackInfo info) {
		WindShader.remove(((GlProgram)(Object)this).getProgramId());
	}
}
