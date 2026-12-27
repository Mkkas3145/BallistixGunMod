package com.ballistic.gun;

import com.ballistic.ModComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 발사 모드. 조정간으로 바꾼다. 총에 적혀 있지 않으면 연발이다. */
public enum FireMode {
	/** 방아쇠를 당기고 있는 동안 계속 나간다. */
	AUTO,
	/** 방아쇠를 당길 때마다 한 발. */
	SEMI;

	/** 단발로만 쏘는 총 (권총). 조정간이 없어서 발사 모드를 바꿀 수 없다. ModItems 에서 넣는다. */
	private static final java.util.Set<net.minecraft.world.item.Item> SEMI_ONLY = new java.util.HashSet<>();

	public static void registerSemiOnly(net.minecraft.world.item.Item gun) {
		SEMI_ONLY.add(gun);
	}

	/** 연발로만 쏘는 것 (화염 방사기). 조정간이 없다. ModItems 에서 넣는다. */
	private static final java.util.Set<net.minecraft.world.item.Item> AUTO_ONLY = new java.util.HashSet<>();

	public static void registerAutoOnly(net.minecraft.world.item.Item gun) {
		AUTO_ONLY.add(gun);
	}

	/** 조정간이 없어서 발사 모드를 바꿀 수 없는가. */
	public static boolean fixed(ItemStack gun) {
		return SEMI_ONLY.contains(gun.getItem()) || AUTO_ONLY.contains(gun.getItem());
	}

	private static final java.util.Map<net.minecraft.world.item.Item, Float> AIM_FLIP = new java.util.HashMap<>();

	/** 정조준 중에 총구 들림이 남는 비율을 정한다 (저격용 소총: 어깨와 볼에 단단히 붙여 쏘므로 지향 사격보다 덜 들린다). */
	public static void registerAimFlip(net.minecraft.world.item.Item gun, float scale) {
		AIM_FLIP.put(gun, scale);
	}

	/** 정조준 중에 총구 들림이 남는 비율 (정해 두지 않은 총은 null). */
	public static Float aimFlip(ItemStack gun) {
		return AIM_FLIP.get(gun.getItem());
	}

	public static boolean semiOnly(ItemStack gun) {
		return SEMI_ONLY.contains(gun.getItem());
	}

	public static FireMode of(ItemStack gun) {
		if (semiOnly(gun)) {
			return SEMI;
		}
		if (AUTO_ONLY.contains(gun.getItem())) {
			return AUTO;
		}
		Integer stored = gun.get(ModComponents.FIRE_MODE);
		return stored != null && stored == SEMI.ordinal() ? SEMI : AUTO;
	}

	public FireMode next() {
		return this == AUTO ? SEMI : AUTO;
	}

	/** 화면에 쓰는 이름의 번역 키. */
	public String key() {
		return this == AUTO ? "hud.ballistic.mode.auto" : "hud.ballistic.mode.semi";
	}

	/** 서버: 들고 있는 총의 발사 모드를 바꾼다. */
	public static void set(ServerPlayer player, int mode) {
		ItemStack gun = player.getMainHandItem();
		if (GunStats.get(gun).isEmpty() || fixed(gun) || mode < 0 || mode >= values().length) {
			return;
		}
		if (mode == AUTO.ordinal()) {
			gun.remove(ModComponents.FIRE_MODE);        // 새 총과 같은 상태로 둔다
		} else {
			gun.set(ModComponents.FIRE_MODE, mode);
		}
	}
}
