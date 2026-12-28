package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 오른쪽 어깨 위에서 반대편 허리까지 양손으로 베는 동작. */
final class KatanaAnim {
	private static final int HIT = BatItem.Timing.KATANA.contactTick;
	private static final int END = BatItem.Timing.KATANA.swingTicks;
	private static final float RAD = (float) Math.PI / 180;

	private KatanaAnim() {}

	static float armYaw(boolean main) {
		return (main ? 22 : 50) * RAD;
	}

	private static float[] ready(float t) {
		float yaw = -6, pitch = 11, roll = -12;
		// 가드 바로 아래를 잡는 주손의 전방(-Z)과 칼날(-X)을 일치시킨다.
		Quaternionf rotation = new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD);
		Vector3f forward = BatAnim.gripAxis(rotation).rotateY(armYaw(true)).transform(new Vector3f(0, 0, -1));
		rotation.transformInverse(forward);
		float edge = (float) Math.toDegrees(Math.atan2(forward.z, -forward.x));
		return new float[]{t, .205F, -.302F, -.565F, yaw, pitch, roll, edge};
	}

	private static float[] contact() {
		// 칼끝 대신 날 중앙의 실제 연마면이 조준선을 지나도록 손 위치를 정한다.
		float yaw = -32, pitch = -52, edge = -15;
		Vector3f point = new Vector3f(BatMesh.katanaX(-1, 15), 15, 0).mul(.6F / 16);
		new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, 0).rotateY(edge * RAD).transform(point);
		return new float[]{HIT, -point.x, -point.y, -.633F, yaw, pitch, 0, edge};
	}

	private static final float[][] CUT = {
			ready(0),
			{1.4F, .313F, -.174F, -.50F, -27, 14, -21, -70},
			{2.7F, .52F, .163F, -.383F, -62, 19, -30, -61},
			{3.55F, .55F, .219F, -.414F, -90, 3, -16, -53},
			{4.24F, .248F, -.092F, -.566F, -61, -35, -7, -21},
			contact(),
			{5.8F, -.548F, -.455F, -.55F, -8, -66, 0, -25},
			{6.94F, -.731F, -.566F, -.425F, 43, -99, 7, -27},
			{8.13F, -.574F, -.577F, -.476F, 64, -112, 10, -29},
			{9.7F, -.119F, -.493F, -.564F, 43, -94, 8, -49},
			{11.63F, .169F, -.33F, -.581F, -6, -13, -7, -74},
			ready(END)
	};
	private static final float[][] VIEW = {
			{0, 0, 0, 0}, {2, -.6F, 1.6F, -1},
			{3.52F, -2.7F, 3.45F, -2}, {HIT, 0, 0, 0},
			{6.88F, 3.53F, -4.22F, 2.31F}, {8.5F, 2.68F, -3.22F, 1.67F},
			{11.55F, .28F, -.42F, .18F}, {END, 0, 0, 0}
	};

	static float pose(float t, int i) { return BatAnim.sample(CUT, t, i); }
	static float view(float t, int i) { return BatAnim.sample(VIEW, t, i); }

	// 대기, 접촉, 복귀를 통과하는 이차식으로 무기별 재생 시간을 부드럽게 맞춘다.
	static float cutView(float t, int channel, BatItem.Timing timing) {
		float end = timing.swingTicks;
		float hit = timing.contactTick;
		float rate = END / end;
		float time = t * rate + t * (end - t) * (HIT - hit * rate) / (hit * (end - hit));
		return view(time, channel);
	}

	static float guardWeight(float t) {
		float u = Math.clamp(Math.max(1 - t / 2.7F, (t - 9.7F) / (END - 9.7F)), 0, 1);
		return u * u * (3 - 2 * u);
	}

	// 몸통, 주 팔의 높이와 방향, 몸통 기준 검의 방향과 날 회전
	static final TwoHandPose ARMS = new TwoHandPose(new float[][] {
			{0, 0, -77, 0, 15, -153, 90},
			{2.7F, 24, -123, 18, 41, -178, 119},
			{3.55F, 40, -143, 22, 50, -205, 134},
			{HIT, -19, -67, -17, 47, -128, 144},
			{6.94F, -46, -37, -22, -14, -70, 153},
			{8.13F, -42, -36, -21, -27, -51, 150},
			{9.7F, -21, -48, -11, -13, -80, 134},
			{11.63F, -3, -71, -2, 12, -139, 99},
			{END, 0, -77, 0, 15, -153, 90}
	});
}
