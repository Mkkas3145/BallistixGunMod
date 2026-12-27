package com.ballistic.gun;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import java.util.Set;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 총기 성능 수치.
 *
 * @param roundsPerMinute 연사 속도
 * @param damage          한 발 피해량 (하트 반 칸 = 1)
 * @param range           사거리 (블록)
 * @param hipSpread       지향 사격 탄퍼짐 (도, 표준편차)
 * @param aimSpread       정조준 탄퍼짐 (도, 표준편차)
 * @param hipRecoil       지향 사격 때 한 발당 시점이 위로 튀는 각도 (도)
 * @param aimRecoil       정조준 때 한 발당 시점이 위로 튀는 각도 (도)
 * @param magazineSize    탄창 용량
 * @param reloadTicks     재장전 시간 (틱, 20틱 = 1초)
 * @param ammo            쓰는 탄약 아이템
 * @param fireSound       다른 사람에게 들리는 총성 (모노)
 * @param fireSoundLocal  쏜 본인에게 들리는 총성 (스테레오)
 * @param suppressedSound      소음기를 달았을 때 다른 사람에게 들리는 총성 (모노)
 * @param suppressedSoundLocal 소음기를 달았을 때 쏜 본인에게 들리는 총성 (스테레오)
 * @param emptyReloadTicks 빈 총에서 시작한 재장전에 걸리는 시간 (틱). 장전손잡이를 당기는 총은 더 길다
 * @param reload          재장전의 시간표 (탄이 남은 채)
 * @param reloadEmpty     빈 총 재장전의 시간표
 * @param slots           이 총에 달 수 있는 파츠의 자리 (총의 컴포넌트). 여기에 없는 자리의 파츠는 끼울 수 없다
 */
public record GunStats(float roundsPerMinute, float damage, double range, float muzzleVelocity, float drag, float hipSpread, float aimSpread,
		float hipRecoil, float aimRecoil, int magazineSize, int reloadTicks, Item ammo, SoundEvent fireSound,
		SoundEvent fireSoundLocal, SoundEvent suppressedSound, SoundEvent suppressedSoundLocal,
		int emptyReloadTicks, ReloadTiming.Profile reload, ReloadTiming.Profile reloadEmpty,
		Set<DataComponentType<Identifier>> slots) {
	/** 재장전에 걸리는 시간 (틱). fromEmpty 는 빈 총에서 시작하는가. */
	public int reloadTicks(boolean fromEmpty) {
		return fromEmpty ? this.emptyReloadTicks : this.reloadTicks;
	}

	/** 재장전의 시간표. */
	public ReloadTiming.Profile reload(boolean fromEmpty) {
		return fromEmpty ? this.reloadEmpty : this.reload;
	}

	/** 움직임·공중·연사로 탄퍼짐이 커질 수 있는 최대 배율. 서버가 이 범위를 넘는 값을 자른다. */
	public static final float MAX_SPREAD_MULTIPLIER = 6.0F;

	private static final Map<Item, GunStats> BY_ITEM = new HashMap<>();

	public static void register(Item item, GunStats stats) {
		BY_ITEM.put(item, stats);
	}

	public static Optional<GunStats> get(ItemStack stack) {
		return Optional.ofNullable(BY_ITEM.get(stack.getItem()));
	}

	/** 한 번 쏠 때 여러 알이 나가는 총 (산탄총) 과 그 알의 수. 탄퍼짐 수치가 곧 알이 퍼지는 정도다. */
	private static final Map<Item, Integer> PELLETS = new HashMap<>();

	public static void registerPellets(Item item, int pellets) {
		PELLETS.put(item, pellets);
	}

	/** 한 번 쏠 때 나가는 알의 수 (보통 총은 1). */
	public static int pellets(Item item) {
		return PELLETS.getOrDefault(item, 1);
	}

	/** 탄약 아이템 하나가 여러 발 몫인 총 (화염 방사기: 연료통 하나가 한 통 가득) 과 그 몫. */
	private static final Map<Item, Integer> AMMO_UNITS = new HashMap<>();

	public static void registerAmmoUnits(Item item, int units) {
		AMMO_UNITS.put(item, units);
	}

	/** 탄약 아이템 하나로 채워지는 발 수 (보통 총은 1). */
	public static int ammoUnits(Item item) {
		return AMMO_UNITS.getOrDefault(item, 1);
	}

	/** 한 틱에 쏘는 발 수 (1보다 작을 수 있다). */
	public float shotsPerTick() {
		return this.roundsPerMinute / 1200.0F;
	}
}
