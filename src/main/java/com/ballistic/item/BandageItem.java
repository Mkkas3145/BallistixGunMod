package com.ballistic.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class BandageItem extends Item {
	public static final int DURATION = 60;
	public static final int WRAP_START = 10;
	public static final int TURN_TICKS = 12;
	public static final int TURNS = 3;

	private static final float HEAL = 6.0F;
	private final float recovery;

	public BandageItem(Properties properties) {
		this(properties, HEAL);
	}

	public static BandageItem tourniquet(Properties properties) {
		return new BandageItem(properties, HEAL / 2);
	}

	private BandageItem(Properties properties, float recovery) {
		super(properties);
		this.recovery = recovery;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return DURATION;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		if (!level.isClientSide() && user.isAlive()) {
			user.heal(recovery);
			stack.consume(1, user);
		}
		return stack;
	}
}
