package com.ballistic.client.render;

import com.ballistic.client.AimState;
import com.ballistic.item.BatItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * 총을 꺼내고 넣는 모션. 손에 든 것이 바뀐 순간부터 정해진 시간표대로 진행한다:
 * <ol>
 * <li>넣기: 손잡이를 쥔 채 총구를 아래·안쪽으로 떨구며 몸 앞으로 내린다.</li>
 * <li>꺼내기: 총구를 아래로 숙인 채(로우 레디) 손잡이부터 올라와 개머리판을 어깨에 대고,
 * 그 다음에 총구를 들어 올려 앞을 겨눈다. 받치는 손은 총이 올라온 뒤에 핸드가드를 잡는다.</li>
 * </ol>
 * 기계처럼 보이지 않도록: 손(위치)이 먼저 움직이고 총구(회전)는 늦게 따라오며, 기울기는 가장 늦게 바로 선다.
 * 회전은 살짝 출렁이는 스프링으로 따라가서 멈출 때 총의 무게가 느껴지고, 움직이는 동안에는 손의 잔떨림이 섞인다.
 * 회전은 전부 손잡이(주 손)를 중심으로 한다. 총 한가운데를 중심으로 돌리면 공중에 뜬 물건처럼 보인다.
 * 바닐라가 아이템을 내렸다 올리는 움직임은 총에서는 지운다 (같은 종류의 총끼리는 바닐라가 즉시 바꾸므로 맞출 수 없다).
 * 꺼내는 동안에는 쏘거나 조준할 수 없다.
 */
public final class SwapAnim {
	/** 넣는 데 걸리는 시간 (초). 바닐라가 보이는 아이템을 바꾸기까지의 시간(3틱)에 맞춘 값. */
	static final float LOWER_SECONDS = 0.17F;
	/** 꺼내는 데 걸리는 시간 (초)과, 그중 쏠 수 있게 되는 시점 (0~1). */
	static final float DRAW_SECONDS = 0.50F;
	private static final float READY_AT = 0.72F;
	/**
	 * 이만큼(초), 그리고 이만큼의 프레임 동안 총이 그려지지 않았으면 화면에 새로 나타난 것으로 본다.
	 * 시간만 보면 창 크기를 바꾸는 동안처럼 화면이 통째로 멈췄던 것도 새로 나타난 것으로 잘못 본다.
	 */
	private static final float STALE_SECONDS = 0.15F;
	private static final int STALE_FRAMES = 4;
	/** 월드를 그린 프레임 수와, 총을 마지막으로 그린 프레임. */
	private static int frameCount;
	private static int lastDrawnFrame;
	/** 바닐라가 아이템을 내리는 높이 (블록). 이만큼 되돌려서 바닐라의 움직임을 지운다. */
	private static final float VANILLA_DROP = 0.6F;

	/** 회전 중심: 손잡이를 쥔 주 손의 위치 (1인칭 아이템 기준점에서의 블록, 오른손잡이 기준). */
	private static final float PIVOT_X = -0.243F;
	private static final float PIVOT_Y = -0.016F;
	private static final float PIVOT_Z = 0.238F;

	/*
	 * 자세 {x, y, z (블록), 피치, 요, 롤 (도)} (오른손잡이 기준). 이동은 손잡이가 움직이는 양이다.
	 * y+ 위, z+ 몸쪽, 피치+ 총구 위, 요+ 총구 왼쪽.
	 */
	/** 넣은 자세: 손을 허리로 내리고 총구를 아래·안쪽으로 떨궜다. */
	private static final float[] STOWED = {-0.06F, -0.52F, 0.10F, -62.0F, 38.0F, -18.0F};
	/** 꺼내기 시작 자세: 손잡이가 화면 아래에 있고 총구는 아래·안쪽을 향한다 (몸 앞에 걸려 있던 자세). */
	private static final float[] HOLSTERED = {0.07F, -0.40F, 0.13F, -56.0F, 24.0F, 16.0F};
	/** 로우 레디: 손잡이는 거의 다 올라와 개머리판이 어깨에 닿았고, 총구는 아직 아래를 향한다. */
	private static final float[] HIGH_READY = {0.02F, -0.07F, 0.09F, -32.0F, 11.0F, 9.0F};
	/** 총구를 들어 올리는 중간 자세: 제자리 바로 앞에서 느려진다. */
	private static final float[] PUNCHED = {0.003F, -0.006F, 0.015F, -3.0F, 1.4F, 2.0F};
	private static final float[] REST = {0, 0, 0, 0, 0, 0};
	private static final float UP_AT = 0.34F;
	private static final float PUNCH_AT = 0.74F;
	/** 총구(피치·요)와 기울기(롤)가 손의 움직임보다 늦게 따라오는 정도 (꺼내기 진행도). */
	private static final float AIM_LAG = 0.10F;
	private static final float ROLL_LAG = 0.18F;
	/** 움직이는 동안 섞이는 손의 잔떨림 {x, y, z (블록), 피치, 요, 롤 (도)}. 다 꺼내면 사라진다. */
	private static final float[] TREMOR = {0.0015F, 0.002F, 0.001F, 0.7F, 0.6F, 0.9F};
	private static final float[] TREMOR_HERTZ = {5.3F, 6.9F, 4.1F, 7.7F, 5.9F, 4.7F};

	/** 받치는 손이 핸드가드에서 떨어져 있을 때의 위치 (모델 px, 제자리 기준): 아래·몸쪽. */
	private static final Vector3f HAND_AWAY = new Vector3f(1.5F, -10.0F, 7.0F);
	private static final float HAND_AWAY_PITCH = 28.0F;
	private static final float HAND_FROM = 0.46F;
	private static final float HAND_TO = 0.78F;

	/*
	 * 화면 움직임: 총을 들어 올릴 때 머리와 상체가 하는 일을 따로 설계했다 (재장전과 다르다).
	 * 재장전은 탄창을 뽑고 꽂는 "사건"마다 충격이 오지만, 총을 드는 것은 끊김 없는 한 동작이라 충격이 없다.
	 * 대신 시선이 총으로 내려갔다가 총구와 함께 돌아오고, 상체가 총 쪽으로 살짝 돌았다가 풀리고,
	 * 개머리판에 뺨을 대듯 고개가 기울었다가 선다. 세 움직임이 조금씩 늦게 이어지며 하나의 흐름이 된다.
	 *
	 * 만드는 방법: 축마다 "가려는 각도"를 부드러운 언덕 모양으로 주고, 머리가 그것을 무른 스프링으로 따라간다.
	 * 스프링이라서 출발이 느리고, 가장 기운 곳에서 머물렀다가, 돌아올 때 아주 조금 지나쳤다 멈춘다 (머리의 무게).
	 */
	/** 전환 중 화면 움직임을 쓸지. */
	private static final boolean CAMERA_ENABLED = true;
	/** 가장 많이 기울 때의 각도 {피치(아래로 +), 요, 롤} (도). */
	private static final float[] CAMERA_REACH = {1.9F, -0.9F, -1.3F};
	/** 축마다 시작하는 시각 (전환 후 초): 총이 올라오기 직전에 시선 → 상체 → 고개 기울임 순으로 꺾인다. */
	private static final float[] CAMERA_DELAY = {0.10F, 0.14F, 0.18F};
	/** 머리 스프링의 빠르기 (rad/초)와 감쇠비. 빠르게 꺾이고, 돌아올 때 한 번 살짝 지나쳤다 멈춘다. */
	private static final float[] CAMERA_SPEED = {21.0F, 18.0F, 16.0F};
	private static final float[] CAMERA_DAMPING = {0.42F, 0.46F, 0.42F};
	/** 언덕 모양: 이만큼(초) 걸려 오르고, 이 시각까지 머물렀다가, 이만큼 걸려 내려온다. */
	private static final float CAMERA_RISE = 0.08F;
	private static final float CAMERA_HOLD_UNTIL = 0.20F;
	private static final float CAMERA_FALL = 0.24F;
	/** 총을 넣기만 할 때(다른 아이템으로 바꿈)의 크기 배율. */
	private static final float CAMERA_STOW_SCALE = 0.45F;

	/**
	 * 시간표의 자세를 스프링으로 따라간다 {x, y, z, 피치, 요, 롤}.
	 * 손의 위치는 출렁임 없이 멈추고, 총구와 기울기는 더 느슨해서 멈출 때 아주 조금 지나쳤다 돌아온다 (총의 무게).
	 */
	private static final float[] DRAW_STIFFNESS = {420.0F, 420.0F, 420.0F, 300.0F, 280.0F, 210.0F};
	private static final float[] DRAW_DAMPING = {40.0F, 40.0F, 40.0F, 25.0F, 24.0F, 20.0F};
	/** 넣을 때는 짧은 시간 안에 화면 밖으로 나가야 하므로 바짝 따라간다. */
	private static final float LOWER_STIFFNESS = 1500.0F;
	private static final float LOWER_DAMPING = 62.0F;

	private static final long LONG_AGO = Long.MIN_VALUE / 2;

	private static Item heldItem;
	private static int heldSlot = -1;
	/** 손에 든 것이 마지막으로 바뀐 시각. */
	private static long switchNanos = LONG_AGO;
	/** 다음에 총이 그려질 때 꺼내기 시작 자세에서 바로 시작한다. */
	private static boolean snap;
	/** 이번 전환에서 꺼내기를 시작했는가. */
	private static boolean drawStarted = true;

	private static final float[] position = new float[6];
	private static final float[] velocity = new float[6];
	private static final float[] target = new float[6];
	private static final float[] scratch = new float[6];
	private static long lastNanos = LONG_AGO;

	private static final float[] camera = new float[3];
	private static final float[] cameraOut = new float[3];
	/** 머리 스프링의 각속도 (도/초). */
	private static final float[] cameraStage = new float[3];
	/** 이번 전환의 화면 움직임 크기 (총을 꺼내면 1, 넣기만 하면 작게, 총과 상관없으면 0). */
	private static float cameraScale;
	private static float cameraMirror = 1.0F;
	private static long cameraNanos;

	private SwapAnim() {
	}

	private static float elapsed(long now) {
		return (now - switchNanos) / 1.0E9F;
	}

	/** 꺼내기 진행도 (넣는 중이면 음수, 다 꺼냈으면 1 이상). */
	private static float drawProgress(long now) {
		return (elapsed(now) - LOWER_SECONDS) / DRAW_SECONDS;
	}

	/** 꺼내는 동작이 충분히 끝나서 쏘거나 조준할 수 있는가. */
	public static boolean ready() {
		return drawProgress(System.nanoTime()) >= READY_AT;
	}

	/** 월드를 그리는 매 프레임 호출 (총이 화면에 없어도). */
	public static void frame() {
		frameCount++;
	}

	/** 매 틱: 손에 든 것(아이템 종류나 핫바 칸)이 바뀌었으면 전환을 시작한다. */
	public static void tick(Minecraft minecraft) {
		var player = minecraft.player;
		if (player == null) {
			heldItem = null;
			return;
		}
		ItemStack stack = player.getMainHandItem();
		Item item = stack.getItem();
		int slot = player.getInventory().getSelectedSlot();
		if (item == heldItem && slot == heldSlot) {
			return;
		}
		boolean wasGun = heldItem != null && GunRefs.get(new ItemStack(heldItem)).isPresent();
		Item previous = heldItem;
		boolean isBat = item instanceof BatItem;
		heldItem = item;
		heldSlot = slot;
		switchNanos = System.nanoTime();
		if (previous instanceof BatItem || isBat) {
			BatAnim.startSwap(previous, !isBat, switchNanos);
		}
		// 총이 아닌 것을 들고 있었으면, 새 총은 꺼내기 시작 자세에서 올라오기 시작한다
		snap = !wasGun;
		drawStarted = false;
		// 총을 꺼낼 때는 온전히, 넣기만 할 때는 작게 움직인다
		boolean isGun = GunRefs.get(stack).isPresent();
		// 총과 방망이가 하나의 카메라 스프링을 공유해 서로 바꿀 때도 한 번만 움직인다.
		boolean drawing = isGun || isBat;
		boolean puttingAway = wasGun || previous instanceof BatItem;
		cameraScale = !CAMERA_ENABLED ? 0 : drawing ? 1 : puttingAway ? CAMERA_STOW_SCALE : 0;
		cameraMirror = player.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
		AimState.cancel();
	}

	/**
	 * 1인칭 총(과 팔)에 전환 모션을 적용한다. 매 프레임 호출.
	 * lowered 는 바닐라가 아이템을 내린 정도 (0 = 다 올림, 1 = 다 내림).
	 */
	public static void apply(PoseStack poseStack, float mirror, float lowered) {
		long now = System.nanoTime();
		float dt = Math.clamp((now - lastNanos) / 1.0E9F, 0.0F, 0.1F);
		boolean missed = frameCount - lastDrawnFrame >= STALE_FRAMES;
		lastDrawnFrame = frameCount;
		if (missed && (now - lastNanos) / 1.0E9F > STALE_SECONDS && drawProgress(now) >= 1.0F) {
			// 전환 없이 총이 화면에 새로 나타났다 (월드에 들어옴, 3인칭에서 돌아옴): 꺼내기부터 한다
			switchNanos = now - (long) (LOWER_SECONDS * 1.0E9F);
			snap = true;
			drawStarted = false;
		}
		lastNanos = now;
		cameraMirror = mirror;

		float lowering = elapsed(now) / LOWER_SECONDS;
		boolean lower = lowering < 1.0F;
		if (!lower && !drawStarted) {
			// 넣은 총은 이미 화면 밖이다. 새 총을 꺼내기 시작 자세에 놓고 올리기 시작한다
			drawStarted = true;
			snap = true;
		}
		if (snap) {
			snap = false;
			System.arraycopy(HOLSTERED, 0, position, 0, 6);
			java.util.Arrays.fill(velocity, 0.0F);
		}
		if (lower) {
			lowerPose(lowering, target);
		} else {
			// 손(위치)이 먼저 가고, 총구와 기울기는 늦게 따라온다
			float progress = drawProgress(now);
			sample(Math.min(progress, 1.0F), scratch);
			System.arraycopy(scratch, 0, target, 0, 3);
			sample(Math.clamp(progress - AIM_LAG, 0.0F, 1.0F), scratch);
			target[3] = scratch[3];
			target[4] = scratch[4];
			sample(Math.clamp(progress - ROLL_LAG, 0.0F, 1.0F), scratch);
			target[5] = scratch[5];
			// 손의 잔떨림: 움직이는 동안에만 있고, 자리를 잡으면서 사라진다
			float busy = 1.0F - smooth((progress - 0.55F) / 0.6F);
			if (busy > 0.0F) {
				float seconds = elapsed(now);
				for (int i = 0; i < 6; i++) {
					target[i] += TREMOR[i] * busy * (float) (Math.sin(2.0 * Math.PI * TREMOR_HERTZ[i] * seconds + i * 1.7)
							+ 0.5 * Math.sin(2.0 * Math.PI * TREMOR_HERTZ[i] * 1.83 * seconds + i * 0.9));
				}
			}
		}
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 6; i++) {
				float stiffness = lower ? LOWER_STIFFNESS : DRAW_STIFFNESS[i];
				float damping = lower ? LOWER_DAMPING : DRAW_DAMPING[i];
				velocity[i] += ((target[i] - position[i]) * stiffness - velocity[i] * damping) * step;
				position[i] += velocity[i] * step;
			}
		}

		// 바닐라의 내림을 지운다. 손을 쓸 수 없는 상태(배를 젓는 중)에서 바닐라가 숨기는 것은 그대로 둔다
		var player = Minecraft.getInstance().player;
		float cancel = player != null && player.isHandsBusy() ? 0.0F : VANILLA_DROP * lowered;
		// 손잡이를 옮긴 뒤, 손잡이를 중심으로 돌린다
		poseStack.translate(mirror * (position[0] + PIVOT_X), cancel + position[1] + PIVOT_Y, position[2] + PIVOT_Z);
		poseStack.rotateDegrees(Axis.YP, mirror * position[4]);
		poseStack.rotateDegrees(Axis.XP, position[3]);
		poseStack.rotateDegrees(Axis.ZP, mirror * position[5]);
		poseStack.translate(-mirror * PIVOT_X, -PIVOT_Y, -PIVOT_Z);

	}

	/** 넣기 진행도(0~1)에서의 목표 자세: 처음엔 천천히, 갈수록 빠르게 떨어진다. */
	private static void lowerPose(float progress, float[] out) {
		float amount = 1.1F * (float) Math.pow(Math.clamp(progress, 0.0F, 1.0F), 1.6);
		for (int i = 0; i < 6; i++) {
			out[i] = STOWED[i] * amount;
		}
	}

	/** 꺼내기 진행도(0~1)에서의 목표 자세. */
	private static void sample(float progress, float[] out) {
		float[] from;
		float[] to;
		float t;
		if (progress < UP_AT) {
			// 손잡이가 빠르게 올라와서 천천히 멈춘다
			from = HOLSTERED;
			to = HIGH_READY;
			float left = 1.0F - Math.max(progress, 0.0F) / UP_AT;
			t = 1.0F - left * left;
		} else if (progress < PUNCH_AT) {
			from = HIGH_READY;
			to = PUNCHED;
			t = smooth((progress - UP_AT) / (PUNCH_AT - UP_AT));
		} else {
			from = PUNCHED;
			to = REST;
			t = smooth((progress - PUNCH_AT) / (1.0F - PUNCH_AT));
		}
		for (int i = 0; i < 6; i++) {
			out[i] = from[i] + (to[i] - from[i]) * t;
		}
	}

	/** 받치는 손: 넣을 때 핸드가드에서 떨어지고, 꺼낼 때는 총이 올라온 뒤에 다시 잡는다. */
	public static GunRefs.Hand leftHand(GunRefs.Hand rest) {
		long now = System.nanoTime();
		float progress = drawProgress(now);
		if (progress >= HAND_TO) {
			return rest;
		}
		float away = progress < 0.0F
				? smooth(elapsed(now) / LOWER_SECONDS)
				: 1.0F - smooth((progress - HAND_FROM) / (HAND_TO - HAND_FROM));
		if (away <= 0.0F) {
			return rest;
		}
		Vector3f center = new Vector3f(rest.center()).add(HAND_AWAY.x() * away, HAND_AWAY.y() * away, HAND_AWAY.z() * away);
		Vector3f rotation = new Vector3f(rest.rotation()).add(HAND_AWAY_PITCH * away, 0.0F, 0.0F);
		return new GunRefs.Hand(center, rotation, rest.armPixelScale());
	}

	/** 전환 중 화면 기울임 {피치, 요, 롤} (도). 움직임이 없으면 null. 매 프레임 호출된다 (총이 화면에 없어도). */
	public static float[] cameraShake() {
		long now = System.nanoTime();
		float dt = Math.clamp((now - cameraNanos) / 1.0E9F, 0.0F, 0.1F);
		cameraNanos = now;
		float seconds = elapsed(now);
		float moving = 0.0F;
		for (int i = 0; i < 3; i++) {
			float t = seconds - CAMERA_DELAY[i];
			float goal = CAMERA_REACH[i] * cameraScale * smooth(t / CAMERA_RISE) * (1.0F - smooth((t - CAMERA_HOLD_UNTIL) / CAMERA_FALL));
			float speed = CAMERA_SPEED[i];
			for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
				float step = Math.min(remaining, 1.0F / 240.0F);
				cameraStage[i] += ((goal - camera[i]) * speed * speed - 2.0F * CAMERA_DAMPING[i] * speed * cameraStage[i]) * step;
				camera[i] += cameraStage[i] * step;
			}
			moving += Math.abs(camera[i]) + Math.abs(cameraStage[i]) * 0.1F + Math.abs(goal);
		}
		if (moving < 0.003F) {
			java.util.Arrays.fill(camera, 0.0F);
			java.util.Arrays.fill(cameraStage, 0.0F);
			return null;
		}
		cameraOut[0] = camera[0];
		cameraOut[1] = cameraMirror * camera[1];
		cameraOut[2] = cameraMirror * camera[2];
		return cameraOut;
	}

	private static float smooth(float value) {
		float t = Math.clamp(value, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}
}
