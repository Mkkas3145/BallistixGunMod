package com.ballistic.client.mixin;

import com.ballistic.client.render.HighlandAir;
import com.ballistic.world.Reclamation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AtmosphericFogEnvironment.class)
abstract class HighlandFogMixin {
	@Inject(method="setupFog",at=@At("RETURN"))
	private void ballistic$haze(FogData fog, Camera camera, ClientLevel level, float distance,
			DeltaTracker timer, CallbackInfo ci) {
		if (!HighlandAir.active(level) || fog.shouldCreateBossFog) return;
		var p=camera.position();
		float damp=Reclamation.damp(p.x,p.z);
		float rain=level.getRainLevel(timer.getGameTimeDeltaPartialTick(false));
		fog.environmentalEnd=Math.min(fog.environmentalEnd,236-76*damp-50*rain);
		fog.environmentalStart=Math.min(fog.environmentalStart,36-23*damp-8*rain);
	}

	@Inject(method="getBaseColor",at=@At("RETURN"),cancellable=true)
	private void ballistic$overcast(ClientLevel level,Camera camera,int distance,float partial,
			CallbackInfoReturnable<Vector3fc> cir) {
		if (!HighlandAir.active(level)) return;
		var rgb=cir.getReturnValue();
		float light=.24f*rgb.x()+.61f*rgb.y()+.15f*rgb.z();
		cir.setReturnValue(new Vector3f(rgb).lerp(new Vector3f(.82f*light,.93f*light,.98f*light),.58f));
	}
}
