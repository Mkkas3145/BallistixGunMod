package com.ballistic.client.render;

import com.ballistic.client.AmmoState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 재장전 모션 (HK416 기준 수치; AK 계열은 아래의 "rack" 방식 참고). 재장전 진행도 0~1 에 따라 총 자세, 왼손, 탄창, 노리쇠를 키프레임으로 움직인다.
 * <ol>
 * <li>총을 얼굴 앞 작업 공간으로 당겨 올리고 탄창 삽입구를 안쪽으로 살짝 돌린다</li>
 * <li>왼손이 핸드가드에서 탄창으로 내려가 잡는다</li>
 * <li>탄창을 뽑아 화면 아래로 내린다 (새 탄창으로 바꿔 쥔다)</li>
 * <li>새 탄창을 올려 삽입구에 맞추고 밀어 넣은 뒤, 손을 뗐다가 바닥을 한 번 쳐서 고정한다</li>
 * <li>빈 총이었으면 왼손바닥으로 총몸 왼쪽의 노리쇠 멈치를 쳐서 노리쇠를 전진시킨다</li>
 * <li>왼손이 핸드가드로 돌아가는 동안 총을 수평으로 세우고, 앞으로 밀어 내며 다시 겨눈다</li>
 * </ol>
 * 손과 탄창 좌표는 총 모델 좌표(px), 총 자세는 블록·도 단위.
 * 왼팔은 항상 화면 아래쪽에서 올라오는 각도를 유지해야 팔 끝(어깨 쪽 단면)이 화면에 보이지 않는다.
 */
public final class ReloadAnim {
	private static final float PX = 1.0F / 16.0F;

	/** 탄창이 빠지기 시작 / 새 탄창이 꽂힘 / 탄창 바닥을 침 / 노리쇠 멈치를 침 (소리·충격 시점). */
	public static final float MAG_OUT = com.ballistic.gun.ReloadTiming.MAG_OUT;
	public static final float MAG_IN = com.ballistic.gun.ReloadTiming.MAG_IN;
	public static final float MAG_TAP = com.ballistic.gun.ReloadTiming.MAG_TAP;
	public static final float BOLT_RELEASE = com.ballistic.gun.ReloadTiming.BOLT_RELEASE;
	/** 왼손이 탄창을 잡는 시점. */
	private static final float GRAB = 0.17F;

	/** 탄창 회전 중심 (모델 px). */
	private static final Vector3f MAG_PIVOT = new Vector3f(8.0F, 5.6F, 7.9F);

	/** 왼손 자세: 탄창을 아래에서 감싸 쥠 / 손바닥으로 노리쇠 멈치를 침. {x, y, z, 회전x, 회전y, 회전z} */
	private static final float[] HAND_ON_MAG = {6.9F, 0.6F, 9.0F, 68.0F, -24.0F, 0.0F};
	private static final float[] HAND_ON_CATCH = {5.9F, 7.6F, 11.2F, 60.0F, -34.0F, 0.0F};

	/** 총 자세 {x, y, z, 피치(총구 위로 +), 요(총구 왼쪽으로 +), 롤(윗면이 오른쪽으로 -)}. */
	private static final float[] GUN_REST = {0, 0, 0, 0, 0, 0};
	/** 작업 자세: 총을 얼굴 앞으로 크게 당겨 올려 삽입구를 본다. */
	private static final float[] GUN_WORK = {-0.10F, 0.07F, 0.085F, 25.0F, 15.0F, -21.0F};
	/** 탄창을 뽑는 순간 총을 비틀어 채 준다. */
	private static final float[] GUN_EJECT = {-0.115F, 0.05F, 0.09F, 21.0F, 19.0F, -31.0F};
	/** 탄창 무게가 빠져 총이 튀어 오른다. */
	private static final float[] GUN_LIGHT = {-0.10F, 0.088F, 0.085F, 28.5F, 14.0F, -17.0F};
	/** 새 탄창을 꺼내는 동안 총이 조금 처진다. */
	private static final float[] GUN_WAIT = {-0.09F, 0.058F, 0.08F, 22.5F, 16.5F, -23.0F};
	/** 탄창을 맞으러 총을 내린다. */
	private static final float[] GUN_MEET = {-0.10F, 0.04F, 0.088F, 21.0F, 15.0F, -25.0F};
	/** 탄창을 밀어 넣는 힘에 총이 들린다. */
	private static final float[] GUN_SEAT = {-0.10F, 0.105F, 0.078F, 31.5F, 13.0F, -15.0F};
	private static final float[] GUN_TAP = {-0.10F, 0.092F, 0.085F, 29.0F, 14.0F, -18.5F};
	/** 노리쇠 멈치를 치기 좋게 총 왼쪽 면을 보이게 돌린다 / 맞은 순간 밀린다. */
	private static final float[] GUN_CATCH = {-0.07F, 0.05F, 0.08F, 15.0F, 20.0F, -6.0F};
	private static final float[] GUN_CATCH_HIT = {-0.035F, 0.05F, 0.082F, 15.5F, 13.5F, -14.0F};

	/** 복귀 준비: 총을 먼저 수평으로 세워 어깨 쪽에 당겨 둔다. 여기서 앞으로 밀어 내며 겨눈다. */
	private static final float[] GUN_READY = {-0.03F, 0.012F, 0.075F, 3.5F, 3.0F, -4.0F};

	private static final Track GUN_TACTICAL = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.10F, Ease.OUT, GUN_WORK), key(0.19F, Ease.SMOOTH, GUN_WORK),
			key(0.225F, Ease.IN, GUN_EJECT), key(0.29F, Ease.OUT, GUN_LIGHT), key(0.42F, Ease.SMOOTH, GUN_WAIT),
			key(0.555F, Ease.SMOOTH, GUN_MEET), key(0.61F, Ease.IN, GUN_SEAT), key(0.66F, Ease.OUT, GUN_WORK),
			key(0.70F, Ease.IN, GUN_TAP), key(0.74F, Ease.OUT, GUN_WORK), key(0.76F, Ease.SMOOTH, GUN_WORK),
			key(0.86F, Ease.SMOOTH, GUN_READY), key(0.95F, Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));
	private static final Track GUN_EMPTY = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.10F, Ease.OUT, GUN_WORK), key(0.19F, Ease.SMOOTH, GUN_WORK),
			key(0.225F, Ease.IN, GUN_EJECT), key(0.29F, Ease.OUT, GUN_LIGHT), key(0.42F, Ease.SMOOTH, GUN_WAIT),
			key(0.555F, Ease.SMOOTH, GUN_MEET), key(0.61F, Ease.IN, GUN_SEAT), key(0.66F, Ease.OUT, GUN_WORK),
			key(0.70F, Ease.IN, GUN_TAP), key(0.74F, Ease.OUT, GUN_WORK), key(0.785F, Ease.SMOOTH, GUN_CATCH),
			key(0.80F, Ease.IN, GUN_CATCH_HIT), key(0.84F, Ease.OUT, GUN_CATCH), key(0.85F, Ease.SMOOTH, GUN_CATCH),
			key(0.91F, Ease.SMOOTH, GUN_READY), key(0.97F, Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));

	/** 탄창이 삽입구에서 벗어난 정도 {x, y, z, 회전x, 회전z}. 삽입구 축을 따라 빠진 뒤 옆으로 벗어난다. */
	private static final float[] MAG_SEATED = {0, 0, 0, 0, 0};
	private static final float[] MAG_PULLED = {0, -6.0F, 0.7F, 0, 0};
	private static final float[] MAG_AWAY = {-5.0F, -22.0F, 5.0F, 30.0F, 20.0F};
	private static final float[] MAG_BELOW = {-1.6F, -10.5F, 1.8F, 14.0F, 10.0F};
	private static final float[] MAG_ALIGNED = {0, -4.4F, 0.4F, 0, 0};
	private static final float[] MAG_PUSHED = {0, 0.35F, 0, 0, 0};
	private static final Track MAG = new Track(
			key(0.00F, Ease.SMOOTH, MAG_SEATED), key(0.20F, Ease.SMOOTH, MAG_SEATED), key(0.235F, Ease.IN, MAG_PULLED),
			// 새 탄창은 멈추지 않고 한 동작으로 들어간다: 아래에서 올라오며 붙은 빠르기 그대로 삽입구 밑을 지나 꽂힌다.
			// 구간마다 멈췄다 다시 출발하면(삽입구 밑에서 서고, 맞춘 뒤 또 서면) 꽂기 직전에 머뭇거리는 것처럼 보인다.
			// 시각은 이어지는 구간들의 빠르기가 비슷하도록 잡았다 (ACCEL 의 끝 빠르기 = 거리 x 2 / 시간)
			key(0.31F, Ease.OUT, MAG_AWAY), key(0.45F, Ease.SMOOTH, MAG_AWAY), key(0.55F, Ease.ACCEL, MAG_BELOW),
			key(0.585F, Ease.LINEAR, MAG_ALIGNED), key(0.61F, Ease.LINEAR, MAG_PUSHED), key(0.64F, Ease.OUT, MAG_SEATED),
			key(1.00F, Ease.SMOOTH, MAG_SEATED));

	/*
	 * ---- 탄창이 손잡이 뒤에 있는 총(불펍)의 탄창 길 (GunRefs.carryReload). 삽입구가 눈 옆이라 거기서 벌어지는 일은 보이지 않는다.
	 * 대신 손이 탄창을 들고 총 앞쪽을 지나 오가는 것이 보인다. 실제로도 탄창은 앞의 탄입대와 뒤의 삽입구 사이를 오간다:
	 *  뽑는다(안 보임) -> 빈 탄창을 앞으로 가져와 아래로 내린다 -> 새 탄창을 아래에서 꺼내 올린다 -> 뒤로 가져가 꽂는다(안 보임).
	 * 시간표는 AR 과 같다. 값은 삽입구에 꽂힌 자리에서 벗어난 양 {x(왼쪽 -), y, z(앞 -), 회전x, 회전z}.
	 */
	private static final float[] CARRY_PULLED = {0, -5.0F, 0.5F, 0, 0};
	// (앞으로 가져온 자리는 총의 왼쪽 옆, 앞쪽이다. 총 밑으로 내리면 화면 아래로 벗어나 보이지 않는다)
	private static final float[] CARRY_FRONT = {-5.5F, 0.5F, -16.0F, 15.0F, 15.0F};
	private static final float[] CARRY_AWAY = {-9.0F, -24.0F, -9.0F, 30.0F, 25.0F};
	private static final float[] CARRY_BELOW = {-0.5F, -5.5F, 0.6F, 4.0F, 3.0F};
	private static final Track CARRY_MAG = new Track(
			key(0.00F, Ease.SMOOTH, MAG_SEATED), key(0.20F, Ease.SMOOTH, MAG_SEATED), key(0.235F, Ease.IN, CARRY_PULLED),
			key(0.31F, Ease.OUT, CARRY_FRONT), key(0.39F, Ease.IN, CARRY_AWAY), key(0.44F, Ease.SMOOTH, CARRY_AWAY),
			// (새 탄창도 서지 않고 한 동작으로: 올라와 앞을 지나 그대로 뒤로 가서 꽂힌다)
			key(0.535F, Ease.ACCEL, CARRY_FRONT), key(0.59F, Ease.LINEAR, CARRY_BELOW), key(0.61F, Ease.LINEAR, MAG_PUSHED),
			key(0.64F, Ease.OUT, MAG_SEATED), key(1.00F, Ease.SMOOTH, MAG_SEATED));

	private static boolean carry() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player != null && GunRefs.get(player.getMainHandItem()).map(GunRefs::carryReload).orElse(false);
	}

	/** 빈 총 재장전의 끝에 왼손이 치는 자리가 HK416 의 노리쇠 멈치에서 벗어난 양 (모델 px). */
	private static Vector3f catchOffset() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? NO_OFFSET : GunRefs.get(player.getMainHandItem()).map(GunRefs::reloadCatchOffset).orElse(NO_OFFSET);
	}

	/** 왼손이 탄창을 쥐고 따라가는 정도 (0 = 따로, 1 = 탄창과 함께). */
	private static final Track HAND_FOLLOW = new Track(
			key(0.00F, 0), key(0.17F, 1), key(0.64F, 1), key(0.66F, 0), key(1.00F, 0));
	/** 탄창 바닥을 치는 동작: 손을 아래로 뗐다가(-) 올려 친다. 탄창을 쥔 자세에 더해지는 높이 (px). */
	private static final Track HAND_TAP = new Track(
			key(0.00F, 0), key(0.64F, 0), key(0.68F, Ease.OUT, -4.0F), key(0.70F, Ease.IN, 0.6F),
			key(0.725F, Ease.OUT, 0), key(1.00F, 0));
	/** 왼손이 어디에 있는가: 0 = 핸드가드, 1 = 탄창. 손을 뻗을 때는 빠르게 가서 천천히 멈춘다. */
	private static final Track HAND_TO_MAG_TACTICAL = new Track(
			key(0.00F, 0), key(0.045F, 0), key(0.17F, Ease.OUT, 1), key(0.73F, 1), key(0.87F, 0), key(1.00F, 0));
	private static final Track HAND_TO_MAG_EMPTY = new Track(
			key(0.00F, 0), key(0.045F, 0), key(0.17F, Ease.OUT, 1), key(0.73F, 1), key(0.80F, 0), key(1.00F, 0));
	/** 빈 총일 때 왼손이 노리쇠 멈치에 가 있는 정도. */
	private static final Track HAND_TO_CATCH = new Track(
			key(0.00F, 0), key(0.73F, 0), key(0.80F, 1), key(0.83F, 1), key(0.92F, 0), key(1.00F, 0));
	/** 노리쇠 멈치를 치는 동작: 옆으로 벌렸다가(-) 총몸에 붙인다. 멈치 자세에 더해지는 x (px). */
	private static final Track HAND_SLAP = new Track(
			key(0.00F, 0), key(0.73F, 0), key(0.775F, Ease.OUT, -3.4F), key(0.80F, Ease.IN, 0.5F),
			key(0.83F, Ease.OUT, -0.6F), key(0.86F, -1.2F), key(1.00F, 0));

	/*
	 * ---- SCAR 의 재장전 ("press" 방식; GunRefs.pressReload). 시간표는 AR 과 같고 동작이 다르다. 숙달된 사수의 재장전이다:
	 *  - 총을 내리지 않는다. 총구를 든 채 눈높이의 "작업 공간"으로 당겨 와서, 눈은 앞을 보며 다룬다 (AR 보다 높고 덜 눕는다).
	 *  - 빈 탄창은 손목을 한 번 털어 떨어뜨리고, 새 탄창이 올 동안 삽입구를 왼손 쪽으로 내밀어 둔다.
	 *  - 꽂은 뒤에는 바닥을 치지 않는다. 밀어 넣고 곧바로 아래로 당겨 본다 (밀고 당겨 확인).
	 *  - 빈 총이었으면 손을 옆으로 벌려 치지 않는다. 탄창을 쥐었던 손이 총몸을 타고 그대로 올라가 엄지로 노리쇠 멈치를 누른다.
	 *    손이 총에서 떨어지지 않으므로 총도 거의 돌지 않는다.
	 *  - 끝나면 총을 앞으로 밀어 내며 겨눈다 (살짝 지나쳤다가 멎는다).
	 */
	private static final float[] SCAR_WORK = {-0.085F, 0.085F, 0.092F, 30.0F, 11.0F, -13.0F};
	/** 손목을 털어 빈 탄창을 떨어뜨린다 / 무게가 빠져 총이 튄다. */
	private static final float[] SCAR_FLICK = {-0.075F, 0.068F, 0.096F, 26.5F, 6.0F, 5.0F};
	private static final float[] SCAR_LIGHT = {-0.085F, 0.100F, 0.092F, 33.0F, 10.0F, -9.0F};
	/** 새 탄창이 올 동안 삽입구를 왼손 쪽으로 내밀어 둔다 / 탄창을 맞으러 조금 내린다. */
	private static final float[] SCAR_WAIT = {-0.080F, 0.078F, 0.088F, 28.0F, 12.0F, -19.0F};
	private static final float[] SCAR_MEET = {-0.085F, 0.066F, 0.092F, 27.0F, 11.5F, -21.0F};
	/** 밀어 넣는 힘에 총이 들린다 / 당겨 보는 힘에 끌려 내려온다. */
	private static final float[] SCAR_SEAT = {-0.085F, 0.112F, 0.085F, 34.0F, 10.0F, -11.0F};
	private static final float[] SCAR_TUG = {-0.085F, 0.068F, 0.093F, 27.0F, 11.0F, -15.5F};
	/** 엄지가 노리쇠 멈치에 얹힌다 (총은 거의 그대로) / 노리쇠가 전진하는 힘에 앞으로 튄다. */
	private static final float[] SCAR_CATCH = {-0.080F, 0.082F, 0.090F, 28.0F, 13.0F, -10.0F};
	private static final float[] SCAR_CATCH_HIT = {-0.072F, 0.080F, 0.083F, 29.5F, 11.0F, -12.5F};
	/** 어깨에 붙여 세운다 / 앞으로 밀어 내며 살짝 지나친다. */
	private static final float[] SCAR_READY = {-0.030F, 0.020F, 0.070F, 6.0F, 3.0F, -4.0F};
	private static final float[] SCAR_DRIVE = {0.004F, -0.003F, -0.016F, -1.4F, -0.4F, 0.8F};
	private static final Track SCAR_GUN_TACTICAL = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.10F, Ease.OUT, SCAR_WORK), key(0.19F, Ease.SMOOTH, SCAR_WORK),
			key(0.225F, Ease.IN, SCAR_FLICK), key(0.29F, Ease.OUT, SCAR_LIGHT), key(0.42F, Ease.SMOOTH, SCAR_WAIT),
			key(0.555F, Ease.SMOOTH, SCAR_MEET), key(0.61F, Ease.IN, SCAR_SEAT), key(0.66F, Ease.OUT, SCAR_WORK),
			key(0.70F, Ease.IN, SCAR_TUG), key(0.74F, Ease.OUT, SCAR_WORK), key(0.78F, Ease.SMOOTH, SCAR_WORK),
			key(0.87F, Ease.SMOOTH, SCAR_READY), key(0.95F, Ease.OUT, SCAR_DRIVE), key(1.00F, Ease.SMOOTH, GUN_REST));
	private static final Track SCAR_GUN_EMPTY = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.10F, Ease.OUT, SCAR_WORK), key(0.19F, Ease.SMOOTH, SCAR_WORK),
			key(0.225F, Ease.IN, SCAR_FLICK), key(0.29F, Ease.OUT, SCAR_LIGHT), key(0.42F, Ease.SMOOTH, SCAR_WAIT),
			key(0.555F, Ease.SMOOTH, SCAR_MEET), key(0.61F, Ease.IN, SCAR_SEAT), key(0.66F, Ease.OUT, SCAR_WORK),
			key(0.70F, Ease.IN, SCAR_TUG), key(0.74F, Ease.OUT, SCAR_WORK), key(0.785F, Ease.SMOOTH, SCAR_CATCH),
			key(0.80F, Ease.IN, SCAR_CATCH_HIT), key(0.84F, Ease.OUT, SCAR_CATCH), key(0.90F, Ease.SMOOTH, SCAR_READY),
			key(0.96F, Ease.OUT, SCAR_DRIVE), key(1.00F, Ease.SMOOTH, GUN_REST));
	/** 왼손이 엄지로 노리쇠 멈치를 누르는 자세. 탄창 쪽에서 올라오므로 AR 의 자세보다 낮다. */
	private static final float[] SCAR_HAND_ON_CATCH = {6.0F, 7.3F, 11.3F, 64.0F, -30.0F, 0.0F};
	/** 꽂은 뒤 아래로 당겨 본다. 탄창을 쥔 자세에 더해지는 높이 (px). */
	private static final Track SCAR_HAND_TUG = new Track(
			key(0.00F, 0), key(0.66F, 0), key(0.70F, Ease.IN, -0.7F), key(0.73F, Ease.OUT, 0), key(1.00F, 0));
	/** 빈 총: 탄창에서 손을 떼지 않고 그대로 멈치로 올라간다. */
	private static final Track SCAR_HAND_TO_MAG_EMPTY = new Track(
			key(0.00F, 0), key(0.045F, 0), key(0.17F, Ease.OUT, 1), key(0.735F, 1), key(0.79F, 0), key(1.00F, 0));
	private static final Track SCAR_HAND_TO_CATCH = new Track(
			key(0.00F, 0), key(0.735F, 0), key(0.79F, Ease.OUT, 1), key(0.835F, 1), key(0.93F, Ease.SMOOTH, 0), key(1.00F, 0));
	/** 엄지로 누른다: 벌리지 않고, 살짝 뗐다가 총몸 쪽으로 누른다. 멈치 자세에 더해지는 x (px). */
	private static final Track SCAR_HAND_PRESS = new Track(
			key(0.00F, 0), key(0.74F, 0), key(0.785F, Ease.OUT, -0.5F), key(0.80F, Ease.IN, 0.6F), key(0.835F, Ease.OUT, 0.2F),
			key(0.88F, 0), key(1.00F, 0));

	/*
	 * ---- 회전식 권총의 재장전 (GunRefs.cylinder). 한 발씩 넣는다: 길이는 넣을 탄 수에 따라 달라진다 (ReloadTiming 의 ROUNDS_*).
	 *  여는 부분: 총을 얼굴 앞으로 당겨 와 왼쪽 면이 보이게 눕힌다. 받치던 왼손이 실린더 밑으로 와서 왼쪽으로 밀어 젖힌다.
	 *             총구를 세우고 왼손바닥으로 밀대를 한 번 내리쳐 빈 탄피를 턴다. 총구를 숙여 약실이 위를 보게 한다.
	 *  한 발마다: 왼손이 탄을 쥐고 올라와 빈 약실에 한 발씩 밀어 넣는다. 그 사이 실린더가 한 칸 돌아 다음 빈 약실이 온다.
	 *  닫는 부분: 왼손으로 실린더를 밀어 닫고(딸깍), 총을 세워 앞으로 밀어 내며 겨눈다.
	 * 아래 트랙의 시각은 모두 초다 (그 부분이 시작한 뒤로). 실린더는 탄창 레이어, 탄은 낱개의 레이어 여섯이다.
	 */
	private static final float REV_OPEN_S = com.ballistic.gun.ReloadTiming.ROUNDS_OPEN;
	private static final float REV_EACH_S = com.ballistic.gun.ReloadTiming.ROUNDS_EACH;
	private static final float REV_CLOSE_S = com.ballistic.gun.ReloadTiming.ROUNDS_CLOSE;
	private static final float REV_EJECT_S = com.ballistic.gun.ReloadTiming.ROUNDS_EJECT;
	/** 한 발을 넣는 동작 안에서 (0~1): 탄이 손에 들려 보이기 시작 / 약실에 들어감 / 실린더가 다음 칸으로 돌기 시작. */
	private static final float REV_SHOW = 0.10F;
	private static final float REV_SEAT = com.ballistic.gun.ReloadTiming.ROUNDS_SEAT / REV_EACH_S;
	private static final float REV_TURN = 0.76F;
	/** 묶음 장전의 한 동작 안에서 (0~1): 여섯 발이 한꺼번에 들어감. */
	private static final float REV_BULK_SEAT = com.ballistic.gun.ReloadTiming.ROUNDS_BULK_SEAT / com.ballistic.gun.ReloadTiming.ROUNDS_BULK;
	/** 실린더가 젖혀져 자유롭게 도는 시각 (여는 부분). 이때 첫 빈 약실이 손이 닿는 자리로 돌아온다. */
	private static final float REV_FREE_S = 0.58F;

	private static final float[] REV_WORK = {-0.070F, 0.070F, 0.085F, 22.0F, 14.0F, -24.0F};
	/** 실린더를 밀어 젖히는 힘에 총이 조금 밀린다. */
	private static final float[] REV_OPEN = {-0.062F, 0.072F, 0.086F, 23.0F, 11.0F, -31.0F};
	/** 총구를 세운다 / 밀대를 내리친 순간 눌린다. */
	private static final float[] REV_UP = {-0.070F, 0.100F, 0.092F, 58.0F, 10.0F, -20.0F};
	private static final float[] REV_UP_HIT = {-0.070F, 0.082F, 0.096F, 53.0F, 10.0F, -21.5F};
	/** 총구를 숙여 약실이 위를 보게 한다 / 탄을 밀어 넣는 힘에 눌린다. */
	private static final float[] REV_DOWN = {-0.085F, 0.050F, 0.082F, -8.0F, 16.0F, -34.0F};
	private static final float[] REV_DOWN_SEAT = {-0.085F, 0.043F, 0.083F, -10.0F, 16.0F, -35.0F};
	/** 실린더를 밀어 닫는 힘에 총이 오른쪽으로 밀린다 / 닫힌 뒤 바로잡는다. */
	private static final float[] REV_CLOSE = {-0.050F, 0.052F, 0.082F, 3.0F, 9.0F, -10.0F};
	private static final float[] REV_SET = {-0.065F, 0.056F, 0.082F, 7.0F, 12.0F, -17.0F};
	private static final Track REV_GUN_OPEN = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.28F, Ease.OUT, REV_WORK), key(0.44F, Ease.SMOOTH, REV_WORK),
			key(0.58F, Ease.OUT, REV_OPEN), key(0.76F, Ease.SMOOTH, REV_UP), key(0.84F, Ease.IN, REV_UP_HIT),
			key(0.94F, Ease.OUT, REV_UP), key(REV_OPEN_S, Ease.SMOOTH, REV_DOWN));
	private static final Track REV_GUN_EACH = new Track(
			key(0.00F, Ease.SMOOTH, REV_DOWN), key(0.52F, Ease.SMOOTH, REV_DOWN), key(REV_SEAT, Ease.IN, REV_DOWN_SEAT),
			key(0.80F, Ease.OUT, REV_DOWN), key(1.00F, Ease.SMOOTH, REV_DOWN));
	private static final Track REV_GUN_CLOSE = new Track(
			key(0.00F, Ease.SMOOTH, REV_DOWN), key(0.14F, Ease.SMOOTH, REV_DOWN), key(0.26F, Ease.IN, REV_CLOSE),
			key(0.40F, Ease.OUT, REV_SET), key(0.60F, Ease.SMOOTH, SCAR_READY), key(0.75F, Ease.OUT, SCAR_DRIVE),
			key(REV_CLOSE_S, Ease.SMOOTH, GUN_REST));
	/** 실린더가 젖혀진 정도 (0 = 닫힘, 1 = 끝까지 젖혀짐): 여는 부분 / 닫는 부분. */
	private static final Track REV_SWING_OPEN = new Track(key(0.00F, 0), key(0.44F, 0), key(REV_FREE_S, Ease.OUT, 1), key(REV_OPEN_S, 1));
	private static final Track REV_SWING_CLOSE = new Track(key(0.00F, 1), key(0.14F, 1), key(0.26F, Ease.IN, 0), key(REV_CLOSE_S, 0));
	/** 왼손이 실린더에 가 있는 정도 (나머지는 받치는 자리): 여는 부분 / 닫는 부분. */
	private static final Track REV_TO_CYL_OPEN = new Track(key(0.00F, 0), key(0.12F, 0), key(0.42F, Ease.OUT, 1), key(REV_OPEN_S, 1));
	private static final Track REV_TO_CYL_CLOSE = new Track(key(0.00F, 1), key(0.32F, 1), key(0.60F, 0), key(REV_CLOSE_S, 0));
	/*
	 * 실린더를 다루는 것은 모두 왼손이다 (오른손은 손잡이를 쥔 채로 있다). 손의 자리는 GunRefs.Cylinder.hand (실린더의 왼쪽 아래)
	 * 에서 벗어난 양 {x(왼쪽 -), y, z(앞 -)} (px) 이다.
	 *  여는 부분: 밀어 젖힌다 -> 밀대 앞으로 가서 내리친다 -> 탄을 꺼내러 내려간다.
	 *  한 발마다: 탄 여러 발을 손바닥에 쥐고 올라와, 실린더 곁에 머문 채 한 발씩 손끝으로 밀어 넣는다. 한 발을 넣을 때마다
	 *             아래로 내려갔다 오지 않는다: 손을 조금 뺐다가(다음 탄을 손끝으로 옮겨 쥔다) 다시 밀어 넣는다.
	 *  닫는 부분: 그 손으로 실린더를 밀어 닫는다.
	 * 탄을 넣는 손은 실린더의 왼쪽 아래에서 멎는다: 손끝만 약실에 닿고, 실린더의 뒷면(탄이 드는 자리)은 가리지 않는다.
	 */
	private static final float[] REV_LOW = {-5.5F, -13.0F, 3.0F};
	private static final float[] REV_AT_SEAT = {-4.4F, -4.0F, 1.0F};
	/*
	 * 탄은 약실에 곧게 들어간다: 손이 먼저 탄을 약실의 바로 뒤(REV_ALIGN: 약실의 축 위, 탄의 길이보다 조금 더 뒤)에 가져다 대고,
	 * 거기서 앞으로 곧게 밀어 넣는다. 옆에서 비스듬히 들어오지 않는다. 넣은 뒤에도 손은 곧게 뒤로 빠진다.
	 */
	// 손 자체는 조금만 뒤로 간다: 손을 탄의 길이만큼 뒤로 빼면 팔이 눈앞까지 와서 화면을 덮는다. 탄은 뻗은 손끝에 들려 있다고 보고,
	// 손이 뒤로 간 거리의 REV_REACH 배만큼 뒤에 그린다 (carried). 그래서 탄은 제 길이보다 더 뒤에서 곧게 들어간다
	private static final float REV_REACH = 2.4F;
	private static final float[] REV_ALIGN = {REV_AT_SEAT[0], REV_AT_SEAT[1], REV_AT_SEAT[2] + 1.8F};
	/** 다음 탄을 옮겨 쥐느라 손을 조금 뺀 자리 (약실의 뒤, 조금 아래). */
	private static final float[] REV_HOLD = {REV_AT_SEAT[0] - 0.5F, REV_AT_SEAT[1] - 1.3F, REV_AT_SEAT[2] + 2.1F};
	private static final Track REV_HAND_OPEN = new Track(
			key(0.00F, Ease.SMOOTH, 0, 0, 0), key(0.44F, Ease.SMOOTH, 0, 0, 0), key(REV_FREE_S, Ease.OUT, -1.6F, 0.4F, 0),
			key(0.76F, Ease.SMOOTH, -1.8F, 1.2F, -5.0F), key(0.84F, Ease.IN, -1.8F, 1.2F, -2.6F), key(0.93F, Ease.OUT, -1.8F, 1.0F, -4.0F),
			key(REV_OPEN_S, Ease.SMOOTH, REV_LOW));
	/** 첫 탄: 아래에서 탄을 쥐고 올라와 약실 뒤에 대고, 곧게 밀어 넣고, 곧게 뺀다. */
	private static final Track REV_HAND_FIRST = new Track(
			key(0.00F, Ease.SMOOTH, REV_LOW), key(0.40F, Ease.OUT, REV_ALIGN), key(REV_SEAT, Ease.IN, REV_AT_SEAT),
			key(0.76F, Ease.SMOOTH, REV_AT_SEAT), key(0.92F, Ease.OUT, REV_ALIGN), key(1.00F, Ease.SMOOTH, REV_HOLD));
	/** 둘째 탄부터: 뒤에 머문 손이 다음 탄을 옮겨 쥐고 약실 뒤에 대서 곧게 밀어 넣는다. */
	private static final Track REV_HAND_EACH = new Track(
			key(0.00F, Ease.SMOOTH, REV_HOLD), key(0.22F, Ease.SMOOTH, REV_HOLD), key(0.40F, Ease.SMOOTH, REV_ALIGN),
			key(REV_SEAT, Ease.IN, REV_AT_SEAT), key(0.76F, Ease.SMOOTH, REV_AT_SEAT), key(0.92F, Ease.OUT, REV_ALIGN),
			key(1.00F, Ease.SMOOTH, REV_HOLD));
	/*
	 * 묶음: 묶음을 약실 뒤에 대고 곧게 밀어 넣는다 -> 손잡이를 비틀어 탄을 놓는다(REV_BULK_TWIST 까지) -> 빈 묶음을 곧게 뒤로 뺀다
	 * (REV_BULK_FREE 까지) -> 쥔 채로 손이 아래로 가져가 치운다 (REV_BULK_GONE 에 화면 밖) -> 빈손으로 돌아와 실린더를 닫을 자리에 선다.
	 * 빈 묶음은 끝까지 손에 들려 있다: 손을 떠나 따로 움직이지 않는다 (loader).
	 */
	private static final float REV_BULK_TWIST = REV_BULK_SEAT + 0.12F;
	private static final float REV_BULK_FREE = REV_BULK_SEAT + 0.23F;
	private static final float REV_BULK_GONE = 0.82F;
	/** 빈 묶음을 뒤로 빼는 손의 거리 (px; 묶음은 그 REV_REACH 배만큼 빠진다) / 비트는 각도 (도). */
	private static final float REV_BULK_BACK = 1.25F;
	private static final float REV_BULK_TURN = 40.0F;
	private static final Track REV_HAND_BULK = new Track(
			key(0.00F, Ease.SMOOTH, REV_LOW), key(0.25F, Ease.OUT, REV_ALIGN), key(REV_BULK_SEAT, Ease.IN, REV_AT_SEAT),
			key(REV_BULK_TWIST, Ease.SMOOTH, REV_AT_SEAT),
			key(REV_BULK_FREE, Ease.OUT, REV_AT_SEAT[0], REV_AT_SEAT[1], REV_AT_SEAT[2] + REV_BULK_BACK),
			key(REV_BULK_GONE, Ease.SMOOTH, REV_LOW), key(1.00F, Ease.SMOOTH, REV_HOLD));
	private static final Track REV_HAND_CLOSE = new Track(
			key(0.00F, Ease.SMOOTH, REV_HOLD), key(0.14F, Ease.OUT, -2.2F, 0.2F, 0), key(0.26F, Ease.IN, 0.2F, 0.3F, 0),
			key(0.32F, Ease.OUT, 0, 0, 0), key(REV_CLOSE_S, Ease.SMOOTH, 0, 0, 0));
	private static final float[] REV_DOWN_PUSH = {-0.085F, 0.034F, 0.085F, -12.5F, 16.0F, -36.0F};
	private static final Track REV_GUN_BULK = new Track(
			key(0.00F, Ease.SMOOTH, REV_DOWN), key(0.25F, Ease.SMOOTH, REV_DOWN), key(REV_BULK_SEAT, Ease.IN, REV_DOWN_PUSH),
			key(REV_BULK_TWIST, Ease.OUT, REV_DOWN), key(1.00F, Ease.SMOOTH, REV_DOWN));
	private static final float[] revHand = new float[3];
	/** 실린더가 제 축 둘레로 돈 각도와 가야 할 각도 (도). 쏠 때마다 한 칸(60도) 돌고, 탄을 넣을 때는 빈 약실이 손 앞으로 오게 돈다. */
	private static float spinAngle;
	private static float spinTarget;
	private static int spinLoaded = -1;
	private static long spinNanos;
	/** 실린더에 남아 있는 빈 탄피의 수 (마지막으로 탄피를 턴 뒤에 쏜 수). */
	private static int spent;
	/** 이번 재장전: 가리는 값, 시작할 때의 실린더 각도, 첫 빈 약실이 손 앞에 오는 각도. */
	private static long spinReloadId;
	private static float spinAtStart;
	private static float spinAtLoad;

	private static GunRefs.Cylinder cylinder() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? null : GunRefs.get(player.getMainHandItem()).map(GunRefs::cylinder).orElse(null);
	}

	/** 지금 재장전의 어느 부분인가: out = {부분 (0 여는, 1 한 발 넣는, 2 닫는), 그 부분 안의 시각(초; 한 발 넣는 부분은 0~1), 몇 번째 탄}. */
	private static void revPhase(float progress, float[] out) {
		// 묶음 장전은 탄을 넣는 동작이 한 번뿐이다 (길이도 다르다)
		boolean bulk = AmmoState.reloadBulk();
		int steps = bulk ? 1 : AmmoState.reloadRounds();
		// 여는 부분과 한 발의 길이는 총마다 다르다 (회전식 권총 / 펌프 샷건)
		var player = net.minecraft.client.Minecraft.getInstance().player;
		com.ballistic.gun.ReloadTiming.RoundTimes times = player == null ? com.ballistic.gun.ReloadTiming.REVOLVER_TIMES
				: com.ballistic.gun.ReloadTiming.times(player.getMainHandItem().getItem());
		// 빈 총의 첫 발을 따로 넣는 총 (펌프 샷건): 그 시간이 여는 부분의 맨 앞에 붙고, 넣는 동작은 하나 준다
		boolean empty = AmmoState.reloadFromEmpty();
		float open = times.open() + (empty ? times.emptyExtra() : 0.0F);
		if (times.portLoad(empty) && !bulk) {
			steps = Math.max(0, steps - 1);
		}
		float each = bulk && player != null ? com.ballistic.gun.ReloadTiming.bulkSeconds(player.getMainHandItem().getItem())
				: bulk ? com.ballistic.gun.ReloadTiming.ROUNDS_BULK : times.each();
		float seconds = progress * AmmoState.reloadSeconds();
		if (seconds < open) {
			out[0] = 0;
			out[1] = seconds;
			out[2] = 0;
		} else if (seconds < open + steps * each) {
			float t = (seconds - open) / each;
			out[0] = 1;
			out[2] = Math.min((int) t, steps - 1);
			out[1] = t - out[2];
		} else {
			out[0] = 2;
			out[1] = seconds - open - steps * each;
			out[2] = steps;
		}
	}

	private static final float[] revPhase = new float[3];

	private static Track revTrack(Track open, Track each, Track close) {
		return revPhase[0] == 0 ? open : revPhase[0] == 1 ? each : close;
	}

	/** 실린더의 상태를 지금 시각까지 진행시킨다 (돈 각도, 남은 탄피). 돌아가 있는 각도(라디안)를 돌려준다. */
	private static float spin() {
		int loaded = AmmoState.loaded();
		float progress = AmmoState.reloadProgress();
		if (progress < 0.0F) {
			if (spinLoaded >= 0 && loaded == spinLoaded - 1) {
				spinTarget += 60.0F;
				spent = Math.min(spent + 1, 6);
			}
		} else {
			if (spinReloadId != AmmoState.reloadId()) {
				spinReloadId = AmmoState.reloadId();
				spinAtStart = spinTarget;
				// 첫 빈 약실(번호 = 남은 탄 수)이 맨 위(젖혀진 뒤에는 바깥쪽, 손이 닿는 자리)에 오는 각도 가운데 지금에서 가장 가까운 것
				float wanted = -60.0F * AmmoState.reloadStartLoaded();
				spinAtLoad = wanted + 360.0F * Math.round((spinTarget - wanted) / 360.0F);
			}
			revPhase(progress, revPhase);
			if (revPhase[0] == 0) {
				spinTarget = revPhase[1] < REV_FREE_S ? spinAtStart : spinAtLoad;
				if (revPhase[1] >= REV_EJECT_S) {
					spent = 0;
				}
			} else {
				spent = 0;
				// 탄을 넣을 때마다 한 칸 돌아 다음 빈 약실이 온다 (마지막 탄 뒤에는 돌지 않는다)
				int turned = revPhase[0] == 1 ? (int) revPhase[2] + (revPhase[1] >= REV_TURN ? 1 : 0) : AmmoState.reloadRounds();
				spinTarget = spinAtLoad - (AmmoState.reloadBulk() ? 0.0F : 60.0F * Math.min(turned, Math.max(AmmoState.reloadRounds() - 1, 0)));
			}
		}
		spinLoaded = loaded;
		long now = System.nanoTime();
		float dt = Math.clamp((now - spinNanos) / 1.0E9F, 0.0F, 0.1F);
		spinNanos = now;
		spinAngle += (spinTarget - spinAngle) * (1.0F - (float) Math.exp(-dt * 26.0F));
		return (float) Math.toRadians(spinAngle);
	}

	/** 실린더(와 그 안의 탄)의 변환: 도는 축(crane)을 중심으로 왼쪽으로 젖혀지고, 제 축 둘레로 돌아가 있다. */
	private static void cylinderMatrix(Matrix4f matrix, GunRefs.Cylinder cylinder) {
		float progress = AmmoState.reloadProgress();
		float angle = spin();
		float swing = 0.0F;
		if (progress >= 0.0F) {
			revPhase(progress, revPhase);
			swing = revPhase[0] == 0 ? REV_SWING_OPEN.sample(revPhase[1]) : revPhase[0] == 1 ? 1.0F : REV_SWING_CLOSE.sample(revPhase[1]);
		}
		matrix.translation(cylinder.crane().x() * PX, cylinder.crane().y() * PX, 0.0F)
				.rotateZ((float) Math.toRadians(cylinder.swing() * swing))
				.translate((cylinder.axis().x() - cylinder.crane().x()) * PX, (cylinder.axis().y() - cylinder.crane().y()) * PX, 0.0F)
				.rotateZ(angle)
				.translate(-cylinder.axis().x() * PX, -cylinder.axis().y() * PX, 0.0F);
	}

	/**
	 * 탄 하나의 레이어 (index 번째 약실; 모델은 맨 위 약실에 든 것 하나다). used 면 쏘고 남은 빈 탄피의 레이어, 아니면 쏘지 않은 탄의 레이어.
	 * live 가 아니면(남이 든 총 등) 탄은 제 약실에 그대로 두고 빈 탄피는 숨긴다.
	 * 약실은 0 번부터 차례로: 쏘지 않은 탄 -> 아직 털지 않은 빈 탄피 -> 빈 약실. 재장전 중 지금 넣고 있는 탄은 손에 들려 오다가 들어간다.
	 */
	public static void round(Matrix4f matrix, int index, boolean live, boolean used) {
		GunRefs.Cylinder cylinder = cylinder();
		if (cylinder == null) {
			matrix.identity();
			return;
		}
		float turn = (float) Math.toRadians(60.0F * index);
		float ax = cylinder.axis().x() * PX;
		float ay = cylinder.axis().y() * PX;
		if (!live) {
			matrix.translation(ax, ay, 0.0F).rotateZ(turn).scale(used ? 0.001F : 1.0F).translate(-ax, -ay, 0.0F);
			return;
		}
		float progress = AmmoState.reloadProgress();
		cylinderMatrix(matrix, cylinder);
		int fresh = AmmoState.loaded();
		int empties = spent;
		boolean inHand = false;
		if (progress >= 0.0F) {
			revPhase(progress, revPhase);
			int start = AmmoState.reloadStartLoaded();
			boolean bulk = AmmoState.reloadBulk();
			if (revPhase[0] == 0) {
				fresh = start;
				empties = revPhase[1] < REV_EJECT_S ? empties : 0;
			} else if (revPhase[0] == 1) {
				empties = 0;
				boolean seated = revPhase[1] >= (bulk ? REV_BULK_SEAT : REV_SEAT);
				if (bulk) {
					fresh = seated ? AmmoState.reloadRounds() : 0;
					inHand = !seated && revPhase[1] >= REV_SHOW;
				} else {
					int current = (int) revPhase[2];
					fresh = start + current + (seated ? 1 : 0);
					inHand = index == start + current && !seated && revPhase[1] >= REV_SHOW;
				}
			} else {
				empties = 0;
				fresh = start + AmmoState.reloadRounds();
			}
		}
		boolean shown = used ? index >= fresh && index < Math.min(6, fresh + empties) : index < fresh;
		if (inHand && !used) {
			carried(matrix);
		} else if (!shown) {
			matrix.translate(ax, ay, 0.0F).scale(0.001F).translate(-ax, -ay, 0.0F);
			return;
		}
		matrix.translate(ax, ay, 0.0F).rotateZ(turn).translate(-ax, -ay, 0.0F);
	}

	/** 손에 들려 오는 것: 손끝이 약실에 닿을 때의 자리에서 벗어난 만큼 (총 좌표로) 떨어져 있다. matrix 는 실린더의 변환이어야 한다. */
	private static void carried(Matrix4f matrix) {
		boolean bulk = AmmoState.reloadBulk();
		handEach().sample(revPhase[1], revHand);
		Matrix4f seated = new Matrix4f(matrix);
		matrix.translation((revHand[0] - REV_AT_SEAT[0]) * PX, (revHand[1] - REV_AT_SEAT[1]) * PX,
						(revHand[2] - REV_AT_SEAT[2]) * REV_REACH * PX)
				.mul(seated);
	}

	/** 탄 묶음(스피드로더)의 레이어: 묶음 장전에서만 보인다. 탄과 함께 손에 들려 와서 탄을 넣고, 손과 함께 떠난다. */
	public static void loader(Matrix4f matrix, boolean live) {
		GunRefs.Cylinder cylinder = cylinder();
		float progress = AmmoState.reloadProgress();
		boolean shown = false;
		if (live && cylinder != null && progress >= 0.0F && AmmoState.reloadBulk()) {
			revPhase(progress, revPhase);
			shown = revPhase[0] == 1 && revPhase[1] >= REV_SHOW && revPhase[1] < REV_BULK_GONE;
		}
		if (cylinder == null) {
			matrix.identity();
			return;
		}
		if (!shown) {
			matrix.translation(cylinder.axis().x() * PX, cylinder.axis().y() * PX, 0.0F).scale(0.001F)
					.translate(-cylinder.axis().x() * PX, -cylinder.axis().y() * PX, 0.0F);
			return;
		}
		cylinderMatrix(matrix, cylinder);
		revPhase(progress, revPhase);
		float u = revPhase[1];
		if (u < REV_BULK_SEAT) {
			carried(matrix);
			return;
		}
		// 탄을 넣은 뒤: 제자리에서 비틀려 탄을 놓고, 그 뒤로는 비틀린 채 손에 들려 곧게 뒤로 빠져 아래로 치워진다
		float ax = cylinder.axis().x() * PX;
		float ay = cylinder.axis().y() * PX;
		float twist = Ease.SMOOTH.apply(Math.clamp((u - REV_BULK_SEAT) / (REV_BULK_TWIST - REV_BULK_SEAT), 0.0F, 1.0F)) * REV_BULK_TURN;
		if (u < REV_BULK_FREE) {
			carried(matrix);
		} else {
			// 다 뺀 뒤로는 손이 움직인 만큼만 같이 간다 (뒤로 빼는 동안처럼 손보다 더 멀리 가면 손에서 떨어져 보인다)
			REV_HAND_BULK.sample(u, revHand);
			Matrix4f seated = new Matrix4f(matrix);
			matrix.translation((revHand[0] - REV_AT_SEAT[0]) * PX, (revHand[1] - REV_AT_SEAT[1]) * PX,
					(revHand[2] - REV_AT_SEAT[2] - REV_BULK_BACK + REV_BULK_BACK * REV_REACH) * PX).mul(seated);
		}
		matrix.translate(ax, ay, 0.0F).rotateZ((float) Math.toRadians(twist)).translate(-ax, -ay, 0.0F);
	}

	/** 탄을 넣는 부분의 왼손 트랙: 묶음 / 첫 탄 / 둘째 탄부터 (revPhase 가 지금 시각으로 채워져 있어야 한다). */
	private static Track handEach() {
		return AmmoState.reloadBulk() ? REV_HAND_BULK : revPhase[2] < 0.5F ? REV_HAND_FIRST : REV_HAND_EACH;
	}

	private static GunRefs.Hand revolverLeftHand(GunRefs.Hand rest, float progress, GunRefs.Cylinder cylinder) {
		revPhase(progress, revPhase);
		float to = revPhase[0] == 0 ? REV_TO_CYL_OPEN.sample(revPhase[1]) : revPhase[0] == 1 ? 1.0F : REV_TO_CYL_CLOSE.sample(revPhase[1]);
		revTrack(REV_HAND_OPEN, handEach(), REV_HAND_CLOSE).sample(revPhase[1], revHand);
		Vector3f hand = cylinder.hand();
		Vector3f center = new Vector3f(rest.center()).mul(1.0F - to)
				.add((hand.x() + revHand[0]) * to, (hand.y() + revHand[1]) * to, (hand.z() + revHand[2]) * to);
		Vector3f rotation = new Vector3f(rest.rotation()).mul(1.0F - to)
				.add(HAND_ON_MAG[3] * to, HAND_ON_MAG[4] * to, HAND_ON_MAG[5] * to);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	private static boolean press() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player != null && GunRefs.get(player.getMainHandItem()).map(GunRefs::pressReload).orElse(false);
	}

	/*
	 * ---- 화염 방사기의 재장전: 밸브 뭉치 밑에 가로로 물린 연료통을 간다. 탄창처럼 뽑고 꽂는 것이 아니라 돌려서 풀고 돌려서 잠근다.
	 * 시간표는 ReloadTiming 의 TANK_* (진행도 0~1, 3초). 빈 통이든 남은 통이든 동작은 같다.
	 *  - 방사기를 얼굴 앞으로 당겨 올린다. 크게 눕히지는 않는다: 팔은 총과 함께 돌므로, 총을 많이 눕히면 팔이 어깨에서 빠진 것처럼 보인다.
	 *  - 왼손이 통을 감싸 쥐고 손목을 비틀어 돌린다 (통이 제 축을 따라 돈다). 물림이 풀리면 통의 무게가 손에 실리며 아래로 빠진다.
	 *  - 빈 통을 내려 보내고 새 통을 올린다. 풀린 각도 그대로 자리에 맞춰 밀어 올리고, 반대로 비틀어 잠근다 (딸깍).
	 *  - 잠긴 통을 한 번 당겨 보고, 방사기를 세워 앞으로 밀어 내며 겨눈다.
	 * 통이 무거워서 총의 움직임이 소총의 탄창 교체보다 크고 느리다.
	 */
	private static final float TANK_UNLOCK = com.ballistic.gun.ReloadTiming.TANK_UNLOCK;
	private static final float TANK_OUT = com.ballistic.gun.ReloadTiming.TANK_OUT;
	private static final float TANK_IN = com.ballistic.gun.ReloadTiming.TANK_IN;
	private static final float TANK_LOCK = com.ballistic.gun.ReloadTiming.TANK_LOCK;
	/** 통을 돌려 푸는 각도 (도, 통의 축 둘레). */
	private static final float TANK_TWIST = -78.0F;
	/** 통이 도는 축 (모델 px): 통의 한가운데. */
	private static final Vector3f TANK_PIVOT = new Vector3f(8.0F, 6.0F, 7.15F);
	/** 왼손이 통을 아래에서 감싸 쥔 자세 {x, y, z, 회전x, 회전y, 회전z}. */
	private static final float[] TANK_HAND = {6.7F, 2.4F, 8.6F, 66.0F, -22.0F, 0.0F};
	private static final float[] TANK_WORK = {-0.088F, 0.092F, 0.094F, 32.0F, 11.0F, -15.0F};
	/** 손목을 비트는 힘에 방사기가 반대로 끌려 돈다 / 풀린 통의 무게가 빠져 튀어 오른다. */
	private static final float[] TANK_WRING = {-0.094F, 0.084F, 0.097F, 30.0F, 14.0F, -26.0F};
	private static final float[] TANK_LIGHT = {-0.083F, 0.126F, 0.090F, 39.5F, 9.5F, -7.0F};
	/** 풀린 통을 잡아채는 힘에 방사기가 끌려 내려온다 / 튀어 오른 뒤 한 번 출렁이고 가라앉는다. */
	private static final float[] TANK_YANK = {-0.092F, 0.068F, 0.098F, 27.0F, 13.5F, -24.0F};
	private static final float[] TANK_SETTLE = {-0.087F, 0.088F, 0.093F, 31.0F, 11.5F, -16.0F};
	private static final float[] TANK_WAIT = {-0.082F, 0.084F, 0.090F, 30.0F, 12.0F, -19.0F};
	private static final float[] TANK_MEET = {-0.088F, 0.070F, 0.094F, 28.5F, 11.5F, -21.0F};
	/** 무거운 통을 밀어 올리는 힘에 들린다 / 잠그는 손목에 반대쪽으로 돈다 / 당겨 보는 힘에 끌려 내려온다. */
	private static final float[] TANK_SEAT = {-0.088F, 0.122F, 0.086F, 37.0F, 10.0F, -11.0F};
	private static final float[] TANK_LOCKED = {-0.084F, 0.100F, 0.092F, 33.0F, 9.0F, -8.0F};
	private static final float[] TANK_TUG = {-0.088F, 0.074F, 0.095F, 29.0F, 11.0F, -16.0F};
	private static final Track TANK_GUN = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.095F, Ease.OUT, TANK_WORK), key(TANK_UNLOCK - 0.055F, Ease.SMOOTH, TANK_WORK),
			// 빼는 대목: 비틀어 풀고(끌려 돈다) -> 잡아채고(끌려 내려온다) -> 무거운 통이 빠져나가며 크게 튀어 오르고 -> 한 번 출렁여 가라앉는다
			key(TANK_UNLOCK, Ease.IN, TANK_WRING), key(TANK_OUT + 0.005F, Ease.IN, TANK_YANK), key(TANK_OUT + 0.055F, Ease.OUT, TANK_LIGHT),
			key(TANK_OUT + 0.115F, Ease.SMOOTH, TANK_SETTLE), key(0.43F, Ease.SMOOTH, TANK_WAIT),
			key(TANK_IN - 0.05F, Ease.SMOOTH, TANK_MEET), key(TANK_IN, Ease.IN, TANK_SEAT), key(TANK_IN + 0.045F, Ease.OUT, TANK_WORK),
			key(TANK_LOCK, Ease.IN, TANK_LOCKED), key(TANK_LOCK + 0.04F, Ease.OUT, TANK_WORK), key(0.795F, Ease.IN, TANK_TUG),
			key(0.83F, Ease.OUT, TANK_WORK), key(0.90F, Ease.SMOOTH, SCAR_READY), key(0.965F, Ease.OUT, SCAR_DRIVE),
			key(1.00F, Ease.SMOOTH, GUN_REST));
	/** 통이 자리에서 벗어난 정도 {x, y, z, 회전x, 통의 축 둘레로 돈 각도}. */
	private static final Track TANK_MAG = new Track(
			key(0.00F, Ease.SMOOTH, 0, 0, 0, 0, 0), key(TANK_UNLOCK - 0.05F, Ease.SMOOTH, 0, 0, 0, 0, 0),
			// 힘주어 비틀어 푼다: 물림이 풀리는 순간 조금 지나쳐 돌았다가 돌아오고, 풀린 통은 제 무게로 손에 툭 내려앉는다 (앞이 조금 처진다).
			// 그다음 잡아채 뺀다: 빠져나오며 앞쪽이 더 숙여진다
			key(TANK_UNLOCK - 0.006F, Ease.IN, 0, 0, 0, 0, TANK_TWIST * 1.12F),
			key(TANK_UNLOCK + 0.014F, Ease.OUT, 0, -0.9F, 0.1F, 3.0F, TANK_TWIST),
			key(TANK_OUT - 0.006F, Ease.SMOOTH, 0, -1.2F, 0.1F, 4.0F, TANK_TWIST),
			key(TANK_OUT + 0.03F, Ease.IN, 0, -5.8F, 0.5F, 7.0F, TANK_TWIST),
			// 손을 내리는 대목. 같은 빠르기로 곧게 내리기만 하면 밋밋하다. 통은 무겁다:
			//  - 빠져나온 통의 무게가 손에 실리는 순간 빠르기가 한 번 죽는다. 통은 왼쪽(쥔 손 쪽)으로 조금 밀려 나오며 앞이 푹 숙여진다
			//  - 거기서 무게에 끌려 점점 빨라지며 화면 밖으로 떨어진다. 떨어지면서 통이 손목을 따라 더 넘어가고 비틀림이 풀린다
			// 서는 곳은 없다 (느려질 뿐이다). 길은 완만하게 왼쪽으로 휘는 한 줄이다
			key(TANK_OUT + 0.062F, Ease.LINEAR, -2.6F, -11.2F, 1.3F, 21.0F, TANK_TWIST * 0.9F),
			key(TANK_OUT + 0.145F, Ease.GAIN, -7.0F, -42.0F, 8.0F, 44.0F, TANK_TWIST * 0.45F),
			// 새 통은 같은 길을 거슬러 한 동작으로 올라온다: 화면 밑에서 붙은 빠르기 그대로 자리 밑을 지나 밀려 올라간다.
			// (구간마다 멈췄다 다시 출발하면 끼우기 직전에 머뭇거리는 것처럼 보인다. 시각은 이어지는 구간의 빠르기가 비슷하게 잡았다)
			key(0.40F, Ease.SMOOTH, -7.0F, -42.0F, 8.0F, 30.0F, TANK_TWIST * 0.6F),
			key(TANK_IN - 0.055F, Ease.ACCEL, -2.6F, -16.0F, 2.2F, 9.0F, TANK_TWIST),
			key(TANK_IN - 0.029F, Ease.LINEAR, -0.5F, -8.4F, 0.8F, 2.0F, TANK_TWIST),
			key(TANK_IN - 0.016F, Ease.LINEAR, 0, -4.6F, 0.3F, 0, TANK_TWIST), key(TANK_IN, Ease.LINEAR, 0, 0.3F, 0, 0, TANK_TWIST),
			key(TANK_IN + 0.03F, Ease.OUT, 0, 0, 0, 0, TANK_TWIST), key(TANK_LOCK - 0.045F, Ease.SMOOTH, 0, 0, 0, 0, TANK_TWIST),
			key(TANK_LOCK, Ease.IN, 0, 0, 0, 0, 0), key(1.00F, Ease.SMOOTH, 0, 0, 0, 0, 0));
	/** 왼손이 통에 가 있는 정도 / 통을 쥐고 따라가는 정도 / 잠근 뒤 아래로 당겨 보는 높이 (px). */
	private static final Track TANK_HAND_TO = new Track(
			key(0.00F, 0), key(0.04F, 0), key(0.14F, Ease.OUT, 1), key(0.83F, 1), key(0.93F, 0), key(1.00F, 0));
	private static final Track TANK_HAND_FOLLOW = new Track(
			key(0.00F, 0), key(0.14F, 1), key(0.81F, 1), key(0.83F, 0), key(1.00F, 0));
	private static final Track TANK_HAND_TUG = new Track(
			key(0.00F, 0), key(0.765F, 0), key(0.795F, Ease.IN, -0.8F), key(0.825F, Ease.OUT, 0), key(1.00F, 0));

	private static boolean tank() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player != null && com.ballistic.gun.Flamethrower.is(player.getMainHandItem());
	}

	private static GunRefs.Hand tankLeftHand(GunRefs.Hand rest, float progress) {
		float to = TANK_HAND_TO.sample(progress);
		float follow = TANK_HAND_FOLLOW.sample(progress);
		float tug = TANK_HAND_TUG.sample(progress);
		TANK_MAG.sample(progress, mag);
		// 통을 돌릴 때 손목만 조금 따라 돈다 (팔 전체가 통을 따라 돌면 팔이 화면을 가로질러 휘둘린다)
		Vector3f center = new Vector3f(rest.center()).mul(1.0F - to)
				.add(TANK_HAND[0] * to, TANK_HAND[1] * to, TANK_HAND[2] * to)
				.add(mag[0] * follow, mag[1] * follow + tug, mag[2] * follow);
		Vector3f rotation = new Vector3f(rest.rotation()).mul(1.0F - to)
				.add(TANK_HAND[3] * to, TANK_HAND[4] * to, TANK_HAND[5] * to)
				.add(mag[3] * follow, 0.0F, mag[4] * follow * 0.3F);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/*
	 * ---- 펌프 샷건의 재장전 (GunRefs.pump). 숙달된 사수의 재장전이다: 총을 내리지 않고, 손이 총을 떠나 헤매지 않는다.
	 *  (빈 총이면 먼저) 약실 장전: 받치던 손으로 펌프를 세게 당겨 열고, 탄피 구멍이 위로 오게 총을 왼쪽으로 기울인다.
	 *             왼손이 셸 하나를 쥐고 총 위를 넘어와 구멍에 던져 넣고, 곧바로 펌프로 돌아가 밀어 닫는다. 이제 한 발은 쏠 수 있다.
	 *  여는 부분: 총을 얼굴 앞으로 당겨 총구를 들고 밑면의 장전구가 왼손 쪽을 보게 눕힌다. 왼손은 셸을 한 줌 쥐고 장전구 밑으로 온다.
	 *  한 발마다: 손은 장전구를 떠나지 않는다. 셸을 장전구에 얹고 엄지로 앞으로 죽 밀어 관 속에 넣은 뒤, 손만 조금 물려 다음 셸을 댄다.
	 *             밀어 넣을 때마다 총이 그 힘에 앞으로 조금 밀렸다 돌아온다. 박자는 고르다.
	 *  닫는 부분: 총을 바로 세워 어깨에 붙이고, 손이 펌프를 쥐면 앞으로 밀어 내며 겨눈다 (살짝 지나쳤다 멎는다).
	 * 트랙의 시각은 여는·닫는 부분은 초, 한 발을 넣는 부분은 0~1 이다. 손의 자리는 GunRefs.Pump 의 port / eject 에서 벗어난 양
	 * {x(왼쪽 -), y, z(앞 -)} (px).
	 */
	private static final float SG_OPEN_S = com.ballistic.gun.ReloadTiming.SHELL_OPEN;
	private static final float SG_CLOSE_S = com.ballistic.gun.ReloadTiming.SHELL_CLOSE;
	/** 빈 총의 약실 장전 (여는 부분의 맨 앞, 초): 전체 길이 / 펌프를 당기기 시작 / 다 열림 / 셸이 구멍에 들어감 / 펌프를 밀기 시작 / 닫힘. */
	private static final float SG_PORT_S = com.ballistic.gun.ReloadTiming.SHELL_PORT_EXTRA;
	private static final float SG_T_OPEN = com.ballistic.gun.ReloadTiming.SHELL_PORT_BACK;
	private static final float SG_T_OPENED = SG_T_OPEN + 0.13F;
	private static final float SG_T_DROP = com.ballistic.gun.ReloadTiming.SHELL_PORT_SEAT;
	private static final float SG_T_SHUT = com.ballistic.gun.ReloadTiming.SHELL_PORT_FORWARD;
	private static final float SG_T_SHUT_DONE = SG_T_SHUT + 0.12F;
	/** 한 발을 넣는 동작 안에서 (0~1): 셸이 손에 들려 보이기 시작 / 장전구에 닿음 (이때 장탄수가 는다) / 다 밀려 들어감. */
	private static final float SG_SHOW = 0.04F;
	private static final float SG_SEAT = com.ballistic.gun.ReloadTiming.SHELL_SEAT / com.ballistic.gun.ReloadTiming.SHELL_EACH;
	private static final float SG_IN = 0.80F;
	/** 장전구에서 관 속으로 밀려 들어가는 거리 {y, z} (px): 앞으로 가면서 총몸 속으로 올라가 사라진다. */
	private static final float SG_SLIDE_UP = 0.75F;
	private static final float SG_SLIDE_FORWARD = -2.8F;

	/**
	 * 장전구를 다루는 자세: 다른 총의 탄창을 갈 때처럼 총을 얼굴 앞으로 당겨 총구를 들고, 밑면이 왼손 쪽을 보게 눕힌다.
	 * (총을 뒤집듯 크게 눕혀 장전구를 눈 쪽으로 돌리는 자세는 쓰지 않는다: 셸을 넣는 팔이 눈앞을 지나 화면을 덮는다)
	 * / 셸을 밀어 넣는 힘에 들린다.
	 */
	private static final float[] SG_WORK = {-0.090F, 0.078F, 0.088F, 27.0F, 13.0F, -38.0F};
	private static final float[] SG_PUSH = {-0.090F, 0.088F, 0.080F, 29.5F, 12.5F, -35.5F};
	/** 약실 장전: 펌프를 당기는 힘에 끌린다 / 탄피 구멍이 위로 오게 왼쪽으로 기울인다 / 셸이 떨어져 든다 / 펌프를 밀 자세 / 닫히는 힘에 채인다. */
	private static final float[] SG_YANK = {-0.006F, -0.004F, 0.030F, 2.5F, 0.5F, 5.0F};
	private static final float[] SG_PORT = {-0.100F, 0.075F, 0.020F, 14.0F, 8.0F, 42.0F};
	private static final float[] SG_PORT_DROP = {-0.100F, 0.068F, 0.021F, 13.0F, 8.0F, 45.0F};
	private static final float[] SG_PORT_READY = {-0.070F, 0.050F, 0.025F, 10.0F, 6.0F, 22.0F};
	private static final float[] SG_PORT_SNAP = {-0.074F, 0.056F, 0.006F, 7.5F, 6.5F, 18.0F};
	private static final Track SG_GUN_OPEN = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.38F, Ease.OUT, SG_WORK), key(SG_OPEN_S, Ease.SMOOTH, SG_WORK));
	private static final Track SG_GUN_OPEN_EMPTY = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(SG_T_OPEN, Ease.SMOOTH, GUN_REST), key(SG_T_OPENED, Ease.OUT, SG_YANK),
			key(0.42F, Ease.SMOOTH, SG_PORT), key(0.58F, Ease.SMOOTH, SG_PORT), key(SG_T_DROP + 0.03F, Ease.IN, SG_PORT_DROP),
			key(SG_T_SHUT, Ease.SMOOTH, SG_PORT_READY), key(SG_T_SHUT_DONE, Ease.IN, SG_PORT_SNAP),
			key(SG_PORT_S, Ease.OUT, SG_PORT_READY), key(SG_PORT_S + 0.38F, Ease.SMOOTH, SG_WORK),
			key(SG_PORT_S + SG_OPEN_S, Ease.SMOOTH, SG_WORK));
	private static final Track SG_GUN_EACH = new Track(
			key(0.00F, Ease.SMOOTH, SG_WORK), key(0.46F, Ease.SMOOTH, SG_WORK), key(SG_SEAT + 0.12F, Ease.OUT, SG_PUSH),
			key(0.90F, Ease.SMOOTH, SG_WORK), key(1.00F, Ease.SMOOTH, SG_WORK));
	private static final Track SG_GUN_CLOSE = new Track(
			key(0.00F, Ease.SMOOTH, SG_WORK), key(0.06F, Ease.SMOOTH, SG_WORK), key(0.33F, Ease.SMOOTH, SCAR_READY),
			key(0.46F, Ease.OUT, SCAR_DRIVE), key(SG_CLOSE_S, Ease.SMOOTH, GUN_REST));
	/** 약실 장전 동안 펌프가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤). 여는 부분의 시각(초)으로 읽는다. */
	private static final Track SG_PUMP = new Track(
			key(0.00F, 0), key(SG_T_OPEN, 0), key(SG_T_OPENED, Ease.OUT, 1), key(SG_T_SHUT, 1), key(SG_T_SHUT_DONE, Ease.IN, 0),
			key(SG_PORT_S + SG_OPEN_S, 0));
	/** 왼손이 장전구 쪽에 가 있는 정도 (나머지는 펌프를 쥔 자리): 여는 부분 / 닫는 부분. 빈 총은 약실 장전이 끝난 뒤에 간다. */
	private static final Track SG_TO_PORT_OPEN = new Track(key(0.00F, 0), key(0.06F, 0), key(0.42F, Ease.OUT, 1), key(SG_OPEN_S, 1));
	private static final Track SG_TO_PORT_OPEN_EMPTY = new Track(
			key(0.00F, 0), key(SG_T_SHUT_DONE + 0.04F, 0), key(SG_PORT_S + 0.42F, Ease.SMOOTH, 1), key(SG_PORT_S + SG_OPEN_S, 1));
	private static final Track SG_TO_PORT_CLOSE = new Track(key(0.00F, 1), key(0.05F, 1), key(0.36F, Ease.SMOOTH, 0), key(SG_CLOSE_S, 0));
	/** 왼손이 탄피 구멍 쪽에 가 있는 정도 (약실 장전): 펌프를 다 당긴 뒤 떠나서, 셸을 넣고 곧바로 펌프로 돌아간다. */
	private static final Track SG_TO_EJECT = new Track(
			key(0.00F, 0), key(SG_T_OPENED + 0.02F, 0), key(0.36F, Ease.SMOOTH, 1), key(SG_T_DROP + 0.04F, 1),
			key(SG_T_SHUT - 0.02F, Ease.SMOOTH, 0), key(SG_PORT_S + SG_OPEN_S, 0));
	/** 탄피 구멍으로 가는 손: 셸을 꺼내며 아래를 돌아 / 구멍 위에 와서 / 던져 넣고 / 살짝 든다. eject 자리에서 벗어난 양. */
	private static final Track SG_HAND_EJECT = new Track(
			key(0.00F, Ease.SMOOTH, -3.0F, -9.0F, 4.0F), key(0.34F, Ease.SMOOTH, -3.0F, -9.0F, 4.0F), key(0.54F, Ease.OUT, 0.0F, 1.4F, 0.6F),
			key(SG_T_DROP, Ease.IN, 0.0F, 0.0F, 0.0F), key(SG_T_DROP + 0.06F, Ease.OUT, 0.0F, 0.9F, 0.4F),
			key(SG_PORT_S + SG_OPEN_S, Ease.SMOOTH, 0.0F, 0.9F, 0.4F));
	/** 탄피 구멍에 든 손의 방향 (총 위를 넘어와 손끝이 구멍을 향해 숙는다) / 장전구에 든 손의 방향 (밑에서 올라와 댄다). */
	private static final float[] SG_EJECT_TURN = {-30.0F, -40.0F, 0.0F};
	private static final float[] SG_PORT_TURN = {68.0F, -24.0F, 0.0F};
	/** 셸을 쥐어 오는 자리 (화면 아래) / 장전구 바로 뒤에 셸을 댄 자리 / 장전구에 얹은 자리 / 엄지로 밀어 넣은 자리 / 다음 셸을 대려고 물린 자리. */
	private static final float[] SG_LOW = {-3.5F, -12.0F, 5.0F};
	private static final float[] SG_ALIGN = {-0.3F, -2.3F, 1.7F};
	private static final float[] SG_AT_PORT = {0.0F, 0.0F, 0.0F};
	private static final float[] SG_THUMBED = {0.0F, 0.45F, -1.5F};
	private static final float[] SG_HOLD = {-0.9F, -3.4F, 2.6F};
	private static final Track SG_HAND_FIRST = new Track(
			key(0.00F, Ease.SMOOTH, SG_LOW), key(0.38F, Ease.OUT, SG_ALIGN), key(SG_SEAT, Ease.SMOOTH, SG_AT_PORT),
			key(SG_IN, Ease.OUT, SG_THUMBED), key(1.00F, Ease.SMOOTH, SG_HOLD));
	private static final Track SG_HAND_EACH = new Track(
			key(0.00F, Ease.SMOOTH, SG_HOLD), key(0.14F, Ease.SMOOTH, SG_HOLD), key(0.38F, Ease.SMOOTH, SG_ALIGN),
			key(SG_SEAT, Ease.SMOOTH, SG_AT_PORT), key(SG_IN, Ease.OUT, SG_THUMBED), key(1.00F, Ease.SMOOTH, SG_HOLD));
	private static final float[] sgHand = new float[3];

	/** 지금 든 총의 펌프 (펌프 샷건일 때만; 볼트액션은 bolt() 가 돌려준다). */
	private static GunRefs.Pump pump() {
		GunRefs.Pump pump = anyPump();
		return pump == null || pump.bolt() != null ? null : pump;
	}

	/** 지금 든 총의 노리쇠 (탄을 위에서 넣는 볼트액션일 때만; 탄창을 가는 볼트액션은 magBolt() 가 돌려준다). */
	private static GunRefs.Pump bolt() {
		GunRefs.Pump pump = anyPump();
		return pump == null || pump.bolt() == null || !perRound() ? null : pump;
	}

	/**
	 * 탄창을 가는 볼트액션 (AWM) 의 노리쇠. 재장전은 탄창을 가는 총의 것을 그대로 쓴다 (SCAR 의 동작).
	 * 빈 총이었으면 약실이 비어 있으므로, 탄창을 다 간 뒤에 쏜 뒤와 똑같은 노리쇠 조작을 한 번 한다
	 * (ReloadTiming 의 MAG_BOLT_*; 탄창을 다루는 빠르기는 두 경우가 같고 그만큼 더 오래 걸린다).
	 */
	private static GunRefs.Pump magBolt() {
		GunRefs.Pump pump = anyPump();
		return pump == null || pump.bolt() == null || perRound() ? null : pump;
	}

	private static boolean perRound() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player != null && com.ballistic.gun.ReloadTiming.perRound(player.getMainHandItem().getItem());
	}

	/** 탄창을 가는 볼트액션의 빈 총 재장전 중인가. */
	private static boolean magBoltEmpty() {
		return AmmoState.reloadFromEmpty() && magBolt() != null;
	}

	/** 탄창을 가는 볼트액션: 탄창을 다루는 트랙을 읽을 자리 (빈 총 재장전은 더 길다; 그 비율만큼 늘려 읽고 끝에서 멈춘다). */
	private static float magBoltPhase(float progress) {
		return magBoltEmpty() ? Math.min(progress / com.ballistic.gun.ReloadTiming.MAG_BOLT_SCALE, 1.0F) : progress;
	}

	/** 탄창을 가는 볼트액션의 빈 총 재장전에서, 끝의 노리쇠 조작이 "쏜 뒤 몇 밀리초" 에 해당하는가. 그 밖에는 음수. */
	private static float magBoltMs(GunRefs.Pump pump) {
		float progress = AmmoState.reloadProgress();
		if (progress < 0.0F || !AmmoState.reloadFromEmpty()) {
			return -1.0F;
		}
		return (progress * AmmoState.reloadSeconds() - com.ballistic.gun.ReloadTiming.MAG_BOLT_CYCLE) * 1000.0F + pump.delayMs();
	}

	private static GunRefs.Pump anyPump() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? null : GunRefs.get(player.getMainHandItem()).map(GunRefs::pump).orElse(null);
	}

	/*
	 * ---- 볼트액션의 재장전 (GunRefs.Pump 의 bolt). 짜임과 길이는 ReloadTiming 의 BOLT_* 를 따른다.
	 *  오른손이 노리쇠 손잡이를 올려 뒤로 당겨 연다. 총을 조금 당겨 와 트인 윗면이 눈 쪽을 보게 기울인다.
	 *  빈 총: 왼손이 다섯 발 묶음을 쥐고 총몸 왼쪽으로 올라와 뒤 다리의 홈에 꽂고, 엄지로 탄을 눌러 탄창 속에 밀어 넣는다.
	 *  탄이 남은 총: 왼손이 탄을 하나씩 가져와 트인 윗면에 얹고 눌러 넣는다 (모자란 만큼).
	 *  왼손이 앞덮개로 돌아가는 동안 총을 바로 세우고, 노리쇠를 밀어 닫고 손잡이를 내린다. 오른손이 손목으로 돌아가며 다시 겨눈다.
	 * 아래 트랙의 시각은 묶음 장전을 처음부터 잰 초다. 한 발씩 넣는 재장전은 여는 부분과 닫는 부분에서 같은 트랙을 읽고 (karTime),
	 * 그 사이의 한 발마다는 KAR_*_EACH (0~1) 를 읽는다.
	 */
	private static final float KAR_S = com.ballistic.gun.ReloadTiming.BOLT_TICKS / 20.0F;
	private static final float KAR_LOAD = com.ballistic.gun.ReloadTiming.BOLT_ROUNDS_OPEN;
	private static final float KAR_BULK = com.ballistic.gun.ReloadTiming.BOLT_BULK;
	private static final float KAR_OPEN = com.ballistic.gun.ReloadTiming.BOLT_OPEN;
	private static final float KAR_OPENED = KAR_OPEN + 0.20F;
	private static final float KAR_CLIP = com.ballistic.gun.ReloadTiming.BOLT_CLIP;
	private static final float KAR_SEAT = com.ballistic.gun.ReloadTiming.BOLT_SEAT;
	private static final float KAR_SHUT = com.ballistic.gun.ReloadTiming.BOLT_SHUT;
	private static final float KAR_SHUT_DONE = com.ballistic.gun.ReloadTiming.BOLT_CLOSED;
	/** 한 발을 넣는 동작 안에서 (0~1): 탄이 손에 들려 보이기 시작 / 트인 윗면에 얹힘 (이때 장탄수가 는다) / 다 눌려 들어감. */
	private static final float KAR_EACH_SHOW = 0.08F;
	private static final float KAR_EACH_SEAT = com.ballistic.gun.ReloadTiming.BOLT_EACH_SEAT / com.ballistic.gun.ReloadTiming.BOLT_EACH;
	private static final float KAR_EACH_IN = 0.84F;
	/** 총 자세: 노리쇠를 당기는 힘에 끌린다 / 트인 윗면을 눈 쪽으로 기울여 든다 / 탄을 누르는 힘에 눌린다 / 닫을 자세 / 닫히는 힘에 채인다. */
	private static final float[] KAR_YANK = {-0.006F, -0.004F, 0.030F, 2.5F, 0.5F, 5.0F};
	private static final float[] KAR_WORK = {-0.070F, 0.050F, 0.060F, 13.0F, 16.0F, 12.0F};
	private static final float[] KAR_PRESS = {-0.070F, 0.040F, 0.061F, 11.5F, 16.0F, 13.5F};
	private static final float[] KAR_READY = {-0.040F, 0.022F, 0.030F, 5.0F, 4.0F, 10.0F};
	private static final float[] KAR_SNAP = {-0.042F, 0.026F, 0.012F, 3.0F, 4.5F, 7.0F};
	private static final Track KAR_GUN = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(KAR_OPEN, Ease.SMOOTH, GUN_REST), key(KAR_OPENED, Ease.OUT, KAR_YANK),
			key(0.82F, Ease.SMOOTH, KAR_WORK), key(KAR_CLIP + 0.04F, Ease.SMOOTH, KAR_WORK), key(KAR_SEAT + 0.04F, Ease.OUT, KAR_PRESS),
			key(1.52F, Ease.SMOOTH, KAR_WORK), key(1.80F, Ease.SMOOTH, KAR_READY), key(KAR_SHUT, Ease.SMOOTH, KAR_READY),
			key(KAR_SHUT_DONE, Ease.IN, KAR_SNAP), key(KAR_SHUT_DONE + 0.14F, Ease.OUT, KAR_READY), key(KAR_S, Ease.SMOOTH, GUN_REST));
	/** 노리쇠가 당겨진 정도 (0 = 닫힘, 1 = 끝까지 뒤) / 오른손이 손잡이에 가 있는 정도. */
	private static final Track KAR_BOLT = new Track(
			key(0.00F, 0), key(KAR_OPEN, 0), key(KAR_OPENED, Ease.OUT, 1), key(KAR_SHUT, 1), key(KAR_SHUT_DONE, Ease.IN, 0), key(KAR_S, 0));
	private static final Track KAR_REACH = new Track(
			key(0.00F, 0), key(KAR_OPEN - 0.02F, Ease.SMOOTH, 1), key(KAR_SHUT_DONE + 0.04F, 1), key(KAR_SHUT_DONE + 0.30F, Ease.SMOOTH, 0),
			key(KAR_S, 0));
	/** 왼손이 탄 묶음을 다루러 가 있는 정도 (나머지는 앞덮개를 받친 자리). */
	private static final Track KAR_TO_CLIP = new Track(
			key(0.00F, 0), key(KAR_OPENED + 0.02F, 0), key(0.70F, Ease.SMOOTH, 1), key(1.54F, 1), key(1.84F, Ease.SMOOTH, 0), key(KAR_S, 0));
	/** 묶음을 쥔 손: 꺼내며 아래를 돌아 / 총 위에 와서 / 홈에 꽂고 / 엄지로 눌러 넣고 / 뗀다. 꽂는 순간의 자리에서 벗어난 양. */
	private static final float KAR_SINK = -1.75F;
	private static final Track KAR_HAND = new Track(
			key(0.00F, Ease.SMOOTH, -3.0F, -9.0F, 4.0F), key(0.72F, Ease.SMOOTH, -3.0F, -9.0F, 4.0F), key(KAR_CLIP - 0.10F, Ease.OUT, -0.4F, 1.4F, 0.5F),
			key(KAR_CLIP, Ease.IN, 0.0F, 0.0F, 0.0F), key(KAR_CLIP + 0.06F, Ease.SMOOTH, 0.0F, 0.0F, 0.0F),
			key(KAR_SEAT + 0.08F, Ease.OUT, 0.0F, KAR_SINK, 0.0F), key(1.54F, Ease.SMOOTH, -1.0F, 0.3F, 0.6F), key(KAR_S, Ease.SMOOTH, -1.0F, 0.3F, 0.6F));
	/** 묶음을 다루는 손의 방향: 총몸 왼쪽에서 손바닥이 총을 보고 올라온다 (팔이 총 위를 넘어오면 총을 다 가린다). */
	private static final float[] KAR_CLIP_TURN = {60.0F, -34.0F, 0.0F};
	/** 한 발씩 넣을 때: 총은 탄을 누르는 힘에 눌렸다 돌아온다 / 손은 탄을 가져와 얹고, 눌러 넣고, 다음 탄을 가지러 내려간다. */
	private static final Track KAR_GUN_EACH = new Track(
			key(0.00F, Ease.SMOOTH, KAR_WORK), key(KAR_EACH_SEAT, Ease.SMOOTH, KAR_WORK), key(KAR_EACH_SEAT + 0.16F, Ease.OUT, KAR_PRESS),
			key(0.95F, Ease.SMOOTH, KAR_WORK), key(1.00F, Ease.SMOOTH, KAR_WORK));
	private static final float[] KAR_LOW = {-3.0F, -9.0F, 4.0F};
	private static final float[] KAR_NEXT = {-2.6F, -7.0F, 3.4F};
	private static final Track KAR_HAND_FIRST = new Track(
			key(0.00F, Ease.SMOOTH, KAR_LOW), key(KAR_EACH_SEAT - 0.16F, Ease.OUT, -0.4F, 1.2F, 0.5F), key(KAR_EACH_SEAT, Ease.IN, 0.0F, 0.0F, 0.0F),
			key(KAR_EACH_IN, Ease.OUT, 0.0F, KAR_SINK, 0.0F), key(1.00F, Ease.SMOOTH, KAR_NEXT));
	private static final Track KAR_HAND_EACH = new Track(
			key(0.00F, Ease.SMOOTH, KAR_NEXT), key(0.10F, Ease.SMOOTH, KAR_NEXT), key(KAR_EACH_SEAT - 0.16F, Ease.OUT, -0.4F, 1.2F, 0.5F),
			key(KAR_EACH_SEAT, Ease.IN, 0.0F, 0.0F, 0.0F), key(KAR_EACH_IN, Ease.OUT, 0.0F, KAR_SINK, 0.0F), key(1.00F, Ease.SMOOTH, KAR_NEXT));
	private static final float[] karHand = new float[3];

	/**
	 * 볼트액션 재장전의 지금 시각을 묶음 장전의 시각(초)으로. 한 발씩 넣는 중이면 -1 (그때는 revPhase[1] 이 그 한 발의 0~1 이다).
	 * 부르고 나면 revPhase 가 채워져 있다.
	 */
	private static float karTime(float progress) {
		revPhase(progress, revPhase);
		if (revPhase[0] == 0) {
			return revPhase[1];
		}
		if (revPhase[0] == 2) {
			return KAR_LOAD + KAR_BULK + revPhase[1];
		}
		return AmmoState.reloadBulk() ? KAR_LOAD + revPhase[1] * KAR_BULK : -1.0F;
	}

	/** 볼트액션 재장전 중 오른손이 노리쇠 손잡이에 가 있는 정도. 그 밖에는 0. */
	public static float boltReach() {
		float progress = AmmoState.reloadProgress();
		GunRefs.Pump magBolt = progress < 0.0F ? null : magBolt();
		if (magBolt != null) {
			float ms = magBoltMs(magBolt);
			return ms < 0.0F ? 0.0F : GunAnim.boltReachAt(magBolt, ms);
		}
		if (progress < 0.0F || bolt() == null) {
			return 0.0F;
		}
		float t = karTime(progress);
		return t < 0.0F ? 1.0F : KAR_REACH.sample(t);
	}

	/** 한 발씩 넣는 탄의 레이어: 손에 들려 와서 트인 윗면에 얹히고, 눌려서 탄창 속으로 내려가 사라진다. 그 밖에는 숨긴다. */
	public static void single(Matrix4f matrix, boolean live) {
		GunRefs.Pump bolt = bolt();
		if (bolt == null) {
			matrix.identity();
			return;
		}
		Vector3f at = bolt.shell();
		float progress = live ? AmmoState.reloadProgress() : -1.0F;
		if (progress >= 0.0F && karTime(progress) < 0.0F && revPhase[1] >= KAR_EACH_SHOW && revPhase[1] < KAR_EACH_IN) {
			(revPhase[2] < 0.5F ? KAR_HAND_FIRST : KAR_HAND_EACH).sample(revPhase[1], karHand);
			matrix.translation(karHand[0] * PX, karHand[1] * PX, karHand[2] * PX);
		} else {
			matrix.translation(at.x() * PX, at.y() * PX, at.z() * PX).scale(0.001F).translate(-at.x() * PX, -at.y() * PX, -at.z() * PX);
		}
	}

	private static GunRefs.Hand boltLeftHand(GunRefs.Hand rest, float progress, GunRefs.Pump bolt) {
		float seconds = karTime(progress);
		float toClip = seconds < 0.0F ? 1.0F : KAR_TO_CLIP.sample(seconds);
		if (seconds < 0.0F) {
			(revPhase[2] < 0.5F ? KAR_HAND_FIRST : KAR_HAND_EACH).sample(revPhase[1], karHand);
		} else if (AmmoState.reloadBulk()) {
			KAR_HAND.sample(seconds, karHand);
		} else {
			// 한 발씩 넣는 재장전의 여는 부분과 닫는 부분: 탄을 가지러 내려가 있다 / 마지막 탄을 넣고 내린 자리에서 돌아간다
			System.arraycopy(revPhase[0] == 0 ? KAR_LOW : KAR_NEXT, 0, karHand, 0, 3);
		}
		Vector3f at = bolt.eject();
		Vector3f center = new Vector3f(rest.center()).mul(1.0F - toClip)
				.add((at.x() + karHand[0]) * toClip, (at.y() + karHand[1]) * toClip, (at.z() + karHand[2]) * toClip);
		Vector3f rotation = new Vector3f(rest.rotation()).mul(1.0F - toClip)
				.add(KAR_CLIP_TURN[0] * toClip, KAR_CLIP_TURN[1] * toClip, KAR_CLIP_TURN[2] * toClip);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/** 빈 총 재장전의 약실 장전 동안 펌프가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤). 그 밖에는 0. */
	public static float pumpPulled() {
		float progress = AmmoState.reloadProgress();
		GunRefs.Pump magBolt = progress < 0.0F ? null : magBolt();
		if (magBolt != null) {
			float ms = magBoltMs(magBolt);
			return ms < 0.0F ? 0.0F : magBolt.pulled(ms);
		}
		if (progress >= 0.0F && bolt() != null) {
			float t = karTime(progress);
			return t < 0.0F ? 1.0F : KAR_BOLT.sample(t);
		}
		if (progress < 0.0F || !AmmoState.reloadFromEmpty() || pump() == null) {
			return 0.0F;
		}
		revPhase(progress, revPhase);
		return revPhase[0] == 0 ? SG_PUMP.sample(revPhase[1]) : 0.0F;
	}

	/** 셸의 레이어: 재장전 중 지금 넣고 있는 한 발. 손에 들려 와서 들어간다. 그 밖에는 숨긴다. */
	public static void shell(Matrix4f matrix, boolean live) {
		GunRefs.Pump bolt = bolt();
		if (bolt != null) {
			// 탄 묶음: 손에 들려 와서 홈에 꽂히고, 눌려서 탄창 속으로 내려가 사라진다
			Vector3f at = bolt.shell();
			float seconds = live && AmmoState.reloadProgress() >= 0.0F && AmmoState.reloadBulk() ? karTime(AmmoState.reloadProgress()) : -1.0F;
			if (seconds >= 0.74F && seconds < KAR_SEAT + 0.08F) {
				KAR_HAND.sample(seconds, karHand);
				matrix.translation(karHand[0] * PX, karHand[1] * PX, karHand[2] * PX);
			} else {
				matrix.translation(at.x() * PX, at.y() * PX, at.z() * PX).scale(0.001F).translate(-at.x() * PX, -at.y() * PX, -at.z() * PX);
			}
			return;
		}
		GunRefs.Pump pump = pump();
		if (pump == null) {
			matrix.identity();
			return;
		}
		Vector3f at = pump.shell();
		float progress = AmmoState.reloadProgress();
		if (live && progress >= 0.0F) {
			revPhase(progress, revPhase);
			float u = revPhase[1];
			if (revPhase[0] == 1 && u >= SG_SHOW && u < SG_IN) {
				if (u < SG_SEAT) {
					// 손에 들려 온다: 손이 장전구에 닿을 때의 자리에서 벗어난 만큼 떨어져 있다
					(revPhase[2] < 0.5F ? SG_HAND_FIRST : SG_HAND_EACH).sample(u, sgHand);
				} else {
					// 엄지에 밀려 관 속으로: 앞으로 가면서 총몸 속으로 올라가 사라진다
					float slide = Ease.OUT.apply((u - SG_SEAT) / (SG_IN - SG_SEAT));
					sgHand[0] = 0.0F;
					sgHand[1] = SG_SLIDE_UP * slide;
					sgHand[2] = SG_SLIDE_FORWARD * slide;
				}
				matrix.translation(sgHand[0] * PX, sgHand[1] * PX, sgHand[2] * PX);
				return;
			}
			if (revPhase[0] == 0 && AmmoState.reloadFromEmpty() && u >= 0.40F && u < SG_T_SHUT_DONE) {
				// 약실 장전: 손에 들려 탄피 구멍 위로 와서 떨어져 들고, 펌프를 밀면 노리쇠에 밀려 약실로 들어간다
				Vector3f in = pump.ejectShell();
				if (u < SG_T_DROP) {
					SG_HAND_EJECT.sample(u, sgHand);
				} else {
					sgHand[0] = 0.0F;
					sgHand[1] = 0.0F;
					sgHand[2] = -pump.travel() * (1.0F - SG_PUMP.sample(u));
				}
				matrix.translation((in.x() - at.x() + sgHand[0]) * PX, (in.y() - at.y() + sgHand[1]) * PX, (in.z() - at.z() + sgHand[2]) * PX);
				return;
			}
		}
		matrix.translation(at.x() * PX, at.y() * PX, at.z() * PX).scale(0.001F).translate(-at.x() * PX, -at.y() * PX, -at.z() * PX);
	}

	private static GunRefs.Hand shellLeftHand(GunRefs.Hand rest, float progress, GunRefs.Pump pump) {
		revPhase(progress, revPhase);
		boolean empty = AmmoState.reloadFromEmpty();
		float toPort = revPhase[0] == 0 ? (empty ? SG_TO_PORT_OPEN_EMPTY : SG_TO_PORT_OPEN).sample(revPhase[1])
				: revPhase[0] == 1 ? 1.0F : SG_TO_PORT_CLOSE.sample(revPhase[1]);
		float toEject = revPhase[0] == 0 && empty ? SG_TO_EJECT.sample(revPhase[1]) : 0.0F;
		float toRest = Math.max(0.0F, 1.0F - toPort - toEject);
		if (revPhase[0] == 1) {
			(revPhase[2] < 0.5F ? SG_HAND_FIRST : SG_HAND_EACH).sample(revPhase[1], revHand);
		} else {
			System.arraycopy(revPhase[0] == 0 ? SG_LOW : SG_HOLD, 0, revHand, 0, 3);
		}
		SG_HAND_EJECT.sample(revPhase[0] == 0 ? revPhase[1] : 0.0F, sgHand);
		Vector3f port = pump.port();
		Vector3f eject = pump.eject();
		Vector3f center = new Vector3f(rest.center()).mul(toRest)
				.add((port.x() + revHand[0]) * toPort, (port.y() + revHand[1]) * toPort, (port.z() + revHand[2]) * toPort)
				.add((eject.x() + sgHand[0]) * toEject, (eject.y() + sgHand[1]) * toEject, (eject.z() + sgHand[2]) * toEject);
		Vector3f rotation = new Vector3f(rest.rotation()).mul(toRest)
				.add(SG_PORT_TURN[0] * toPort, SG_PORT_TURN[1] * toPort, SG_PORT_TURN[2] * toPort)
				.add(SG_EJECT_TURN[0] * toEject, SG_EJECT_TURN[1] * toEject, SG_EJECT_TURN[2] * toEject);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/*
	 * ---- 꺾는 총의 재장전 (GunRefs.breakAction; 더블배럴 샷건). 길이는 언제나 같다 (ReloadTiming 의 BREAK_*). 시각은 모두 초다.
	 *  총을 얼굴 앞으로 당겨 와 조금 눕힌다. 여는 레버를 밀면 총열이 제 무게로 꺾여 떨어지고(받치던 왼손이 같이 내려간다),
	 *  쏜 셸이 약실에서 튀어나와 뒤로 날아간다. 쏘지 않은 셸은 그대로 남는다.
	 *  왼손이 앞덮개를 놓고 새 셸을 쥐고 올라와, 약실 바로 뒤에 대고 약실의 축을 따라 곧게 밀어 넣는다 (두 발이면 둘을 나란히 쥐고 한 번에).
	 *  왼손이 앞덮개로 돌아가 총열을 올려 닫는다. 닫히는 힘에 총이 들렸다가, 앞으로 밀어 내며 다시 겨눈다.
	 */
	private static final float DB_S = com.ballistic.gun.ReloadTiming.BREAK_TICKS / 20.0F;
	private static final float DB_OPEN = com.ballistic.gun.ReloadTiming.BREAK_OPEN;
	private static final float DB_EJECT = com.ballistic.gun.ReloadTiming.BREAK_EJECT;
	private static final float DB_SEAT = com.ballistic.gun.ReloadTiming.BREAK_SEAT;
	private static final float DB_CLOSE = com.ballistic.gun.ReloadTiming.BREAK_CLOSE;
	private static final float DB_SHUT = com.ballistic.gun.ReloadTiming.BREAK_SHUT;
	/** 새 셸이 손에 들려 보이기 시작하는 시각 / 튀어나온 셸이 보이는 시간. */
	private static final float DB_SHOW = 0.98F;
	private static final float DB_FLY = 0.42F;

	/*
	 * 총 자세. 약실이 화면 가운데쯤에서 눈을 향해 열리도록, 총을 얼굴 앞으로 높이 들고 총구를 든다 (그래야 꺾인 총열이 수평쯤이 되고
	 * 약실의 입이 위·뒤를 본다). 총을 옆으로 돌려 옆면을 보이게 하지는 않는다 (그렇게 해 봤는데 더 나빴다). 움직임은 손목으로 채는 동작 둘이 뼈대다:
	 *  - 열기: 손목을 아래로 채서 총열을 떨어뜨린다 (FLICK). 총열이 끝에 턱 걸리면 그 반동으로 총이 튀어 오른다 (CATCH).
	 *  - 닫기: 살짝 내렸다가 (WIND) 위로 채 올려 탁 닫는다 (SNAP). 그 힘 그대로 앞으로 밀어 내며 겨눈다.
	 * 그 사이에는 가만히 든 채로 셸을 넣는다 (셸이 들어갈 때 그 힘에 조금 눌린다: PUSH).
	 */
	private static final float[] DB_WORK = {-0.115F, 0.095F, 0.055F, 20.0F, 9.0F, -13.0F};
	private static final float[] DB_FLICK = {-0.115F, 0.076F, 0.060F, 12.5F, 9.0F, -15.0F};
	private static final float[] DB_CATCH = {-0.115F, 0.104F, 0.052F, 23.5F, 9.0F, -12.0F};
	private static final float[] DB_PUSH = {-0.115F, 0.087F, 0.046F, 18.0F, 9.0F, -13.5F};
	private static final float[] DB_WIND = {-0.110F, 0.084F, 0.058F, 16.5F, 9.0F, -14.0F};
	private static final float[] DB_SNAP = {-0.090F, 0.116F, 0.050F, 27.0F, 8.0F, -9.0F};
	private static final Track DB_GUN = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.26F, Ease.OUT, DB_WORK), key(DB_OPEN, Ease.SMOOTH, DB_WORK),
			key(0.44F, Ease.IN, DB_FLICK), key(0.58F, Ease.OUT, DB_CATCH), key(0.76F, Ease.SMOOTH, DB_WORK),
			key(1.30F, Ease.SMOOTH, DB_WORK), key(DB_SEAT + 0.04F, Ease.IN, DB_PUSH), key(1.64F, Ease.OUT, DB_WORK),
			key(1.92F, Ease.SMOOTH, DB_WIND), key(DB_SHUT + 0.02F, Ease.IN, DB_SNAP), key(2.26F, Ease.SMOOTH, SCAR_READY),
			key(2.44F, Ease.OUT, SCAR_DRIVE), key(DB_S, Ease.SMOOTH, GUN_REST));
	/**
	 * 총열이 꺾인 정도 (0 = 닫힘, 1 = 다 열림): 채인 힘과 제 무게로 떨어져 끝에 턱 걸리고, 한 번 되튀었다 내려앉는다.
	 * 닫을 때는 올려 쳐서 탁 닫는다.
	 */
	private static final Track DB_BARRELS = new Track(
			key(0.00F, 0), key(DB_OPEN, 0), key(DB_EJECT, Ease.IN, 1), key(0.57F, Ease.OUT, 0.9F), key(0.66F, Ease.IN, 1),
			key(DB_CLOSE, 1), key(DB_SHUT, Ease.IN, 0), key(DB_S, 0));
	/** 왼손이 약실 쪽에 가 있는 정도 (나머지는 앞덮개를 쥔 자리). 총열이 내려앉은 뒤에 앞덮개를 놓는다. */
	private static final Track DB_TO_BREECH = new Track(
			key(0.00F, 0), key(0.64F, 0), key(0.90F, Ease.SMOOTH, 1), key(1.58F, 1), key(1.90F, Ease.SMOOTH, 0), key(DB_S, 0));
	/**
	 * 약실로 가는 손: 셸을 쥐어 오는 자리 (화면 아래) -> 열린 약실의 왼쪽 아래 -> 밀어 넣으며 조금 올려 민다 -> 조금 물린다.
	 * GunRefs.Break.hand 에서 벗어난 양 {x(왼쪽 -), y, z(뒤 +)} (px). 총의 좌표 그대로다: 손은 총몸의 왼쪽 옆을 타고 밑에서 올라와
	 * 약실보다 낮은 데서 멎는다 (손을 약실의 축 위, 총몸 위쪽으로 올리면 눈앞이라 팔이 화면을 덮고 약실을 가린다).
	 */
	private static final Track DB_HAND = new Track(
			key(0.00F, Ease.SMOOTH, -1.5F, -11.0F, 4.0F), key(0.94F, Ease.SMOOTH, -1.5F, -11.0F, 4.0F),
			key(1.26F, Ease.OUT, 0.0F, 0.0F, 0.6F), key(DB_SEAT, Ease.IN, 0.2F, 0.9F, -0.5F),
			key(1.58F, Ease.OUT, 0.0F, -0.4F, 0.6F), key(DB_S, Ease.SMOOTH, 0.0F, -0.4F, 0.6F));
	/**
	 * 손에 들려 오는 셸: 약실에서 벗어난 양 (px). 총열과 같이 꺾인 좌표라서 z 가 곧 약실의 축이다:
	 * 왼쪽 아래에서 올라와 약실 바로 뒤의 축 위에 놓이고, 거기서 축을 따라 곧게 들어간다.
	 */
	private static final Track DB_SHELL = new Track(
			key(0.00F, Ease.SMOOTH, -2.5F, -9.0F, 5.0F), key(DB_SHOW, Ease.SMOOTH, -2.5F, -9.0F, 5.0F),
			key(1.26F, Ease.OUT, 0.0F, 0.0F, 2.8F), key(DB_SEAT, Ease.IN, 0.0F, 0.0F, 0.0F), key(DB_S, Ease.SMOOTH, 0.0F, 0.0F, 0.0F));
	private static final float[] dbHand = new float[3];

	private static GunRefs.Break breakRefs() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? null : GunRefs.get(player.getMainHandItem()).map(GunRefs::breakAction).orElse(null);
	}

	/** 총열이 꺾인 각도 (라디안; 총구가 내려가는 쪽이 -). 재장전 중이 아니면 0. */
	private static float breakAngle(GunRefs.Break refs) {
		float progress = AmmoState.reloadProgress();
		return progress < 0.0F ? 0.0F : (float) Math.toRadians(-refs.open() * DB_BARRELS.sample(progress * DB_S));
	}

	/** 경첩을 축으로 꺾는 변환. */
	private static Matrix4f hinge(Matrix4f matrix, GunRefs.Break refs, float angle) {
		return matrix.translation(0.0F, refs.hinge().y() * PX, refs.hinge().z() * PX).rotateX(angle)
				.translate(0.0F, -refs.hinge().y() * PX, -refs.hinge().z() * PX);
	}

	/** 총열 뭉치 레이어의 변환. */
	public static void barrels(Matrix4f matrix, boolean live) {
		GunRefs.Break refs = breakRefs();
		if (refs == null || !live) {
			matrix.identity();
			return;
		}
		hinge(matrix, refs, breakAngle(refs));
	}

	/**
	 * 약실에 든 셸의 레이어 (0 = 오른쪽: 먼저 쏜다, 1 = 왼쪽). 평소에는 약실 속에 있어 보이지 않고 총열과 같이 움직인다.
	 * 재장전: 쏜 셸은 총열이 열리면 튀어나와 뒤로 날아가고, 그 자리에 새 셸이 손에 들려 와 들어간다. 쏘지 않은 셸은 그대로 있다.
	 */
	public static void chamber(Matrix4f matrix, int index, boolean live) {
		GunRefs.Break refs = breakRefs();
		float progress = AmmoState.reloadProgress();
		if (refs == null || !live || progress < 0.0F) {
			matrix.identity();
			return;
		}
		float seconds = progress * DB_S;
		hinge(matrix, refs, breakAngle(refs));
		int spent = 2 - Math.clamp(AmmoState.reloadStartLoaded(), 0, 2);       // 쏜 셸의 수: 오른쪽부터
		if (index >= spent || seconds < DB_EJECT) {
			return;
		}
		Vector3f breech = refs.breech();
		float side = index == 0 ? 1.0F : -1.0F;
		float flight = seconds - DB_EJECT;
		if (flight < DB_FLY) {
			// 튀어나온 셸: 약실의 축을 따라 뒤로 튀어나와 조금 벌어지며 돌면서 떨어진다
			matrix.translate(side * 5.0F * flight * PX, (22.0F * flight - 190.0F * flight * flight) * PX, 46.0F * flight * PX)
					.translate(breech.x() * PX, breech.y() * PX, breech.z() * PX)
					.rotateX(-9.0F * flight).rotateZ(side * 4.0F * flight)
					.translate(-breech.x() * PX, -breech.y() * PX, -breech.z() * PX);
			return;
		}
		// 새 셸이 들어오는 약실: 넣을 수 있는 만큼만 (쏜 약실 가운데 뒤쪽부터)
		boolean refill = index >= spent - AmmoState.reloadFill();
		if (refill && seconds >= DB_SHOW) {
			if (seconds < DB_SEAT) {
				DB_SHELL.sample(seconds, dbHand);
				matrix.translate(dbHand[0] * PX, dbHand[1] * PX, dbHand[2] * PX);
			}
			return;
		}
		matrix.translate(breech.x() * PX, breech.y() * PX, breech.z() * PX).scale(0.001F)
				.translate(-breech.x() * PX, -breech.y() * PX, -breech.z() * PX);
	}

	private static GunRefs.Hand breakLeftHand(GunRefs.Hand rest, float progress, GunRefs.Break refs) {
		float seconds = progress * DB_S;
		float angle = breakAngle(refs);
		float to = DB_TO_BREECH.sample(seconds);
		DB_HAND.sample(seconds, dbHand);
		Matrix4f turn = hinge(new Matrix4f(), refs, angle);
		// 앞덮개를 쥔 손은 총열과 같이 꺾인다 (좌표는 px, 변환은 블록이라 단위를 맞춘다). 약실로 간 손은 총의 좌표 그대로다
		Vector3f held = turn.transformPosition(new Vector3f(rest.center()).mul(PX)).div(PX);
		Vector3f loading = new Vector3f(refs.hand()).add(dbHand[0], dbHand[1], dbHand[2]);
		Vector3f center = held.mul(1.0F - to).add(loading.mul(to));
		// 팔의 방향은 총열을 따라 숙이지 않는다: 손의 자리만 앞덮개를 따라 내려간다.
		// 팔까지 같이 숙이면 팔의 어깨 쪽 끝이 위로 들려 화면 위쪽에 팔의 단면이 솟아 보인다 (팔은 늘 화면 아래에서 올라와야 한다)
		Vector3f rotation = new Vector3f(rest.rotation()).mul(1.0F - to).add(new Vector3f(refs.turn()).mul(to));
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/*
	 * ---- AK 계열의 재장전 ("rack" 방식; GunRefs.rackReload). 시간표가 따로 있다 (ReloadTiming 의 AK_*):
	 * 탄창을 다루는 부분은 탄이 남았든 비었든 같은 빠르기이고, 빈 총이었으면 그 뒤에 장전손잡이를 당기는 동작이
	 * 제 시간만큼 더 붙는다. 그래서 빈 총 재장전이 더 오래 걸린다.
	 *  - 총을 얼굴 앞으로 당겨 올리면서 탄창 삽입구가 보이게 안쪽으로 크게 비튼다.
	 *  - 탄창은 곧게 뽑히지 않는다. 손목을 채서 앞으로 돌려 걸이에서 풀고(총이 그 힘에 비틀린다) 아래로 뺀다.
	 *  - 새 탄창은 앞을 먼저 걸고(총을 살짝 숙여 맞는다) 뒤로 돌려 "철컥" 끼운다. 그 힘에 총이 들린다.
	 *  - 꽂은 뒤에는 바닥을 치지 않고, 탄창을 뒤로 한 번 당겨 제대로 걸렸는지 확인한다.
	 *  - 노리쇠 멈치가 없다: 탄을 다 쏴도 노리쇠는 앞에 있다. 빈 총이었으면 총을 왼쪽으로 크게 눕혀 오른쪽 면이
	 *    위를 보게 하고, 왼손으로 장전손잡이를 끝까지 당겼다가 놓는다 (오른손은 손잡이에서 떼지 않는다).
	 *    손이 닿고, 당기고, 잠깐 멈췄다 놓고, 노리쇠가 닫히는 것이 각각 따로 보일 만큼의 시간이 있다.
	 */
	/** 빈 총 재장전에서 탄창을 다루는 부분이 차지하는 비율 (탄이 남은 채 하는 재장전의 길이 / 빈 총 재장전의 길이). */
	private static final float AK_SCALE = (float) com.ballistic.gun.ReloadTiming.AK_TICKS / com.ballistic.gun.ReloadTiming.AK_EMPTY_TICKS;
	/** 탄창을 다 다룬 시점 (탄이 남은 채 하는 재장전의 진행도). 이 뒤는 손을 떼고 돌아가는 부분이라 빈 총에서는 쓰지 않는다. */
	private static final float AK_MAG_PHASE = 0.725F;

	/** 빈 총 재장전의 시각(초)을 진행도로. */
	private static float ak(float seconds) {
		return com.ballistic.gun.ReloadTiming.akEmpty(seconds);
	}

	private static final float AK_T_DONE = ak(com.ballistic.gun.ReloadTiming.AK_MAG_DONE);
	private static final float AK_T_PULL = ak(com.ballistic.gun.ReloadTiming.AK_PULL_START);
	private static final float AK_T_PULLED = ak(com.ballistic.gun.ReloadTiming.AK_PULL_END);
	private static final float AK_T_RELEASE = ak(com.ballistic.gun.ReloadTiming.AK_RELEASE);
	private static final float AK_T_CLOSED = ak(com.ballistic.gun.ReloadTiming.AK_CLOSED);
	private static final float AK_T_SETTLED = ak(com.ballistic.gun.ReloadTiming.AK_SETTLED);

	/** 총 자세: 작업 자세는 AR 보다 더 크게 비튼다 (탄창을 돌려 끼우려면 삽입구가 잘 보여야 한다). */
	private static final float[] AK_GUN_WORK = {-0.11F, 0.075F, 0.09F, 27.0F, 17.0F, -27.0F};
	/** 탄창을 채서 푸는 순간 총이 비틀린다 / 탄창 무게가 빠져 튀어 오른다 / 새 탄창을 꺼내는 동안 처진다. */
	private static final float[] AK_GUN_FLICK = {-0.122F, 0.045F, 0.096F, 19.0F, 22.5F, -37.0F};
	private static final float[] AK_GUN_LIGHT = {-0.106F, 0.096F, 0.088F, 31.5F, 15.0F, -21.0F};
	private static final float[] AK_GUN_WAIT = {-0.096F, 0.062F, 0.084F, 24.0F, 18.0F, -28.0F};
	/** 탄창의 앞을 걸려고 총을 숙여 맞는다 / 뒤로 돌려 끼우는 힘에 들린다 / 뒤로 당겨 보는 힘에 끌린다. */
	private static final float[] AK_GUN_HOOK = {-0.106F, 0.04F, 0.092F, 19.0F, 16.0F, -30.0F};
	private static final float[] AK_GUN_LOCK = {-0.1F, 0.11F, 0.074F, 34.0F, 13.0F, -18.0F};
	private static final float[] AK_GUN_TUG = {-0.103F, 0.068F, 0.098F, 25.0F, 16.5F, -25.5F};
	private static final Track AK_GUN_TACTICAL = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(0.10F, Ease.OUT, AK_GUN_WORK), key(0.19F, Ease.SMOOTH, AK_GUN_WORK),
			key(0.225F, Ease.IN, AK_GUN_FLICK), key(0.29F, Ease.OUT, AK_GUN_LIGHT), key(0.42F, Ease.SMOOTH, AK_GUN_WAIT),
			key(0.585F, Ease.SMOOTH, AK_GUN_HOOK), key(0.61F, Ease.IN, AK_GUN_LOCK), key(0.66F, Ease.OUT, AK_GUN_WORK),
			key(0.70F, Ease.IN, AK_GUN_TUG), key(AK_MAG_PHASE, Ease.OUT, AK_GUN_WORK), key(0.76F, Ease.SMOOTH, AK_GUN_WORK),
			key(0.86F, Ease.SMOOTH, GUN_READY), key(0.95F, Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));

	/** 탄창: 앞으로 돌아 걸이에서 풀린 자세 / 새 탄창의 앞을 건 자세 / 뒤로 돌려 끼우며 살짝 지나친 자세. */
	private static final float[] AK_MAG_ROCKED = {0, -1.2F, -1.5F, 22.0F, 0};
	private static final float[] AK_MAG_AWAY = {-5.0F, -22.0F, 3.0F, 36.0F, 20.0F};
	private static final float[] AK_MAG_BELOW = {-1.0F, -7.5F, -2.8F, 28.0F, 6.0F};
	private static final float[] AK_MAG_HOOKED = {0, -1.6F, -1.8F, 25.0F, 0};
	private static final float[] AK_MAG_LOCKED = {0, 0.2F, 0.3F, -2.0F, 0};
	private static final Track AK_MAG = new Track(
			key(0.00F, Ease.SMOOTH, MAG_SEATED), key(0.20F, Ease.SMOOTH, MAG_SEATED), key(0.235F, Ease.IN, AK_MAG_ROCKED),
			// 새 탄창은 멈추지 않고 한 동작으로 들어간다: 올라오면서 속도가 붙은 채로 앞을 걸고(여기서 서지 않는다),
			// 그 속도 그대로 뒤로 돌아 끼워진다. 구간마다 멈췄다 다시 출발하면 꽂기 직전에 멈칫하는 것처럼 보인다
			key(0.31F, Ease.OUT, AK_MAG_AWAY), key(0.45F, Ease.SMOOTH, AK_MAG_AWAY), key(0.53F, Ease.IN, AK_MAG_BELOW),
			key(0.585F, Ease.LINEAR, AK_MAG_HOOKED), key(0.61F, Ease.LINEAR, AK_MAG_LOCKED), key(0.64F, Ease.OUT, MAG_SEATED),
			key(1.00F, Ease.SMOOTH, MAG_SEATED));
	/** 꽂은 뒤 탄창을 뒤로 당겨 보는 동작: 손이 뒤로 갔다가(+) 돌아온다. 탄창을 쥔 자세에 더해지는 z (px). */
	private static final Track AK_HAND_TUG = new Track(
			key(0.00F, 0), key(0.66F, 0), key(0.70F, Ease.IN, 1.1F), key(AK_MAG_PHASE, Ease.OUT, 0), key(1.00F, 0));

	// ---- 빈 총: 장전손잡이 당기기. 여기서부터의 시각은 빈 총 재장전의 진행도다
	/**
	 * 왼손 자세: 장전손잡이에 건 손. {x, y, z, 회전x, 회전y, 회전z}
	 * 이때 총은 왼쪽으로 크게 누워 있어서(AK_GUN_RACK) 총의 오른쪽 면이 위를 본다. 손은 화면 아래에서 곧게 올라와
	 * 덮개 옆을 지나 손잡이에 걸린다: 총의 좌표로는 팔이 오른쪽(+x)을 향하고, 덮개보다 위(+y)에 있다.
	 * 손을 옮기는 동안 팔이 화면을 가리지만, 실제로 그렇게 보이는 동작이므로 그대로 둔다.
	 */
	private static final float[] AK_HAND_ON_HANDLE = {9.9F, 14.6F, 7.9F, 0.0F, -90.0F, 0.0F};
	/** 왼손이 탄창에 있는 정도: 탄창을 다 다루면 손을 떼어 장전손잡이로 간다. */
	private static final Track AK_HAND_TO_MAG_EMPTY = new Track(
			key(0.00F, 0), key(0.045F * AK_SCALE, 0), key(0.17F * AK_SCALE, Ease.OUT, 1), key(AK_T_DONE, 1), key(AK_T_PULL, 0),
			key(1.00F, 0));
	/** 왼손이 장전손잡이에 가 있는 정도. 놓은 뒤 노리쇠가 닫힐 때까지 그 자리에 있다가 핸드가드로 돌아간다. */
	private static final Track AK_HAND_TO_HANDLE = new Track(
			key(0.00F, 0), key(AK_T_DONE, 0), key(AK_T_PULL, 1), key(AK_T_CLOSED, 1), key(ak(3.42F), 0), key(1.00F, 0));
	/**
	 * 장전손잡이(와 노리쇠)가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤): 힘주어 끝까지 당기고, 잠깐 멈췄다가, 놓으면
	 * 용수철 힘으로 닫힌다. 닫히는 데 걸리는 시간은 소리(akm_bolt_release)에서 "철컥" 이 나는 때에 맞췄다.
	 */
	private static final Track AK_BOLT_PULL = new Track(
			key(0.00F, 0), key(AK_T_PULL, 0), key(AK_T_PULLED, Ease.OUT, 1), key(AK_T_RELEASE, 1), key(AK_T_CLOSED, Ease.IN, 0),
			key(1.00F, 0));
	/**
	 * 손은 손잡이를 잡아채듯 뒤로 당긴다: 빠르게 출발해 끝에서 턱 멈춘다 (천천히 밀면 당기는 것으로 보이지 않는다).
	 * 손잡이가 실제로 가는 거리보다 조금 더 간다 (팔꿈치까지 같이 빠지는 만큼). 놓은 뒤에는 그 자리에서 떨어져 나온다.
	 * 손잡이 자세에 더해지는 z (px).
	 */
	private static final Track AK_HAND_RACK = new Track(
			key(0.00F, 0), key(AK_T_PULL, 0), key(AK_T_PULLED, Ease.OUT, 6.6F), key(AK_T_RELEASE, 6.9F),
			key(ak(2.98F), Ease.OUT, 4.6F), key(1.00F, 0));
	/**
	 * 당기는 팔은 곧게 뒤로만 가지 않는다: 팔꿈치를 몸 쪽으로 끌어내리므로 손이 조금 내려가고, 놓는 순간에는
	 * 용수철이 손을 떼어 내서 위로 튕겨 오른다. 손잡이 자세에 더해지는 y (px).
	 */
	private static final Track AK_HAND_RACK_LIFT = new Track(
			key(0.00F, 0), key(AK_T_PULL, 0), key(AK_T_PULLED, Ease.OUT, -1.6F), key(AK_T_RELEASE, -1.8F),
			key(AK_T_CLOSED, Ease.OUT, 2.6F), key(ak(3.2F), 1.4F), key(1.00F, 0));
	/** 손잡이가 위로 오게 총을 왼쪽으로 크게 눕힌다 / 당기는 힘에 총이 뒤로 끌린다 / 노리쇠가 닫히며 앞으로 채인다. */
	// 총은 가만히 있지 않는다: 당기는 손에 총 전체가 끌려 뒤로 오고 총구가 들리며 더 눕는다. 그 힘을 버티려고
	// 오른손이 총을 앞으로 밀고 있다가(BRACE), 손잡이가 끝에 닿는 순간 턱 걸리고(PULL), 놓으면 노리쇠가 닫히는
	// 충격에 총이 앞으로 채이며 총구가 숙는다(SNAP)
	private static final float[] AK_GUN_RACK = {-0.03F, 0.045F, 0.085F, 11.0F, 9.0F, 66.0F};
	private static final float[] AK_GUN_RACK_BRACE = {-0.034F, 0.05F, 0.068F, 9.0F, 10.5F, 63.0F};
	private static final float[] AK_GUN_RACK_PULL = {-0.018F, 0.03F, 0.132F, 18.5F, 5.5F, 75.0F};
	private static final float[] AK_GUN_RACK_HELD = {-0.02F, 0.034F, 0.124F, 17.0F, 6.0F, 73.0F};
	private static final float[] AK_GUN_RACK_SNAP = {-0.038F, 0.058F, 0.056F, 5.0F, 11.0F, 58.0F};
	private static final Track AK_GUN_RACKING = new Track(
			key(0.00F, Ease.SMOOTH, AK_GUN_WORK), key(AK_T_DONE, Ease.SMOOTH, AK_GUN_WORK),
			key(AK_T_PULL - ak(0.07F), Ease.SMOOTH, AK_GUN_RACK), key(AK_T_PULL, Ease.SMOOTH, AK_GUN_RACK_BRACE),
			key(AK_T_PULLED, Ease.OUT, AK_GUN_RACK_PULL), key(AK_T_RELEASE, Ease.SMOOTH, AK_GUN_RACK_HELD),
			key(AK_T_CLOSED, Ease.IN, AK_GUN_RACK_SNAP), key(AK_T_SETTLED, Ease.OUT, AK_GUN_RACK),
			key(ak(3.5F), Ease.SMOOTH, GUN_READY), key(ak(3.66F), Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));
	/** 탄창을 SCAR 처럼 다루는 총 (straightMag): 탄창을 다룬 자세가 SCAR 의 것이므로 거기서 눕히기 시작한다. 그 뒤는 같다. */
	private static final Track AK_GUN_RACKING_STRAIGHT = new Track(
			key(0.00F, Ease.SMOOTH, SCAR_WORK), key(AK_T_DONE, Ease.SMOOTH, SCAR_WORK),
			key(AK_T_PULL - ak(0.07F), Ease.SMOOTH, AK_GUN_RACK), key(AK_T_PULL, Ease.SMOOTH, AK_GUN_RACK_BRACE),
			key(AK_T_PULLED, Ease.OUT, AK_GUN_RACK_PULL), key(AK_T_RELEASE, Ease.SMOOTH, AK_GUN_RACK_HELD),
			key(AK_T_CLOSED, Ease.IN, AK_GUN_RACK_SNAP), key(AK_T_SETTLED, Ease.OUT, AK_GUN_RACK),
			key(ak(3.5F), Ease.SMOOTH, GUN_READY), key(ak(3.66F), Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));
	/** 빈 총 재장전에서 손이 총을 다루는 구간. */
	private static final Track AK_BUSY_EMPTY = new Track(key(0.00F, 0), key(0.12F * AK_SCALE, 1), key(AK_T_SETTLED, 1), key(1.00F, 0));

	/**
	 * 탄창을 다루는 트랙(탄이 남은 채 하는 재장전의 진행도로 만든 것)을 읽을 자리. 빈 총 재장전은 더 길지만
	 * 탄창을 다루는 빠르기는 같으므로, 그 비율만큼 늘려 읽고 탄창을 다 다룬 시점에서 멈춘다.
	 */
	private static float magPhase(float progress, boolean rackEmpty) {
		return rackEmpty ? Math.min(progress / AK_SCALE, AK_MAG_PHASE) : progress;
	}

	/** 지금 든 총이 AK 계열의 방식으로 재장전하는가. */
	private static final Vector3f NO_OFFSET = new Vector3f();

	/** 이 총의 탄창이 HK416 의 탄창 자리에서 벗어난 양 (모델 px). 탄창과 그것을 다루는 왼손이 이만큼 옮겨 간다. */
	private static Vector3f offset() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? NO_OFFSET : GunRefs.get(player.getMainHandItem()).map(GunRefs::reloadOffset).orElse(NO_OFFSET);
	}

	/**
	 * 탄창이 뒤로 기운 채 꽂히는 총 (GunRefs.reloadTilt): 탄창이 움직이는 방향을 그 각도만큼 돌린다.
	 * 곧게 아래로 뽑으면 기운 삽입구의 앞면을 뚫고 나온다. 삽입구의 축을 따라 비스듬히 뽑고 꽂아야 한다.
	 */
	private static void tilt(float[] mag) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		float degrees = player == null ? 0.0F : GunRefs.get(player.getMainHandItem()).map(GunRefs::reloadTilt).orElse(0.0F);
		if (degrees == 0.0F) {
			return;
		}
		float cos = (float) Math.cos(Math.toRadians(degrees));
		float sin = (float) Math.sin(Math.toRadians(degrees));
		float y = mag[1];
		float z = mag[2];
		mag[1] = y * cos + z * sin;
		mag[2] = z * cos - y * sin;
	}

	/**
	 * 장전손잡이를 당기는 총 가운데, 탄창은 SCAR 처럼 곧게 다루는 총 ("rack_press"; DMR 과 바렛).
	 * 탄창을 돌려 걸지 않는다: 곧게 뽑고 곧게 밀어 넣은 뒤 아래로 당겨 본다. 총 자세도 SCAR 의 것이다 (총구를 든 채 눈높이에서 다룬다).
	 * 빈 총이었으면 그 뒤에 AK 처럼 장전손잡이를 당긴다.
	 */
	private static boolean straightMag() {
		return rack() && press();
	}

	private static boolean rack() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player != null && GunRefs.get(player.getMainHandItem()).map(GunRefs::rackReload).orElse(false);
	}

	/*
	 * ---- MP5 의 빈 총 재장전 (GunRefs.slap). 탄이 남았으면 AR 과 똑같이 탄창만 갈고, 빈 총이면 앞뒤로 동작이 붙는다
	 * (시간표는 ReloadTiming 의 MP5_*):
	 *  - 노리쇠 멈치가 없다. 받치던 왼손이 바로 위의 장전손잡이를 쥐고 뒤로 끝까지 당겨, 위로 돌려 홈에 걸어 둔다.
	 *    손잡이가 받치는 손 바로 위에 있어서 총은 거의 움직이지 않는다 (왼쪽 면만 살짝 보이게 든다).
	 *  - 탄창을 가는 것은 AR 과 같은 동작, 같은 빠르기다 (같은 트랙을 시간만 옮겨 쓴다).
	 *  - 왼손이 걸린 손잡이 위로 올라가, 손날로 내리쳐 홈에서 떨어뜨린다. 손잡이는 용수철 힘으로 앞으로 튀어 나가고
	 *    노리쇠가 닫힌다. 손은 친 힘으로 조금 더 내려갔다가 총열덮개로 돌아간다.
	 */
	private static float mp(float seconds) {
		return com.ballistic.gun.ReloadTiming.mp5Empty(seconds);
	}

	private static float mpMag(float progress) {
		return com.ballistic.gun.ReloadTiming.mp5Mag(progress);
	}

	private static final float MP5_SECONDS = com.ballistic.gun.ReloadTiming.MP5_EMPTY_TICKS / 20.0F;
	private static final float MP5_MAG_SECONDS = com.ballistic.gun.ReloadTiming.MP5_TICKS / 20.0F;
	private static final float MP5_T_PULL = mp(com.ballistic.gun.ReloadTiming.MP5_PULL_START);
	private static final float MP5_T_PULLED = mp(com.ballistic.gun.ReloadTiming.MP5_PULL_END);
	private static final float MP5_T_SLAP = mp(com.ballistic.gun.ReloadTiming.MP5_SLAP);
	private static final float MP5_T_CLOSED = mp(com.ballistic.gun.ReloadTiming.MP5_CLOSED);
	/** 탄창을 다 다룬 시점 (탄이 남은 채 하는 재장전의 진행도). 이 뒤는 손을 떼고 돌아가는 부분이라 빈 총에서는 쓰지 않는다. */
	private static final float MP5_MAG_PHASE = 0.74F;
	/** 왼손이 걸린 손잡이 위에 와 있는 시각. */
	private static final float MP5_T_OVER = mp(2.30F);
	/** 내리치려고 들어 올린 손이 꼭대기에 다다른 시각 / 내리치기 시작하는 시각. */
	private static final float MP5_T_RAISED = mp(2.34F);
	private static final float MP5_T_STRIKE = mp(2.405F);

	/** 손잡이를 다루는 자세: 왼쪽 면이 살짝 보이게 든다 / 당기는 손에 끌려 뒤로 온다. */
	private static final float[] MP5_LOCK = {-0.05F, 0.045F, 0.06F, 13.0F, 13.0F, -9.0F};
	private static final float[] MP5_LOCK_PULL = {-0.044F, 0.04F, 0.088F, 16.5F, 11.0F, -11.0F};
	// 총은 손잡이를 다루는 자세로 돌아와 기다리고, 손이 그 위로 올라가 내리친다 (총이 먼저 돌아가 버리면 치는 동작이 묻힌다)
	/** 내리치기 전에 버틴다 / 맞은 순간 왼쪽이 짧게 눌린다 (눌려 내려가지 않는다: 충격은 떨림이 낸다) / 노리쇠가 닫히는 힘에 앞으로 채인다. */
	private static final float[] MP5_BRACE = {-0.05F, 0.052F, 0.058F, 14.0F, 13.0F, -10.0F};
	private static final float[] MP5_SLAP_HIT = {-0.053F, 0.034F, 0.061F, 11.0F, 13.5F, -5.0F};
	private static final float[] MP5_SLAP_SNAP = {-0.05F, 0.04F, 0.044F, 12.0F, 12.5F, -8.0F};
	private static final Track MP5_GUN_EMPTY = new Track(
			key(0.00F, Ease.SMOOTH, GUN_REST), key(mp(0.20F), Ease.OUT, MP5_LOCK), key(MP5_T_PULL, Ease.SMOOTH, MP5_LOCK),
			key(MP5_T_PULLED, Ease.OUT, MP5_LOCK_PULL), key(mp(0.50F), Ease.SMOOTH, MP5_LOCK),
			// 여기서부터 탄창: AR 의 트랙(GUN_TACTICAL)과 같은 자세를 시간만 옮겨 쓴다
			key(mpMag(0.10F), Ease.SMOOTH, GUN_WORK), key(mpMag(0.19F), Ease.SMOOTH, GUN_WORK),
			key(mpMag(0.225F), Ease.IN, GUN_EJECT), key(mpMag(0.29F), Ease.OUT, GUN_LIGHT), key(mpMag(0.42F), Ease.SMOOTH, GUN_WAIT),
			key(mpMag(0.555F), Ease.SMOOTH, GUN_MEET), key(mpMag(0.61F), Ease.IN, GUN_SEAT), key(mpMag(0.66F), Ease.OUT, GUN_WORK),
			key(mpMag(0.70F), Ease.IN, GUN_TAP), key(mpMag(MP5_MAG_PHASE), Ease.OUT, GUN_WORK),
			// 손잡이를 쳐서 내린다
			key(MP5_T_OVER, Ease.SMOOTH, MP5_LOCK), key(mp(2.43F), Ease.SMOOTH, MP5_BRACE), key(MP5_T_SLAP, Ease.IN, MP5_SLAP_HIT),
			key(MP5_T_CLOSED, Ease.OUT, MP5_SLAP_SNAP), key(mp(2.66F), Ease.SMOOTH, MP5_LOCK), key(mp(2.86F), Ease.SMOOTH, GUN_READY),
			key(mp(3.00F), Ease.OUT, GUN_REST), key(1.00F, Ease.SMOOTH, GUN_REST));
	/** 장전손잡이(와 노리쇠)가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤). 맞아서 홈에서 떨어진 뒤에 용수철 힘으로 닫힌다. */
	private static final Track MP5_PULL = new Track(
			key(0.00F, 0), key(MP5_T_PULL, 0), key(MP5_T_PULLED, Ease.OUT, 1), key(mp(2.475F), 1), key(MP5_T_CLOSED, Ease.IN, 0),
			key(1.00F, 0));
	/** 장전손잡이가 홈에 걸린 정도 (0 = 누운 채, 1 = 위로 돌아 걸림). 당김이 끝날 즈음 올리고, 맞는 순간 떨어진다. */
	private static final Track MP5_LIFT = new Track(
			key(0.00F, 0), key(mp(0.38F), 0), key(mp(0.48F), Ease.OUT, 1), key(mp(2.455F), 1), key(mp(2.478F), Ease.IN, 0),
			key(1.00F, 0));
	/** 왼손이 탄창에 있는 정도 / 장전손잡이에 있는 정도 (나머지는 총열덮개). 처음과 끝에 손잡이에 간다. */
	private static final Track MP5_HAND_TO_MAG = new Track(
			key(0.00F, 0), key(mpMag(0.045F), 0), key(mpMag(0.17F), Ease.OUT, 1), key(mpMag(0.73F), 1), key(MP5_T_RAISED, Ease.OUT, 0),
			key(1.00F, 0));
	private static final Track MP5_HAND_TO_HANDLE = new Track(
			key(0.00F, 0), key(mp(0.05F), 0), key(mp(0.21F), Ease.OUT, 1), key(mpMag(0.045F), 1), key(mpMag(0.17F), Ease.OUT, 0),
			key(mpMag(0.73F), 0), key(MP5_T_RAISED, Ease.OUT, 1), key(mp(2.53F), 1), key(mp(2.82F), 0), key(1.00F, 0));
	/** 손이 손잡이를 따라 뒤로 간 정도. 걸어 둔 뒤로는 손잡이가 뒤에 있으므로 돌아올 때도 그 자리로 온다. */
	private static final Track MP5_HAND_BACK = new Track(
			key(0.00F, 0), key(MP5_T_PULL, 0), key(MP5_T_PULLED, Ease.OUT, 1), key(1.00F, 1));
	/*
	 * 끝의 내리치기는 제자리에서 누르는 것이 아니라, 손을 들어 올렸다가 아래로 "촥" 훑어 내리는 것이다:
	 *  - 탄창에서 뗀 손은 손잡이에 내려앉지 않는다. 곧바로 손잡이 바로 위의 높은 자리로 올라간다 (이 올라가는 것이 준비 동작이다).
	 *  - 꼭대기에서 아주 잠깐 머문 뒤 곧게 아래로 내리친다. 손잡이를 맞히고도 멈추지 않고 그대로 아래로 지나간다.
	 *    지나간 손은 총열덮개 아래의 받치는 자리로 이어져 들어간다.
	 *  - 손목을 꺾거나 옆에서 비스듬히 들어오지 않는다: 손의 방향은 그대로 두고 높이만 움직인다.
	 */
	/** 내리치려고 손을 들어 올린 높이 (px) / 손잡이를 지나 더 내려간 깊이 (px). */
	private static final float MP5_RAISE = 7.0F;
	private static final float MP5_THROUGH = -3.2F;
	/** 손잡이 자세에 더해지는 높이 (px): 걸 때 손목을 돌려 조금 올린다. 끝에는 높이 들었다가 곧게 내리쳐 지나간다. */
	private static final Track MP5_HAND_LIFT = new Track(
			key(0.00F, 0), key(mp(0.38F), 0), key(mp(0.48F), Ease.OUT, 0.9F), key(mpMag(0.17F), 0.9F),
			key(mpMag(0.73F), MP5_RAISE * 0.9F), key(MP5_T_RAISED, Ease.OUT, MP5_RAISE * 0.9F), key(MP5_T_STRIKE, Ease.SMOOTH, MP5_RAISE),
			// 맞히는 순간(MP5_T_SLAP)에도 느려지지 않는다: 같은 빠르기로 지나가서 아래에서 멎는다
			key(MP5_T_SLAP, Ease.IN, 0.2F), key(mp(2.53F), Ease.OUT, MP5_THROUGH), key(1.00F, MP5_THROUGH));
	/** 손잡이 자세에 더해지는 x (px, 총에서 멀어지는 쪽이 -): 손잡이를 지난 뒤에만, 총몸에 걸리지 않게 조금 벌어진다. */
	private static final Track MP5_HAND_OUT = new Track(
			key(0.00F, 0), key(MP5_T_SLAP, 0), key(mp(2.53F), Ease.OUT, -0.8F), key(1.00F, -0.8F));
	private static final Track MP5_BUSY_EMPTY = new Track(key(0.00F, 0), key(mp(0.15F), 1), key(mp(2.70F), 1), key(1.00F, 0));

	private static GunRefs.Slap slapRefs() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		return player == null ? null : GunRefs.get(player.getMainHandItem()).map(GunRefs::slap).orElse(null);
	}

	/** 지금 MP5 방식의 빈 총 재장전을 하는 중인가. */
	private static boolean slapEmpty() {
		return AmmoState.reloadProgress() >= 0.0F && AmmoState.reloadFromEmpty() && slapRefs() != null;
	}

	/** MP5 의 빈 총 재장전에서, 탄창을 다루는 트랙(탄이 남은 채 하는 재장전의 진행도로 만든 것)을 읽을 자리. */
	private static float slapPhase(float progress) {
		return Math.clamp((progress * MP5_SECONDS - com.ballistic.gun.ReloadTiming.MP5_MAG_START) / MP5_MAG_SECONDS, 0.0F, MP5_MAG_PHASE);
	}

	/** 당겨 걸어 두는 장전손잡이가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤) / 홈에 걸린 정도. */
	public static float handlePulled() {
		return slapEmpty() ? MP5_PULL.sample(AmmoState.reloadProgress()) : 0.0F;
	}

	public static float handleLifted() {
		return slapEmpty() ? MP5_LIFT.sample(AmmoState.reloadProgress()) : 0.0F;
	}

	private static GunRefs.Hand slapLeftHand(GunRefs.Hand rest, float progress, GunRefs.Slap slap) {
		float phase = slapPhase(progress);
		float toMag = MP5_HAND_TO_MAG.sample(progress);
		float toHandle = MP5_HAND_TO_HANDLE.sample(progress);
		float toRest = Math.max(0.0F, 1.0F - toMag - toHandle);
		float follow = HAND_FOLLOW.sample(phase);
		float tapUp = HAND_TAP.sample(phase);
		float back = slap.travel() * MP5_HAND_BACK.sample(progress);
		float lift = MP5_HAND_LIFT.sample(progress);
		float out = MP5_HAND_OUT.sample(progress);
		MAG.sample(phase, mag);
		Vector3f hand = slap.hand();
		Vector3f center = new Vector3f(rest.center()).mul(toRest)
				.add(HAND_ON_MAG[0] * toMag, HAND_ON_MAG[1] * toMag, HAND_ON_MAG[2] * toMag)
				.add((hand.x() + out) * toHandle, (hand.y() + lift) * toHandle, (hand.z() + back) * toHandle)
				.add(mag[0] * follow, mag[1] * follow + tapUp, mag[2] * follow)
				.add(new Vector3f(offset()).mul(toMag));
		Vector3f rotation = new Vector3f(rest.rotation()).mul(toRest)
				.add(HAND_ON_MAG[3] * toMag, HAND_ON_MAG[4] * toMag, HAND_ON_MAG[5] * toMag)
				.add(HAND_ON_CATCH[3] * toHandle, HAND_ON_CATCH[4] * toHandle, HAND_ON_CATCH[5] * toHandle)
				.add(mag[3] * follow, 0.0F, mag[4] * follow);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/** 재장전 진행도에서 손이 총을 다루는 구간 (이 안에서만 잔떨림과 고개 기울임이 있다). */
	private static final Track BUSY = new Track(key(0.00F, 0), key(0.12F, 1), key(0.84F, 1), key(1.00F, 0));

	/**
	 * 떨림 세기 묶음. rate 는 충격이 출렁이는 빠르기 배율(낮으면 느리고 길게 출렁인다). 잔떨림 {피치, 요, 롤 (도), 위치 (블록)},
	 * 그리고 사건별 충격 {피치, 요, 롤 (도), 뒤로 밀림 (블록)}: 잡기, 탄창 뽑기, 탄창 꽂기, 탄창 바닥 치기, 노리쇠 전진.
	 */
	private record Shake(float rate, float[] idle, float[] grab, float[] magOut, float[] magIn, float[] tap, float[] boltRelease) {
	}

	private static final Shake GUN_SHAKE = new Shake(1.0F,
			new float[] {0.7F, 0.6F, 0.9F, 0.0034F},
			new float[] {-1.4F, 0.8F, -2.2F, 0.0F},
			new float[] {-2.8F, -1.3F, 3.4F, 0.006F},
			new float[] {3.8F, 1.0F, -2.4F, -0.009F},
			new float[] {2.8F, -0.6F, 1.6F, -0.004F},
			new float[] {2.4F, -2.4F, -3.2F, -0.02F});
	/** 화면(카메라): 총이 받는 충격에 머리가 따라 흔들린다. */
	private static final Shake CAMERA_SHAKE = new Shake(0.4F,
			new float[] {0.10F, 0.08F, 0.14F, 0.0F},
			new float[] {1.1F, -0.6F, 1.5F, 0.0F},
			new float[] {2.4F, 1.1F, -3.1F, 0.0F},
			new float[] {-3.9F, -0.8F, 2.5F, 0.0F},
			new float[] {-2.1F, 0.6F, -1.4F, 0.0F},
			new float[] {-3.1F, 1.3F, 2.7F, 0.0F});
	/** 재장전 중 고개가 총 쪽으로 기우는 정도 {피치(아래로 +), 요, 롤} (도). */
	private static final float[] CAMERA_LEAN = {2.2F, -1.0F, -0.3F};
	/** 화면 움직임을 고르게 펴는 빠르기 (1/초). 낮을수록 부드럽고 둔하다. 잔떨림과 날카로운 튐이 걸러진다. */
	private static final float CAMERA_SMOOTH_RATE = 16.0F;

	private static final float[] gun = new float[6];
	private static final float[] mag = new float[5];
	private static final float[] one = new float[1];
	private static final float[] shake = new float[6];
	private static final float[] camera = new float[3];

	private ReloadAnim() {
	}

	/** 한 키프레임까지 가는 구간의 속도 변화. */
	enum Ease {
		/** 천천히 출발해 천천히 멈춘다. */
		SMOOTH,
		/** 점점 빨라져서 끝에서 탁 닿는다 (치기·꽂기). */
		IN,
		/** 빠르게 출발해 천천히 멈춘다 (뻗기·튕겨 나오기). */
		OUT,
		/** 같은 빠르기로 지나간다 (앞뒤 구간과 끊기지 않고 이어지는 중간 구간). */
		LINEAR,
		/** 서 있다가 점점 빨라져서, 그 빠르기 그대로 다음 구간(LINEAR)으로 넘어간다. 끝의 빠르기는 구간 평균의 두 배다. */
		ACCEL,
		/** 움직이던 채로 들어와서 더 빨라진다 (서지 않는다): 처음은 구간 평균의 0.4배, 끝은 1.6배의 빠르기. 무게에 끌려 떨어지는 것. */
		GAIN;

		float apply(float t) {
			return switch (this) {
				case SMOOTH -> t * t * (3.0F - 2.0F * t);
				case IN -> t * t * t;
				case OUT -> 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
				case LINEAR -> t;
				case ACCEL -> t * t;
				case GAIN -> t * (0.4F + 0.6F * t);
			};
		}
	}

	record Key(float time, Ease ease, float[] values) {
	}

	static Key key(float time, Ease ease, float... values) {
		return new Key(time, ease, values);
	}

	static Key key(float time, float value) {
		return new Key(time, Ease.SMOOTH, new float[] {value});
	}

	/** 키프레임을 잇는 값 묶음. 구간마다 속도 변화(Ease)가 다르다. */
	static final class Track {
		private final Key[] keys;

		Track(Key... keys) {
			this.keys = keys;
		}

		void sample(float progress, float[] out) {
			int next = 1;
			while (next < this.keys.length - 1 && progress > this.keys[next].time()) {
				next++;
			}
			Key from = this.keys[next - 1];
			Key to = this.keys[next];
			float span = to.time() - from.time();
			float t = span <= 0.0F ? 1.0F : Math.clamp((progress - from.time()) / span, 0.0F, 1.0F);
			t = to.ease().apply(t);
			for (int i = 0; i < out.length; i++) {
				out[i] = from.values()[i] + (to.values()[i] - from.values()[i]) * t;
			}
		}

		float sample(float progress) {
			sample(progress, one);
			return one[0];
		}
	}

	// ---- 총 자세는 키프레임을 그대로 쓰지 않고 스프링으로 따라간다.
	// 살짝 늦게 따라오고 멈출 때 지나쳤다 돌아와서, 팔로 든 무게처럼 보인다.
	private static final float FOLLOW_STIFFNESS = 420.0F;
	private static final float FOLLOW_DAMPING = 19.0F;
	private static final float[] followPosition = new float[6];
	private static final float[] followVelocity = new float[6];
	private static long followNanos;
	private static boolean followActive;

	/** 스프링을 지금 시각까지 진행시킨다. 재장전이 끝난 뒤에도 가라앉을 때까지 계속된다. */
	private static void follow() {
		long now = System.nanoTime();
		float dt = Math.clamp((now - followNanos) / 1.0E9F, 0.0F, 0.1F);
		followNanos = now;
		float progress = AmmoState.reloadProgress();
		if (progress >= 0.0F) {
			boolean empty = AmmoState.reloadFromEmpty();
			if (tank()) {
				TANK_GUN.sample(progress, gun);
			} else if (cylinder() != null) {
				revPhase(progress, revPhase);
				revTrack(REV_GUN_OPEN, AmmoState.reloadBulk() ? REV_GUN_BULK : REV_GUN_EACH, REV_GUN_CLOSE).sample(revPhase[1], gun);
			} else if (breakRefs() != null) {
				DB_GUN.sample(progress * DB_S, gun);
			} else if (bolt() != null) {
				float t = karTime(progress);
				if (t < 0.0F) {
					KAR_GUN_EACH.sample(revPhase[1], gun);
				} else {
					KAR_GUN.sample(t, gun);
				}
			} else if (pump() != null) {
				revPhase(progress, revPhase);
				revTrack(empty ? SG_GUN_OPEN_EMPTY : SG_GUN_OPEN, SG_GUN_EACH, SG_GUN_CLOSE).sample(revPhase[1], gun);
			} else if (slapEmpty()) {
				MP5_GUN_EMPTY.sample(progress, gun);
			} else if (rack()) {
				// 빈 총: 탄창을 다루는 동안은 같은 자세 트랙을 (늘려서) 쓰고, 그 뒤는 장전손잡이를 당기는 트랙으로 넘어간다
				if (empty && progress >= AK_T_DONE) {
					(press() ? AK_GUN_RACKING_STRAIGHT : AK_GUN_RACKING).sample(progress, gun);
				} else {
					(press() ? SCAR_GUN_TACTICAL : AK_GUN_TACTICAL).sample(magPhase(progress, empty), gun);
				}
			} else if (magBolt() != null) {
				// 빈 총이어도 탄창을 다루는 자세는 같다. 다 갈고 돌아와 겨눈 자세에서 노리쇠를 조작한다 (그 충격은 GunAnim 이 낸다)
				(press() ? SCAR_GUN_TACTICAL : GUN_TACTICAL).sample(magBoltPhase(progress), gun);
			} else {
				boolean press = press();
				(empty ? (press ? SCAR_GUN_EMPTY : GUN_EMPTY) : (press ? SCAR_GUN_TACTICAL : GUN_TACTICAL)).sample(progress, gun);
			}
			followActive = true;
		} else if (followActive) {
			java.util.Arrays.fill(gun, 0.0F);
		} else {
			return;
		}
		float energy = 0.0F;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 6; i++) {
				followVelocity[i] += ((gun[i] - followPosition[i]) * FOLLOW_STIFFNESS - followVelocity[i] * FOLLOW_DAMPING) * step;
				followPosition[i] += followVelocity[i] * step;
			}
		}
		for (int i = 0; i < 6; i++) {
			// 위치(블록)와 각도(도)의 크기를 맞춰 남은 움직임을 잰다
			float scale = i < 3 ? 100.0F : 1.0F;
			energy += Math.abs(followPosition[i] * scale) + Math.abs(followVelocity[i] * scale) * 0.05F;
		}
		if (progress < 0.0F && energy < 0.02F) {
			followActive = false;
			java.util.Arrays.fill(followPosition, 0.0F);
			java.util.Arrays.fill(followVelocity, 0.0F);
		}
	}

	/** 정조준 중 재장전: 좌우·상하 이동을 줄이는 비율, 작업 자세에서 내리는 양과 앞으로 내미는 양 (블록, 앞이 -). */
	private static final float AIM_SHIFT_REDUCE = 0.6F;
	private static final float AIM_WORK_DROP = -0.035F;
	private static final float AIM_WORK_PUSH = -0.07F;

	/** 1인칭 총(과 팔)에 재장전 자세를 적용한다. aim 은 정조준 정도 0~1. */
	public static void applyGunPose(PoseStack poseStack, float mirror, float aim) {
		follow();
		if (!followActive) {
			return;
		}
		float[] pose = followPosition;
		float progress = AmmoState.reloadProgress();
		if (progress >= 0.0F) {
			// 손으로 다루는 동안의 미세한 떨림과, 탄창·노리쇠를 다룰 때의 충격
			shake(progress, GUN_SHAKE, shake);
		} else {
			java.util.Arrays.fill(shake, 0.0F);
		}
		// 정조준 중에는 총이 이미 눈앞에 있다. 더 당기지 않고 오히려 앞·아래로 조금 내밀어서 다룬다.
		float work = Math.clamp(pose[2] / GUN_WORK[2], 0.0F, 1.2F);
		float x = pose[0] * (1.0F - AIM_SHIFT_REDUCE * aim);
		float y = pose[1] * (1.0F - AIM_SHIFT_REDUCE * aim) + AIM_WORK_DROP * aim * work;
		float z = pose[2] * (1.0F - aim) + AIM_WORK_PUSH * aim * work;
		// 탄창이 뒤에 있는 총(불펍): 그대로는 탄창이 눈 옆, 화면 밖에 있다. 다루는 동안 총을 옮겨 들고 돌려서 화면에 들어오게 한다
		var player = net.minecraft.client.Minecraft.getInstance().player;
		GunRefs refs = player == null ? null : GunRefs.get(player.getMainHandItem()).orElse(null);
		float amount = Math.min(work, 1.0F);
		Vector3f shift = refs == null ? NO_OFFSET : refs.reloadShift();
		Vector3f turn = refs == null ? NO_OFFSET : refs.reloadTurn();
		poseStack.translate(mirror * (x + shift.x() * amount) + shake[3], y + shift.y() * amount + shake[4], z + shift.z() * amount + shake[5]);
		poseStack.rotateDegrees(Axis.YP, mirror * (pose[4] + shake[1]));
		poseStack.rotateDegrees(Axis.XP, pose[3] + shake[0]);
		poseStack.rotateDegrees(Axis.ZP, mirror * (pose[5] + shake[2]));
		if (refs != null) {
			poseStack.rotateDegrees(Axis.YP, mirror * turn.y() * amount);
			poseStack.rotateDegrees(Axis.XP, turn.x() * amount);
			poseStack.rotateDegrees(Axis.ZP, mirror * turn.z() * amount);
			poseStack.translate(0.0F, 0.0F, -refs.reloadPush() * PX * refs.firstPersonRight().scale().z() * amount);
		}
	}

	/** 탄창 레이어의 변환. 재장전 중이 아니면 제자리. */
	public static void magazine(Matrix4f matrix) {
		float progress = AmmoState.reloadProgress();
		GunRefs.Cylinder cylinder = cylinder();
		if (cylinder != null) {
			cylinderMatrix(matrix, cylinder);
			return;
		}
		if (progress < 0.0F) {
			matrix.identity();
			return;
		}
		if (tank()) {
			// 연료통: 제 축(길이 방향)을 따라 돌며 풀리고 잠긴다
			TANK_MAG.sample(progress, mag);
			matrix.translation((TANK_PIVOT.x() + mag[0]) * PX, (TANK_PIVOT.y() + mag[1]) * PX, (TANK_PIVOT.z() + mag[2]) * PX)
					.rotateX((float) Math.toRadians(mag[3]))
					.rotateZ((float) Math.toRadians(mag[4]))
					.translate(-TANK_PIVOT.x() * PX, -TANK_PIVOT.y() * PX, -TANK_PIVOT.z() * PX);
			return;
		}
		if (slapEmpty()) {
			MAG.sample(slapPhase(progress), mag);
		} else if (rack()) {
			(press() ? MAG : AK_MAG).sample(magPhase(progress, AmmoState.reloadFromEmpty()), mag);
		} else {
			(carry() ? CARRY_MAG : MAG).sample(magBoltPhase(progress), mag);
		}
		tilt(mag);
		Vector3f offset = offset();
		float px = MAG_PIVOT.x() + offset.x();
		float py = MAG_PIVOT.y() + offset.y();
		float pz = MAG_PIVOT.z() + offset.z();
		matrix.translation((px + mag[0]) * PX, (py + mag[1]) * PX, (pz + mag[2]) * PX)
				.rotateX((float) Math.toRadians(mag[3]))
				.rotateZ((float) Math.toRadians(mag[4]))
				.translate(-px * PX, -py * PX, -pz * PX);
	}

	/**
	 * 노리쇠가 뒤에 걸려 있는 정도 (0 = 전진, 1 = 완전 후퇴).
	 * 탄창이 비면 노리쇠가 뒤에서 멈추고, 빈 총 재장전에서 노리쇠 멈치를 치는 순간 전진한다.
	 */
	public static float boltHeld() {
		float progress = AmmoState.reloadProgress();
		if (slapRefs() != null) {
			// 노리쇠 멈치가 없다: 비어도 노리쇠는 앞에 있고, 장전손잡이를 걸어 둔 동안만 뒤에 있다
			return handlePulled();
		}
		if (rack()) {
			// 노리쇠 멈치가 없는 총: 비어도 노리쇠는 앞에 있고, 빈 총 재장전에서 장전손잡이를 당기는 동안만 뒤로 간다
			return progress >= 0.0F && AmmoState.reloadFromEmpty() ? AK_BOLT_PULL.sample(progress) : 0.0F;
		}
		if (progress < 0.0F) {
			return AmmoState.loaded() <= 0 ? 1.0F : 0.0F;
		}
		if (!AmmoState.reloadFromEmpty()) {
			return 0.0F;
		}
		return Math.clamp(1.0F - (progress - BOLT_RELEASE) / 0.012F, 0.0F, 1.0F);
	}

	/** 재장전 중 왼손의 자세. 재장전 중이 아니면 rest 를 그대로 돌려준다. */
	public static GunRefs.Hand leftHand(GunRefs.Hand rest) {
		float progress = AmmoState.reloadProgress();
		if (progress < 0.0F) {
			return rest;
		}
		if (tank()) {
			return tankLeftHand(rest, progress);
		}
		GunRefs.Cylinder cylinder = cylinder();
		if (cylinder != null) {
			return revolverLeftHand(rest, progress, cylinder);
		}
		GunRefs.Pump bolt = bolt();
		if (bolt != null) {
			return boltLeftHand(rest, progress, bolt);
		}
		GunRefs.Pump pump = pump();
		if (pump != null) {
			return shellLeftHand(rest, progress, pump);
		}
		GunRefs.Break breakAction = breakRefs();
		if (breakAction != null) {
			return breakLeftHand(rest, progress, breakAction);
		}
		boolean empty = AmmoState.reloadFromEmpty();
		if (magBolt() != null) {
			// 탄창을 가는 볼트액션: 빈 총이어도 왼손은 탄창만 갈고 돌아간다 (노리쇠는 오른손이 조작한다)
			progress = magBoltPhase(progress);
			empty = false;
		}
		if (empty) {
			GunRefs.Slap slap = slapRefs();
			if (slap != null) {
				return slapLeftHand(rest, progress, slap);
			}
		}
		boolean rack = rack();
		// 탄창을 다룬 뒤의 손: AR 은 노리쇠 멈치를 치고(옆으로), AK 는 장전손잡이를 당긴다(뒤로)
		boolean straight = rack && press();
		boolean press = !rack && press();
		float[] action = rack ? AK_HAND_ON_HANDLE : press ? SCAR_HAND_ON_CATCH : HAND_ON_CATCH;
		// AK 의 빈 총 재장전은 더 길다: 탄창을 다루는 트랙은 그 비율만큼 늘려 읽는다 (magPhase)
		float phase = magPhase(progress, rack && empty);
		float toMag = (empty ? (rack ? AK_HAND_TO_MAG_EMPTY : press ? SCAR_HAND_TO_MAG_EMPTY : HAND_TO_MAG_EMPTY)
				: HAND_TO_MAG_TACTICAL).sample(progress);
		float toCatch = empty ? (rack ? AK_HAND_TO_HANDLE : press ? SCAR_HAND_TO_CATCH : HAND_TO_CATCH).sample(progress) : 0.0F;
		float follow = HAND_FOLLOW.sample(phase);
		// 꽂은 뒤의 확인: AR 은 바닥을 올려 치고(위로), AK 는 뒤로 당겨 본다
		// (SCAR 는 치지 않고 아래로 당겨 본다)
		float tapUp = straight ? SCAR_HAND_TUG.sample(phase) : rack ? 0.0F : (press ? SCAR_HAND_TUG : HAND_TAP).sample(progress);
		float tapBack = rack && !straight ? AK_HAND_TUG.sample(phase) : 0.0F;
		float slap = empty && !rack ? (press ? SCAR_HAND_PRESS : HAND_SLAP).sample(progress) : 0.0F;
		float pull = empty && rack ? AK_HAND_RACK.sample(progress) : 0.0F;
		float lift = empty && rack ? AK_HAND_RACK_LIFT.sample(progress) : 0.0F;
		float toRest = Math.max(0.0F, 1.0F - toMag - toCatch);
		(rack && !straight ? AK_MAG : carry() ? CARRY_MAG : MAG).sample(phase, mag);
		tilt(mag);

		Vector3f center = new Vector3f(rest.center()).mul(toRest)
				.add(HAND_ON_MAG[0] * toMag, HAND_ON_MAG[1] * toMag, HAND_ON_MAG[2] * toMag)
				.add(action[0] * toCatch, action[1] * toCatch, action[2] * toCatch)
				.add(mag[0] * follow + slap, mag[1] * follow + tapUp + lift, mag[2] * follow + tapBack + pull)
				// 탄창(과 그 곁의 노리쇠 멈치)이 다른 자리에 있는 총은 손도 그만큼 옮겨 간다
				.add(new Vector3f(offset()).mul(toMag))
				.add(new Vector3f(catchOffset()).mul(rack ? 0.0F : toCatch));
		Vector3f rotation = new Vector3f(rest.rotation()).mul(toRest)
				.add(HAND_ON_MAG[3] * toMag, HAND_ON_MAG[4] * toMag, HAND_ON_MAG[5] * toMag)
				.add(action[3] * toCatch, action[4] * toCatch, action[5] * toCatch)
				.add(mag[3] * follow, 0.0F, mag[4] * follow);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	// ---- 떨림과 충격
	/** 사건 뒤로 잦아드는 흔들림: 처음에 튀고 감쇠하며 몇 번 출렁인다. */
	static float impulse(float seconds, float hertz, float decay) {
		if (seconds < 0.0F || seconds > 1.0F) {
			return 0.0F;
		}
		return (float) (Math.exp(-decay * seconds) * Math.sin(2.0 * Math.PI * hertz * seconds + 0.9));
	}

	/** 서로 맞지 않는 주기의 사인파 셋을 더한 -1~1 잡음. */
	static float noise(float seconds, float seed) {
		return (float) (Math.sin(seconds * 9.1 + seed) * 0.5 + Math.sin(seconds * 15.7 + seed * 2.3) * 0.3
				+ Math.sin(seconds * 23.9 + seed * 4.1) * 0.2);
	}

	/** out = {피치, 요, 롤 (도), x, y, z (블록)}. */
	private static void shake(float progress, Shake amount, float[] out) {
		float duration = AmmoState.reloadSeconds();
		float seconds = progress * duration;
		// 소리가 나는 순간들은 이번 재장전의 시간표에서 읽는다 (총마다, 빈 총인지에 따라 다르다)
		com.ballistic.gun.ReloadTiming.Profile timing = AmmoState.reloadProfile();
		boolean rackEmpty = rack() && AmmoState.reloadFromEmpty();
		boolean slapEmpty = slapEmpty();
		float busy = (rackEmpty ? AK_BUSY_EMPTY : slapEmpty ? MP5_BUSY_EMPTY : BUSY).sample(magBoltPhase(progress));
		float[] idle = amount.idle();
		out[0] = noise(seconds, 0.0F) * idle[0] * busy;
		out[1] = noise(seconds, 1.7F) * idle[1] * busy;
		out[2] = noise(seconds, 3.1F) * idle[2] * busy;
		out[3] = noise(seconds, 5.3F) * idle[3] * busy;
		out[4] = noise(seconds, 7.9F) * idle[3] * busy;
		out[5] = 0.0F;
		addImpulse(out, amount.grab(), impulse((progress - (slapEmpty ? mpMag(GRAB) : GRAB * (rackEmpty ? AK_SCALE : magBoltEmpty() ? com.ballistic.gun.ReloadTiming.MAG_BOLT_SCALE : 1.0F))) * duration, 7.0F * amount.rate(), 11.0F * amount.rate()));
		addImpulse(out, amount.magOut(), impulse((progress - timing.magOut()) * duration, 6.0F * amount.rate(), 9.0F * amount.rate()));
		addImpulse(out, amount.magIn(), impulse((progress - timing.magIn()) * duration, 8.0F * amount.rate(), 8.0F * amount.rate()));
		// 한 발씩 넣는 총: 둘째 탄부터도 넣을 때마다 조금씩 흔들린다
		var holder = net.minecraft.client.Minecraft.getInstance().player;
		for (int i = 1; holder != null && i < AmmoState.reloadRounds() && !AmmoState.reloadBulk(); i++) {
			addImpulse(out, amount.magIn(), 0.7F * impulse(seconds - com.ballistic.gun.ReloadTiming.roundSeat(holder.getMainHandItem().getItem(), i, false,
					AmmoState.reloadFromEmpty()), 8.0F * amount.rate(), 8.0F * amount.rate()));
		}
		if (pump() != null && AmmoState.reloadFromEmpty()) {
			// 맨 앞의 펌프질: 잡아채 끝에 걸리는 순간에도 흔들린다 (밀어 닫는 순간은 아래의 노리쇠 전진이 낸다)
			addImpulse(out, amount.grab(), impulse(seconds - SG_T_OPENED, 7.0F * amount.rate(), 11.0F * amount.rate()));
		}
		// 꽂은 뒤의 확인: 바닥을 올려 치면 총이 들리고, 아래로 당겨 보면(SCAR) 반대로 끌려 내려온다
		addImpulse(out, amount.tap(), (press() ? -0.6F : 1.0F)
				* impulse((progress - timing.magTap()) * duration, 9.0F * amount.rate(), 10.0F * amount.rate()));
		if (rackEmpty) {
			// 장전손잡이를 잡아채는 순간과, 끝에 턱 닿는 순간에도 총과 화면이 흔들린다
			addImpulse(out, amount.grab(), impulse((progress - AK_T_PULL) * duration, 7.0F * amount.rate(), 11.0F * amount.rate()));
			addImpulse(out, amount.magIn(), 0.7F * impulse((progress - AK_T_PULLED) * duration, 8.0F * amount.rate(), 9.0F * amount.rate()));
		}
		if (slapEmpty) {
			// 장전손잡이를 잡아채는 순간, 끝에 턱 닿는 순간, 내리치는 순간
			addImpulse(out, amount.grab(), impulse((progress - MP5_T_PULL) * duration, 7.0F * amount.rate(), 11.0F * amount.rate()));
			addImpulse(out, amount.magIn(), 0.6F * impulse((progress - MP5_T_PULLED) * duration, 8.0F * amount.rate(), 9.0F * amount.rate()));
			addImpulse(out, amount.tap(), -1.1F * impulse((progress - MP5_T_SLAP) * duration, 9.0F * amount.rate(), 10.0F * amount.rate()));
		}
		// 꺾는 총은 빈 총이 아니어도 닫는 순간의 충격이 있다
		if (bolt() != null) {
			// 노리쇠를 잡아채 끝에 걸리는 순간 (밀어 닫는 순간은 아래의 노리쇠 전진이 낸다)
			addImpulse(out, amount.grab(), impulse(seconds - KAR_OPENED, 7.0F * amount.rate(), 11.0F * amount.rate()));
		}
		if ((AmmoState.reloadFromEmpty() || breakRefs() != null || bolt() != null) && cylinder() == null) {
			addImpulse(out, amount.boltRelease(), impulse((progress - timing.boltRelease()) * duration, 9.0F * amount.rate(), 8.0F * amount.rate()));
		}
	}

	private static void addImpulse(float[] out, float[] strength, float value) {
		out[0] += strength[0] * value;
		out[1] += strength[1] * value;
		out[2] += strength[2] * value;
		out[5] += strength[3] * value;
	}

	/** 화면이 총의 움직임을 따라가는 비율 {피치, 요, 롤}. 총이 들리고 비틀리면 시야도 조금 끌려간다. */
	private static final float[] CAMERA_FOLLOW = {-0.07F, 0.10F, 0.03F};
	/** 화면 움직임을 두 번 걸러서(2차 저역 통과) 출발과 멈춤이 모두 둥글게 된다. */
	private static final float[] cameraStage = new float[3];
	private static long cameraNanos;

	/** 재장전 중 화면 흔들림 {피치, 요, 롤} (도). 움직임이 없으면 null. */
	public static float[] cameraShake() {
		follow();
		long now = System.nanoTime();
		float dt = Math.clamp((now - cameraNanos) / 1.0E9F, 0.0F, 0.1F);
		cameraNanos = now;
		float progress = AmmoState.reloadProgress();
		float lean = 0.0F;
		if (progress >= 0.0F) {
			shake(progress, CAMERA_SHAKE, shake);
			lean = BUSY.sample(progress);
		} else {
			java.util.Arrays.fill(shake, 0.0F);
		}
		float blend = 1.0F - (float) Math.exp(-dt * CAMERA_SMOOTH_RATE);
		float moving = 0.0F;
		for (int i = 0; i < 3; i++) {
			float target = followActive ? shake[i] + CAMERA_LEAN[i] * lean + followPosition[3 + i] * CAMERA_FOLLOW[i] : 0.0F;
			cameraStage[i] += (target - cameraStage[i]) * blend;
			camera[i] += (cameraStage[i] - camera[i]) * blend;
			moving += Math.abs(camera[i]) + Math.abs(cameraStage[i]);
		}
		if (!followActive && moving < 0.01F) {
			java.util.Arrays.fill(camera, 0.0F);
			java.util.Arrays.fill(cameraStage, 0.0F);
			return null;
		}
		return camera;
	}
}
