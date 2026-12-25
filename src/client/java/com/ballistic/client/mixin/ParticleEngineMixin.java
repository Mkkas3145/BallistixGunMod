package com.ballistic.client.mixin;

import com.ballistic.client.impact.BlockImpactEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 탄착 파편과 탄흔을 바닐라 파티클과 같은 흐름(틱·그리기·비우기)에 태운다. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void ballistic$tickImpacts(CallbackInfo ci) {
		BlockImpactEffects.tickChips();
	}

	@Inject(method = "clearParticles", at = @At("TAIL"))
	private void ballistic$clearImpacts(CallbackInfo ci) {
		BlockImpactEffects.clearChips();
	}

	@Inject(method = "extract", at = @At("TAIL"))
	private void ballistic$extractImpacts(ParticlesRenderState particles, Frustum frustum, Camera camera,
			float partialTick, CallbackInfo ci) {
		BlockImpactEffects.extract(particles, frustum, camera, partialTick);
	}
}
