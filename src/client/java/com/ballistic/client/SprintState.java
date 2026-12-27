package com.ballistic.client;

import com.ballistic.client.render.GunRefs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** 달리기 자세. 총을 들고 달리면 총을 옆으로 젖히고 발걸음에 맞춰 흔든다. 클라이언트 표시 전용. */
public final class SprintState {
	/** 달리기 자세로 넘어가는 데 걸리는 틱 수. 총의 무게가 느껴지도록 느긋하게 넘긴다. */
	private static final float ENTER_TICKS = 10.0F;
	/** 달리기 자세에서 돌아오는 데 걸리는 틱 수. 쏘거나 조준하려는 것이므로 들어갈 때보다는 빠르다. */
	private static final float EXIT_TICKS = 6.0F;
	/** 달리는 동안 틱마다 진행하는 발걸음 위상 (라디안). 한 걸음에 약 6틱. */
	private static final float STRIDE_SPEED = 0.55F;

	/** 달리기 자세가 이만큼 이하로 풀려야 쏠 수 있다 (0 = 평소 자세, 1 = 완전히 젖힌 자세). */
	private static final float FIRE_READY = 0.25F;

	/** 이만큼(틱) 넘게 떠 있으면 달리기 자세를 푼다. */
	private static final int AIR_GRACE_TICKS = 2;

	/** 쏜 뒤 이만큼(틱)은 달릴 수 없다. 방아쇠를 계속 당기고 있으면 놓을 때까지 이어진다. */
	private static final int FIRE_HOLD_TICKS = 2;

	private static int fireTicks;
	private static int airTicks;
	private static float progress;
	private static float oldProgress;
	private static float stride;
	private static float oldStride;

	private SprintState() {
	}

	public static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		boolean holdingGun = player != null && GunRefs.get(player.getMainHandItem()).isPresent();
		boolean triggerDown = minecraft.gui.screen() == null && minecraft.options.keyAttack.isDown();
		// 달리기 자세에서 방아쇠를 당겨 총을 들기 시작하는 순간부터 달리기를 막는다. 당기고 있는 동안 유지하고, 놓으면 곧 풀린다
		if (holdingGun && triggerDown && (progress > 0.0F || fireTicks > 0)) {
			fireTicks = FIRE_HOLD_TICKS;
		} else {
			fireTicks = Math.max(fireTicks - 1, 0);
		}
		// 정조준 중이거나 쏘는 중에는 총을 다시 앞으로 든다
		// 공중에서는 달리기 자세를 풀고(점프 모션이 대신한다) 착지하면 다시 잡는다. 계단처럼 잠깐 뜨는 것은 무시한다
		boolean inAir = player != null && !player.onGround() && !player.isInWater() && !player.getAbilities().flying;
		airTicks = inAir ? airTicks + 1 : 0;
		// 앉으면 달리기 자세를 푼다. 달리다가 앉아도 게임은 "달리는 중" 표시를 그대로 두므로 따로 걸러야 한다
		boolean active = holdingGun && player.isSprinting() && !player.isCrouching() && !player.isSwimming() && !player.isFallFlying()
				// 날고 있을 때도 달리기 자세가 아니다 (날면서 달리기 키를 누르면 빨리 날 뿐, 발로 뛰는 것이 아니다)
				&& !player.getAbilities().flying
				&& !AimState.isAiming() && !triggerDown && airTicks < AIR_GRACE_TICKS;

		oldProgress = progress;
		progress = Math.clamp(progress + (active ? 1.0F / ENTER_TICKS : -1.0F / EXIT_TICKS), 0.0F, 1.0F);

		oldStride = stride;
		if (progress > 0.0F) {
			stride += STRIDE_SPEED;
			if (stride > Mth.TWO_PI) {
				stride -= Mth.TWO_PI;
				oldStride -= Mth.TWO_PI;
			}
		} else {
			stride = 0.0F;
			oldStride = 0.0F;
		}
	}

	/**
	 * 쏠 수 있는가. 달리기 자세에서는 총이 옆으로 젖혀져 있어서 바로 쏠 수 없다: 방아쇠를 당기면 총을 앞으로 드는 동작이
	 * 먼저 나오고, 총이 거의 다 올라온 뒤에 첫 발이 나간다 (완전히 젖힌 자세에서 약 0.23초).
	 */
	public static boolean readyToFire() {
		return progress <= FIRE_READY;
	}

	/** 한 발 쐈다 (화염 방사기는 연료 한 단위). */
	public static void onShot() {
		fireTicks = FIRE_HOLD_TICKS;
	}

	/** 쏘는 중인가. 이동안에는 달릴 수 없다. */
	public static boolean firing() {
		return fireTicks > 0;
	}

	/** 0(평소) ~ 1(달리기 자세), 부드럽게 보간된 값. */
	public static float progress(float partialTicks) {
		float linear = Mth.lerp(partialTicks, oldProgress, progress);
		// 천천히 움직이기 시작해서 천천히 멈춘다 (처음과 끝이 더 완만한 곡선: 무거운 물건을 옮기는 느낌)
		return linear * linear * linear * (linear * (linear * 6.0F - 15.0F) + 10.0F);
	}

	/** 발걸음 위상 (라디안). 2π 가 좌우 한 번씩 두 걸음. */
	public static float stride(float partialTicks) {
		return Mth.lerp(partialTicks, oldStride, stride);
	}
}
