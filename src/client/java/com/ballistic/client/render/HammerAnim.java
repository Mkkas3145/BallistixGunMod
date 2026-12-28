package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 두 손으로 들어 올리고, 머리의 무게를 따라 낮게 내려갔다가 거둔다. */
final class HammerAnim {
	private static final int HIT = BatItem.Timing.SLEDGEHAMMER.contactTick;
	private static final int END = BatItem.Timing.SLEDGEHAMMER.swingTicks;
	private static final float RAD = (float) Math.PI / 180;

	private HammerAnim() {}

	private static float[] ready(float t) {
		return new float[]{t, .19F, -.39F, -.66F, 0, 14, -11, -80};
	}

	private static float[] contact() {
		// gen_sledgehammer.py의 왼쪽 타격면 중심을 시선에 맞춘다.
		float yaw = 8, pitch = -55, edge = -90;
		Vector3f face = new Vector3f(-4.96F, 16, 0).mul(.6F / 16);
		new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, 0).rotateY(edge * RAD).transform(face);
		return new float[]{HIT, -face.x, -face.y, -.756F, yaw, pitch, 0, edge};
	}

	private static final float[][] SWING = {
			ready(0),
			{2.1F, .192F, -.432F, -.61F, 0, 10, -13, -81},
			{4.35F, .274F, -.159F, -.51F, -14, 16, -18, -82},
			{7.15F, .263F, .432F, -.326F, -14, 26, -14, -81},
			{9F, .176F, .618F, -.285F, -8, 43, -8, -87},
			{9.85F, .15F, .599F, -.331F, -6, 48, -5, -90},
			{10.94F, .121F, .337F, -.587F, 2, 22, -1, -90},
			contact(),
			{12.86F, .03F, -.559F, -.698F, 9, -97, 4, -90},
			{14.1F, -.058F, -.707F, -.538F, 13, -121, 7, -85},
			{15.9F, -.054F, -.673F, -.50F, 14, -123, 8, -81},
			{19.1F, .059F, -.502F, -.543F, 9, -82, 4, -78},
			{22.65F, .18F, -.409F, -.67F, 0, -3, -9, -80},
			{24.6F, .19F, -.381F, -.655F, 0, 15, -11, -80},
			ready(END)
	};

	private static final float[][] VIEW = {
			{0, 0, 0, 0}, {2.1F, .63F, .19F, -.23F}, {6.9F, -2.4F, 1.27F, -.89F},
			{9.65F, -4.8F, 1.48F, -1.08F}, {11F, -3.44F, .82F, -.55F},
			{HIT, 0, 0, 0}, {13.87F, 6.15F, -1.37F, 1.1F},
			{16.4F, 4.63F, -1.13F, .82F}, {21F, 1.5F, -.41F, .39F}, {END, 0, 0, 0}
	};

	static float pose(float t, int i) { return BatAnim.sample(SWING, t, i); }
	static float view(float t, int i) { return BatAnim.sample(VIEW, t, i); }

	static float guardWeight(float t) {
		float u = Math.clamp(Math.max(1 - t / 5, (t - 19) / (END - 19)), 0, 1);
		return u * u * (3 - 2 * u);
	}

	static final TwoHandPose ARMS = new TwoHandPose(new float[][] {
			{0, 0, -73, 0, 12, -156, 90},
			{2.1F, 4, -63, 2, 13, -147, 90},
			{7.15F, 19, -138, 9, 9, -198, 90},
			{9.65F, 22, -158, 11, 6, -231, 90},
			{10.94F, 12, -124, 5, 1, -184, 90},
			{HIT, -2, -79, -3, -6, -114, 90},
			{14.1F, -14, -32, -9, -7, -39, 90},
			{15.9F, -14, -32, -9, -7, -38, 90},
			{19.1F, -9, -46, -6, -3, -74, 90},
			{22.65F, -1, -68, -1, 9, -142, 90},
			{END, 0, -73, 0, 12, -156, 90}
	});
}
