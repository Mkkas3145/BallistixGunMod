package com.ballistic.client.mixin;

import com.ballistic.client.render.GrenadeEffects;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class SmokeNameMixin {
	@Inject(method="extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",at=@At("HEAD"),cancellable=true)
	private void ballistic$hideName(Entity entity,EntityRenderState state,float partial,double a,double b,CallbackInfo ci) {
		if (GrenadeEffects.hides(entity.getEyePosition())) {
			state.nameTag=null;
			ci.cancel();
		}
	}
}
