package com.ballistic.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 통조림과 간식이 이 클래스 하나를 쓴다. 종류마다 다른 것은 Kind 의 값뿐이다 (아이디와 포장). */
public final class FoodItem extends Item {
	/** 포장. 모델과 여는 방식, 먹는 방식, 걸리는 시간이 포장을 따른다. */
	public enum Pack {
		/** 통조림: 고리를 당겨 뚜껑을 말아 열고, 입에 대고 세 번 넘긴다. */
		TIN(96),
		/** 상자: 윗덮개를 젖히고 한 개씩 꺼내 먹는다. */
		BOX(80),
		/** 봉지: 윗단을 뜯어 젖히고 한 개씩 꺼내 먹는다. */
		BAG(80),
		/** 막대: 포장 윗부분을 벗기고 세 번 베어 먹는다. */
		BAR(80);

		public final int ticks;

		Pack(int ticks) {
			this.ticks = ticks;
		}
	}

	public enum Kind {
		// {아이디, 포장, 허기 회복 (반 칸 단위), 포만 배율}. 통조림은 한 끼, 간식은 요기 정도다.
		CANNED_TUNA("canned_tuna", Pack.TIN, 7, .7F), CANNED_HAM("canned_ham", Pack.TIN, 8, .8F),
		CANNED_CORN("canned_corn", Pack.TIN, 5, .5F), CANNED_BEANS("canned_beans", Pack.TIN, 6, .6F),
		CANNED_PEACH("canned_peach", Pack.TIN, 5, .4F), CANNED_SAURY("canned_saury", Pack.TIN, 7, .7F),
		CHOCO_BAR("choco_bar", Pack.BAR, 4, .4F), ENERGY_BAR("energy_bar", Pack.BAR, 4, .6F), YOKAN("yokan", Pack.BAR, 4, .5F),
		CHOCO_CHIP_COOKIE("choco_chip_cookie", Pack.BOX, 3, .3F), CRACKER("cracker", Pack.BOX, 3, .3F),
		CHOCO_PIE("choco_pie", Pack.BOX, 4, .4F),
		POTATO_CHIPS("potato_chips", Pack.BAG, 3, .2F), GUMMY("gummy", Pack.BAG, 2, .2F),
		HARDTACK("hardtack", Pack.BAG, 4, .5F), POPCORN("popcorn", Pack.BAG, 2, .2F);

		public final String id;
		public final Pack pack;
		final int nutrition;
		final float saturation;

		Kind(String id, Pack pack, int nutrition, float saturation) {
			this.id = id;
			this.pack = pack;
			this.nutrition = nutrition;
			this.saturation = saturation;
		}
	}

	public final Kind kind;

	public FoodItem(Properties properties, Kind kind) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		// 바닐라 음식처럼 배가 가득 차 있으면 먹지 않는다 (크리에이티브는 예외).
		if (!player.canEat(false)) return InteractionResult.FAIL;
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return kind.pack.ticks;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		if (!level.isClientSide() && user.isAlive()) {
			if (user instanceof Player player) player.getFoodData().eat(kind.nutrition, kind.saturation);
			stack.consume(1, user);
		}
		return stack;
	}
}
