package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.Std140Builder;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager$GlobalUniforms", remap = false)
abstract class SodiumWindDataMixin {
	// Append once, immediately before the builder flips the completed buffer.
	@ModifyReceiver(method = "write", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/buffers/Std140Builder;get()Ljava/nio/ByteBuffer;"))
	private Std140Builder ballistic$windData(Std140Builder buffer, @Local(argsOnly = true) ByteBuffer target) {
		// Other renderers can supply their own unextended storage for this writer.
		int padding = -target.position() & 15;
		if (target.remaining() >= padding + WindShader.WIND_BYTES) WindShader.writeTerrain(buffer);
		return buffer;
	}
}
