package com.ballistic.client.render;

import static com.ballistic.client.render.ReloadAnim.key;

import com.ballistic.client.FireModeState;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;
import com.ballistic.gun.FireMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * 조정간을 돌리는 동작. 총마다 조정간의 자리가 달라 동작도 다르다. 빠르게 해치우는 동작이 아니라, 손이 하는 일이 단계마다 보이는 동작이다.
 * <ul>
 * <li>엄지식 (AR 계열): 조정간이 손잡이 바로 위 왼쪽에 있다.
 * 총을 어깨 쪽으로 당겨 총구를 든다 → 엄지가 조정간에 얹힌다(작은 충격) → 엄지에 힘이 실려 총이 조금씩 더 눌린다
 * → 조정간이 넘어가며 딸깍 → 반동으로 되튄다 → 잠깐 그대로 두고 눈으로 확인한다 → 사격 자세로 돌아오며 살짝 지나쳤다가 멎는다.</li>
 * <li>쓸어내리기식 (AK 계열): 오른쪽 면의 긴 철판 레버다.
 * 오른손이 손잡이를 놓으며 왼손이 무게를 받는다(총 뒤가 조금 처진다) → 오른쪽 면이 위로 오게 눕힌다 → 손가락이 레버에 닿는다(작은 충격)
 * → 뻑뻑한 레버에 힘이 실린다 → 레버가 홈에 걸리며 철컥, 총이 미는 쪽으로 눌렸다가 되튄다 → 손이 손잡이로 돌아가며 총이 선다
 * → 손잡이를 다시 쥐는 충격 → 살짝 지나쳤다가 멎는다.</li>
 * </ul>
 */
public final class FireModeAnim {
	/** 걸리는 시간 (초) 과 조정간이 걸리는 시점 (진행도). */
	private static final float THUMB_SECONDS = 0.72F;
	private static final float THUMB_CLICK = 0.50F;
	private static final float SWEEP_SECONDS = 0.98F;
	private static final float SWEEP_CLICK = 0.52F;
	/** 조정간이 실제로 도는 구간의 길이 (진행도). 걸리는 시점에 끝난다. */
	private static final float THUMB_TURN = 0.07F;
	private static final float SWEEP_TURN = 0.07F;
	/** 손(가락)이 조정간에 닿는 시점 / 손잡이를 다시 쥐는 시점 (진행도). */
	private static final float THUMB_TOUCH = 0.28F;
	private static final float SWEEP_TOUCH = 0.37F;
	private static final float SWEEP_REGRIP = 0.85F;

	/** 총 자세 {x, y, z, 피치(총구 위로 +), 요(총구 왼쪽으로 +), 롤(윗면이 오른쪽으로 -)}. */
	private static final float[] REST = {0, 0, 0, 0, 0, 0};
	// ---- 엄지식
	// 총을 들어 올리거나 왼쪽으로 내밀면 화면 아래에서 오른팔의 끝(잘린 면)이 드러난다. 그래서 반대로 움직인다:
	// 총을 어깨 쪽으로 당겨 내리면서 총구를 든다. 팔은 화면 밖으로 더 들어가고, 손잡이 위의 조정간은 눈앞으로 온다.
	/** 총을 당겨 총구를 든다 / 엄지가 얹히며 자리를 잡는다. */
	private static final float[] THUMB_CANT = {0.004F, -0.012F, 0.020F, 7.0F, 3.0F, -4.0F};
	private static final float[] THUMB_SET = {0.004F, -0.013F, 0.022F, 7.4F, 3.3F, -4.6F};
	/** 엄지에 힘이 실린다 / 조정간이 넘어가는 순간 / 되튄다. */
	private static final float[] THUMB_LOAD = {0.005F, -0.014F, 0.023F, 7.7F, 3.6F, -5.4F};
	private static final float[] THUMB_PRESS = {0.005F, -0.017F, 0.026F, 8.6F, 4.0F, -7.0F};
	private static final float[] THUMB_REBOUND = {0.004F, -0.011F, 0.020F, 6.6F, 2.9F, -3.6F};
	/** 눈으로 확인한다 / 총구를 내리며 살짝 지나친다. */
	private static final float[] THUMB_CHECK = {0.004F, -0.012F, 0.019F, 6.6F, 2.8F, -3.6F};
	private static final float[] THUMB_OVER = {-0.001F, 0.002F, -0.002F, -0.8F, -0.3F, 0.6F};
	private static final Track THUMB_GUN = new Track(
			key(0.00F, Ease.SMOOTH, REST), key(0.20F, Ease.OUT, THUMB_CANT), key(0.30F, Ease.SMOOTH, THUMB_SET),
			key(0.43F, Ease.SMOOTH, THUMB_LOAD), key(THUMB_CLICK, Ease.IN, THUMB_PRESS), key(0.58F, Ease.OUT, THUMB_REBOUND),
			key(0.72F, Ease.SMOOTH, THUMB_CHECK), key(0.91F, Ease.SMOOTH, THUMB_OVER), key(1.00F, Ease.SMOOTH, REST));
	/** 엄지를 뻗느라 오른손목이 꺾이는 정도 (0~1) 와 그 양 {x, y, z (px), 회전 x, y, z (도)}. 손은 손잡이에서 움직이지 않는다 (팔 끝이 드러나지 않게). */
	private static final Track THUMB_HAND = new Track(
			key(0.00F, 0), key(0.10F, 0), key(THUMB_TOUCH, Ease.OUT, 1), key(0.60F, 1), key(0.82F, Ease.SMOOTH, 0), key(1.00F, 0));
	private static final float[] THUMB_HAND_REACH = {0.0F, 0.0F, 0.0F, -2.0F, 0.0F, 0.0F};

	// ---- 쓸어내리기식
	/** 오른손이 손잡이를 놓아 왼손이 무게를 받는다: 총 뒤가 조금 처지고 눕기 시작한다. */
	private static final float[] SWEEP_LOOSEN = {-0.010F, 0.004F, 0.010F, 2.6F, -1.0F, 5.0F};
	/** 오른쪽 면이 위로 오게 눕힌다 / 손가락이 닿으며 자리를 잡는다. */
	private static final float[] SWEEP_CANT = {-0.035F, 0.030F, 0.030F, 6.0F, -4.0F, 17.0F};
	private static final float[] SWEEP_SET = {-0.036F, 0.029F, 0.031F, 5.8F, -4.2F, 17.6F};
	/** 손이 돌아가는 동안 총이 선다 / 손잡이를 다시 쥔다 / 살짝 지나친다. */
	private static final float[] SWEEP_BACK = {-0.024F, 0.020F, 0.021F, 4.0F, -2.6F, 11.0F};
	private static final float[] SWEEP_GRIP = {-0.004F, 0.003F, 0.006F, 0.8F, -0.5F, 2.0F};
	private static final float[] SWEEP_OVER = {0.002F, -0.002F, -0.002F, -0.5F, 0.3F, -1.1F};
	private static final Track SWEEP_GUN = new Track(
			key(0.00F, Ease.SMOOTH, REST), key(0.14F, Ease.SMOOTH, SWEEP_LOOSEN), key(0.30F, Ease.OUT, SWEEP_CANT),
			key(0.39F, Ease.SMOOTH, SWEEP_SET), key(0.66F, Ease.SMOOTH, SWEEP_SET), key(0.76F, Ease.SMOOTH, SWEEP_BACK),
			key(SWEEP_REGRIP, Ease.OUT, SWEEP_GRIP), key(0.94F, Ease.SMOOTH, SWEEP_OVER), key(1.00F, Ease.SMOOTH, REST));
	/** 레버를 미는 쪽으로 총이 눌리는 양 (내릴 때 기준, 올릴 때는 반대). */
	private static final float[] SWEEP_PRESS = {0.0F, -0.012F, 0.0F, -2.6F, 0.0F, 3.0F};
	/** 레버를 미는 힘 (0~1). 뻑뻑해서 처음에는 천천히 실리다가, 걸리는 순간에 가장 세고 곧 풀리며 조금 되튄다. */
	private static final Track SWEEP_FORCE = new Track(
			key(0.00F, 0), key(0.40F, 0), key(0.47F, Ease.SMOOTH, 0.4F), key(SWEEP_CLICK, Ease.IN, 1), key(0.60F, Ease.OUT, -0.18F),
			key(0.68F, Ease.SMOOTH, 0), key(1.00F, 0));
	/** 오른손이 손잡이를 떠나 레버에 가 있는 정도 (0~1) 와, 그때 손잡이 자리에서 옮겨 가는 양 {x, y, z (px), 회전 x, y, z (도)}. */
	private static final Track SWEEP_HAND = new Track(
			key(0.00F, 0), key(0.07F, 0), key(0.34F, Ease.OUT, 1), key(0.63F, 1), key(SWEEP_REGRIP, Ease.SMOOTH, 0), key(1.00F, 0));
	private static final float[] SWEEP_HAND_AT_LEVER = {0.7F, 2.3F, -2.1F, -9.0F, 0.0F, 0.0F};
	/** 레버를 따라 손이 내려가는(올라가는) 거리 (px). */
	private static final float SWEEP_HAND_TRAVEL = 0.75F;

	/** 사건별 떨림 {피치, 요, 롤 (도)}: 손이 닿음, 조정간이 걸림, 손잡이를 다시 쥠. */
	private static final float[] THUMB_TOUCH_SHAKE = {-0.25F, 0.15F, -0.6F};
	private static final float[] THUMB_SNAP = {0.6F, -0.3F, 1.5F};
	private static final float[] SWEEP_TOUCH_SHAKE = {-0.4F, -0.2F, 0.9F};
	private static final float[] SWEEP_SNAP = {-1.0F, 0.4F, -2.0F};
	private static final float[] SWEEP_REGRIP_SHAKE = {0.7F, -0.3F, -0.9F};

	/** 화면: 총 쪽으로 눈이 가는 정도 (0~1), 그때의 고개 {피치(아래로 +), 요, 롤} (도), 걸리는 순간의 흔들림. */
	private static final Track THUMB_LOOK = new Track(
			key(0.00F, 0), key(0.26F, Ease.SMOOTH, 1), key(0.70F, 1), key(1.00F, Ease.SMOOTH, 0));
	private static final Track SWEEP_LOOK = new Track(
			key(0.00F, 0), key(0.32F, Ease.SMOOTH, 1), key(0.68F, 1), key(1.00F, Ease.SMOOTH, 0));
	private static final float[] THUMB_LEAN = {0.7F, -0.2F, -0.3F};
	private static final float[] SWEEP_LEAN = {1.3F, 0.4F, 0.8F};
	private static final float[] CAMERA_SNAP = {0.3F, 0.0F, 0.45F};
	/** 정조준 중에는 조준선이 크게 벗어나지 않게 동작을 줄인다. */
	private static final float AIM_KEEP = 0.3F;

	private static final float[] gun = new float[6];
	private static final float[] camera = new float[3];

	private FireModeAnim() {
	}

	public static float seconds(boolean sweep) {
		return sweep ? SWEEP_SECONDS : THUMB_SECONDS;
	}

	public static float click(boolean sweep) {
		return sweep ? SWEEP_CLICK : THUMB_CLICK;
	}

	/** 그 시점(진행도)에 일어난 사건의 떨림: 빠르게 떨다 멎는다. 아직 일어나지 않았으면 0. */
	private static float ring(float progress, float at, boolean sweep, float hertz, float decay) {
		return ReloadAnim.impulse((progress - at) * seconds(sweep), hertz, decay);
	}

	/** 레버를 내리는 쪽이면 +1, 올리는 쪽이면 -1 (단발 쪽이 아래다). */
	private static float direction() {
		return FireModeState.to() == FireMode.SEMI ? 1.0F : -1.0F;
	}

	/** 1인칭 총(과 팔)에 조정간을 돌리는 자세를 적용한다. */
	public static void applyGunPose(PoseStack poseStack, float mirror, float aim) {
		float progress = FireModeState.progress();
		if (progress < 0.0F) {
			return;
		}
		boolean sweep = FireModeState.sweep();
		(sweep ? SWEEP_GUN : THUMB_GUN).sample(progress, gun);
		float pitch = 0.0F;
		float yaw = 0.0F;
		float roll = 0.0F;
		if (sweep) {
			float direction = direction();
			float force = SWEEP_FORCE.sample(progress) * direction;
			for (int i = 0; i < 6; i++) {
				gun[i] += SWEEP_PRESS[i] * force;
			}
			float touch = ring(progress, SWEEP_TOUCH, true, 9.0F, 15.0F);
			float snap = ring(progress, SWEEP_CLICK, true, 12.0F, 15.0F) * direction;
			float regrip = ring(progress, SWEEP_REGRIP, true, 8.0F, 13.0F);
			pitch = SWEEP_TOUCH_SHAKE[0] * touch + SWEEP_SNAP[0] * snap + SWEEP_REGRIP_SHAKE[0] * regrip;
			yaw = SWEEP_TOUCH_SHAKE[1] * touch + SWEEP_SNAP[1] * snap + SWEEP_REGRIP_SHAKE[1] * regrip;
			roll = SWEEP_TOUCH_SHAKE[2] * touch + SWEEP_SNAP[2] * snap + SWEEP_REGRIP_SHAKE[2] * regrip;
		} else {
			float touch = ring(progress, THUMB_TOUCH, false, 10.0F, 16.0F);
			float snap = ring(progress, THUMB_CLICK, false, 12.0F, 16.0F);
			pitch = THUMB_TOUCH_SHAKE[0] * touch + THUMB_SNAP[0] * snap;
			yaw = THUMB_TOUCH_SHAKE[1] * touch + THUMB_SNAP[1] * snap;
			roll = THUMB_TOUCH_SHAKE[2] * touch + THUMB_SNAP[2] * snap;
		}
		float keep = 1.0F - (1.0F - AIM_KEEP) * aim;
		poseStack.translate(mirror * gun[0] * keep, gun[1] * keep, gun[2] * keep);
		poseStack.rotateDegrees(Axis.YP, mirror * (gun[4] + yaw) * keep);
		poseStack.rotateDegrees(Axis.XP, (gun[3] + pitch) * keep);
		poseStack.rotateDegrees(Axis.ZP, mirror * (gun[5] + roll) * keep);
	}

	/** 오른손의 자세. 엄지식은 엄지를 뻗느라 조금 올라가고, 쓸어내리기식은 손잡이를 떠나 레버까지 간다. */
	public static GunRefs.Hand rightHand(GunRefs.Hand rest) {
		float progress = FireModeState.progress();
		if (progress < 0.0F) {
			return rest;
		}
		boolean sweep = FireModeState.sweep();
		float at = (sweep ? SWEEP_HAND : THUMB_HAND).sample(progress);
		if (at <= 0.0F) {
			return rest;
		}
		float[] h = sweep ? SWEEP_HAND_AT_LEVER : THUMB_HAND_REACH;
		// 쓸어내리기식: 레버의 지금 자리를 따라간다 (바꾸기 전 자리에서 바꾼 뒤 자리로)
		float along = sweep ? (0.5F - turned(progress, true)) * direction() * SWEEP_HAND_TRAVEL : 0.0F;
		Vector3f center = new Vector3f(rest.center()).add(h[0] * at, (h[1] + along) * at, h[2] * at);
		Vector3f rotation = new Vector3f(rest.rotation()).add(h[3] * at, h[4] * at, h[5] * at);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/** 조정간을 돌리는 중 화면 움직임 {피치, 요, 롤} (도): 눈이 총 쪽으로 갔다가 돌아오고, 걸리는 순간 조금 흔들린다. 아니면 null. */
	public static float[] cameraShake() {
		float progress = FireModeState.progress();
		if (progress < 0.0F) {
			return null;
		}
		boolean sweep = FireModeState.sweep();
		float look = (sweep ? SWEEP_LOOK : THUMB_LOOK).sample(progress);
		float[] lean = sweep ? SWEEP_LEAN : THUMB_LEAN;
		float snap = ring(progress, click(sweep), sweep, 5.0F, 9.0F) * (sweep ? direction() : 1.0F);
		// 정조준 중에는 눈을 조준선에서 떼지 않는다
		float keep = com.ballistic.client.AimState.isAiming() ? AIM_KEEP * 0.5F : 1.0F;
		for (int i = 0; i < 3; i++) {
			camera[i] = (lean[i] * look + CAMERA_SNAP[i] * snap) * keep;
		}
		return camera;
	}

	/** 조정간이 새 자리로 돌아간 정도 (0~1). */
	private static float turned(float progress, boolean sweep) {
		float t = Math.clamp((progress - (click(sweep) - (sweep ? SWEEP_TURN : THUMB_TURN))) / (sweep ? SWEEP_TURN : THUMB_TURN), 0.0F, 1.0F);
		return t * t;           // 버티다가 한순간에 넘어간다
	}

	/** 조정간의 지금 각도 (도). 바꾸는 중이면 두 자리 사이를 돈다. */
	public static float selectorAngle(ItemStack stack, GunRefs.Selector selector, boolean live) {
		float progress = live ? FireModeState.progress() : -1.0F;
		if (progress < 0.0F) {
			return selector.angle(FireModeState.mode(stack));
		}
		float turned = turned(progress, FireModeState.sweep());
		float a = selector.angle(FireModeState.from());
		return a + (selector.angle(FireModeState.to()) - a) * turned;
	}
}
