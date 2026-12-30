package com.ballistic.client.render;

/** 실제 시간으로 감쇠하는 통과탄과 피격 충격. 조준 방향이나 탄도에는 쓰지 않는다. */
final class SuppressionResponse {
	private static final long BURST = 38_000_000L;
	private static final long LIFETIME = 4_000_000_000L;
	private record Impulse(long start, float strength, float side, boolean hit) {}
	private final Impulse[] impulses = new Impulse[32];
	private int next;
	private Impulse lastHit, lastPass;
	final float[] rotation = new float[3];
	float pressure, shock, wound, direction, doubleVision, drift;

	static float intensity(float distanceFraction, double speed) {
		float near = 1 - Math.clamp(distanceFraction, 0, 1);
		float velocity = (float) Math.clamp(speed / 650.0, 0, 1);
		return near * near * (2 - near) * (.55f + .45f * velocity);
	}

	// 한 번에 날아온 여러 산탄은 가장 강한 충격만 남긴다. 피격과 스침은 별도로 묶는다.
	boolean add(long now, boolean hit, float strength, float side) {
		Impulse prev = hit ? lastHit : lastPass;
		boolean fresh = prev == null || now - prev.start >= BURST;
		if (!fresh && prev.strength >= strength) return false;
		Impulse impulse = new Impulse(fresh ? now : prev.start, strength, side, hit);
		if (fresh) {
			impulses[next] = impulse;
			next = (next + 1) % impulses.length;
		} else {
			for (int i=0; i<impulses.length; i++) if (impulses[i] == prev) impulses[i] = impulse;
		}
		if (hit) lastHit = impulse;
		else lastPass = impulse;
		return fresh;
	}

	boolean sample(long now) {
		float pitch=0, yaw=0, roll=0;
		pressure=shock=wound=direction=doubleVision=drift=0;
		if (lastHit != null) {
			float t = Math.max(0,now-lastHit.start)*1e-9f;
			// 눈을 다시 맞추는 데에는 짧은 머리 흔들림보다 시간이 더 걸린다.
			if (t < 1.25f) {
				doubleVision = (1-(float)Math.exp(-62*t))*(float)Math.exp(-3.6f*t);
				drift = lastHit.side*(float)Math.cos(12*t);
			}
		}
		boolean active=false;
		for (int i=0; i<impulses.length; i++) {
			Impulse impulse=impulses[i];
			if (impulse==null) continue;
			long age=now-impulse.start;
			if (age>=LIFETIME) {
				impulses[i]=null;
				continue;
			}
			active=true;
			float t=Math.max(0, age)*1e-9f;
			boolean hit=impulse.hit;
			float side=impulse.side;
			// 짧게 움찔한 뒤 시야 가장자리의 압박감만 천천히 풀린다.
			float onset=1-(float)Math.exp(-48*t);
			float pulse=impulse.strength*onset;
			float stress=pulse*(hit ? .98f : .69f)*(float)Math.exp(-1.25f*t);
			pressure+=(1-pressure)*stress;
			if (t>.95f) continue;
			float snap=pulse*(float)Math.exp(-(hit ? 5.6f : 10f)*t);
			shock=Math.max(shock,snap);
			if (hit) wound=Math.max(wound,snap);
			direction+=side*snap;
			// 처음에는 탄을 피하듯 움츠리고, 뒤늦게 고개가 기울었다가 되돌아온다.
			float kick=snap*(hit ? 4.6f : 1.12f);
			pitch+=kick*(float)(Math.sin(34*t)+.24*Math.sin(83*t));
			yaw+=side*kick*(float)(.78*Math.sin(29*t)+.19*Math.sin(97*t));
			roll+=side*kick*(float)(1.45*Math.sin(23*t));
		}
		direction=Math.clamp(direction,-1,1);
		rotation[0]=limit(pitch,4);
		rotation[1]=limit(yaw,3);
		rotation[2]=limit(roll,5);
		return active;
	}

	private static float limit(float angle, float max) {
		return max*(float)Math.tanh(angle/max);
	}
}
