package com.ballistic;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

public final class ModComponents {
	/** 총에 장전되어 있는 탄 수. */
	public static final DataComponentType<Integer> AMMO = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("ammo"), DataComponentType.<Integer>builder()
					.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	/** 총에 장착된 조준기 파츠 (아이템 ID). 없으면 기계식 조준기를 쓴다. */
	public static final DataComponentType<Identifier> SIGHT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("sight"), DataComponentType.<Identifier>builder()
					.persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

	/** 총에 장착된 손잡이 파츠 (아이템 ID). 핸드가드 아랫레일에 단다. */
	public static final DataComponentType<Identifier> GRIP = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("grip"), DataComponentType.<Identifier>builder()
					.persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

	/** 총에 장착된 탄창 파츠 (아이템 ID). 없으면 기본 탄창이다. */
	public static final DataComponentType<Identifier> MAGAZINE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("magazine"), DataComponentType.<Identifier>builder()
					.persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

	/** 총에 장착된 총구 파츠 (아이템 ID): 소음기 등. 총구에 단다. */
	public static final DataComponentType<Identifier> MUZZLE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("muzzle"), DataComponentType.<Identifier>builder()
					.persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

	/** 총에 장착된 개머리판 파츠 (아이템 ID). 없으면 기본 개머리판이다. */
	public static final DataComponentType<Identifier> STOCK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("stock"), DataComponentType.<Identifier>builder()
					.persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

	/** 발사 모드 (FireMode 의 순서). 없으면 연발이다. */
	public static final DataComponentType<Integer> FIRE_MODE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("fire_mode"), DataComponentType.<Integer>builder()
					.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	/**
	 * 파츠 화면에 크게 보여 줄 총이라는 표시. 화면에 그릴 때만 쓰는 복사본에 붙이고, 실제 아이템에는 붙지 않는다.
	 * 아이템 모델이 이 표시를 보고 옆모습용 배치를 고른다 (items/hk416.json).
	 */
	public static final DataComponentType<net.minecraft.util.Unit> SHOWCASE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("showcase"), DataComponentType.<net.minecraft.util.Unit>builder()
					.persistent(net.minecraft.util.Unit.CODEC).networkSynchronized(net.minecraft.util.Unit.STREAM_CODEC).build());

	/**
	 * 파츠를 작은 모델로 그리라는 표시. 저장되는 아이템에는 붙지 않는다: 총에 달린 파츠를 그릴 때, 그 총이 그 파츠를
	 * 제 규격의 작은 모델로 보여 주는 총이면(권총의 레드도트) 그리는 순간의 임시 아이템에만 붙인다.
	 * 파츠의 아이템 모델(items/red_dot.json)이 이것을 보고 모델을 고른다.
	 */
	public static final DataComponentType<net.minecraft.util.Unit> COMPACT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("compact"), DataComponentType.<net.minecraft.util.Unit>builder()
					.persistent(net.minecraft.util.Unit.CODEC).networkSynchronized(net.minecraft.util.Unit.STREAM_CODEC).build());

	/**
	 * 재장전을 마친 뒤 아직 한 발도 쏘지 않았다는 표시. 붙어 있는 동안에는 탄창이 찬 총을 다시 재장전해 약실의 한 발을
	 * 더 얻을 수 없다. 쏘면 떨어진다.
	 */
	public static final DataComponentType<net.minecraft.util.Unit> RELOADED = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Ballistic.id("reloaded"), DataComponentType.<net.minecraft.util.Unit>builder()
					.persistent(net.minecraft.util.Unit.CODEC).networkSynchronized(net.minecraft.util.Unit.STREAM_CODEC).build());

	private ModComponents() {
	}

	public static void init() {
	}
}
