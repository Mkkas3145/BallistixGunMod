package com.ballistic.item;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class TransfusionItem extends Item {
	public static final int DURATION = 8 * 20;
	private static final float HEAL = 20;
	// 서버에서 처음 선택한 대상만 유지한다. 조준점이 바뀌어도 다른 대상에게 넘어가지 않는다.
	private static final WeakHashMap<LivingEntity, WeakReference<LivingEntity>> TARGETS = new WeakHashMap<>();

	public TransfusionItem(Properties properties) {
		super(properties);
	}

	public static void init() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!player.getItemInHand(hand).is(ModItems.TRANSFUSION_KIT) || player.isSpectator()
					|| !(entity instanceof LivingEntity target)
					|| !(target instanceof Player || target instanceof Mob || target instanceof Mannequin))
				return InteractionResult.PASS;
			if (player.isUsingItem() || !valid(player, target)) return InteractionResult.FAIL;
			player.startUsingItem(hand);
			if (!level.isClientSide() && player.isUsingItem()) TARGETS.put(player, new WeakReference<>(target));
			return InteractionResult.CONSUME;
		});
	}

	private static boolean valid(Player player, LivingEntity target) {
		return target != null && target != player && player.isAlive() && !player.isSpectator()
				&& target.isAlive() && !target.isSpectator() && target.level() == player.level()
				&& player.isWithinEntityInteractionRange(target, 0) && player.hasLineOfSight(target);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return DURATION;
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
		if (level.isClientSide()) return;
		var ref = TARGETS.get(user);
		if (!(user instanceof Player player) || ref == null || !valid(player, ref.get())) {
			TARGETS.remove(user);
			user.stopUsingItem();
		}
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
		if (!level.isClientSide()) TARGETS.remove(user);
		return false;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		if (level instanceof ServerLevel server && user instanceof Player player) {
			var ref = TARGETS.remove(user);
			var target = ref == null ? null : ref.get();
			if (valid(player, target)) {
				target.heal(HEAL);
				stack.consume(1, user);
				server.sendParticles(ParticleTypes.HEART, target.getX(), target.getY(.85), target.getZ(),
						5, .24, .15, .24, .02);
			}
		}
		return stack;
	}
}
