package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import org.joml.Quaternionf;

/** 3인칭 상체와 검 또는 망치의 손잡이를 같은 기준으로 움직인다. */
record TwoHandPose(float[][] keys) {
	private static final float RAD = (float) Math.PI / 180;

	static TwoHandPose forWeapon(BatItem.Timing timing) {
		return switch (timing) {
			case KATANA -> KatanaAnim.ARMS;
			case FIELD_SHOVEL -> ShovelAnim.ARMS;
			case FIRE_AXE -> FireAxeAnim.ARMS;
			case SLEDGEHAMMER -> HammerAnim.ARMS;
			default -> null;
		};
	}

	private float angle(float t, int i) { return BatAnim.sample(keys, t, i) * RAD; }
	float bodyTurn(float t, float side) { return side * angle(t, 1); }

	Quaternionf shoulder(float t, float side, float pitch) {
		return new Quaternionf().rotationX(.46F * pitch).rotateY(side * angle(t, 3))
				.rotateX(angle(t, 2)).rotateZ(-side * .59F);
	}

	Quaternionf wrist(float t, float side) {
		// 팔과 무기에 공통으로 적용되는 시선 회전은 상쇄된다.
		return shoulder(t, side, 0).conjugate().rotateY(side * angle(t, 4))
				.rotateX(angle(t, 5)).rotateY(90 * RAD + side * (angle(t, 6) - 90 * RAD))
				.rotateY(-180 * RAD).rotateX(90 * RAD);
	}
}
