package com.ballistic.client.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 접안부에 비칠 주변의 개방도만 표본화한다. 엔티티와 월드 색상은 읽지 않는다. */
final class LensEnvironment {
	static final int SECTORS = 12;
	private static final double RANGE = 20.0;
	private static final Vec3[] RAYS = new Vec3[SECTORS * 4];
	static {
		// 월드 +X부터 +Z 방향, 각 방위의 아래쪽부터 위쪽까지. scope_lens.fsh와 동일한 간격.
		for (int i = 0; i < SECTORS; i++) {
			double angle = i * Math.TAU / SECTORS;
			for (int j = 0; j < 4; j++) {
				double y = -0.24 + j * 0.36;
				double h = Math.sqrt(1 - y * y);
				RAYS[i * 4 + j] = new Vec3(h * Math.cos(angle), y, h * Math.sin(angle)).scale(RANGE);
			}
		}
	}

	private final float[] exposure = new float[RAYS.length];
	private final float[] target = new float[RAYS.length];
	private Vec3 lastEye;
	private long lastSample;
	private long lastFrame;
	private float sun, sunTarget;

	void update(ClientLevel level, Vec3 eye, float sunX, float sunY) {
		long now = System.nanoTime();
		boolean reset = lastEye == null || now - lastFrame > 500_000_000L || eye.distanceToSqr(lastEye) > 16.0;
		// 고개만 돌릴 때는 같은 월드 표본을 재사용한다. 이동 중에도 초당 최대 10회 갱신한다.
		long interval = !reset && eye.distanceToSqr(lastEye) < 0.04 ? 400_000_000L : 100_000_000L;
		if (reset || now - lastSample >= interval) {
			for (int i = 0; i < RAYS.length; i++) {
				var hit = trace(level, eye, eye.add(RAYS[i]));
				target[i] = hit.getType() == HitResult.Type.MISS ? 1.0F
						: (float) (0.42 * eye.distanceTo(hit.getLocation()) / RANGE);
			}
			sunTarget = sunY > 0 && trace(level, eye, eye.add(sunX * RANGE, sunY * RANGE, 0)).getType() == HitResult.Type.MISS
					? 1.0F : 0.0F;
			lastSample = now;
			lastEye = eye;
		}
		float mix = reset ? 1.0F : (float) -Math.expm1((lastFrame - now) / 90_000_000.0);
		lastFrame = now;
		for (int i = 0; i < target.length; i++) exposure[i] += (target[i] - exposure[i]) * mix;
		sun += (sunTarget - sun) * mix;
	}

	private static HitResult trace(ClientLevel level, Vec3 start, Vec3 end) {
		return level.clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
	}

	float sun() {
		return sun;
	}

	void write(Std140Builder buffer) {
		for (int i = 0; i < exposure.length; i += 4) {
			buffer.putVec4(exposure[i], exposure[i + 1], exposure[i + 2], exposure[i + 3]);
		}
	}
}
