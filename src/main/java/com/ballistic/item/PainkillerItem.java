package com.ballistic.item;

import com.ballistic.Ballistic;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public final class PainkillerItem extends PillItem {
	private static final int EFFECT_TICKS = 60 * 20;
	private static final int INTERVAL = 6 * 20;

	private static final Holder<MobEffect> RELIEF = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			Ballistic.id("pain_relief"), new MobEffect(MobEffectCategory.BENEFICIAL, 0xF69C36) {
				@Override
				public boolean shouldApplyEffectTickThisTick(int remaining, int amplifier) {
					// 남은 시간이 감소하기 직전에 호출된다. 120번째부터 1200번째 틱까지 총 10회.
					return remaining > 0 && remaining % INTERVAL == 1;
				}

				@Override
				public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
					entity.heal(1.0F);
					return true;
				}
			});

	public PainkillerItem(Properties properties) {
		super(properties);
	}

	@Override
	protected boolean applyDose(LivingEntity user) {
		// 같은 강도의 효과를 60초로 갱신한다. 이전 효과의 남은 시간은 더하지 않는다.
		return user.addEffect(new MobEffectInstance(RELIEF, EFFECT_TICKS, 0, false, false, true));
	}
}
