package com.ballistic.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 모든 음료가 이 클래스 하나를 쓴다. 종류마다 다른 것은 Kind 의 값뿐이다 (아이디와 용기). */
public final class DrinkItem extends Item {
	/** 용기. 모델과 여는 방식, 마시는 데 걸리는 시간이 용기를 따른다. */
	public enum Container {
		/** 뚜껑을 돌려 따고, 마신 뒤 다시 잠근다. */
		PET(70),
		/** 지붕 앞쪽을 벌려 주둥이를 연다. */
		CARTON(64),
		/** 고리를 당겨 딴다. */
		CAN(60);

		public final int ticks;

		Container(int ticks) {
			this.ticks = ticks;
		}
	}

	public enum Kind {
		WATER("water", Container.PET), COLA("cola", Container.PET), CIDER("cider", Container.PET),
		ORANGE_JUICE("orange_juice", Container.PET), FANTA("fanta", Container.PET),
		MILK("milk", Container.CARTON), CHOCO_MILK("choco_milk", Container.CARTON), BANANA_MILK("banana_milk", Container.CARTON),
		CANNED_COFFEE("canned_coffee", Container.CAN), ENERGY_DRINK("energy_drink", Container.CAN), BEER("beer", Container.CAN);

		public final String id;
		public final Container container;

		Kind(String id, Container container) {
			this.id = id;
			this.container = container;
		}
	}

	public final Kind kind;

	public DrinkItem(Properties properties, Kind kind) {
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
		return kind.container.ticks;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		// 마셔도 효과는 없다. 한 개가 줄어들 뿐이다.
		if (!level.isClientSide() && user.isAlive()) stack.consume(1, user);
		return stack;
	}
}
