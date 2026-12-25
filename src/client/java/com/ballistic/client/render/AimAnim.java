package com.ballistic.client.render;

import com.ballistic.client.AimState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * 정조준에 들어가고 나올 때의 총 움직임. 총이 조준 위치로 곧게 미끄러져 가는 기본 이동(GunHandRenderer.applyAim) 위에
 * 사람이 총을 어깨로 끌어 올리는 몸짓을 얹는다.
 * <ul>
 * <li>들어갈 때: 총을 몸 쪽으로 당겨 붙이면서 윗면이 안쪽으로 살짝 기울고, 총구가 조금 숙었다가 표적으로 올라온다.
 * 조준 위치에 다 닿은 뒤에는 견착을 굳히며 자리를 잡는다 (눈앞에 기계처럼 딱 멈추지 않는다. 아래 SETTLE 참고).</li>
 * <li>나올 때: 견착을 풀며 총이 앞으로 조금 밀려 나가고, 반대로 기울었다가 선다. 들어갈 때보다 작고 빠르다.</li>
 * </ul>
 * 만드는 방법: 조준을 바꾸는 순간 축마다 한 번씩 밀어 주고(충격), 감쇠 스프링이 그것을 되돌린다.
 * 시간표가 아니라 스프링이라서 도중에 조준을 다시 바꿔도 끊기지 않고 이어지며, 가만히 있으면 반드시 0 으로 돌아간다.
 * 즉 조준을 마친 뒤의 자세(조준선 정렬)는 건드리지 않는다.
 */
public final class AimAnim {
	/** 스프링: 초당 약 2.5번 출렁이는 빠르기에, 한 번만 살짝 지나치고 멎는 감쇠. 약 0.3초면 가라앉는다. */
	private static final float STIFFNESS = 250.0F;
	private static final float DAMPING = 23.0F;
	/** 충격을 싣는 빠르기 (1/초). 한 프레임에 뚝 튀지 않고 약 0.03초에 걸쳐 실린다. */
	private static final float FEED_RATE = 34.0F;

	/** 축: 좌우·상하·앞뒤 이동(블록), 총구 들림·좌우 틀어짐·기울어짐(도). */
	private static final int X = 0, Y = 1, Z = 2, PITCH = 3, YAW = 4, ROLL = 5;
	/**
	 * 조준에 들어갈 때의 충격 (블록/초, 도/초; 오른손잡이 기준).
	 * 아래로 살짝 가라앉고(-y), 몸 쪽으로 당겨지고(+z), 총구가 숙고(-피치) 안쪽으로 틀리며(+요), 윗면이 안쪽으로 기운다(-롤).
	 */
	private static final float[] RAISE = {0.0F, -0.42F, 0.50F, -58.0F, 34.0F, -150.0F};
	/** 조준에서 나올 때의 충격: 앞으로 밀려 나가고(-z), 총구가 조금 들리고, 반대로 기운다. */
	private static final float[] LOWER = {0.0F, -0.22F, -0.30F, 30.0F, -18.0F, 85.0F};
	/*
	 * 조준 위치에 다 닿은 뒤의 자리 잡기. 총이 눈앞에서 딱 멈추지 않고, 사람이 견착을 굳히며 자세를 잡는 것처럼 움직인다.
	 * 한 번 밀고 스프링으로 되돌리면 모든 축이 같은 박자로 출렁여서 용수철 장난감처럼 보인다. 그래서 축마다 따로 만든다:
	 *  - 개머리판을 어깨에 눌러 붙인다: 총이 몸 쪽으로 짧게 당겨졌다가 조금만 풀린다 (출렁이지 않는다).
	 *  - 그 힘으로 총구가 살짝 숙었다가 돌아오고, 뺨을 대면서 총이 조금 기울었다 선다.
	 *  - 축마다 빠르기와 시작 시각이 달라서 움직임이 한 덩어리로 겹치지 않는다. 총구(상하)가 먼저, 기울기가 그다음, 좌우가 마지막.
	 *  - 그 위에 손의 잔떨림이 얹혔다가 반 초쯤에 걸쳐 사라진다.
	 */
	/** 자리 잡기가 이어지는 시간 (초). */
	private static final float SETTLE_SECONDS = 0.75F;
	/** 어깨에 눌러 붙이는 당김 (블록)과 내려앉음. */
	private static final float SETTLE_PULL = 0.0045F;
	private static final float SETTLE_DROP = -0.0018F;
	/** 축마다 {크기 (도), 빠르기 (Hz), 잦아드는 빠르기 (1/초), 시작 시각 (초)}: 총구 상하, 좌우, 기울기. */
	private static final float[] SETTLE_PITCH = {-0.3F, 3.4F, 9.5F, 0.0F};
	private static final float[] SETTLE_YAW = {0.12F, 4.3F, 8.0F, 0.07F};
	private static final float[] SETTLE_ROLL = {0.42F, 2.6F, 7.0F, 0.035F};
	/** 손의 잔떨림 {피치, 요, 롤 (도)}과 사라지는 빠르기 (1/초). */
	private static final float[] SETTLE_TREMOR = {0.04F, 0.035F, 0.055F};
	private static final float SETTLE_TREMOR_DECAY = 5.5F;
	/** 회전의 중심: 어깨 견착 부근 (FireControl 의 반동과 같은 자리, 블록). */
	private static final float PIVOT_Y = -0.06F;
	private static final float PIVOT_Z = 0.55F;

	private static final float[] position = new float[6];
	private static final float[] velocity = new float[6];
	private static final float[] pending = new float[6];
	private static boolean wasAiming;
	/** 이번 조준에서 조준 위치에 닿은 시각. 아직 안 닿았으면 0. */
	private static long settledNanos;
	private static final float[] settle = new float[6];
	private static long lastNanos;

	/*
	 * 조준 모션 중의 화면 움직임. 총만 움직이면 화면이 남의 일처럼 가만히 있어서, 총을 어깨로 끌어 올리는 몸짓이
	 * 머리에도 실리게 한다. 아주 작다: 화면이 총과 같은 쪽으로 살짝 기울고(롤) 조금 숙었다가(피치) 돌아온다.
	 * 조준 위치에 닿는 순간에는 개머리판이 어깨에 붙는 충격으로 한 번 더 살짝 끄덕인다.
	 * 스프링이라 반드시 0 으로 돌아가고, 조준 방향(탄이 나가는 곳)은 바뀌지 않는다 (화면만 돈다. 총은 GunHandRenderer 가 되돌린다).
	 */
	/** 화면 스프링: 총보다 조금 느리고 무겁다 (머리는 총보다 늦게 따라온다). 거의 지나치지 않고 멎는다. */
	private static final float CAMERA_STIFFNESS = 190.0F;
	private static final float CAMERA_DAMPING = 21.0F;
	/** 축: 끄덕임(+ 가 아래), 좌우(쓰지 않는다), 기울임. CameraMixin 이 받는 순서와 같다. */
	private static final int CAM_PITCH = 0, CAM_ROLL = 2;
	/** 충격 (도/초) {끄덕임, 0, 기울임}. 조준 시작: 약 0.4도 숙고 약 1도 기운다 (0.1초쯤에 가장 크고 0.5초쯤이면 멎는다). */
	private static final float[] CAMERA_RAISE = {15.0F, 0.0F, -36.0F};
	/** 조준 위치에 닿는 순간: 약 0.27도 끄덕이고, 기울임은 반대로 약 0.2도 되받는다. */
	private static final float[] CAMERA_ARRIVE = {10.0F, 0.0F, 8.0F};
	/** 조준을 풀 때: 반대로, 더 작게. */
	private static final float[] CAMERA_LOWER = {-8.0F, 0.0F, 20.0F};

	private static final float[] camera = new float[3];
	private static final float[] cameraVelocity = new float[3];
	private static final float[] cameraPending = new float[3];
	private static final float[] cameraOut = new float[3];
	private static boolean cameraWasAiming;
	private static boolean cameraArrived;
	private static long cameraNanos;

	private AimAnim() {
	}

	/** 조준 모션 중 화면 움직임 {피치, 요, 롤} (도). 움직임이 없으면 null. 매 프레임 호출된다 (총이 화면에 없어도). */
	public static float[] cameraShake() {
		long now = System.nanoTime();
		float dt = Math.clamp((now - cameraNanos) / 1.0E9F, 0.0F, 0.1F);
		cameraNanos = now;
		boolean aiming = AimState.isAiming();
		if (aiming != cameraWasAiming) {
			cameraWasAiming = aiming;
			cameraArrived = false;
			push(aiming ? CAMERA_RAISE : CAMERA_LOWER);
		}
		if (aiming && !cameraArrived && AimState.progress(1.0F) >= 1.0F) {
			cameraArrived = true;
			push(CAMERA_ARRIVE);
		}
		float energy = 0.0F;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 3; i++) {
				float feed = cameraPending[i] * (1.0F - (float) Math.exp(-step * FEED_RATE));
				cameraPending[i] -= feed;
				cameraVelocity[i] += feed;
				cameraVelocity[i] += (-CAMERA_STIFFNESS * camera[i] - CAMERA_DAMPING * cameraVelocity[i]) * step;
				camera[i] += cameraVelocity[i] * step;
			}
		}
		for (int i = 0; i < 3; i++) {
			energy += Math.abs(camera[i]) + Math.abs(cameraVelocity[i]) * 0.05F + Math.abs(cameraPending[i]) * 0.05F;
		}
		if (energy < 0.002F) {
			java.util.Arrays.fill(camera, 0.0F);
			java.util.Arrays.fill(cameraVelocity, 0.0F);
			java.util.Arrays.fill(cameraPending, 0.0F);
			return null;
		}
		// 배율이 높으면 줄인다. 끄덕임은 조준점이 화면에서 움직이는 양이 배율만큼 커 보이므로 배율로 나누고,
		// 기울임은 화면 가운데를 축으로 돌 뿐이라 조금만 줄인다
		float magnification = Math.max(AimState.worldZoom(), 1.0F);
		boolean leftHanded = net.minecraft.client.Minecraft.getInstance().options.mainHand().get()
				== net.minecraft.world.entity.HumanoidArm.LEFT;
		cameraOut[CAM_PITCH] = camera[CAM_PITCH] / magnification;
		cameraOut[1] = 0.0F;
		cameraOut[CAM_ROLL] = (leftHanded ? -1.0F : 1.0F) * camera[CAM_ROLL] / (float) Math.sqrt(magnification);
		return cameraOut;
	}

	private static void push(float[] impulse) {
		for (int i = 0; i < 3; i++) {
			cameraPending[i] += impulse[i];
		}
	}

	/**
	 * 1인칭 총(과 팔)에 적용한다. 매 프레임 호출. mirror 는 왼손잡이면 -1,
	 * closeScale 은 앞뒤 이동의 배율 (조준기가 눈에 가깝거나 배율이 있으면 1 보다 작다).
	 */
	public static void apply(PoseStack poseStack, float mirror, float closeScale) {
		long now = System.nanoTime();
		float dt = Math.clamp((now - lastNanos) / 1.0E9F, 0.0F, 0.1F);
		lastNanos = now;
		boolean aiming = AimState.isAiming();
		if (aiming != wasAiming) {
			wasAiming = aiming;
			settledNanos = 0L;
			float[] push = aiming ? RAISE : LOWER;
			for (int i = 0; i < 6; i++) {
				pending[i] += push[i];
			}
		}
		// 조준 위치에 다 닿은 순간
		if (aiming && settledNanos == 0L && AimState.progress(1.0F) >= 1.0F) {
			settledNanos = now;
		}
		boolean settling = settle(now);
		float energy = 0.0F;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 6; i++) {
				float feed = pending[i] * (1.0F - (float) Math.exp(-step * FEED_RATE));
				pending[i] -= feed;
				velocity[i] += feed;
				velocity[i] += (-STIFFNESS * position[i] - DAMPING * velocity[i]) * step;
				position[i] += velocity[i] * step;
			}
		}
		for (int i = 0; i < 6; i++) {
			// 위치(블록)와 각도(도)의 크기를 맞춰 남은 움직임을 잰다
			float scale = i < 3 ? 100.0F : 1.0F;
			energy += (Math.abs(position[i]) + Math.abs(velocity[i]) * 0.05F + Math.abs(pending[i]) * 0.05F) * scale;
		}
		if (energy < 0.004F) {
			java.util.Arrays.fill(position, 0.0F);
			java.util.Arrays.fill(velocity, 0.0F);
			java.util.Arrays.fill(pending, 0.0F);
			if (!settling) {
				return;
			}
		}
		poseStack.translate(mirror * (position[X] + settle[X]), position[Y] + settle[Y], (position[Z] + settle[Z]) * closeScale);
		poseStack.translate(0.0F, PIVOT_Y, PIVOT_Z);
		poseStack.rotateDegrees(Axis.YP, mirror * (position[YAW] + settle[YAW]));
		poseStack.rotateDegrees(Axis.XP, position[PITCH] + settle[PITCH]);
		poseStack.rotateDegrees(Axis.ZP, mirror * (position[ROLL] + settle[ROLL]));
		poseStack.translate(0.0F, -PIVOT_Y, -PIVOT_Z);
	}

	/** 자리 잡기의 지금 값을 settle 에 채운다. 자리 잡는 중이 아니면 0 으로 채우고 false. */
	private static boolean settle(long now) {
		float t = settledNanos == 0L ? -1.0F : (now - settledNanos) / 1.0E9F;
		if (t < 0.0F || t >= SETTLE_SECONDS) {
			java.util.Arrays.fill(settle, 0.0F);
			return false;
		}
		// 끝에서 뚝 끊기지 않게 마지막 구간에서 0 으로 줄인다
		float fade = 1.0F - smooth((t - SETTLE_SECONDS * 0.7F) / (SETTLE_SECONDS * 0.3F));
		// 눌러 붙이기: 0.05초 만에 당겨지고, 60% 만 풀린 채 천천히 사라진다 (출렁임 없음)
		float press = smooth(t / 0.05F) * (0.4F + 0.6F * (float) Math.exp(-t * 11.0F));
		settle[X] = 0.0F;
		settle[Y] = SETTLE_DROP * press * fade;
		settle[Z] = SETTLE_PULL * press * fade;
		settle[PITCH] = (wave(t, SETTLE_PITCH) + ReloadAnim.noise(t * 2.1F, 0.4F) * SETTLE_TREMOR[0] * tremor(t)) * fade;
		settle[YAW] = (wave(t, SETTLE_YAW) + ReloadAnim.noise(t * 2.1F, 2.9F) * SETTLE_TREMOR[1] * tremor(t)) * fade;
		settle[ROLL] = (wave(t, SETTLE_ROLL) + ReloadAnim.noise(t * 2.1F, 5.3F) * SETTLE_TREMOR[2] * tremor(t)) * fade;
		return true;
	}

	/** 한 축의 잦아드는 흔들림. 시작 시각 전에는 0 이고, 0 에서 부드럽게 시작한다 (처음에 튀지 않는다). */
	private static float wave(float seconds, float[] axis) {
		float t = seconds - axis[3];
		if (t <= 0.0F) {
			return 0.0F;
		}
		return axis[0] * (float) (Math.exp(-axis[2] * t) * Math.sin(2.0 * Math.PI * axis[1] * t));
	}

	private static float tremor(float seconds) {
		return (float) Math.exp(-seconds * SETTLE_TREMOR_DECAY);
	}

	private static float smooth(float value) {
		float t = Math.clamp(value, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}
}
