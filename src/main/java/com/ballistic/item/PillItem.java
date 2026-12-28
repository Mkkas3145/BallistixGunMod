package com.ballistic.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public abstract class PillItem extends Item {
	public static final int USE_TICKS = 5 * 20;

	protected PillItem(Properties properties) {
		super(properties);
	}

	public static PillItem healing(Properties properties, float hearts) {
		return new PillItem(properties) {
			@Override
			protected boolean applyDose(LivingEntity user) {
				user.heal(hearts * 2);
				return true;
			}
		};
	}

	protected abstract boolean applyDose(LivingEntity user);

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return USE_TICKS;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		if (!level.isClientSide() && user.isAlive() && applyDose(user)) {
			stack.consume(1, user);
		}
		return stack;
	}
}
