package com.ballistic.client;

/**
 * 이번 프레임에 카메라에 실제로 더해진 화면 흔들림 {피치, 요, 롤} (도). 재장전·사격·전환·둘러보기의 합이다.
 * 흔들림은 화면만 돌리고 조준 방향(탄이 나가는 곳)은 바꾸지 않는다. 그 차이를 총을 그릴 때 되돌리는 데 쓴다.
 */
public final class CameraShake {
	private static final float[] applied = new float[3];

	// Motion samplers reuse their output arrays and can disappear one tick after a hotbar change.
	private static final float[] action = new float[3], start = new float[3];
	private static int slot = -1;
	private static java.lang.ref.WeakReference<Object> owner = new java.lang.ref.WeakReference<>(null);
	private static boolean sampling;
	private static long since;
	private static final long SETTLE = 180_000_000L;

	public static float[] action(Object player, int selected, float[] melee, float[] use, long now) {
		boolean active = melee != null || use != null;
		if (player == null || owner.get() != player) {
			if (player == null) owner.clear();
			else owner = new java.lang.ref.WeakReference<>(player);
			since = now - SETTLE;
			sampling = false;
			java.util.Arrays.fill(action, 0);
		} else if ((sampling && (!active || slot != selected)) || (slot != selected && now-since < SETTLE)) {
			System.arraycopy(action, 0, start, 0, 3);
			since = now;
		}
		slot = selected;
		sampling = active;
		float t = Math.clamp((now-since)/(float)SETTLE, 0, 1);
		float blend = t*t*(3-2*t);
		for (int i=0;i<3;i++) {
			float target = (melee==null ? 0 : melee[i]) + (use==null ? 0 : use[i]);
			action[i] = start[i]*(1-blend) + target*blend;
		}
		return active || t<1 ? action : null;
	}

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
