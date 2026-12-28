package com.ballistic.client.render;

import com.ballistic.client.BatSwing;
import com.ballistic.item.BatItem;

/** 한 손으로 곧게 찌르고 연속 입력 시 짧게 가로로 벤다. */
final class KnifeAnim {
	private static final int HIT = BatItem.Timing.KNIFE.contactTick;
	private static final int END = BatItem.Timing.KNIFE.swingTicks;
	private static float[] ready(float t) {
		float x = .255F, y = -.218F, z = -.495F;
		var hand = BatAnim.armPose(x, y, z, y, 1, true, false, 1);
		return new float[]{t, x, y, z, (float) Math.toDegrees(hand.yaw()),
				(float) Math.toDegrees(hand.pitch()), 0, -90};
	}

	private static float[] contact() {
		// gen_combat_knife.py의 손 중심부터 칼끝까지. 칼끝의 X와 Y가 동시에 0이 되게 한다.
		float length = 10.4F * .6F / 16;
		float x = .206F, y = -.18F;
		float pitch = -(float) Math.acos(-y / length);
		float yaw = (float) Math.asin(x / (-length * Math.sin(pitch)));
		return new float[]{HIT, x, y, -.706F, (float) Math.toDegrees(yaw), (float) Math.toDegrees(pitch), 0, -43};
	}

	private static final float[][] STAB = {
			ready(0), {1.15F, .315F, -.269F, -.386F, 8, -25, -6, -60},
			{1.86F, .283F, -.241F, -.435F, 24, -61, -3, -46},
			contact(), {3.52F, .198F, -.175F, -.733F, 36, -63, 0, -42},
			{5.18F, .222F, -.197F, -.621F, 33, -57, 3, -53},
			{7.25F, .268F, -.263F, -.447F, 12, -22, -7, -76}, ready(END)
	};
	private static final float[][] SLASH = {
			ready(0), {1.46F, .514F, -.042F, -.446F, -86, -39, -8, -37},
			{2.3F, .421F, -.084F, -.538F, -96, -62, 0, -11},
			SwingContact.key(HIT, .49F, 0, 10.4F, false),
			{3.52F, -.029F, -.144F, -.651F, 1, -73, 0, -14},
			{4.46F, -.313F, -.257F, -.583F, 68, -83, 0, -17},
			{5.5F, -.367F, -.341F, -.48F, 87, -78, 3, -18},
			{7.5F, .069F, -.292F, -.51F, 27, -43, 6, -60}, ready(END)
	};

	private static final float[][] STAB_VIEW = {
			{0, 0, 0, 0}, {1.48F, -.93F, .62F, -.51F}, {HIT, 0, 0, 0},
			{3.95F, 1.12F, -.41F, .35F}, {6, .46F, -.14F, .12F}, {END, 0, 0, 0}
	};
	private static final float[][] SLASH_VIEW = {
			{0, 0, 0, 0}, {1.73F, -.54F, 2.4F, -.96F}, {HIT, 0, 0, 0},
			{4.9F, .83F, -2.86F, 1.18F}, {END, 0, 0, 0}
	};

	static final float[][] STAB_ARM = {
			{0, 0, -12, -56, 8, -156, 90}, {1.4F, 18, 12, -48, -16, -112, 104},
			{HIT, -12, -13, -89, 4, -91, 123}, {3.6F, -14, -12, -90, 6, -90, 124},
			{6.5F, 6, 0, -59, -8, -117, 105}, {END, 0, -12, -56, 8, -156, 90}
	};
	static final float[][] SLASH_ARM = {
			{0, 0, -12, -56, 8, -156, 90}, {1.6F, 24, 31, -92, 64, -115, 151},
			{HIT, 4, -15, -83, 32, -102, 168}, {5, -28, -47, -63, -60, -86, 177},
			{7, -12, -34, -53, -34, -108, 121}, {END, 0, -12, -56, 8, -156, 90}
	};

	private KnifeAnim() {}

	static float view(float t, int channel) {
		return BatAnim.sample(BatSwing.backhand() ? SLASH_VIEW : STAB_VIEW, t, channel);
	}

	static float pose(float t, int channel, boolean slash) {
		return BatAnim.sample(slash ? SLASH : STAB, t, channel);
	}
}
