package com.ballistic.client.render;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 1인칭 손 중심과 타격부를 지나는 두 시선으로 손잡이 방향을 구한다. */
final class SwingContact {
	// 70도 수직 시야각의 기준 화면에서 읽은 손과 끝점. 화면 중심 기준, 위가 +Y.
	private static final float FOCAL = 313F / (float) Math.tan(Math.toRadians(35));
	private static final float SCALE = .6F / 16; // firstperson 모델 픽셀 → 손 좌표계

	private SwingContact() {}

	record Arc(float[][] keys, float reach, float height) {
		private static final float RAD = (float) Math.PI / 180;

		private Vector3f bladeCenter(float t) {
			Quaternionf q = new Quaternionf().rotationYXZ(BatAnim.sample(keys, t, 4) * RAD,
					BatAnim.sample(keys, t, 5) * RAD, BatAnim.sample(keys, t, 6) * RAD);
			return q.rotateY(BatAnim.sample(keys, t, 7) * RAD).transform(new Vector3f(-reach, height, 0))
					.add(BatAnim.sample(keys, t, 1), BatAnim.sample(keys, t, 2), BatAnim.sample(keys, t, 3));
		}

		// 베기에서는 자루를 따라 미끄러지는 속도를 남기고, 날의 옆면만 진행 방향으로 돌린다.
		float alignSlice(float t, float[] grip, float edge, float weight) {
			float u = Math.clamp(weight, 0, 1);
			if (u == 0) return edge;
			Vector3f tangent = bladeCenter(t + .01F).sub(bladeCenter(t - .01F));
			Quaternionf base = new Quaternionf().rotationYXZ(grip[4] * RAD, grip[5] * RAD, grip[6] * RAD);
			base.transformInverse(tangent);
			if (tangent.x * tangent.x + tangent.z * tangent.z < 1e-10F) return edge;
			float target = (float) Math.atan2(tangent.z, -tangent.x) / RAD;
			float angle = edge + net.minecraft.util.Mth.wrapDegrees(target - edge) * u * u * (3 - 2 * u);
			Vector3f delta = new Vector3f(-reach, 0, 0).rotateY(edge * RAD)
					.sub(new Vector3f(-reach, 0, 0).rotateY(angle * RAD));
			base.transform(delta);
			grip[1] += delta.x;
			grip[2] += delta.y;
			grip[3] += delta.z;
			return angle;
		}

	}

	// 모델 손잡이는 +Y, 날은 -X. 되베기는 손 위치와 날을 함께 반사한다.
	static float[] key(float tick, float reach, float tipX, float tipY, boolean reverse) {
		Vector3f hand = new Vector3f(150 / FOCAL, -108 / FOCAL, -1).mul(reach);
		Vector3f ray = new Vector3f(464 / FOCAL, -19 / FOCAL, -1).normalize();
		float x = tipX * SCALE, y = tipY * SCALE;
		// 손을 중심으로 한 구와 끝점 시선의 교점 중 카메라에서 먼 쪽을 택한다.
		float along = hand.dot(ray);
		float discriminant = x * x + y * y - hand.lengthSquared() + along * along;
		if (discriminant < 0) throw new IllegalArgumentException("Unreachable melee contact");
		Vector3f delta = ray.mul(along + (float) Math.sqrt(discriminant)).sub(hand);
		double pitch = -Math.acos(Math.clamp(delta.y / y, -1, 1));
		double yaw = Math.atan2(x, -y * Math.sin(pitch)) - Math.atan2(delta.x, -delta.z);
		float side = reverse ? -1 : 1;
		return new float[]{tick, side * hand.x, hand.y, hand.z,
				side * (float) Math.toDegrees(yaw), (float) Math.toDegrees(pitch), 0, reverse ? -180 : 0};
	}
}
