package com.ballistic.client;

import com.ballistic.gun.GunStats;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 점프·공중·착지의 총 모션. 몸이 위아래로 움직일 때 총은 관성 때문에 늦게 따라온다:
 * 뛰어오르면 총이 눌려 내려가고, 떨어지는 동안에는 떠오르며 총구가 들리고, 착지하면 아래로 쿵 내려앉았다 돌아온다.
 * 전부 스프링으로 따라가게 해서 딱딱 끊기지 않는다.
 */
public final class AirState {
	/** 점프 직후의 위쪽 속도 (블록/틱). 공중 자세의 세기를 재는 기준. */
	private static final float JUMP_SPEED = 0.42F;
	/** 위쪽 속도가 JUMP_SPEED 일 때의 자세 {x, y, z (블록), 피치, 롤 (도)}. 떨어질 때는 부호가 뒤집힌다. */
	private static final float[] RISE_POSE = {0.0F, -0.032F, 0.012F, -3.5F, 0.0F};
	/** 공중에 있는 동안 늘 더해지는 자세: 총을 몸쪽으로 조금 당기고 살짝 기울인다. */
	private static final float[] AIR_POSE = {-0.012F, 0.0F, 0.02F, 0.0F, -3.0F};
	/** 떨어지는 속도로 자세가 커지는 한계 (JUMP_SPEED 의 배수). */
	private static final float MAX_FALL = 2.2F;
	/** 뛰어오르는 순간의 충격 (초당): 총이 눌리고 총구가 숙여진다. */
	private static final float[] JUMP_KICK = {0.0F, -0.55F, 0.10F, -30.0F, -22.0F};
	/** 착지하는 순간의 충격 (점프 높이에서 떨어졌을 때 기준): 총이 내려앉고 총구가 처졌다가 튀어 오른다. */
	private static final float[] LAND_KICK = {0.0F, -0.85F, 0.16F, -46.0F, 34.0F};
	/** 착지 충격이 떨어진 속도에 따라 커지는 한계 (배수). */
	private static final float MAX_LAND = 2.4F;
	/** 이보다 짧게 뜬 것(계단, 반블록)은 공중으로 치지 않는다 (초). */
	private static final float MIN_AIR_TIME = 0.09F;
	/** 스프링: 앉기보다 느슨해서 공중에서 총이 떠 있는 느낌이 난다. */
	private static final float STIFFNESS = 170.0F;
	private static final float DAMPING = 15.0F;
	/** 정조준 중에 남기는 비율: 가늠자가 크게 벗어나지 않도록 줄이되 착지 충격은 느껴지게 한다. */
	private static final float AIM_AMOUNT = 0.2F;

	private static final float[] position = new float[5];
	private static final float[] velocity = new float[5];
	private static final float[] target = new float[5];
	private static boolean airborne;
	private static float airTime;
	private static float lastVerticalSpeed;
	private static long lastNanos;

	private AirState() {
	}

	/** 1인칭 총(과 팔)에 공중 모션을 적용한다. 매 프레임 호출. aim 은 정조준 정도 0~1. */
	public static void apply(PoseStack poseStack, float mirror, float aim) {
		long now = System.nanoTime();
		float dt = Math.clamp((now - lastNanos) / 1.0E9F, 0.0F, 0.1F);
		lastNanos = now;
		LocalPlayer player = Minecraft.getInstance().player;
		boolean inAir = player != null && GunStats.get(player.getMainHandItem()).isPresent() && !player.onGround()
				&& !player.isInWater() && !player.isFallFlying() && !player.onClimbable() && !player.isPassenger()
				&& !player.getAbilities().flying;
		float verticalSpeed = inAir ? (float) player.getDeltaMovement().y : 0.0F;

		if (inAir && !airborne) {
			airTime = 0.0F;
			// 스스로 뛰어오른 경우에만 (낭떠러지에서 걸어 나온 것은 충격이 없다)
			if (verticalSpeed > JUMP_SPEED * 0.6F) {
				kick(JUMP_KICK, 1.0F);
			}
		} else if (!inAir && airborne && airTime >= MIN_AIR_TIME) {
			kick(LAND_KICK, Math.clamp(-lastVerticalSpeed / JUMP_SPEED, 0.35F, MAX_LAND));
		}
		airborne = inAir;
		if (inAir) {
			airTime += dt;
			lastVerticalSpeed = verticalSpeed;
		}

		// 공중 자세: 위아래 속도에 비례해 총이 반대로 밀린다. 짧게 뜬 것은 무시하도록 서서히 켠다
		float held = inAir ? Math.clamp((airTime - MIN_AIR_TIME * 0.5F) / 0.12F, 0.0F, 1.0F) : 0.0F;
		float speed = Math.clamp(verticalSpeed / JUMP_SPEED, -MAX_FALL, 1.0F);
		for (int i = 0; i < 5; i++) {
			target[i] = held * (RISE_POSE[i] * speed + AIR_POSE[i]);
		}
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 5; i++) {
				velocity[i] += ((target[i] - position[i]) * STIFFNESS - velocity[i] * DAMPING) * step;
				position[i] += velocity[i] * step;
			}
		}
		float amount = 1.0F - (1.0F - AIM_AMOUNT) * aim;
		poseStack.translate(mirror * position[0] * amount, position[1] * amount, position[2] * amount);
		poseStack.rotateDegrees(Axis.XP, position[3] * amount);
		poseStack.rotateDegrees(Axis.ZP, mirror * position[4] * amount);
	}

	private static void kick(float[] kick, float scale) {
		for (int i = 0; i < 5; i++) {
			velocity[i] += kick[i] * scale;
		}
	}
}
