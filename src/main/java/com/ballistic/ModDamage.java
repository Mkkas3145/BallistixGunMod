package com.ballistic;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

public final class ModDamage {
	/**
	 * 총알 피해. 데이터팩 태그로 넉백이 없고(no_knockback) 피해 쿨다운을 무시한다(bypasses_cooldown):
	 * 맞아도 밀려나지 않고, 연사한 탄이 무적 시간에 씹히지 않는다.
	 */
	public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, Ballistic.id("bullet"));

	private ModDamage() {
	}
}
