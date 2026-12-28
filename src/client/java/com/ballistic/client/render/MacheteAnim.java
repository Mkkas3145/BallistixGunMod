package com.ballistic.client.render;

import com.ballistic.client.BatSwing;
import com.ballistic.item.BatItem;

/** 한 손으로 내려 베고, 연속 입력 때 손목을 뒤집어 반대편에서 되벤다. */
final class MacheteAnim {
	private static final int HIT = BatItem.Timing.MACHETE.contactTick;
	private static final int END = BatItem.Timing.MACHETE.swingTicks;
	private static final float RAD = (float) Math.PI / 180;

	// 모델의 날(-X)을 정면(-Z)으로 돌린다. 손과 팔의 기준점은 유지한다.
	private static float[] rest(float t) {
		float x = .245F, y = -.251F, z = -.56F;
		// 손의 방향을 기준으로 대기 중에만 칼끝을 바깥으로 기울인다.
		var hand = BatAnim.armPose(x, y, z, y, 1, true, false, 1);
		return new float[]{t, x, y, z, hand.yaw() / RAD, hand.pitch() / RAD, -9, -90};
	}

	// 손 중심, 칼의 회전, 날 방향. 중앙을 통과할 때 손보다 칼끝이 늦게 따라온다.
	// gen_machete.py의 마지막 날 단면 중심. 손이 먼저 지나간 뒤 칼끝이 따라 돈다.
	private static float[] contact(boolean reverse) {
		return SwingContact.key(HIT, .72F, .89F, 17.04F, reverse);
	}

	private static final float[][] CUT = {
			rest(0), {1.4F, .445F, -.083F, -.46F, -59, -32, -11, -41},
			{2.55F, .733F, .113F, -.39F, -116, -60, -4, -15},
			{3.3F, .585F, .018F, -.568F, -108, -71, 0, -4},
			contact(false),
			{4.65F, -.125F, -.298F, -.71F, -6, -82, 0, -12},
			{5.35F, -.496F, -.372F, -.58F, 69, -87, 0, -15},
			{6.25F, -.708F, -.432F, -.455F, 110, -91, 0, -9},
			{7.4F, -.474F, -.458F, -.49F, 93, -81, 4, -16},
			{8.95F, .067F, -.39F, -.56F, 24, -56, 7, -46}, rest(END)
	};
	private static final float[][] RETURN = {
			rest(0), {1.35F, -.083F, -.314F, -.61F, 35, -44, 9, -121},
			{2.55F, -.587F, -.291F, -.482F, 114, -76, 3, -165},
			{3.3F, -.486F, -.248F, -.602F, 106, -79, 0, -176},
			contact(true),
			{4.65F, .167F, -.093F, -.715F, 6, -74, 0, -187},
			{5.35F, .557F, .026F, -.564F, -69, -70, 0, -192},
			{6.25F, .808F, .11F, -.41F, -107, -61, -5, -177},
			{7.4F, .654F, -.029F, -.44F, -88, -50, -13, -149},
			{9F, .378F, -.254F, -.53F, -37, -28, -16, -96}, rest(END)
	};
	private static final float[][] VIEW = {
			{0, 0, 0, 0}, {2.5F, -.82F, 3.25F, -1.34F}, {HIT, 0, 0, 0},
			{5.85F, 1.15F, -4.18F, 1.82F}, {7.55F, .79F, -2.43F, .92F}, {END, 0, 0, 0}
	};

	private MacheteAnim() {}

	static float view(float t, int channel) {
		return BatAnim.sample(VIEW, t, channel) * (BatSwing.backhand() ? -1 : 1);
	}

	static float pose(float t, int channel, boolean reverse) {
		return BatAnim.sample(reverse ? RETURN : CUT, t, channel);
	}


	// 몸통 회전, 팔 좌우/높이, 칼끝 좌우/높이, 날 회전
	static final float[][] ARM = {
			{0, 0, -15, -52, 12, -158, 90}, {2.55F, 29, 46, -97, 75, -104, 161},
			{HIT, 0, -21, -83, -3, -92, 180}, {5.95F, -35, -59, -61, -76, -83, 185},
			{7.7F, -23, -45, -46, -53, -96, 142}, {END, 0, -15, -52, 12, -158, 90}
	};
}
