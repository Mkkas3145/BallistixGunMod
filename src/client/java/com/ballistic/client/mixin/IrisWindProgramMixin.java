package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.opengl.GlShaderBindings", remap = false)
abstract class IrisWindProgramMixin {
	@Shadow @Final public int program;

	@Inject(method = "finishCompilation", at = @At("RETURN"))
	private void ballistic$link(CallbackInfo info) {
		WindShader.register(program);
	}

	@Inject(method = "close", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL20C;glDeleteProgram(I)V"))
	private void ballistic$remove(CallbackInfo info) {
		WindShader.remove(program);
	}
}
