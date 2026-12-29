package com.ballistic.item;

import com.ballistic.Ballistic;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;

public final class BatItem extends Item {
	public enum Timing {
		WOOD(20, 9), IRON(22, 10), CROWBAR(16, 7), MACHETE(11, 4), KNIFE(10, 3), KATANA(13, 5), SLEDGEHAMMER(26, 12), FIRE_AXE(24, 11),
		FIELD_SHOVEL(18, 8), STEEL_PIPE(15, 7);

		public boolean breaksGlass() {
			return this!=KNIFE && this!=KATANA && this!=MACHETE;
		}

		public boolean oneHanded() {
			return this == STEEL_PIPE || alternatingCuts();
		}

		public boolean alternatingCuts() {
			return this == MACHETE || this == KNIFE;
		}

		public final int swingTicks;
		public final int contactTick;

		Timing(int swingTicks, int contactTick) {
			this.swingTicks = swingTicks;
			this.contactTick = contactTick;
		}
	}

	public final Timing timing;


	public static BatItem wood(Properties properties) {
		return new BatItem(properties.durability(160).repairable(ItemTags.WOODEN_TOOL_MATERIALS),
				Timing.WOOD, 5.0, .8);
	}

	public static BatItem iron(Properties properties) {
		return new BatItem(properties.durability(320).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.IRON, 7.0, 1.0);
	}

	public static BatItem crowbar(Properties properties) {
		return new BatItem(properties.durability(280).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.CROWBAR, 5.0, .55);
	}

	public static BatItem machete(Properties properties) {
		return new BatItem(properties.durability(240).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.MACHETE, 4.0, .2);
	}

	public static BatItem knife(Properties properties) {
		return new BatItem(properties.durability(200).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.KNIFE, 3.5, .08);
	}

	public static BatItem katana(Properties properties) {
		return new BatItem(properties.durability(350).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.KATANA, 6.0, .35);
	}

	public static BatItem sledgehammer(Properties properties) {
		return new BatItem(properties.durability(420).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.SLEDGEHAMMER, 9.0, 1.45);
	}

	public static BatItem fieldShovel(Properties properties) {
		return new BatItem(properties.durability(260).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.FIELD_SHOVEL, 5.5, .6);
	}

	public static BatItem steelPipe(Properties properties) {
		return new BatItem(properties.durability(340).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.STEEL_PIPE, 6.5, .95);
	}

	public static BatItem fireAxe(Properties properties) {
		return new BatItem(properties.durability(380).repairable(ItemTags.IRON_TOOL_MATERIALS),
				Timing.FIRE_AXE, 8.0, .85);
	}

	private BatItem(Properties properties, Timing timing, double damage, double knockback) {
		super(properties
				.component(DataComponents.WEAPON, new Weapon(1))
				.attributes(ItemAttributeModifiers.builder()
						.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, damage,
								AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
						.add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, 20.0 / timing.swingTicks - 4.0,
								AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
						.add(Attributes.ATTACK_KNOCKBACK, new AttributeModifier(Ballistic.id("bat_knockback"), knockback,
								AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
						.build()));
		this.timing = timing;
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel level) {
			if (timing == Timing.SLEDGEHAMMER || timing == Timing.FIRE_AXE) {
				level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
						SoundSource.PLAYERS, 1.3F, (timing == Timing.FIRE_AXE ? .84F : .61F) + level.getRandom().nextFloat() * .06F);
				return;
			}
			if (timing.alternatingCuts() || timing == Timing.KATANA || timing == Timing.FIELD_SHOVEL) {
				level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
						SoundSource.PLAYERS, .85F, (timing == Timing.KNIFE ? 1.46F : timing == Timing.FIELD_SHOVEL ? .96F : 1.18F) + level.getRandom().nextFloat() * .1F);
				return;
			}
			level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.SPEAR_WOOD_HIT.value(),
					SoundSource.PLAYERS, 1.1F, 0.72F + level.getRandom().nextFloat() * 0.12F);
		}
	}
}
