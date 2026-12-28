package com.ballistic.item;

import com.ballistic.Ballistic;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class MedicalSupplyItem extends Item {
	public enum Kind {
		// {사용 시간 (초), 회복량 (하트)}. 많이 회복하는 물품일수록 오래 걸린다.
		SPLINT(4, 2), FIRST_AID_POUCH(6, 4), FIELD_MEDKIT(8, 7), TRAUMA_KIT(10, 10),
		ADRENALINE("adrenaline", 0xFFB22D, .10, 180),
		STEROID("steroid", 0x9574EC, .20, 60),
		MORPHINE("morphine", 15, new MobEffect(MobEffectCategory.BENEFICIAL, 0x44DACE) {
			@Override
			public boolean shouldApplyEffectTickThisTick(int remaining, int amplifier) {
				// 300틱 동안 15틱마다 반 칸씩 총 20회.
				return remaining > 0 && remaining % 15 == 1;
			}

			@Override
			public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
				entity.heal(1.0F);
				return true;
			}
		});

		public final int ticks;
		final int hearts;
		final Holder<MobEffect> effect;
		final int duration;

		Kind(int seconds, int hearts) {
			this.ticks = seconds * 20;
			this.hearts = hearts;
			effect = null;
			duration = 0;
		}

		Kind(String id, int color, double bonus, int seconds) {
			this(id, seconds, new MobEffect(MobEffectCategory.BENEFICIAL, color) {}
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, Ballistic.id(id), bonus,
							AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		}

		Kind(String id, int seconds, MobEffect dose) {
			ticks = 8 * 20;
			hearts = 0;
			duration = seconds * 20;
			effect = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Ballistic.id(id), dose);
		}

		public boolean injection() { return effect != null; }
	}

	public final Kind kind;

	public MedicalSupplyItem(Properties properties, Kind kind) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return kind.ticks;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		if (!level.isClientSide() && user.isAlive()) {
			if (kind.injection()) {
				user.addEffect(new MobEffectInstance(kind.effect, kind.duration, 0, false, false, true));
			} else {
				user.heal(kind.hearts * 2);
			}
			stack.consume(1, user);
		}
		return stack;
	}
}
