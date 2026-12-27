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

	/**
	 * 화염 방사기의 불에 덴 피해. 불 피해로 친다 (is_fire: 화염 저항이 막고, 불에 타지 않는 것은 입지 않는다).
	 * 총알처럼 넉백이 없고 피해 쿨다운을 무시한다: 불길 속에 있는 동안 틱마다 조금씩 입는다.
	 */
	public static final ResourceKey<DamageType> FLAME = ResourceKey.create(Registries.DAMAGE_TYPE, Ballistic.id("flame"));

	private ModDamage() {
	}
}
