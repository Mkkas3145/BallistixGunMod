package com.ballistic.client.mixin;

import com.ballistic.client.render.FlashExposure;
import com.ballistic.client.sound.FlashChannel;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static org.lwjgl.openal.EXTEfx.*;

@Mixin(Channel.class)
public abstract class FlashChannelMixin implements FlashChannel {
	@Shadow @Final private int source;
	@Unique private SoundInstance ballistic$sound;
	@Unique private int ballistic$filter;
	@Unique private float ballistic$lastHearing=1;

	@Override public void ballistic$bind(SoundInstance sound) {
		ballistic$sound=sound;
	}

	// Run on the audio thread for new, looping, streaming and already-playing sounds.
	@ModifyVariable(method="setVolume",at=@At("HEAD"),argsOnly=true)
	private float ballistic$hearing(float volume) {
		if (ballistic$sound==null) return volume;
		float hearing=FlashExposure.gain(ballistic$sound);
		if (hearing!=ballistic$lastHearing) {
			ballistic$lastHearing=hearing;
			if (hearing>=1) ballistic$clearFilter();
			else if (AL.getCapabilities().ALC_EXT_EFX) {
				if (ballistic$filter==0) {
					ballistic$filter=alGenFilters();
					if (ballistic$filter!=0) alFilteri(ballistic$filter,AL_FILTER_TYPE,AL_FILTER_LOWPASS);
				}
				if (ballistic$filter!=0) {
					// Recover treble in decibels. OpenAL copies filter parameters on assignment.
					alFilterf(ballistic$filter,AL_LOWPASS_GAINHF,(float)Math.pow(.006,1-hearing));
					AL10.alSourcei(source,AL_DIRECT_FILTER,ballistic$filter);
				}
			}
		}
		return volume*hearing;
	}

	@Unique private void ballistic$clearFilter() {
		if (ballistic$filter==0) return;
		AL10.alSourcei(source,AL_DIRECT_FILTER,AL_FILTER_NULL);
		alDeleteFilters(ballistic$filter);
		ballistic$filter=0;
	}

	@Inject(method="destroy",at=@At("HEAD"))
	private void ballistic$destroy(CallbackInfo ci) {
		ballistic$clearFilter();
	}
}
