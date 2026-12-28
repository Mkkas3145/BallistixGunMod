package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 어깨 옆에서 양손으로 끌어내 파이프의 끝이 뒤따라오도록 옆으로 휘두른다. */
final class PipeAnim {
	private static final int HIT = BatItem.Timing.STEEL_PIPE.contactTick;
	private static final int END = BatItem.Timing.STEEL_PIPE.swingTicks;
	private static final float RAD = (float) Math.PI / 180;

	private PipeAnim() {}

	private static float[] ready(float t) {
		return new float[]{t, .237F, -.336F, -.647F, 0, 16, -13, 0};
	}

	private static float[] contact() {
		float yaw = -43, pitch = -52, roll = 0;
		Vector3f point = new Vector3f(-.92F, 12.5F, 0).mul(.6F / 16);
		new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD)
				.transform(point);
		return new float[]{HIT, -point.x, -point.y, -.646F, yaw, pitch, roll, 0};
	}

	private static final float[][] SWING = {
			ready(0),
			{1.8F, .317F, -.241F, -.532F, -19, 17, -19, 0},
			{3.8F, .565F, .087F, -.418F, -65, 10, -24, 0},
			{4.9F, .648F, .148F, -.398F, -98, -4, -14, 0},
			{5.68F, .42F, .013F, -.511F, -93, -19, -10, 0},
			{6.35F, .073F, -.159F, -.617F, -68, -38, -5, 0},
			contact(),
			{7.92F, -.495F, -.412F, -.569F, -7, -68, 1, 0},
			{9.14F, -.644F, -.523F, -.438F, 53, -98, 6, 0},
			{10.25F, -.509F, -.554F, -.475F, 72, -107, 8, 0},
			{11.9F, -.061F, -.451F, -.578F, 44, -75, 4, 0},
			{13.9F, .226F, -.335F, -.644F, 1, 9, -11, 0},
			ready(END)
	};

	static float pose(float t, int i) { return BatAnim.sample(SWING, t, i); }
	static float view(float t, int i) { return .82F * KatanaAnim.cutView(t, i, BatItem.Timing.STEEL_PIPE); }

	// 몸통과 주 팔이 먼저 돌고 관의 회전은 손목이 풀릴 때까지 늦춘다.
	static final float[][] ARM = {
			{0, 0, -13, -56, 22, -169, 0},
			{1.8F, 5, -6, -68, 26, -176, 0},
			{4.9F, 32, 42, -118, 62, -182, 0},
			{5.68F, 22, 29, -100, 67, -159, 0},
			{6.35F, 7, -6, -86, 58, -142, 0},
			{HIT, -12, -31, -74, 39, -126, 0},
			{7.92F, -29, -50, -60, -3, -102, 0},
			{9.14F, -39, -57, -46, -43, -74, 0},
			{10.25F, -33, -50, -39, -51, -62, 0},
			{11.9F, -14, -34, -45, -19, -91, 0},
			{13.9F, 0, -15, -55, 18, -156, 0},
			{END, 0, -13, -56, 22, -169, 0}
	};
}
