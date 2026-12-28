package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 오른쪽 어깨 위에서 왼쪽 무릎 아래까지 내려찍는다. */
final class FireAxeAnim {
	private static final int HIT = BatItem.Timing.FIRE_AXE.contactTick;
	private static final int END = BatItem.Timing.FIRE_AXE.swingTicks;
	private static final float RAD = (float) Math.PI / 180;

	// 손과 도끼가 같은 회전축을 쓰므로 날(-X)을 위쪽 손의 전방(-Z)에 맞춘다.
	private static final float READY_EDGE = BatAnim.guardYawDegrees(true) - 90;
	private static final float LIFT_EDGE = -61;

	private static final float HEAD = 16 * .6F / 16;
	private static final float BLADE = 5.4F * .6F / 16;

	private FireAxeAnim() {}

	private static float[] ready(float t) {
		return new float[]{t, .18F, -.38F, -.67F, 0, 14, -10, READY_EDGE};
	}

	private static float[] contact() {
		// gen_fire_axe.py의 날 중심을 시선에 맞춘다.
		float yaw = -47, pitch = -51, roll = 0, edge = -18;
		Vector3f face = new Vector3f(-BLADE, HEAD, 0);
		new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD).rotateY(edge * RAD).transform(face);
		return new float[]{HIT, -face.x, -face.y, -.681F, yaw, pitch, roll, edge};
	}

	private static final float[][] SWING = {
			ready(0),
			{1.8F, .206F, -.42F, -.605F, 0, 9, -14, READY_EDGE},
			// 손이 먼저 중앙을 지나고 도끼날이 늦게 풀리면서 옆날로 베어 나간다.
			{5.5F, .466F, .087F, -.446F, -48, 19, -33, LIFT_EDGE},
			{7.8F, .63F, .267F, -.386F, -82, 12, -25, -57},
			{8.65F, .54F, .199F, -.443F, -94, 2, -17, -53},
			{9.55F, .23F, -.063F, -.557F, -79, -26, -9, -34},
			{10.35F, -.053F, -.215F, -.638F, -61, -42, -3, -20},
			contact(),
			{12.25F, -.58F, -.485F, -.582F, -12, -68, 0, -24},
			{13.9F, -.779F, -.612F, -.445F, 39, -99, 7, -27},
			{15.55F, -.695F, -.621F, -.481F, 66, -114, 10, -30},
			{17.7F, -.395F, -.563F, -.556F, 58, -104, 8, -42},
			{19.55F, -.044F, -.483F, -.633F, 37, -64, 0, -67},
			{21F, .135F, -.41F, -.698F, 5, -7, -6, READY_EDGE},
			{22.8F, .18F, -.375F, -.665F, 0, 15, -10, READY_EDGE},
			ready(END)
	};

	static float pose(float t, int i) { return BatAnim.sample(SWING, t, i); }

	private static final SwingContact.Arc STRIKE = new SwingContact.Arc(SWING, BLADE, HEAD);

	static float alignStrike(float t, float[] grip, float edge) {
		return STRIKE.alignSlice(t, grip, edge, Math.min(t - 9.8F, (13.5F - t) / 1.2F));
	}

	static float view(float t, int i) { return KatanaAnim.cutView(t, i, BatItem.Timing.FIRE_AXE); }

	static float guardWeight(float t) {
		float u = Math.clamp(Math.max(1 - t / 5, (t - 19.5F) / (END - 19.5F)), 0, 1);
		return u * u * (3 - 2 * u);
	}

	static final TwoHandPose ARMS = new TwoHandPose(new float[][] {
			{0, 0, -73, 0, 12, -156, -READY_EDGE},
			{1.8F, 5, -64, 3, 15, -144, -READY_EDGE},
			{5, 23, -109, 14, 25, -183, -LIFT_EDGE},
			{7.8F, 43, -142, 22, 50, -205, 57},
			{8.65F, 41, -136, 20, 56, -199, 53},
			{9.55F, 18, -98, 7, 62, -162, 34},
			{HIT, -21, -68, -17, 51, -128, 18},
			{13.9F, -49, -37, -23, -14, -70, 27},
			{15.55F, -43, -36, -21, -27, -51, 30},
			{17.9F, -26, -48, -12, -18, -83, 45},
			{21, -3, -67, -1, 7, -137, -READY_EDGE},
			{END, 0, -73, 0, 12, -156, -READY_EDGE}
	});
}
