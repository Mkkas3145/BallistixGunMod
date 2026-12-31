package com.ballistic;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent WIND_BREEZE = register("wind.breeze", 32);
	public static final SoundEvent WIND_GALE = register("wind.gale", 32);
	public static final SoundEvent CROW_WINGS = register("crow.wings", 48);
	public static final SoundEvent CROW_CAW = register("crow.caw", 100);
	public static final SoundEvent CROW_REPLY = register("crow.reply", 100);

	/** 총성이 들리는 거리 (블록). */
	private static final float GUNSHOT_RANGE = 96.0F;
	/** 화염 방사기의 불길 소리가 들리는 거리 (블록). */
	private static final float FLAME_RANGE = 48.0F;

	/** 다른 사람에게 들리는 총성: 모노라서 쏜 위치에서 방향과 거리가 느껴진다. */
	public static final SoundEvent HK416_FIRE = register("gun.hk416.fire");
	/** 쏜 본인에게 들리는 총성: 스테레오라서 위치 처리 없이 원음 그대로 들린다. */
	public static final SoundEvent HK416_FIRE_LOCAL = register("gun.hk416.fire_local");

	/** AKM 의 총성: 다른 사람에게 들리는 것(모노)과 쏜 본인에게 들리는 것(스테레오). */
	public static final SoundEvent AKM_FIRE = register("gun.akm.fire");
	public static final SoundEvent AKM_FIRE_LOCAL = register("gun.akm.fire_local");

	/** SCAR 의 총성. */
	public static final SoundEvent SCAR_FIRE = register("gun.scar.fire");
	public static final SoundEvent SCAR_FIRE_LOCAL = register("gun.scar.fire_local");

	/** AUG 의 총성. */
	public static final SoundEvent AUG_FIRE = register("gun.aug.fire");
	public static final SoundEvent AUG_FIRE_LOCAL = register("gun.aug.fire_local");

	/** G36C 의 총성. */
	public static final SoundEvent G36C_FIRE = register("gun.g36c.fire");
	public static final SoundEvent G36C_FIRE_LOCAL = register("gun.g36c.fire_local");
	public static final SoundEvent MP5_FIRE = register("gun.mp5.fire");
	public static final SoundEvent MP5_FIRE_LOCAL = register("gun.mp5.fire_local");
	public static final SoundEvent VECTOR_FIRE = register("gun.vector.fire");
	public static final SoundEvent VECTOR_FIRE_LOCAL = register("gun.vector.fire_local");
	public static final SoundEvent UMP45_FIRE = register("gun.ump45.fire");
	public static final SoundEvent UMP45_FIRE_LOCAL = register("gun.ump45.fire_local");
	public static final SoundEvent BERETTA_FIRE = register("gun.beretta.fire");
	public static final SoundEvent GLOCK17_FIRE = register("gun.glock17.fire");
	public static final SoundEvent M1911_FIRE = register("gun.m1911.fire");
	public static final SoundEvent BERETTA_FIRE_LOCAL = register("gun.beretta.fire_local");
	public static final SoundEvent GLOCK17_FIRE_LOCAL = register("gun.glock17.fire_local");
	public static final SoundEvent M1911_FIRE_LOCAL = register("gun.m1911.fire_local");
	public static final SoundEvent DEAGLE_FIRE = register("gun.deagle.fire");
	public static final SoundEvent DEAGLE_FIRE_LOCAL = register("gun.deagle.fire_local");
	/** SKS 의 총성. */
	public static final SoundEvent SKS_FIRE = register("gun.sks.fire");
	public static final SoundEvent SKS_FIRE_LOCAL = register("gun.sks.fire_local");
	/** SVD 의 총성. */
	public static final SoundEvent SVD_FIRE = register("gun.svd.fire");
	public static final SoundEvent SVD_FIRE_LOCAL = register("gun.svd.fire_local");
	/** Kar98k 의 총성. */
	public static final SoundEvent KAR98K_FIRE = register("gun.kar98k.fire");
	public static final SoundEvent KAR98K_FIRE_LOCAL = register("gun.kar98k.fire_local");
	/** AWM 의 총성. 소음기를 단 총성은 아직 제 소리가 없어 Kar98k 의 소리 파일을 가리킨다. */
	public static final SoundEvent AWM_FIRE = register("gun.awm.fire");
	public static final SoundEvent AWM_FIRE_LOCAL = register("gun.awm.fire_local");
	/** 바렛 M82 의 총성. */
	public static final SoundEvent BARRETT_FIRE = register("gun.barrett.fire");
	public static final SoundEvent BARRETT_FIRE_LOCAL = register("gun.barrett.fire_local");
	public static final SoundEvent DOUBLE_BARREL_FIRE = register("gun.double_barrel.fire");
	public static final SoundEvent DOUBLE_BARREL_FIRE_LOCAL = register("gun.double_barrel.fire_local");
	public static final SoundEvent SHOTGUN_FIRE = register("gun.shotgun.fire");
	public static final SoundEvent SHOTGUN_FIRE_LOCAL = register("gun.shotgun.fire_local");
	public static final SoundEvent REVOLVER_FIRE = register("gun.revolver.fire");
	public static final SoundEvent REVOLVER_FIRE_LOCAL = register("gun.revolver.fire_local");

	/** 소음기를 단 총성이 들리는 거리 (블록). 보통 총성의 4분의 1. */
	private static final float SUPPRESSED_RANGE = 24.0F;
	/** 소음기를 단 총성: 다른 사람에게 들리는 것(모노)과 쏜 본인에게 들리는 것(스테레오). */
	public static final SoundEvent HK416_FIRE_SUPPRESSED = register("gun.hk416.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent HK416_FIRE_SUPPRESSED_LOCAL = register("gun.hk416.fire_suppressed_local", SUPPRESSED_RANGE);

	/** 소음기를 단 AKM 의 총성. */
	public static final SoundEvent AKM_FIRE_SUPPRESSED = register("gun.akm.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent AKM_FIRE_SUPPRESSED_LOCAL = register("gun.akm.fire_suppressed_local", SUPPRESSED_RANGE);

	/** 소음기를 단 SCAR 의 총성. */
	public static final SoundEvent SCAR_FIRE_SUPPRESSED = register("gun.scar.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent SCAR_FIRE_SUPPRESSED_LOCAL = register("gun.scar.fire_suppressed_local", SUPPRESSED_RANGE);

	/** 소음기를 단 AUG 의 총성. */
	public static final SoundEvent AUG_FIRE_SUPPRESSED = register("gun.aug.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent AUG_FIRE_SUPPRESSED_LOCAL = register("gun.aug.fire_suppressed_local", SUPPRESSED_RANGE);

	/** 소음기를 단 G36C 의 총성. */
	public static final SoundEvent G36C_FIRE_SUPPRESSED = register("gun.g36c.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent G36C_FIRE_SUPPRESSED_LOCAL = register("gun.g36c.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent MP5_FIRE_SUPPRESSED = register("gun.mp5.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent MP5_FIRE_SUPPRESSED_LOCAL = register("gun.mp5.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent VECTOR_FIRE_SUPPRESSED = register("gun.vector.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent VECTOR_FIRE_SUPPRESSED_LOCAL = register("gun.vector.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent UMP45_FIRE_SUPPRESSED = register("gun.ump45.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent UMP45_FIRE_SUPPRESSED_LOCAL = register("gun.ump45.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent BERETTA_FIRE_SUPPRESSED = register("gun.beretta.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent GLOCK17_FIRE_SUPPRESSED = register("gun.glock17.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent M1911_FIRE_SUPPRESSED = register("gun.m1911.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent BERETTA_FIRE_SUPPRESSED_LOCAL = register("gun.beretta.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent GLOCK17_FIRE_SUPPRESSED_LOCAL = register("gun.glock17.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent M1911_FIRE_SUPPRESSED_LOCAL = register("gun.m1911.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent SVD_FIRE_SUPPRESSED = register("gun.svd.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent SVD_FIRE_SUPPRESSED_LOCAL = register("gun.svd.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent KAR98K_FIRE_SUPPRESSED = register("gun.kar98k.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent KAR98K_FIRE_SUPPRESSED_LOCAL = register("gun.kar98k.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent AWM_FIRE_SUPPRESSED = register("gun.awm.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent AWM_FIRE_SUPPRESSED_LOCAL = register("gun.awm.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent BARRETT_FIRE_SUPPRESSED = register("gun.barrett.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent BARRETT_FIRE_SUPPRESSED_LOCAL = register("gun.barrett.fire_suppressed_local", SUPPRESSED_RANGE);
	public static final SoundEvent SKS_FIRE_SUPPRESSED = register("gun.sks.fire_suppressed", SUPPRESSED_RANGE);
	public static final SoundEvent SKS_FIRE_SUPPRESSED_LOCAL = register("gun.sks.fire_suppressed_local", SUPPRESSED_RANGE);

	/** 재장전 소리가 다른 사람에게 들리는 거리 (블록). */
	private static final float RELOAD_RANGE = 16.0F;

	/** 다른 사람에게 들리는 재장전 소리 (모노): 탄창 뽑기, 탄창 꽂기, 탄창 바닥 치기, 노리쇠 전진. */
	public static final SoundEvent HK416_MAG_OUT = register("gun.hk416.mag_out", RELOAD_RANGE);
	public static final SoundEvent HK416_MAG_IN = register("gun.hk416.mag_in", RELOAD_RANGE);
	public static final SoundEvent HK416_MAG_TAP = register("gun.hk416.mag_tap", RELOAD_RANGE);
	public static final SoundEvent HK416_BOLT_RELEASE = register("gun.hk416.bolt_release", RELOAD_RANGE);
	/** 재장전하는 본인에게 들리는 소리 (스테레오 원본). */
	public static final SoundEvent HK416_MAG_OUT_LOCAL = register("gun.hk416.mag_out_local", RELOAD_RANGE);
	/** 리볼버의 재장전: 실린더를 젖혀 여는 소리 / 젖힌 실린더가 도는 소리 / 탄을 밀어 넣는 소리 / 실린더를 닫는 소리. */
	public static final SoundEvent DOUBLE_BARREL_OPEN = register("gun.double_barrel.open", RELOAD_RANGE);
	public static final SoundEvent DOUBLE_BARREL_OPEN_LOCAL = register("gun.double_barrel.open_local", RELOAD_RANGE);
	public static final SoundEvent DOUBLE_BARREL_INSERT = register("gun.double_barrel.insert", RELOAD_RANGE);
	public static final SoundEvent DOUBLE_BARREL_INSERT_LOCAL = register("gun.double_barrel.insert_local", RELOAD_RANGE);
	public static final SoundEvent DOUBLE_BARREL_CLOSE = register("gun.double_barrel.close", RELOAD_RANGE);
	public static final SoundEvent DOUBLE_BARREL_CLOSE_LOCAL = register("gun.double_barrel.close_local", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_INSERT = register("gun.shotgun.insert", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_INSERT_LOCAL = register("gun.shotgun.insert_local", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_PUMP_BACK = register("gun.shotgun.pump_back", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_PUMP_BACK_LOCAL = register("gun.shotgun.pump_back_local", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_PUMP_FORWARD = register("gun.shotgun.pump_forward", RELOAD_RANGE);
	public static final SoundEvent SHOTGUN_PUMP_FORWARD_LOCAL = register("gun.shotgun.pump_forward_local", RELOAD_RANGE);
	/** Kar98k 의 노리쇠 소리: 손잡이를 올려 당기는 소리, 밀어 닫는 소리 (blockbench/kar98k_bolt_*.wav; 닫히는 소리는 0.2초쯤에 난다). */
	public static final SoundEvent KAR98K_BOLT_BACK = register("gun.kar98k.bolt_back", RELOAD_RANGE);
	public static final SoundEvent KAR98K_BOLT_BACK_LOCAL = register("gun.kar98k.bolt_back_local", RELOAD_RANGE);
	public static final SoundEvent KAR98K_BOLT_FORWARD = register("gun.kar98k.bolt_forward", RELOAD_RANGE);
	public static final SoundEvent KAR98K_BOLT_FORWARD_LOCAL = register("gun.kar98k.bolt_forward_local", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_OPEN = register("gun.revolver.open", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_OPEN_LOCAL = register("gun.revolver.open_local", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_SPIN = register("gun.revolver.spin", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_SPIN_LOCAL = register("gun.revolver.spin_local", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_INSERT = register("gun.revolver.insert", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_INSERT_LOCAL = register("gun.revolver.insert_local", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_CLOSE = register("gun.revolver.close", RELOAD_RANGE);
	public static final SoundEvent REVOLVER_CLOSE_LOCAL = register("gun.revolver.close_local", RELOAD_RANGE);
	public static final SoundEvent HK416_MAG_IN_LOCAL = register("gun.hk416.mag_in_local", RELOAD_RANGE);
	public static final SoundEvent HK416_MAG_TAP_LOCAL = register("gun.hk416.mag_tap_local", RELOAD_RANGE);
	public static final SoundEvent HK416_BOLT_RELEASE_LOCAL = register("gun.hk416.bolt_release_local", RELOAD_RANGE);

	/**
	 * AKM 의 재장전 소리: 노리쇠 후퇴(장전손잡이를 당김), 노리쇠 전진(놓음). 모노와 스테레오.
	 * 탄창을 빼고 끼우는 소리는 HK416 의 것을 같이 쓴다.
	 */
	public static final SoundEvent AKM_BOLT_PULL = register("gun.akm.bolt_pull", RELOAD_RANGE);
	public static final SoundEvent AKM_BOLT_RELEASE = register("gun.akm.bolt_release", RELOAD_RANGE);
	public static final SoundEvent AKM_BOLT_PULL_LOCAL = register("gun.akm.bolt_pull_local", RELOAD_RANGE);
	public static final SoundEvent AKM_BOLT_RELEASE_LOCAL = register("gun.akm.bolt_release_local", RELOAD_RANGE);

	/**
	 * 화염 방사기가 뿜는 소리 (한 번 뿜는 소리, 1.5초). 뿜는 동안 일정한 간격으로 겹쳐 튼다 (클라이언트의 FlameStream).
	 * 다른 사람에게 들리는 것(모노)과 뿜는 본인에게 들리는 것(스테레오).
	 */
	public static final SoundEvent FLAMETHROWER_FIRE = register("gun.flamethrower.fire", FLAME_RANGE);
	public static final SoundEvent FLAMETHROWER_FIRE_LOCAL = register("gun.flamethrower.fire_local", FLAME_RANGE);

	public static final SoundEvent MEDICAL_UNCLIP_LOCAL = register("medical.unclip_local", 8.0F);
	public static final SoundEvent MEDICAL_UNCLIP = register("medical.unclip", 8.0F);
	public static final SoundEvent MEDICAL_SNAP_LOCAL = register("medical.snap_local", 8.0F);
	public static final SoundEvent MEDICAL_SNAP = register("medical.snap", 8.0F);
	public static final SoundEvent MEDICAL_RUSTLE_LOCAL = register("medical.rustle_local", 8.0F);
	public static final SoundEvent MEDICAL_RUSTLE = register("medical.rustle", 8.0F);
	public static final SoundEvent MEDICAL_SLIDE_LOCAL = register("medical.slide_local", 8.0F);
	public static final SoundEvent MEDICAL_SLIDE = register("medical.slide", 8.0F);
	public static final SoundEvent MEDICAL_PRESS_LOCAL = register("medical.press_local", 8.0F);
	public static final SoundEvent MEDICAL_PRESS = register("medical.press", 8.0F);
	public static final SoundEvent TOURNIQUET = register("medical.tourniquet", 8.0F);
	public static final SoundEvent TOURNIQUET_LOCAL = register("medical.tourniquet_local", 8.0F);
	public static final SoundEvent PAINKILLER = register("medical.painkiller", 8.0F);
	public static final SoundEvent PAINKILLER_LOCAL = register("medical.painkiller_local", 8.0F);
	public static final SoundEvent DRY_FIRE = register("gun.dry_fire", RELOAD_RANGE);
	public static final SoundEvent BANDAGE_START_LOCAL = register("bandage.start_local", 8.0F);
	public static final SoundEvent BANDAGE_WRAP_LOCAL = register("bandage.wrap_local", 8.0F);
	public static final SoundEvent BANDAGE_START = register("bandage.start", 8.0F);
	public static final SoundEvent BANDAGE_WRAP = register("bandage.wrap", 8.0F);

	public static final SoundEvent GRENADE_PREPARE_LOCAL = register("grenade.prepare_local", 12.0F);
	public static final SoundEvent GRENADE_PREPARE = register("grenade.prepare", 12.0F);
	public static final SoundEvent GRENADE_PIN_LOCAL = register("grenade.pin_local", 12.0F);
	public static final SoundEvent GRENADE_PIN = register("grenade.pin", 12.0F);
	public static final SoundEvent GRENADE_THROW_LOCAL = register("grenade.throw_local", 16.0F);
	public static final SoundEvent GRENADE_THROW = register("grenade.throw", 16.0F);
	public static final SoundEvent GRENADE_BOUNCE = register("grenade.bounce", 22.0F);
	public static final SoundEvent GRENADE_ROLL = register("grenade.roll", 14.0F);
	public static final SoundEvent GRENADE_MOLOTOV = register("grenade.molotov", 48.0F);
	public static final float BLAST_RANGE = 500.0F;
	public static final SoundEvent GRENADE_BLAST = register("grenade.blast", BLAST_RANGE);
	public static final SoundEvent GRENADE_FLASH = register("grenade.flash", 48.0F);
	public static final SoundEvent GRENADE_HISS = register("grenade.hiss", 24.0F);
	public static final SoundEvent GRENADE_RING = register("grenade.ring", 6.0F);
	private ModSounds() {
	}

	/** 남이 쏜 탄이 가까이 스쳐 지나가는 소리 (세 가지 중 하나). 스친 사람에게만 들린다. */
	public static final SoundEvent[] BULLET_PASS = {register("gun.bullet_pass_1", RELOAD_RANGE),
			register("gun.bullet_pass_2", RELOAD_RANGE), register("gun.bullet_pass_3", RELOAD_RANGE)};

	/** 조정간을 돌리는 소리. 돌리는 본인에게만 들린다. */
	public static final SoundEvent FIRE_SELECTOR = register("gun.fire_selector", RELOAD_RANGE);

	private static SoundEvent register(String name) {
		return register(name, GUNSHOT_RANGE);
	}

	private static SoundEvent register(String name, float range) {
		var id = Ballistic.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, range));
	}

	public static void init() {
	}
}
