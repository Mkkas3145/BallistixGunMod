package com.ballistic.client.render;

import com.ballistic.client.InspectState;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import static com.ballistic.client.render.ReloadAnim.key;

/**
 * 총기 둘러보기 모션 (HK416 기준 수치). 진행도 0~1 에 따라 총 자세, 왼손, 장전손잡이를 키프레임으로 움직인다.
 * 두 손으로 총을 쥔 채 다룬다 (왼손은 장전손잡이를 당길 때만 핸드가드를 떠난다).
 * <ol>
 * <li>총을 얼굴 앞으로 들어 올려 왼쪽 면(조정간·노리쇠 멈치)을 본다. 보는 동안 손목을 천천히 더 돌린다</li>
 * <li>총을 수평에 가깝게 세우고 왼손을 핸드가드에서 떼어 장전손잡이를 잡는다</li>
 * <li>장전손잡이를 조금 당기고, 총 윗면을 왼쪽으로 눕혀 약실을 들여다본다</li>
 * <li>손잡이를 놓는다. 노리쇠가 전진하며 총이 앞으로 튄다</li>
 * <li>왼손이 핸드가드로 돌아가는 동안 총을 더 눕혀 반대쪽을 훑어본다</li>
 * <li>총을 수평으로 세워 어깨 쪽에 당겼다가 앞으로 밀어 내며 다시 겨눈다</li>
 * </ol>
 * 손 좌표는 총 모델 좌표(px), 총 자세는 블록·도 단위. 값의 뜻과 부호는 ReloadAnim 과 같다.
 */
public final class InspectAnim {
	/** 왼손이 장전손잡이를 잡음 / 다 당김 / 놓음 (충격·소리 시점). */
	private static final float GRAB = 0.35F;
	private static final float PULLED = 0.41F;
	public static final float RELEASE = 0.595F;

	/** 장전손잡이를 당기는 거리 (px). 약실만 보이면 되므로 끝까지 당기지 않는다. */
	private static final float HANDLE_PULL = 2.8F;

	/** 총 자세 {x, y, z, 피치(총구 위로 +), 요(총구 왼쪽으로 +), 롤(윗면이 오른쪽으로 -)}. */
	private static final float[] REST = {0, 0, 0, 0, 0, 0};
	/** 왼쪽 면을 본다 / 보면서 손목을 더 돌린다. */
	private static final float[] LOOK_LEFT = {-0.11F, 0.075F, 0.09F, 27.0F, 19.0F, -24.0F};
	private static final float[] LOOK_LEFT_TURN = {-0.12F, 0.086F, 0.096F, 31.0F, 24.0F, -30.0F};
	/** 장전손잡이를 잡기 좋게 총을 세운다 / 당기는 힘에 총이 어깨 쪽으로 끌려온다. */
	private static final float[] HANDLE = {-0.08F, 0.055F, 0.085F, 17.0F, 16.0F, -4.0F};
	private static final float[] HANDLE_PULLED = {-0.085F, 0.048F, 0.097F, 14.5F, 14.0F, -1.5F};
	/** 윗면을 왼쪽으로 눕혀 약실 쪽을 위로 보이게 한다 / 노리쇠가 전진하는 순간 앞으로 튄다. */
	private static final float[] PEEK = {-0.13F, 0.06F, 0.10F, 20.0F, 6.0F, 38.0F};
	private static final float[] PEEK_HIT = {-0.13F, 0.063F, 0.087F, 22.5F, 5.0F, 34.5F};
	/** 더 눕혀 반대쪽을 본다 / 보면서 총구 쪽을 조금 돌린다. */
	private static final float[] LOOK_RIGHT = {-0.15F, 0.05F, 0.09F, 14.0F, -4.0F, 58.0F};
	private static final float[] LOOK_RIGHT_TURN = {-0.16F, 0.058F, 0.096F, 18.0F, -9.0F, 64.0F};
	/** 복귀 준비: 총을 먼저 수평으로 세워 어깨 쪽에 당겨 둔다. */
	private static final float[] READY = {-0.03F, 0.012F, 0.075F, 3.5F, 3.0F, -4.0F};

	private static final Track GUN = new Track(
			key(0.00F, Ease.SMOOTH, REST), key(0.09F, Ease.OUT, LOOK_LEFT), key(0.22F, Ease.SMOOTH, LOOK_LEFT_TURN),
			key(0.30F, Ease.SMOOTH, HANDLE), key(0.365F, Ease.SMOOTH, HANDLE), key(0.41F, Ease.IN, HANDLE_PULLED),
			key(0.50F, Ease.SMOOTH, PEEK), key(0.59F, Ease.SMOOTH, PEEK), key(0.605F, Ease.IN, PEEK_HIT),
			key(0.645F, Ease.OUT, PEEK), key(0.72F, Ease.SMOOTH, LOOK_RIGHT), key(0.83F, Ease.SMOOTH, LOOK_RIGHT_TURN),
			key(0.92F, Ease.SMOOTH, READY), key(0.98F, Ease.OUT, REST), key(1.00F, Ease.SMOOTH, REST));

	/** 왼손 자세: 총 왼쪽에서 장전손잡이 걸쇠를 손가락으로 건다. {x, y, z, 회전x, 회전y, 회전z} */
	private static final float[] HAND_ON_HANDLE = {5.6F, 9.9F, 16.2F, 60.0F, -34.0F, 0.0F};
	/** 왼손이 장전손잡이에 가 있는 정도 (0 = 핸드가드). 뻗을 때는 빠르게 가서 천천히 멈춘다. */
	private static final Track HAND_TO_HANDLE = new Track(
			key(0.00F, 0), key(0.27F, 0), key(GRAB, Ease.OUT, 1), key(0.615F, 1), key(0.72F, 0), key(1.00F, 0));
	/** 장전손잡이가 당겨진 정도 (0~1). 놓으면 스프링 힘으로 한순간에 돌아간다. */
	private static final Track PULL = new Track(
			key(0.00F, 0), key(0.37F, 0), key(PULLED, Ease.IN, 1), key(0.59F, 1), key(0.60F, Ease.IN, 0), key(1.00F, 0));
	/** 손잡이를 놓으며 손을 옆으로 튕겨 뗀다. 손잡이 자세에 더해지는 x (px). */
	private static final Track HAND_FLICK = new Track(
			key(0.00F, 0), key(0.59F, 0), key(0.625F, Ease.OUT, -2.6F), key(0.72F, 0), key(1.00F, 0));

	/** 손이 총을 다루는 구간 (이 안에서만 잔떨림과 고개 기울임이 있다). */
	private static final Track BUSY = new Track(key(0.00F, 0), key(0.10F, 1), key(0.88F, 1), key(1.00F, 0));

	/** 총의 잔떨림 {피치, 요, 롤 (도), 위치 (블록)} 과 사건별 충격 {피치, 요, 롤 (도), 뒤로 밀림 (블록)}. */
	private static final float[] GUN_IDLE = {0.55F, 0.5F, 0.75F, 0.0028F};
	private static final float[] GUN_GRAB = {-1.0F, 0.6F, -1.5F, 0.0F};
	private static final float[] GUN_PULLED = {-1.6F, -0.7F, 1.4F, 0.005F};
	private static final float[] GUN_RELEASE = {2.2F, -1.6F, -2.6F, -0.014F};
	/** 화면(카메라)이 받는 같은 사건들. 느리고 길게 출렁인다. */
	private static final float CAMERA_RATE = 0.4F;
	private static final float[] CAMERA_IDLE = {0.08F, 0.06F, 0.10F, 0.0F};
	private static final float[] CAMERA_GRAB = {0.5F, -0.3F, 0.7F, 0.0F};
	private static final float[] CAMERA_PULLED = {0.9F, 0.4F, -0.8F, 0.0F};
	private static final float[] CAMERA_RELEASE = {-1.9F, 0.8F, 1.6F, 0.0F};
	/** 둘러보는 동안 고개가 총 쪽으로 숙여지는 정도 {피치(아래로 +), 요, 롤} (도). */
	private static final float[] CAMERA_LEAN = {2.6F, -0.8F, 0.0F};
	/** 화면이 총의 움직임을 따라가는 비율 {피치, 요, 롤}. 총을 눕히면 고개도 아주 조금 따라 기운다. */
	private static final float[] CAMERA_FOLLOW = {-0.06F, 0.09F, 0.022F};
	private static final float CAMERA_SMOOTH_RATE = 14.0F;

	/** 총 자세가 키프레임을 따라가는 스프링. 살펴보는 동작이라 재장전보다 조금 무르게 따라간다. */
	private static final float FOLLOW_STIFFNESS = 340.0F;
	private static final float FOLLOW_DAMPING = 20.0F;
	/** 도중에 끊겼을 때 왼손이 핸드가드로 돌아가는 시간 (초). */
	private static final float HAND_RETURN_SECONDS = 0.18F;

	private static final float[] gun = new float[6];
	private static final float[] shake = new float[6];
	private static final float[] camera = new float[3];
	private static final float[] cameraStage = new float[3];
	private static final float[] followPosition = new float[6];
	private static final float[] followVelocity = new float[6];
	private static long followNanos;
	private static boolean followActive;
	private static long cameraNanos;
	private static float cancelProgress = -1.0F;
	private static long cancelNanos;

	private InspectAnim() {
	}

	/** 도중에 끊겼다. 총은 스프링으로, 왼손은 짧은 시간에 걸쳐 제자리로 돌아간다. */
	public static void onCancel(float progress) {
		cancelProgress = progress;
		cancelNanos = System.nanoTime();
	}

	private static void follow() {
		long now = System.nanoTime();
		float dt = Math.clamp((now - followNanos) / 1.0E9F, 0.0F, 0.1F);
		followNanos = now;
		float progress = InspectState.progress();
		if (progress >= 0.0F) {
			GUN.sample(progress, gun);
			followActive = true;
		} else if (followActive) {
			java.util.Arrays.fill(gun, 0.0F);
		} else {
			return;
		}
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 6; i++) {
				followVelocity[i] += ((gun[i] - followPosition[i]) * FOLLOW_STIFFNESS - followVelocity[i] * FOLLOW_DAMPING) * step;
				followPosition[i] += followVelocity[i] * step;
			}
		}
		float energy = 0.0F;
		for (int i = 0; i < 6; i++) {
			float scale = i < 3 ? 100.0F : 1.0F;
			energy += Math.abs(followPosition[i] * scale) + Math.abs(followVelocity[i] * scale) * 0.05F;
		}
		if (progress < 0.0F && energy < 0.02F) {
			followActive = false;
			java.util.Arrays.fill(followPosition, 0.0F);
			java.util.Arrays.fill(followVelocity, 0.0F);
		}
	}

	/** 1인칭 총(과 팔)에 둘러보기 자세를 적용한다. */
	public static void applyGunPose(PoseStack poseStack, float mirror) {
		follow();
		if (!followActive) {
			return;
		}
		float[] pose = followPosition;
		float progress = InspectState.progress();
		if (progress >= 0.0F) {
			shake(progress, 1.0F, GUN_IDLE, GUN_GRAB, GUN_PULLED, GUN_RELEASE, shake);
		} else {
			java.util.Arrays.fill(shake, 0.0F);
		}
		poseStack.translate(mirror * pose[0] + shake[3], pose[1] + shake[4], pose[2] + shake[5]);
		poseStack.rotateDegrees(Axis.YP, mirror * (pose[4] + shake[1]));
		poseStack.rotateDegrees(Axis.XP, pose[3] + shake[0]);
		poseStack.rotateDegrees(Axis.ZP, mirror * (pose[5] + shake[2]));
	}

	/** 장전손잡이가 뒤로 당겨진 거리 (px). 둘러보는 중이 아니면 0. */
	public static float handlePull() {
		float progress = InspectState.progress();
		return progress < 0.0F ? 0.0F : PULL.sample(progress) * HANDLE_PULL;
	}

	/** 둘러보는 중 왼손의 자세. 둘러보는 중이 아니면 rest 를 그대로 돌려준다. */
	public static GunRefs.Hand leftHand(GunRefs.Hand rest) {
		float progress = InspectState.progress();
		float keep = 1.0F;
		if (progress < 0.0F) {
			// 끊긴 직후: 끊긴 순간의 자세에서 제자리로 부드럽게 돌아간다
			float since = (System.nanoTime() - cancelNanos) / 1.0E9F;
			if (cancelProgress < 0.0F || since >= HAND_RETURN_SECONDS) {
				cancelProgress = -1.0F;
				return rest;
			}
			progress = cancelProgress;
			float t = since / HAND_RETURN_SECONDS;
			keep = 1.0F - t * t * (3.0F - 2.0F * t);
		}
		float toHandle = HAND_TO_HANDLE.sample(progress) * keep;
		if (toHandle <= 0.0F) {
			return rest;
		}
		float pull = keep < 1.0F ? 0.0F : PULL.sample(progress) * HANDLE_PULL;
		float flick = HAND_FLICK.sample(progress);
		float toRest = 1.0F - toHandle;
		Vector3f center = new Vector3f(rest.center()).mul(toRest)
				.add((HAND_ON_HANDLE[0] + flick) * toHandle, HAND_ON_HANDLE[1] * toHandle, (HAND_ON_HANDLE[2] + pull) * toHandle);
		Vector3f rotation = new Vector3f(rest.rotation()).mul(toRest)
				.add(HAND_ON_HANDLE[3] * toHandle, HAND_ON_HANDLE[4] * toHandle, HAND_ON_HANDLE[5] * toHandle);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/** out = {피치, 요, 롤 (도), x, y, z (블록)}. */
	private static void shake(float progress, float rate, float[] idle, float[] grab, float[] pulled, float[] release, float[] out) {
		float duration = InspectState.seconds();
		float seconds = progress * duration;
		float busy = BUSY.sample(progress);
		out[0] = ReloadAnim.noise(seconds, 0.6F) * idle[0] * busy;
		out[1] = ReloadAnim.noise(seconds, 2.3F) * idle[1] * busy;
		out[2] = ReloadAnim.noise(seconds, 3.7F) * idle[2] * busy;
		out[3] = ReloadAnim.noise(seconds, 5.9F) * idle[3] * busy;
		out[4] = ReloadAnim.noise(seconds, 8.5F) * idle[3] * busy;
		out[5] = 0.0F;
		addImpulse(out, grab, ReloadAnim.impulse((progress - GRAB) * duration, 7.0F * rate, 11.0F * rate));
		addImpulse(out, pulled, ReloadAnim.impulse((progress - PULLED) * duration, 6.0F * rate, 10.0F * rate));
		addImpulse(out, release, ReloadAnim.impulse((progress - RELEASE) * duration, 9.0F * rate, 8.0F * rate));
	}

	private static void addImpulse(float[] out, float[] strength, float value) {
		out[0] += strength[0] * value;
		out[1] += strength[1] * value;
		out[2] += strength[2] * value;
		out[5] += strength[3] * value;
	}

	/** 둘러보는 중 화면 움직임 {피치, 요, 롤} (도). 움직임이 없으면 null. */
	public static float[] cameraShake() {
		follow();
		long now = System.nanoTime();
		float dt = Math.clamp((now - cameraNanos) / 1.0E9F, 0.0F, 0.1F);
		cameraNanos = now;
		float progress = InspectState.progress();
		float lean = 0.0F;
		if (progress >= 0.0F) {
			shake(progress, CAMERA_RATE, CAMERA_IDLE, CAMERA_GRAB, CAMERA_PULLED, CAMERA_RELEASE, shake);
			lean = BUSY.sample(progress);
		} else {
			java.util.Arrays.fill(shake, 0.0F);
		}
		// 두 번 걸러서 출발과 멈춤이 모두 둥글게 된다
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
