package com.ballistic.client.mixin;

import java.util.concurrent.CompletableFuture;
import com.ballistic.client.render.FlashExposure;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Unique;
import com.ballistic.client.sound.FlashChannel;
import com.mojang.blaze3d.audio.Channel;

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

	@Shadow public abstract void refreshCategoryVolume(SoundSource source);
	@Unique private float ballistic$lastGain=1, ballistic$lastFlashGain=1;

	// Refresh long-running channels as well as newly started and tickable sources.
	@Inject(method="tick",at=@At("TAIL"))
	private void ballistic$recover(boolean paused,CallbackInfo ci) {
		float gain=FlashExposure.gain();
		float flashGain=FlashExposure.flashGain();
		if (ballistic$lastGain!=gain || ballistic$lastFlashGain!=flashGain) {
			ballistic$lastGain=gain;
			ballistic$lastFlashGain=flashGain;
			refreshCategoryVolume(SoundSource.MASTER);
		}
	}

	// Bind before the first volume update. Attenuating here keeps muted loops alive for recovery.
	@WrapOperation(method="lambda$play$0",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/audio/Channel;setVolume(F)V"))
	private static void ballistic$bind(Channel channel,float volume,Operation<Void> original,
			@Local(argsOnly=true) SoundInstance sound) {
		((FlashChannel)channel).ballistic$bind(sound);
		original.call(channel,volume);
	}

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
