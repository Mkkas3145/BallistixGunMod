package com.ballistic.client.mixin;

import java.util.concurrent.CompletableFuture;

import com.ballistic.client.sound.FilteredSound;
import com.ballistic.client.sound.GunshotFilter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.SoundBuffer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngineExecutor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 먼 거리를 지나온 소리(FilteredSound)가 재생되려 할 때, 엔진이 가져가는 소리 데이터를 그 거리만큼 거른 것으로 바꿔 준다
 * (GunshotFilter). 다른 소리는 그대로 지나간다.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Shadow
	@Final
	private SoundEngineExecutor executor;

	@WrapOperation(method = "play", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getCompleteBuffer(Lnet/minecraft/resources/Identifier;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<SoundBuffer> ballistic$carriedSound(SoundBufferLibrary library, Identifier path,
			Operation<CompletableFuture<SoundBuffer>> original, @Local(argsOnly = true) SoundInstance instance) {
		CompletableFuture<SoundBuffer> plain = original.call(library, path);
		return instance instanceof FilteredSound filtered ? GunshotFilter.buffer(path, filtered.distance(), plain, this.executor) : plain;
	}

	/** 소리 엔진을 다시 올릴 때 (리소스 다시 불러오기, 소리 장치 바꾸기): 걸러 둔 소리도 버린다. */
	@Inject(method = "reload", at = @At("HEAD"))
	private void ballistic$forgetCarriedSounds(CallbackInfo info) {
		GunshotFilter.clear(this.executor);
	}
}
