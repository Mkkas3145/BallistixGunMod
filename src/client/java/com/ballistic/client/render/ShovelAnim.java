package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 삽의 넓은 면을 눕히고 옆날로 가슴 높이를 가로지른다. */
final class ShovelAnim {
	private static final int HIT = BatItem.Timing.FIELD_SHOVEL.contactTick;
	private static final int END = BatItem.Timing.FIELD_SHOVEL.swingTicks;
	private static final float RAD = (float) Math.PI / 180;
	private static final float READY_EDGE = BatAnim.guardYawDegrees(true) - 90;
	private static final float SCALE = .6F / 16;
	// BatMesh.shovel의 왼쪽 날 중앙
	private static final Vector3f EDGE = new Vector3f(-3, 12, 0).mul(SCALE);

	private ShovelAnim() {}

	private static float[] ready(float t) {
		return new float[]{t, .189F, -.335F, -.609F, 0, 13, -11, READY_EDGE};
	}

	private static float[] contact() {
		float yaw = -51, pitch = -55, edge = -15;
		Vector3f point = new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, 0)
				.rotateY(edge * RAD).transform(new Vector3f(EDGE));
		return new float[]{HIT, -point.x, -point.y, -.645F, yaw, pitch, 0, edge};
	}

	private static final float[][] SWING = {
			ready(0),
			{1.4F, .218F, -.305F, -.55F, -12, 3, -13, READY_EDGE},
			{3.9F, .465F, -.019F, -.432F, -61, -28, -18, READY_EDGE},
			// 화면 오른쪽으로 빠진 다음에만 삽날을 눕힌다.
			{4.65F, .645F, .068F, -.384F, -94, -45, -12, -54},
			{5.4F, .752F, .102F, -.373F, -114, -53, -8, -12},
			{6.1F, .537F, .033F, -.48F, -116, -48, -6, -18},
			// 카타나처럼 양손이 먼저 중앙을 지나고 옆날이 뒤따라 베도록 한다.
			{6.8F, .199F, -.117F, -.575F, -101, -44, -5, -24},
			{7.32F, -.035F, -.193F, -.62F, -85, -47, -3, -20},
			contact(),
			{8.85F, -.552F, -.355F, -.593F, -19, -65, 0, -22},
			{9.95F, -.735F, -.433F, -.478F, 46, -82, 4, -26},
			{10.85F, -.773F, -.481F, -.46F, 91, -94, 6, -27},
			{12.6F, -.46F, -.467F, -.571F, 87, -84, 7, -31},
			{14.5F, -.044F, -.411F, -.627F, 34, -51, 5, READY_EDGE},
			{16.5F, .167F, -.347F, -.61F, 0, 4, -9, READY_EDGE},
			ready(END)
	};
	private static final SwingContact.Arc STRIKE = new SwingContact.Arc(SWING, -EDGE.x, EDGE.y);

	static float pose(float t, int i) { return BatAnim.sample(SWING, t, i); }

	static float alignStrike(float t, float[] grip, float edge) {
		return STRIKE.alignSlice(t, grip, edge, Math.min((t - 7) / .85F, (9.8F - t) / .85F));
	}

	static float view(float t, int i) {
		var bar = BatItem.Timing.CROWBAR;
		float time = t <= HIT ? t * bar.contactTick / HIT
				: bar.contactTick + (t - HIT) * (bar.swingTicks - bar.contactTick) / (END - HIT);
		return CrowbarAnim.view(time, i) * (i == 1 ? .72F : .96F);
	}

	static float guardWeight(float t) {
		float u = Math.clamp(Math.max(1 - t / 3.8F, (t - 14) / (END - 14)), 0, 1);
		return u * u * (3 - 2 * u);
	}

	static final TwoHandPose ARMS = new TwoHandPose(new float[][] {
			{0, 0, -75, 0, 12, -156, -READY_EDGE},
			{2, 11, -72, 5, 18, -142, -READY_EDGE},
			{5.4F, 51, -92, 21, 62, -137, 12},
			{6.8F, 11, -84, 4, 71, -135, 22},
			{HIT, -24, -69, -17, 54, -126, 15},
			{8.85F, -39, -59, -22, 24, -111, 22},
			{9.95F, -54, -50, -24, -26, -92, 26},
			{10.85F, -56, -48, -23, -75, -85, 16},
			{14.5F, -14, -57, -8, -23, -108, 38},
			{END, 0, -75, 0, 12, -156, -READY_EDGE}
	});
}
