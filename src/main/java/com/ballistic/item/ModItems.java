package com.ballistic.item;

import java.util.List;
import com.ballistic.gun.ReloadTiming;
import com.ballistic.ModSounds;
import java.util.function.Function;

import com.ballistic.Ballistic;
import com.ballistic.ModComponents;
import com.ballistic.gun.GunStats;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModItems {
	public static final Item HK416 = register("hk416", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/** AKM: 7.62mm 돌격소총. 느리지만 한 발이 세고 반동이 크다. 조준기, 총구, 탄창 파츠를 달 수 있다. */
	public static final Item AKM = register("akm", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/** FN SCAR-L: 5.56mm 돌격소총. HK416 보다 느리게 쏘지만 한 발이 조금 더 세고 반동이 작다. 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다. */
	public static final Item SCAR = register("scar", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/**
	 * 슈타이어 AUG: 5.56mm 불펍 돌격소총. 탄창이 손잡이 뒤에 있어서 총열이 긴데도 전체가 짧다. 탄속이 가장 빠르고 멀리까지 세다.
	 * 조준기, 총구, 손잡이, 탄창 파츠를 달 수 있다 (개머리판은 총에 붙어 있다).
	 * 탄창 규격이 달라서, 대용량 탄창 파츠를 달면 AUG 전용의 긴 탄창 모델로 보인다.
	 */
	public static final Item AUG = register("aug", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/**
	 * HK G36C: 5.56mm 돌격소총의 짧은 형. 총열이 짧아 탄속과 사거리는 떨어지지만 비조준 사격이 가장 잘 모이는 근거리용이다.
	 * 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다. 탄창 규격이 달라 대용량 탄창은 전용 모델로 보인다.
	 */
	public static final Item G36C = register("g36c", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/**
	 * HK MP5: 9mm 기관단총. 권총탄이라 한 발이 약하고 탄속이 느려서(400m/s) 멀리서는 크게 떨어지고 약해진다.
	 * 대신 반동과 비조준 탄퍼짐이 가장 작은 근거리용이다. 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다.
	 * 빈 총이면 장전손잡이를 당겨 걸고, 탄창을 갈고, 손잡이를 쳐서 내리는 재장전을 한다.
	 */
	public static final Item MP5 = register("mp5", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 30));
	/**
	 * KRISS 벡터: .45 ACP 기관단총. 분당 1200발로 가장 빨리 쏜다. 한 발의 반동은 보통이지만 워낙 빨리 쏴서 연사하면 시점이 빠르게 올라간다.
	 * 탄이 무겁고 느려서(280m/s) 가까이서만 세고, 25발 탄창이 금방 빈다. 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다.
	 */
	public static final Item VECTOR = register("vector", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 25));
	/**
	 * HK UMP45: .45 ACP 기관단총. 분당 600발로 느리게 쏘지만 기관단총 중 한 발이 가장 세다. 탄이 무겁고 느려서(270m/s)
	 * 가까이서만 제 힘을 낸다. 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다.
	 */
	public static final Item UMP45 = register("ump45", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 25));
	/**
	 * 베레타 92: 9mm 권총. 단발로만 쏜다. 15발 탄창, 총열이 짧아 탄속이 느리고(380m/s) 가까이서만 쓸 만하다.
	 * 대신 재장전이 빠르다. 총구 파츠(소음기)와 레드도트를 달 수 있다 (레드도트는 권총용의 작은 모델로 보인다).
	 */
	public static final Item BERETTA = register("beretta", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 15));
	/** 글록 17: 9mm 권총. 단발 전용. 베레타보다 탄창이 크고(17발) 가볍게 튄다. 파츠는 베레타와 같다. */
	public static final Item GLOCK17 = register("glock17", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 17));
	/** M1911: .45 권총. 단발 전용. 탄창은 7발뿐이지만 한 발이 세고 반동이 크다. 파츠는 다른 권총과 같다 (대용량 탄창은 10발). */
	public static final Item M1911 = register("m1911", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 7));
	/** 데저트 이글: 큰 권총 (탄약은 .45 를 같이 쓴다). 단발 전용. 7발. 권총 가운데 한 발이 가장 세고 멀리 가지만 반동이 가장 크고 연달아 쏘기 어렵다. */
	public static final Item DEAGLE = register("deagle", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 7));
	/** 리볼버: 회전식 권총 (탄약은 .45 를 같이 쓴다). 단발 전용. 6발. 한 발이 세지만 재장전이 길다 (실린더를 젖혀 탄을 갈아 넣는다). 파츠는 달 수 없다. */
	public static final Item REVOLVER = register("revolver", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 6));
	/**
	 * 펌프 샷건: 12게이지 산탄총. 한 번에 아홉 알이 퍼져 나가서 가까이서는 가장 세지만 멀어지면 급히 약해진다.
	 * 한 발 쏠 때마다 펌프를 당겨야 해서 느리고, 6발을 한 발씩 밀어 넣어 재장전한다. 파츠는 달 수 없다.
	 */
	public static final Item SHOTGUN = register("shotgun", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 6));
	/**
	 * 더블배럴 샷건: 총열 둘이 나란히 붙은 꺾는 산탄총. 두 발을 연달아 빠르게 쏠 수 있지만 두 발뿐이고,
	 * 총을 꺾어 열어 쏜 셸을 빼고 새 셸을 넣어야 한다. 파츠는 달 수 없다.
	 */
	public static final Item DOUBLE_BARREL = register("double_barrel", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 2));
	/**
	 * SKS: 7.62mm 반자동 소총 (DMR). 단발 전용. 한 발이 소총 가운데 가장 세고 멀리까지 힘이 남지만, 20발뿐이고 반동이 크다.
	 * 조준기, 총구, 손잡이, 탄창, 개머리판 파츠를 달 수 있다 (조준기를 달면 총몸 위에, 손잡이를 달면 몸통 밑에 레일이 생긴다).
	 */
	public static final Item SKS = register("sks", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 20));
	/**
	 * SVD 드라구노프: 7.62mm 반자동 저격소총 (DMR). 단발 전용. 총열이 아주 길어 탄속이 빠르고 가장 멀리까지 세지만,
	 * 10발뿐이고 반동이 가장 크며 연달아 쏘기 느리다. 조준기, 총구, 탄창 파츠를 달 수 있다 (대용량 탄창은 20발, 전용 모델로 보인다).
	 */
	public static final Item SVD = register("svd", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 10));
	/**
	 * Kar98k: 7.62mm 볼트액션 소총. 한 발 쏠 때마다 노리쇠 손잡이를 올려 당겼다 밀어야 해서 아주 느리지만 한 발이 가장 세고
	 * 가장 멀리 간다. 다섯 발을 묶음째 위에서 눌러 넣는다.
	 */
	public static final Item KAR98K = register("kar98k", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 5));
	/**
	 * AWM: 7.62mm 볼트액션 저격총. Kar98k 보다 한 발이 세고 탄이 빠르며 멀리 가지만, 노리쇠 조작이 조금 더 느리고 지향 사격은 거의 맞지 않는다.
	 * 5발 상자 탄창을 갈아 끼운다. 조준기와 총구 파츠를 달 수 있다.
	 */
	public static final Item AWM = register("awm", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 5));
	public static final Item SPLINT = register("splint", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.SPLINT), new Item.Properties().stacksTo(8));
	public static final Item ADRENALINE = register("adrenaline", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.ADRENALINE), new Item.Properties().stacksTo(8));
	public static final Item MORPHINE = register("morphine", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.MORPHINE), new Item.Properties().stacksTo(8));
	public static final Item STEROID = register("steroid", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.STEROID), new Item.Properties().stacksTo(8));
	public static final Item FIRST_AID_POUCH = register("first_aid_pouch", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.FIRST_AID_POUCH), new Item.Properties().stacksTo(8));
	public static final Item FIELD_MEDKIT = register("field_medkit", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.FIELD_MEDKIT), new Item.Properties().stacksTo(8));
	public static final Item TRAUMA_KIT = register("trauma_kit", p -> new MedicalSupplyItem(p, MedicalSupplyItem.Kind.TRAUMA_KIT), new Item.Properties().stacksTo(8));
	public static final Item ANTI_INFLAMMATORY = register("anti_inflammatory", p -> PillItem.healing(p, 2), new Item.Properties().stacksTo(16));
	public static final Item ANTIBIOTIC = register("antibiotic", p -> PillItem.healing(p, 4), new Item.Properties().stacksTo(16));
	public static final Item PAINKILLER = register("painkiller", PainkillerItem::new, new Item.Properties().stacksTo(16));
	public static final Item TRANSFUSION_KIT = register("transfusion_kit", TransfusionItem::new, new Item.Properties().stacksTo(8));
	public static final Item TOURNIQUET = register("tourniquet", BandageItem::tourniquet, new Item.Properties().stacksTo(16));
	public static final Item FRAG_GRENADE = register("frag_grenade", p -> new GrenadeItem(p,GrenadeItem.Kind.FRAG),new Item.Properties());
	public static final Item FLASHBANG = register("flashbang", p -> new GrenadeItem(p,GrenadeItem.Kind.FLASH),new Item.Properties());
	public static final Item SMOKE_GRENADE = register("smoke_grenade", p -> new GrenadeItem(p,GrenadeItem.Kind.SMOKE),new Item.Properties());
	public static final Item MOLOTOV = register("molotov", p -> new GrenadeItem(p,GrenadeItem.Kind.MOLOTOV),new Item.Properties());
	public static final Item BANDAGE = register("bandage", BandageItem::new, new Item.Properties().stacksTo(16));
	/** 음료. 종류는 DrinkItem.Kind 에 한 줄씩 있고, 여기서는 그 목록을 그대로 등록한다. */
	public static final java.util.Map<DrinkItem.Kind, Item> DRINKS = new java.util.EnumMap<>(DrinkItem.Kind.class);
	static {
		for (DrinkItem.Kind kind : DrinkItem.Kind.values()) {
			DRINKS.put(kind, register(kind.id, p -> new DrinkItem(p, kind), new Item.Properties().stacksTo(16)));
		}
	}
	/** 통조림과 간식. 종류는 FoodItem.Kind 에 있고, 여기서는 그 목록을 그대로 등록한다. */
	public static final java.util.Map<FoodItem.Kind, Item> FOODS = new java.util.EnumMap<>(FoodItem.Kind.class);
	static {
		for (FoodItem.Kind kind : FoodItem.Kind.values()) {
			FOODS.put(kind, register(kind.id, p -> new FoodItem(p, kind), new Item.Properties().stacksTo(16)));
		}
	}
	public static final Item WOODEN_BAT = register("wooden_bat", BatItem::wood, new Item.Properties());
	public static final Item IRON_BAT = register("iron_bat", BatItem::iron, new Item.Properties());
	public static final Item FIELD_SHOVEL = register("field_shovel", BatItem::fieldShovel, new Item.Properties());
	public static final Item STEEL_PIPE = register("steel_pipe", BatItem::steelPipe, new Item.Properties());
	public static final Item FIRE_AXE = register("fire_axe", BatItem::fireAxe, new Item.Properties());
	public static final Item SLEDGEHAMMER = register("sledgehammer", BatItem::sledgehammer, new Item.Properties());
	public static final Item KATANA = register("katana", BatItem::katana, new Item.Properties());
	public static final Item COMBAT_KNIFE = register("combat_knife", BatItem::knife, new Item.Properties());
	public static final Item MACHETE = register("machete", BatItem::machete, new Item.Properties());
	public static final Item CROWBAR = register("crowbar", BatItem::crowbar, new Item.Properties());
	/** 12게이지 셸 (산탄). 한 칸에 60발까지 겹친다. */
	public static final Item AMMO_12G = register("ammo_12g", Item::new, new Item.Properties().stacksTo(60));
	/** .45 ACP 탄약 (권총탄). 한 칸에 60발까지 겹친다. */
	public static final Item AMMO_45 = register("ammo_45", Item::new, new Item.Properties().stacksTo(60));
	/** 9mm 탄약 (권총탄). 한 칸에 60발까지 겹친다. */
	public static final Item AMMO_9MM = register("ammo_9mm", Item::new, new Item.Properties().stacksTo(60));
	/** 7.62mm 탄약. 한 칸에 60발까지 겹친다. */
	public static final Item AMMO_762 = register("ammo_762", Item::new, new Item.Properties().stacksTo(60));
	/** .50 탄약 (대물 저격총탄). 크고 무거워서 한 칸에 20발까지만 겹친다. */
	public static final Item AMMO_50 = register("ammo_50", Item::new, new Item.Properties().stacksTo(20));
	/**
	 * 바렛 M82: .50 구경 반자동 대물 저격총. 한 발이 가장 세고 가장 멀리 가지만 반동이 가장 크고, 지향 사격은 거의 맞지 않는다.
	 * 10발 상자 탄창. 조준기 파츠만 달 수 있다 (제퇴기가 붙박이라 총구 파츠는 없다).
	 */
	public static final Item BARRETT = register("barrett", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 10));
	/** 5.56mm 탄약. 한 칸에 60발까지 겹친다. */
	public static final Item AMMO_556 = register("ammo_556", Item::new, new Item.Properties().stacksTo(60));

	/** 레드도트 사이트: 윗레일에 올리는 조준기 파츠. */
	public static final Item RED_DOT = register("red_dot", SightItem::new, new Item.Properties().stacksTo(1));

	/** 홀로그램 사이트: 보호 덮개가 창을 감싼 조준기 파츠. 조준선은 큰 원과 가운데 점이다. */
	public static final Item HOLO_SIGHT = register("holo_sight", SightItem::new, new Item.Properties().stacksTo(1));

	/** 2배율 스코프: 접안렌즈 안쪽에만 2배로 확대된 장면이 보이는 조준기 파츠. */
	public static final Item SCOPE_2X = register("scope_2x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 3배율 스코프: 2배율보다 길고 대물부가 굵다. 조준선은 가는 십자선에 거리 보정 눈금이 달려 있다. */
	public static final Item SCOPE_3X = register("scope_3x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 4배율 스코프: 받침과 한 덩어리인 굵은 전투용 스코프. 윗면에 붉은 집광 띠가 있고 조준선은 십자선이다. */
	public static final Item SCOPE_4X = register("scope_4x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 6배율 가변 스코프: 3~6배. 조준 중 마우스 휠로 배율을 조절한다. */
	public static final Item SCOPE_6X = register("scope_6x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 8배율 가변 스코프: 4~8배. 굵고 긴 장거리 저격용. 조준 중 마우스 휠로 배율을 조절한다. */
	public static final Item SCOPE_8X = register("scope_8x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 15배율 가변 스코프: 8~15배. 가장 크고 긴 초장거리용. 조준 중 마우스 휠로 배율을 조절한다. */
	public static final Item SCOPE_15X = register("scope_15x", SightItem::new, new Item.Properties().stacksTo(1));

	/** 수직 손잡이: 핸드가드 아랫레일에 단다. 위로 튀는 반동을 15% 줄인다. */
	public static final Item VERTICAL_GRIP = register("vertical_grip", p -> new GripItem(p, 0.85F, 1.0F),
			new Item.Properties().stacksTo(1));

	/** 앵글 손잡이: 핸드가드 아랫레일에 다는 쐐기 모양 손잡이. 좌우로 튀는 반동을 20% 줄인다. */
	public static final Item ANGLED_GRIP = register("angled_grip", p -> new GripItem(p, 1.0F, 0.8F),
			new Item.Properties().stacksTo(1));

	/** 대용량 탄창 (AR, DMR): 돌격소총의 기본 탄창(30발) 대신 끼우는 40발 탄창. SKS 에는 20발 대신 30발, SVD 에는 10발 대신 20발. 아래로 더 길다. 기관단총에는 맞지 않는다. */
	public static final Item EXT_MAGAZINE = register("ext_magazine",
			p -> new MagazineItem(p, java.util.Map.of(HK416, 40, AKM, 40, SCAR, 40, AUG, 40, G36C, 40, SKS, 30, SVD, 20)), new Item.Properties().stacksTo(1));

	/** 대용량 탄창 (SMG): 기관단총의 기본 탄창(30발) 대신 끼우는 40발 탄창. 가늘고 길다. 돌격소총에는 맞지 않는다. */
	public static final Item EXT_MAGAZINE_SMG = register("ext_magazine_smg",
			p -> new MagazineItem(p, 40, java.util.Set.of(MP5, VECTOR, UMP45)), new Item.Properties().stacksTo(1));

	/** 대용량 탄창 (SR): 저격총의 기본 탄창 대신 끼우는 긴 탄창. AWM 에는 5발 대신 7발. 소총에는 맞지 않는다. */
	public static final Item EXT_MAGAZINE_SR = register("ext_magazine_sr",
			p -> new MagazineItem(p, java.util.Map.of(AWM, 7)), new Item.Properties().stacksTo(1));

	/** 대용량 탄창 (권총): 권총의 기본 탄창 대신 끼우는 긴 탄창. 손잡이 밑으로 길게 나온다. 용량은 총마다 다르다 (기본보다 3~5발 많다). */
	public static final Item EXT_MAGAZINE_PISTOL = register("ext_magazine_pistol",
			p -> new MagazineItem(p, java.util.Map.of(BERETTA, 20, GLOCK17, 22, M1911, 10, DEAGLE, 9)), new Item.Properties().stacksTo(1));

	/** 소음기: 총구에 단다. 총성이 작아지고 멀리 들리지 않으며, 총구 화염과 그 불빛이 사라진다. */
	public static final Item SUPPRESSOR = register("suppressor", p -> new MuzzleItem(p, true, 1.0F, 1.0F),
			new Item.Properties().stacksTo(1));

	/** 보정기: 총구에 단다. 가스를 위와 옆으로 뿜어 반동을 줄인다 (위로 10%, 좌우로 10%). 총성과 화염은 그대로다. */
	public static final Item COMPENSATOR = register("compensator", p -> new MuzzleItem(p, false, 0.9F, 0.9F),
			new Item.Properties().stacksTo(1));

	/** 전술 개머리판: 기본 개머리판 대신 끼운다. 탄퍼짐이 15% 줄고 위로 튀는 반동이 5% 준다. */
	public static final Item TACTICAL_STOCK = register("tactical_stock", p -> new StockItem(p, 0.85F, 0.95F, 1.0F, 1.0F),
			new Item.Properties().stacksTo(1));

	/**
	 * 중량형 개머리판: 기본 개머리판 대신 끼우는 무겁고 큰 개머리판. 무게로 반동을 눌러 준다 (위로 12%, 좌우로 8% 감소).
	 * 대신 총이 무거워져서 정조준이 15% 느려진다.
	 */
	public static final Item HEAVY_STOCK = register("heavy_stock", p -> new StockItem(p, 1.0F, 0.88F, 0.92F, 1.15F),
			new Item.Properties().stacksTo(1));

	public static final ResourceKey<CreativeModeTab> TAB_KEY =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Ballistic.id("main"));

	private ModItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Ballistic.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	/**
	 * 탄의 공기저항 (1/블록). 속도가 거리에 따라 e^(-drag × 거리) 로 준다 (Ballistics).
	 * 5.56mm 는 300m 에서 총구 속도의 약 2/3, 7.62×39mm 는 약 3/5 가 남는 값이다.
	 */
	/**
	 * 화염 방사기: 탄 대신 불줄기를 뿜는다 (com.ballistic.gun.Flamethrower). 약 12블록까지 닿고, 닿은 것은 타면서 불이 붙는다.
	 * 연료 100 단위를 10초에 쓴다. 연료통 하나로 가득 채운다. 파츠는 달 수 없다.
	 */
	public static final Item FLAMETHROWER = register("flamethrower", GunItem::new,
			new Item.Properties().stacksTo(1).component(ModComponents.AMMO, 100));
	/** 연료통: 화염 방사기의 연료. 하나가 한 통 가득이다. */
	public static final Item FUEL_CANISTER = register("fuel_canister", Item::new, new Item.Properties().stacksTo(16));

	private static final float DRAG_556 = 0.00135F;
	private static final float DRAG_762 = 0.0017F;
	/** 9mm 권총탄: 뭉툭해서 속도를 빨리 잃는다 (100m 에서 총구 속도의 약 85%). */
	private static final float DRAG_9MM = 0.0016F;
	/** .45 ACP: 무겁고 처음부터 느려서 속도를 덜 잃는다 (100m 에서 총구 속도의 약 91%). */
	private static final float DRAG_45 = 0.0009F;

	public static void init() {
		// AWM 은 처음에 awp 라는 이름으로 나갔다. 그 이름으로 저장된 아이템이 사라지지 않게 옛 이름을 새 이름으로 읽는다
		BuiltInRegistries.ITEM.addAlias(Ballistic.id("awp"), Ballistic.id("awm"));
		// HK416: 분당 800발, 한 발 2.5 피해, 사거리 120블록, 30발 탄창, 재장전 2.3초
		// ---- 재장전 시간표 (소리가 나는 순간과 그 소리). 총마다 다르다
		// HK416: 탄창 뽑기 -> 꽂기 -> 바닥 치기 -> (빈 총이면) 노리쇠 멈치를 쳐서 전진. 빈 총이어도 걸리는 시간은 같다
		ReloadTiming.Profile ar = new ReloadTiming.Profile(ReloadTiming.MAG_OUT, ReloadTiming.MAG_IN, ReloadTiming.MAG_TAP,
				ReloadTiming.BOLT_RELEASE, List.of(
						new ReloadTiming.Cue(ReloadTiming.MAG_OUT, ReloadTiming.MAG_OUT_LEAD, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_IN, ReloadTiming.MAG_IN_LEAD, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_TAP, ReloadTiming.MAG_TAP_LEAD, ModSounds.HK416_MAG_TAP,
								ModSounds.HK416_MAG_TAP_LOCAL, ReloadTiming.MAG_TAP_VOLUME, ReloadTiming.MAG_TAP_PITCH, false),
						new ReloadTiming.Cue(ReloadTiming.BOLT_RELEASE, ReloadTiming.BOLT_RELEASE_LEAD, ModSounds.HK416_BOLT_RELEASE,
								ModSounds.HK416_BOLT_RELEASE_LOCAL, 1.0F, 1.0F, true)));
		// SCAR: 시간표는 HK416 과 같다. 꽂은 뒤 바닥을 치지 않고 당겨 보므로 그 순간에는 소리가 없다
		ReloadTiming.Profile scar = new ReloadTiming.Profile(ReloadTiming.MAG_OUT, ReloadTiming.MAG_IN, ReloadTiming.MAG_TAP,
				ReloadTiming.BOLT_RELEASE, List.of(
						new ReloadTiming.Cue(ReloadTiming.MAG_OUT, ReloadTiming.MAG_OUT_LEAD, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_IN, ReloadTiming.MAG_IN_LEAD, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.BOLT_RELEASE, ReloadTiming.BOLT_RELEASE_LEAD, ModSounds.HK416_BOLT_RELEASE,
								ModSounds.HK416_BOLT_RELEASE_LOCAL, 1.0F, 1.0F, true)));
		// AKM: 탄창을 돌려 빼기 -> 걸어 돌려 끼우기 -> 뒤로 당겨 확인(소리 없음). 빈 총이면 그 뒤에 장전손잡이를 당겼다 놓는
		// 동작이 제 시간만큼 더 붙는다. 탄창을 다루는 빠르기는 두 경우가 같으므로, 빈 총 쪽의 진행도는 그 비율만큼 줄어든다.
		// 노리쇠 소리의 lead 는 소리 파일(blockbench/akm_bolt_*.wav)에서 그 순간까지의 시간이다
		float akScale = (float) ReloadTiming.AK_TICKS / ReloadTiming.AK_EMPTY_TICKS;
		// 탄창을 빼고 끼우는 소리는 HK416 의 것을 같이 쓴다 (lead 도 그 소리의 값)
		float akMagOutLead = ReloadTiming.MAG_OUT_LEAD;
		float akMagInLead = ReloadTiming.MAG_IN_LEAD;
		ReloadTiming.Profile ak = new ReloadTiming.Profile(ReloadTiming.MAG_OUT, ReloadTiming.MAG_IN, ReloadTiming.MAG_TAP,
				ReloadTiming.BOLT_RELEASE, List.of(
						new ReloadTiming.Cue(ReloadTiming.MAG_OUT, akMagOutLead, ModSounds.HK416_MAG_OUT, ModSounds.HK416_MAG_OUT_LOCAL,
								1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_IN, akMagInLead, ModSounds.HK416_MAG_IN, ModSounds.HK416_MAG_IN_LOCAL,
								1.0F, 1.0F, false)));
		ReloadTiming.Profile akEmpty = new ReloadTiming.Profile(ReloadTiming.MAG_OUT * akScale, ReloadTiming.MAG_IN * akScale,
				ReloadTiming.MAG_TAP * akScale, ReloadTiming.akEmpty(ReloadTiming.AK_RELEASE), List.of(
						new ReloadTiming.Cue(ReloadTiming.MAG_OUT * akScale, akMagOutLead, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_IN * akScale, akMagInLead, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.akEmpty(ReloadTiming.AK_PULL_START), 0.07F, ModSounds.AKM_BOLT_PULL,
								ModSounds.AKM_BOLT_PULL_LOCAL, 1.0F, 1.0F, true),
						new ReloadTiming.Cue(ReloadTiming.akEmpty(ReloadTiming.AK_RELEASE), 0.02F, ModSounds.AKM_BOLT_RELEASE,
								ModSounds.AKM_BOLT_RELEASE_LOCAL, 1.0F, 1.0F, true)));

		// 정조준 탄퍼짐은 모든 총이 0 이다: 정조준하면 탄은 조준선이 가리키는 곳으로 정확히 떠난다.
		// 빗나가는 것은 반동으로 조준선이 움직여서이고, 먼 거리에서는 낙차와 도달 시간 때문이다
		// HK416: 분당 800발, 한 발 2.5 피해, 사거리 120블록, 30발 탄창, 재장전 2.3초
		GunStats.register(HK416, new GunStats(800.0F, 2.5F, 120.0, 880.0F, DRAG_556, 2.0F, 0.0F, 2.0F, 2.0F, 30, 46, AMMO_556,
				ModSounds.HK416_FIRE, ModSounds.HK416_FIRE_LOCAL,
				ModSounds.HK416_FIRE_SUPPRESSED, ModSounds.HK416_FIRE_SUPPRESSED_LOCAL,
				46, ar, ar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// AKM: 분당 600발, 한 발 3.5 피해, 사거리 100블록, 30발 탄창. 반동과 탄퍼짐이 HK416 보다 크다.
		// 재장전은 2.6초, 빈 총이면 장전손잡이를 당기느라 3.7초
		GunStats.register(AKM, new GunStats(600.0F, 3.5F, 100.0, 715.0F, DRAG_762, 2.4F, 0.0F, 2.7F, 2.7F, 30, ReloadTiming.AK_TICKS, AMMO_762,
				ModSounds.AKM_FIRE, ModSounds.AKM_FIRE_LOCAL,
				ModSounds.AKM_FIRE_SUPPRESSED, ModSounds.AKM_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.AK_EMPTY_TICKS, ak, akEmpty,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.MAGAZINE)));
		// SKS: 단발 전용 (분당 300발까지), 한 발 5 피해, 사거리 160블록, 20발 탄창. 총열이 길어 AKM 보다 탄속이 빠르다 (735m/s).
		// 재장전은 AKM 과 같은 방식, 같은 시간이다.
		GunStats.register(SKS, new GunStats(300.0F, 5.0F, 160.0, 735.0F, DRAG_762, 2.6F, 0.0F, 3.4F, 3.4F, 20, ReloadTiming.AK_TICKS, AMMO_762,
				ModSounds.SKS_FIRE, ModSounds.SKS_FIRE_LOCAL,
				ModSounds.SKS_FIRE_SUPPRESSED, ModSounds.SKS_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.AK_EMPTY_TICKS, ak, akEmpty,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		com.ballistic.gun.FireMode.registerSemiOnly(SKS);
		// SVD: 단발 전용 (분당 220발까지), 한 발 7 피해, 사거리 220블록, 10발 탄창. 탄속 830m/s, 공기저항이 작아 멀리서도 힘이 남는다.
		// 재장전은 AKM 과 같은 방식, 같은 시간이다
		GunStats.register(SVD, new GunStats(220.0F, 7.0F, 220.0, 830.0F, 0.0012F, 3.0F, 0.0F, 4.4F, 4.4F, 10, ReloadTiming.AK_TICKS, AMMO_762,
				ModSounds.SVD_FIRE, ModSounds.SVD_FIRE_LOCAL,
				ModSounds.SVD_FIRE_SUPPRESSED, ModSounds.SVD_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.AK_EMPTY_TICKS, ak, akEmpty,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(SVD);
		// Kar98k: 볼트액션 (분당 60발까지), 한 발 9 피해, 사거리 260블록, 5발. 탄속 760m/s. 약실에 한 발을 더 넣지 않는다.
		// 재장전: 탄이 남아 있으면 모자란 만큼 한 발씩 넣고, 빈 총이면 다섯 발 묶음을 한 번에 눌러 넣는다
		// (시간과 소리의 시간표는 그때그때 만든다; 아래의 시간표는 자리만 채운다)
		// 탄(묶음)을 넣는 소리는 아직 제 것이 없어 펌프 샷건의 것을 빌려 쓴다
		ReloadTiming.ShellSounds kar98kBolt = new ReloadTiming.ShellSounds(ModSounds.SHOTGUN_INSERT, ModSounds.SHOTGUN_INSERT_LOCAL,
				ModSounds.KAR98K_BOLT_BACK, ModSounds.KAR98K_BOLT_BACK_LOCAL,
				ModSounds.KAR98K_BOLT_FORWARD, ModSounds.KAR98K_BOLT_FORWARD_LOCAL);
		ReloadTiming.registerBolt(KAR98K, kar98kBolt);
		ReloadTiming.Profile kar98k = ReloadTiming.roundsProfile(KAR98K, 5, true, true);
		GunStats.register(KAR98K, new GunStats(60.0F, 9.0F, 260.0, 760.0F, 0.0011F, 3.2F, 0.0F, 5.0F, 5.0F, 5, ReloadTiming.BOLT_TICKS, AMMO_762,
				ModSounds.KAR98K_FIRE, ModSounds.KAR98K_FIRE_LOCAL,
				ModSounds.KAR98K_FIRE_SUPPRESSED, ModSounds.KAR98K_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.BOLT_TICKS, kar98k, kar98k,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE)));
		com.ballistic.gun.FireMode.registerSemiOnly(KAR98K);
		// AWM: 볼트액션 (분당 50발까지), 한 발 12 피해, 사거리 320블록, 5발 탄창 (대용량 7발). 탄속 850m/s, 공기저항이 작다.
		// 재장전: 탄창을 간다 (SCAR 와 같은 동작, 2.3초). 빈 총이었으면 약실이 비어 있으므로 그 뒤에 노리쇠를 한 번 조작한다 (2.9초).
		// 총성과 노리쇠 소리는 아직 제 것이 없어 Kar98k 의 것을 빌려 쓴다
		ReloadTiming.registerCycle(AWM, kar98kBolt);
		float awmScale = ReloadTiming.MAG_BOLT_SCALE;
		ReloadTiming.Profile awmEmpty = new ReloadTiming.Profile(ReloadTiming.MAG_OUT * awmScale, ReloadTiming.MAG_IN * awmScale,
				2.0F, 2.0F, List.of(
						new ReloadTiming.Cue(ReloadTiming.MAG_OUT * awmScale, ReloadTiming.MAG_OUT_LEAD, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.MAG_IN * awmScale, ReloadTiming.MAG_IN_LEAD, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.magBoltEmpty(ReloadTiming.MAG_BOLT_CYCLE), 0.005F, ModSounds.KAR98K_BOLT_BACK,
								ModSounds.KAR98K_BOLT_BACK_LOCAL, 1.0F, 1.0F, true),
						new ReloadTiming.Cue(ReloadTiming.magBoltEmpty(ReloadTiming.MAG_BOLT_FORWARD), 0.0F, ModSounds.KAR98K_BOLT_FORWARD,
								ModSounds.KAR98K_BOLT_FORWARD_LOCAL, 1.0F, 1.0F, true)));
		GunStats.register(AWM, new GunStats(50.0F, 12.0F, 320.0, 850.0F, 0.0009F, 4.2F, 0.0F, 5.6F, 5.6F, 5, ReloadTiming.MAG_BOLT_TICKS, AMMO_762,
				ModSounds.AWM_FIRE, ModSounds.AWM_FIRE_LOCAL,
				ModSounds.AWM_FIRE_SUPPRESSED, ModSounds.AWM_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.MAG_BOLT_EMPTY_TICKS, ak, awmEmpty,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(AWM);
		// 바렛 M82: 단발 전용 (분당 100발까지), 한 발 16 피해, 사거리 400블록, 10발 탄창. 탄속 850m/s, 무거운 탄이라 속도를 거의 잃지 않는다.
		// 지향 사격은 크게 퍼진다. 재장전은 AKM 과 같은 방식, 같은 시간이다.
		GunStats.register(BARRETT, new GunStats(100.0F, 16.0F, 400.0, 850.0F, 0.0006F, 5.0F, 0.0F, 7.0F, 7.0F, 10, ReloadTiming.AK_TICKS, AMMO_50,
				ModSounds.BARRETT_FIRE, ModSounds.BARRETT_FIRE_LOCAL,
				ModSounds.BARRETT_FIRE_SUPPRESSED, ModSounds.BARRETT_FIRE_SUPPRESSED_LOCAL,      // 총구 파츠를 달 수 없어서 쓰이지 않는다
				ReloadTiming.AK_EMPTY_TICKS, ak, akEmpty,
				java.util.Set.of(ModComponents.SIGHT)));
		com.ballistic.gun.FireMode.registerSemiOnly(BARRETT);
		// 저격용 소총: 정조준하면 총구 들림이 지향 사격의 35% 로 준다
		for (Item sniper : new Item[] {SKS, SVD, KAR98K, AWM, BARRETT}) {
			com.ballistic.gun.FireMode.registerAimFlip(sniper, 0.35F);
		}
		GunItem.registerNoChamber(KAR98K);
		// 화염 방사기: 분당 600 단위(초당 10)의 연료를 쓴다. 한 통 100 단위. 피해·사거리·불줄기의 움직임은 Flamethrower 와 FlamePuff 가 정한다
		// (여기의 피해·사거리·탄속·탄퍼짐·반동은 쓰이지 않는다)
		// 연료통 교체 (3초): 돌려 푸는 순간과 돌려 잠그는 순간의 딸깍, 통이 빠지고 들어가는 소리 (소리는 소총의 것을 낮춰 쓴다: 통이 크고 무겁다)
		ReloadTiming.Profile tank = new ReloadTiming.Profile(ReloadTiming.TANK_OUT, ReloadTiming.TANK_IN, ReloadTiming.TANK_LOCK,
				ReloadTiming.TANK_LOCK, List.of(
						new ReloadTiming.Cue(ReloadTiming.TANK_UNLOCK, ReloadTiming.MAG_TAP_LEAD, ModSounds.HK416_MAG_TAP,
								ModSounds.HK416_MAG_TAP_LOCAL, 0.6F, 0.8F, false),
						new ReloadTiming.Cue(ReloadTiming.TANK_OUT, ReloadTiming.MAG_OUT_LEAD, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 0.78F, false),
						new ReloadTiming.Cue(ReloadTiming.TANK_IN, ReloadTiming.MAG_IN_LEAD, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 0.78F, false),
						new ReloadTiming.Cue(ReloadTiming.TANK_LOCK, ReloadTiming.MAG_TAP_LEAD, ModSounds.HK416_MAG_TAP,
								ModSounds.HK416_MAG_TAP_LOCAL, 0.8F, 0.72F, false)));
		GunStats.register(FLAMETHROWER, new GunStats(600.0F, 0.6F, 12.0, 30.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 100, ReloadTiming.TANK_TICKS, FUEL_CANISTER,
				ModSounds.FLAMETHROWER_FIRE, ModSounds.FLAMETHROWER_FIRE_LOCAL,
				ModSounds.FLAMETHROWER_FIRE, ModSounds.FLAMETHROWER_FIRE_LOCAL,
				ReloadTiming.TANK_TICKS, tank, tank, java.util.Set.of()));
		GunStats.registerAmmoUnits(FLAMETHROWER, 100);
		GunItem.registerNoChamber(FLAMETHROWER);
		com.ballistic.gun.FireMode.registerAutoOnly(FLAMETHROWER);
		com.ballistic.gun.Flamethrower.register(FLAMETHROWER);
		// SCAR-L: 분당 625발, 한 발 3 피해, 사거리 120블록, 30발 탄창. 느리게 쏘는 대신 반동과 탄퍼짐이 HK416 보다 작다.
		// 재장전: 탄창과 걸리는 시간은 HK416 과 같고 동작이 다르다 (당겨 확인, 엄지로 노리쇠 멈치; ReloadAnim 의 "press")
		GunStats.register(SCAR, new GunStats(625.0F, 3.0F, 120.0, 870.0F, DRAG_556, 1.8F, 0.0F, 1.75F, 1.75F, 30, 46, AMMO_556,
				ModSounds.SCAR_FIRE, ModSounds.SCAR_FIRE_LOCAL,
				ModSounds.SCAR_FIRE_SUPPRESSED, ModSounds.SCAR_FIRE_SUPPRESSED_LOCAL,
				46, scar, scar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// AUG: 분당 700발, 한 발 2.5 피해, 사거리 140블록, 30발 탄창. 총열이 길어 탄속이 빠르다 (940m/s).
		GunStats.register(AUG, new GunStats(700.0F, 2.5F, 140.0, 940.0F, DRAG_556, 2.1F, 0.0F, 1.9F, 1.9F, 30, 46, AMMO_556,
				ModSounds.AUG_FIRE, ModSounds.AUG_FIRE_LOCAL,
				ModSounds.AUG_FIRE_SUPPRESSED, ModSounds.AUG_FIRE_SUPPRESSED_LOCAL,
				46, ar, ar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE)));
		// G36C: 분당 750발, 한 발 2.5 피해, 사거리 80블록, 30발 탄창. 총열이 짧아 탄속이 느리고(720m/s) 멀리서 약하다.
		// 대신 비조준 탄퍼짐이 가장 작다
		GunStats.register(G36C, new GunStats(750.0F, 2.5F, 80.0, 720.0F, DRAG_556, 1.6F, 0.0F, 2.1F, 2.1F, 30, 46, AMMO_556,
				ModSounds.G36C_FIRE, ModSounds.G36C_FIRE_LOCAL,
				ModSounds.G36C_FIRE_SUPPRESSED, ModSounds.G36C_FIRE_SUPPRESSED_LOCAL,
				46, ar, ar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// MP5: 분당 800발, 한 발 2 피해, 사거리 50블록, 30발 탄창. 탄속이 느리다 (400m/s). 반동과 비조준 탄퍼짐이 가장 작다.
		// 재장전은 2.3초, 빈 총이면 장전손잡이를 걸고 쳐서 내리느라 3.1초.
		// 빈 총: 손잡이 당김 -> (탄창은 AR 과 같은 빠르기) -> 손잡이를 쳐서 노리쇠 전진. 노리쇠 소리는 AKM 의 것을 같이 쓴다
		ReloadTiming.Profile mp5Empty = new ReloadTiming.Profile(ReloadTiming.mp5Mag(ReloadTiming.MAG_OUT),
				ReloadTiming.mp5Mag(ReloadTiming.MAG_IN), ReloadTiming.mp5Mag(ReloadTiming.MAG_TAP),
				ReloadTiming.mp5Empty(ReloadTiming.MP5_SLAP), List.of(
						new ReloadTiming.Cue(ReloadTiming.mp5Empty(ReloadTiming.MP5_PULL_START), 0.07F, ModSounds.AKM_BOLT_PULL,
								ModSounds.AKM_BOLT_PULL_LOCAL, 1.0F, 1.0F, true),
						new ReloadTiming.Cue(ReloadTiming.mp5Mag(ReloadTiming.MAG_OUT), ReloadTiming.MAG_OUT_LEAD, ModSounds.HK416_MAG_OUT,
								ModSounds.HK416_MAG_OUT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.mp5Mag(ReloadTiming.MAG_IN), ReloadTiming.MAG_IN_LEAD, ModSounds.HK416_MAG_IN,
								ModSounds.HK416_MAG_IN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.mp5Mag(ReloadTiming.MAG_TAP), ReloadTiming.MAG_TAP_LEAD, ModSounds.HK416_MAG_TAP,
								ModSounds.HK416_MAG_TAP_LOCAL, ReloadTiming.MAG_TAP_VOLUME, ReloadTiming.MAG_TAP_PITCH, false),
						new ReloadTiming.Cue(ReloadTiming.mp5Empty(ReloadTiming.MP5_SLAP), 0.02F, ModSounds.AKM_BOLT_RELEASE,
								ModSounds.AKM_BOLT_RELEASE_LOCAL, 1.0F, 1.0F, true)));
		GunStats.register(MP5, new GunStats(800.0F, 2.0F, 50.0, 400.0F, DRAG_9MM, 1.4F, 0.0F, 1.3F, 1.3F, 30, ReloadTiming.MP5_TICKS,
				AMMO_9MM, ModSounds.MP5_FIRE, ModSounds.MP5_FIRE_LOCAL,
				ModSounds.MP5_FIRE_SUPPRESSED, ModSounds.MP5_FIRE_SUPPRESSED_LOCAL,
				ReloadTiming.MP5_EMPTY_TICKS, ar, mp5Empty,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// 벡터: 분당 1200발, 한 발 2.2 피해, 사거리 40블록, 25발 탄창. 탄속이 가장 느리다 (280m/s). 한 발 반동은 2.2도.
		// 재장전은 SCAR 와 같은 방식 (꽂은 뒤 당겨 확인하고, 빈 총이면 엄지로 노리쇠 멈치를 누른다; ReloadAnim 의 "press")
		GunStats.register(VECTOR, new GunStats(1200.0F, 2.2F, 40.0, 280.0F, DRAG_45, 1.5F, 0.0F, 2.2F, 2.2F, 25, 46, AMMO_45,
				ModSounds.VECTOR_FIRE, ModSounds.VECTOR_FIRE_LOCAL,
				ModSounds.VECTOR_FIRE_SUPPRESSED, ModSounds.VECTOR_FIRE_SUPPRESSED_LOCAL,
				46, scar, scar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// UMP45: 분당 600발, 한 발 2.6 피해, 사거리 45블록, 25발 탄창. 탄속 270m/s. 느리게 쏘는 대신 한 발이 세다.
		// 재장전은 HK416 과 같은 방식 (탄창 바닥을 치고, 빈 총이면 노리쇠 멈치를 친다)
		GunStats.register(UMP45, new GunStats(600.0F, 2.6F, 45.0, 270.0F, DRAG_45, 1.5F, 0.0F, 1.6F, 1.6F, 25, 46, AMMO_45,
				ModSounds.UMP45_FIRE, ModSounds.UMP45_FIRE_LOCAL,
				ModSounds.UMP45_FIRE_SUPPRESSED, ModSounds.UMP45_FIRE_SUPPRESSED_LOCAL,
				46, ar, ar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MUZZLE, ModComponents.GRIP, ModComponents.MAGAZINE,
						ModComponents.STOCK)));
		// 베레타 92: 단발 전용 (분당 450발은 방아쇠를 연달아 당길 수 있는 가장 빠른 속도), 한 발 1.8 피해, 사거리 30블록, 15발 탄창.
		// 재장전은 1.8초. SCAR 와 같은 방식 (꽂은 뒤 당겨 확인하고, 빈 총이면 엄지로 슬라이드 멈치를 누른다)
		GunStats.register(BERETTA, new GunStats(450.0F, 1.8F, 30.0, 380.0F, DRAG_9MM, 1.2F, 0.0F, 1.7F, 1.7F, 15, 36, AMMO_9MM,
				ModSounds.BERETTA_FIRE, ModSounds.BERETTA_FIRE_LOCAL,
				ModSounds.BERETTA_FIRE_SUPPRESSED, ModSounds.BERETTA_FIRE_SUPPRESSED_LOCAL,
				36, scar, scar,
				java.util.Set.of(ModComponents.MUZZLE, ModComponents.SIGHT, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(BERETTA);
		// 글록 17: 베레타와 같은 탄, 같은 방식. 17발 탄창.
		GunStats.register(GLOCK17, new GunStats(450.0F, 1.8F, 30.0, 375.0F, DRAG_9MM, 1.2F, 0.0F, 1.8F, 1.8F, 17, 36, AMMO_9MM,
				ModSounds.GLOCK17_FIRE, ModSounds.GLOCK17_FIRE_LOCAL,
				ModSounds.GLOCK17_FIRE_SUPPRESSED, ModSounds.GLOCK17_FIRE_SUPPRESSED_LOCAL,
				36, scar, scar,
				java.util.Set.of(ModComponents.MUZZLE, ModComponents.SIGHT, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(GLOCK17);
		SightItem.registerPistol(GLOCK17, RED_DOT, HOLO_SIGHT);
		// M1911: .45 탄이라 한 발이 세고(2.6) 탄이 느리며(255m/s) 반동이 크다. 탄창은 7발.
		GunStats.register(M1911, new GunStats(400.0F, 2.6F, 30.0, 255.0F, DRAG_45, 1.2F, 0.0F, 2.3F, 2.3F, 7, 36, AMMO_45,
				ModSounds.M1911_FIRE, ModSounds.M1911_FIRE_LOCAL,
				ModSounds.M1911_FIRE_SUPPRESSED, ModSounds.M1911_FIRE_SUPPRESSED_LOCAL,
				36, scar, scar,
				java.util.Set.of(ModComponents.MUZZLE, ModComponents.SIGHT, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(M1911);
		SightItem.registerPistol(M1911, RED_DOT, HOLO_SIGHT);
		// 데저트 이글: 탄약 아이템은 .45 를 같이 쓴다 (탄약 종류를 늘리지 않는다). 한 발 4.2 피해(소총탄보다 세다), 탄속 430m/s, 사거리 40블록. 대신 분당 250발까지만 쏠 수 있고
		// 반동이 권총 가운데 가장 크다. 재장전은 2초. 총구 파츠는 달 수 없다 (총열에 나사산이 없고 가스로 움직이는 총이다).
		GunStats.register(DEAGLE, new GunStats(250.0F, 4.2F, 40.0, 430.0F, DRAG_45, 1.4F, 0.0F, 3.2F, 3.2F, 7, 40, AMMO_45,
				ModSounds.DEAGLE_FIRE, ModSounds.DEAGLE_FIRE_LOCAL,
				ModSounds.DEAGLE_FIRE, ModSounds.DEAGLE_FIRE_LOCAL,      // 소음기를 달 수 없어서 쓰이지 않는다
				40, scar, scar,
				java.util.Set.of(ModComponents.SIGHT, ModComponents.MAGAZINE)));
		com.ballistic.gun.FireMode.registerSemiOnly(DEAGLE);
		SightItem.registerPistol(DEAGLE, RED_DOT, HOLO_SIGHT);
		// 리볼버: 탄약 아이템은 .45 를 같이 쓴다 (탄약 종류를 늘리지 않는다). 한 발 3.4 피해, 탄속 440m/s, 사거리 40블록, 6발. 약실이 따로 없어 6발을 넘지 않는다.
		// 재장전은 한 발씩 넣는다 (빈 총이고 탄약이 여섯 발 넘게 있으면 묶음으로 한 번에 넣는다): 걸리는 시간과 소리의 시간표는 넣을 탄 수에 따라 그때그때 만든다 (ReloadTiming.roundsProfile).
		// 아래의 revolver 시간표와 56틱은 GunStats 의 자리를 채울 뿐 쓰이지 않는다
		ReloadTiming.registerRounds(REVOLVER, new ReloadTiming.RoundSounds(ModSounds.REVOLVER_OPEN, ModSounds.REVOLVER_OPEN_LOCAL,
				ModSounds.REVOLVER_SPIN, ModSounds.REVOLVER_SPIN_LOCAL,
				ModSounds.REVOLVER_INSERT, ModSounds.REVOLVER_INSERT_LOCAL, ModSounds.REVOLVER_CLOSE, ModSounds.REVOLVER_CLOSE_LOCAL));
		ReloadTiming.Profile revolver = ReloadTiming.roundsProfile(REVOLVER, 6, true, true);
		GunStats.register(REVOLVER, new GunStats(300.0F, 3.4F, 40.0, 440.0F, DRAG_45, 1.3F, 0.0F, 2.6F, 2.6F, 6, 56, AMMO_45,
				ModSounds.REVOLVER_FIRE, ModSounds.REVOLVER_FIRE_LOCAL,
				ModSounds.REVOLVER_FIRE, ModSounds.REVOLVER_FIRE_LOCAL,      // 소음기를 달 수 없어서 쓰이지 않는다
				56, revolver, revolver,
				java.util.Set.of()));
		com.ballistic.gun.FireMode.registerSemiOnly(REVOLVER);
		GunItem.registerNoChamber(REVOLVER);
		// 펌프 샷건: 한 번에 아홉 알 (알 하나 1.6 피해, 다 맞으면 14.4). 탄퍼짐 수치가 곧 알이 퍼지는 정도이고 정조준해도 퍼진다.
		// 알이 가볍고 뭉툭해 속도를 아주 빨리 잃는다: 18블록까지는 온전하고 50블록에서는 3분의 2 남짓이다.
		// 한 발마다 펌프를 당기므로 분당 80발이 가장 빠르다. 재장전은 한 발씩 (시간과 소리의 시간표는 그때그때 만든다; 아래의 60틱은 자리만 채운다)
		ReloadTiming.registerShells(SHOTGUN, new ReloadTiming.ShellSounds(ModSounds.SHOTGUN_INSERT, ModSounds.SHOTGUN_INSERT_LOCAL,
				ModSounds.SHOTGUN_PUMP_BACK, ModSounds.SHOTGUN_PUMP_BACK_LOCAL,
				ModSounds.SHOTGUN_PUMP_FORWARD, ModSounds.SHOTGUN_PUMP_FORWARD_LOCAL));
		ReloadTiming.Profile shotgun = ReloadTiming.roundsProfile(SHOTGUN, 6, false, true);
		GunStats.register(SHOTGUN, new GunStats(80.0F, 1.6F, 18.0, 400.0F, 0.012F, 2.2F, 1.7F, 10.0F, 9.5F, 6, 60, AMMO_12G,
				ModSounds.SHOTGUN_FIRE, ModSounds.SHOTGUN_FIRE_LOCAL,
				ModSounds.SHOTGUN_FIRE, ModSounds.SHOTGUN_FIRE_LOCAL,      // 소음기를 달 수 없어서 쓰이지 않는다
				60, shotgun, shotgun,
				java.util.Set.of()));
		GunStats.registerPellets(SHOTGUN, 9);
		com.ballistic.gun.FireMode.registerSemiOnly(SHOTGUN);
		GunItem.registerNoChamber(SHOTGUN);
		// 더블배럴 샷건: 펌프 샷건과 같은 셸. 알 하나가 조금 더 세고(1.7) 조금 더 퍼진다. 펌프질이 없어 두 발을 0.25초 간격으로 쏠 수 있다.
		// 재장전은 2.6초: 꺾어 열고(쏜 셸이 튀어나온다), 셸을 넣고, 닫는다. 약실이 곧 탄창이라 2발을 넘지 않는다.
		// 시간표의 순간들 (ReloadAnim 의 꺾는 재장전과 같은 값): 열림 0.36초, 셸이 튀어나옴 0.50초, 셸이 들어감 1.45초, 닫힘 2.06초
		float dbSeconds = ReloadTiming.BREAK_TICKS / 20.0F;
		ReloadTiming.Profile breakOpen = new ReloadTiming.Profile(ReloadTiming.BREAK_EJECT / dbSeconds, ReloadTiming.BREAK_SEAT / dbSeconds,
				2.0F, ReloadTiming.BREAK_SHUT / dbSeconds, List.of(
						new ReloadTiming.Cue(ReloadTiming.BREAK_OPEN / dbSeconds, 0.09F, ModSounds.DOUBLE_BARREL_OPEN,
								ModSounds.DOUBLE_BARREL_OPEN_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.BREAK_SEAT / dbSeconds, 0.14F, ModSounds.DOUBLE_BARREL_INSERT,
								ModSounds.DOUBLE_BARREL_INSERT_LOCAL, 1.0F, 1.0F, false),
						new ReloadTiming.Cue(ReloadTiming.BREAK_SHUT / dbSeconds, 0.03F, ModSounds.DOUBLE_BARREL_CLOSE,
								ModSounds.DOUBLE_BARREL_CLOSE_LOCAL, 1.0F, 1.0F, false)));
		GunStats.register(DOUBLE_BARREL, new GunStats(240.0F, 1.7F, 16.0, 400.0F, 0.012F, 2.5F, 2.0F, 9.0F, 8.5F, 2, ReloadTiming.BREAK_TICKS, AMMO_12G,
				ModSounds.DOUBLE_BARREL_FIRE, ModSounds.DOUBLE_BARREL_FIRE_LOCAL,
				ModSounds.DOUBLE_BARREL_FIRE, ModSounds.DOUBLE_BARREL_FIRE_LOCAL,      // 소음기를 달 수 없어서 쓰이지 않는다
				ReloadTiming.BREAK_TICKS, breakOpen, breakOpen,
				java.util.Set.of()));
		GunStats.registerPellets(DOUBLE_BARREL, 9);
		com.ballistic.gun.FireMode.registerSemiOnly(DOUBLE_BARREL);
		GunItem.registerNoChamber(DOUBLE_BARREL);
		SightItem.registerPistol(BERETTA, RED_DOT, HOLO_SIGHT);   // 조준기는 레드도트와 홀로그램만 달 수 있다 (권총용 모델로 보인다)
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB_KEY, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.ballistic"))
				.icon(() -> new ItemStack(HK416))
				.displayItems((parameters, output) -> {
					output.accept(HK416);
					output.accept(AKM);
					output.accept(SCAR);
					output.accept(AUG);
					output.accept(G36C);
					output.accept(SKS);
					output.accept(SVD);
					output.accept(KAR98K);
					output.accept(AWM);
					output.accept(BARRETT);
					output.accept(FLAMETHROWER);
					output.accept(MP5);
					output.accept(VECTOR);
					output.accept(UMP45);
					output.accept(BERETTA);
					output.accept(GLOCK17);
					output.accept(M1911);
					output.accept(DEAGLE);
					output.accept(REVOLVER);
					output.accept(SHOTGUN);
					output.accept(DOUBLE_BARREL);
					output.accept(WOODEN_BAT);
					output.accept(IRON_BAT);
					output.accept(CROWBAR);
					output.accept(MACHETE);
					output.accept(COMBAT_KNIFE);
					output.accept(KATANA);
					output.accept(SLEDGEHAMMER);
					output.accept(FIRE_AXE);
					output.accept(FIELD_SHOVEL);
					output.accept(STEEL_PIPE);
					output.accept(FRAG_GRENADE);
					output.accept(FLASHBANG);
					output.accept(SMOKE_GRENADE);
					output.accept(MOLOTOV);
					output.accept(BANDAGE);
					output.accept(TOURNIQUET);
					output.accept(TRANSFUSION_KIT);
					output.accept(PAINKILLER);
					output.accept(ANTI_INFLAMMATORY);
					output.accept(ANTIBIOTIC);
					output.accept(SPLINT);
					output.accept(ADRENALINE);
					output.accept(STEROID);
					output.accept(MORPHINE);
					output.accept(FIRST_AID_POUCH);
					output.accept(FIELD_MEDKIT);
					output.accept(TRAUMA_KIT);
					DRINKS.values().forEach(output::accept);
					FOODS.values().forEach(output::accept);
					output.accept(AMMO_556);
					output.accept(AMMO_9MM);
					output.accept(AMMO_45);
					output.accept(AMMO_762);
					output.accept(AMMO_50);
					output.accept(AMMO_12G);
					output.accept(FUEL_CANISTER);
					output.accept(RED_DOT);
					output.accept(HOLO_SIGHT);
					output.accept(SCOPE_2X);
					output.accept(SCOPE_3X);
					output.accept(SCOPE_4X);
					output.accept(SCOPE_6X);
					output.accept(SCOPE_8X);
					output.accept(SCOPE_15X);
					output.accept(VERTICAL_GRIP);
					output.accept(ANGLED_GRIP);
					output.accept(EXT_MAGAZINE);
					output.accept(EXT_MAGAZINE_SMG);
					output.accept(EXT_MAGAZINE_SR);
					output.accept(EXT_MAGAZINE_PISTOL);
					output.accept(SUPPRESSOR);
					output.accept(COMPENSATOR);
					output.accept(TACTICAL_STOCK);
					output.accept(HEAVY_STOCK);
				})
				.build());
	}
}
