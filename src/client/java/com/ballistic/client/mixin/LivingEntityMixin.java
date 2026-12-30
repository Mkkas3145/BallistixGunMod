package com.ballistic.client.mixin;

import com.ballistic.ModDamage;
import com.ballistic.client.render.Suppression;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Suppression.HurtSource {
	@Unique private boolean ballistic$bullet;

	// Track the event that set hurtTime, including a different hit during the same burst.
	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void ballistic$recordDamage(DamageSource source, CallbackInfo ci) {
		ballistic$bullet = source.is(ModDamage.BULLET);
	}

	@Override
	public boolean ballistic$bulletHit() {
		return ballistic$bullet;
	}
}
