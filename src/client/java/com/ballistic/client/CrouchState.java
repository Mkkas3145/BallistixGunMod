package com.ballistic.client;

import com.ballistic.gun.GunStats;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 앉은 자세의 총 모션. 정해진 자세로 일정하게 옮기지 않고 스프링으로 따라가게 해서,
 * 몸이 먼저 내려가고 총이 조금 늦게 따라와 지나쳤다가 자리잡는다.
 * 앉고 일어나는 순간에는 몸의 움직임이 총에 전해지는 충격을 따로 준다.
 */
public final class CrouchState {
	/** 앉은 자세 (오른손잡이 기준) {x, y, z (블록), 피치, 롤 (도)}: 수평으로 어깨에 바짝 붙여 눈높이 가까이 든다. */
	private static final float[] POSE = {-0.08F, 0.032F, 0.075F, 0.0F, 4.0F};
	/** 앉는 순간의 충격 (초당): 몸이 떨어지며 총이 눌리고, 총구가 관성으로 들렸다가, 안쪽으로 살짝 돈다. */
	private static final float[] DROP_KICK = {0.0F, -0.78F, 0.22F, 54.0F, -68.0F};
	/** 일어나는 순간의 충격: 밀어 올리며 총구가 잠깐 숙여지고 바깥으로 돈다. */
	private static final float[] RISE_KICK = {0.0F, -0.42F, -0.19F, -47.0F, 54.0F};
	/** 스프링: 초당 약 2.5번 출렁이는 빠르기에, 한 번 지나쳤다 멈추는 정도의 감쇠. */
	private static final float STIFFNESS = 250.0F;
	private static final float DAMPING = 18.0F;

	private static final float[] position = new float[5];
	private static final float[] velocity = new float[5];
	private static boolean crouched;
	private static long lastNanos;

	private CrouchState() {
	}

	/** 1인칭 총(과 팔)에 앉은 자세를 적용한다. 매 프레임 호출. aim 은 정조준 정도 0~1. */
	public static void apply(PoseStack poseStack, float mirror, float aim) {
		long now = System.nanoTime();
		float dt = Math.clamp((now - lastNanos) / 1.0E9F, 0.0F, 0.1F);
		lastNanos = now;
		LocalPlayer player = Minecraft.getInstance().player;
		boolean crouching = player != null && GunStats.get(player.getMainHandItem()).isPresent()
				&& player.isCrouching() && !player.isSwimming() && !player.isFallFlying();
		if (crouching != crouched) {
			crouched = crouching;
			float[] kick = crouching ? DROP_KICK : RISE_KICK;
			for (int i = 0; i < 5; i++) {
				velocity[i] += kick[i];
			}
		}
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (int i = 0; i < 5; i++) {
				float target = crouched ? POSE[i] : 0.0F;
				velocity[i] += ((target - position[i]) * STIFFNESS - velocity[i] * DAMPING) * step;
				position[i] += velocity[i] * step;
			}
		}
		// 정조준 중에는 가늠자가 화면 정중앙에서 벗어나면 안 되므로 앉은 자세를 전혀 적용하지 않는다
		float amount = 1.0F - aim;
		poseStack.translate(mirror * position[0] * amount, position[1] * amount, position[2] * amount);
		poseStack.rotateDegrees(Axis.XP, position[3] * amount);
		poseStack.rotateDegrees(Axis.ZP, mirror * position[4] * amount);
	}
}
