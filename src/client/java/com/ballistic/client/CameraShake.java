package com.ballistic.client;

/**
 * 이번 프레임에 카메라에 실제로 더해진 화면 흔들림 {피치, 요, 롤} (도). 재장전·사격·전환·둘러보기의 합이다.
 * 흔들림은 화면만 돌리고 조준 방향(탄이 나가는 곳)은 바꾸지 않는다. 그 차이를 총을 그릴 때 되돌리는 데 쓴다.
 */
public final class CameraShake {
	private static final float[] applied = new float[3];

	private CameraShake() {
	}

	public static void set(float[] shake) {
		for (int i = 0; i < 3; i++) {
			applied[i] = shake == null ? 0.0F : shake[i];
		}
	}

	public static float pitch() {
		return applied[0];
	}

	public static float yaw() {
		return applied[1];
	}

	public static float roll() {
		return applied[2];
	}
}
