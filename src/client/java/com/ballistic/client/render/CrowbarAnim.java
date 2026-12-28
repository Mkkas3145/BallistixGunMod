package com.ballistic.client.render;

import com.ballistic.item.BatItem;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** 양손으로 오른쪽 어깨까지 당겼다가 허리와 어깨를 틀어 반대쪽까지 휘두른다. */
final class CrowbarAnim {
	private static final int HIT = BatItem.Timing.CROWBAR.contactTick;
	private static final int END = BatItem.Timing.CROWBAR.swingTicks;
	private static final float RAD = (float) (Math.PI / 180);

	private static float[] rest(float t) {
		return new float[] {t, .184F, -.302F, -.53F, -25, 8, -12};
	}

	// 틱, 손의 위치, 요/피치/롤. 손이 먼저 출발하고 갈고리가 뒤늦게 가속한다.
	private static final float[][] ARC = {
			rest(0),
			{1.4F, .218F, -.273F, -.50F, -32, -6, -17},
			{3.6F, .472F, .032F, -.407F, -79, -46, -9},
			{5.25F, .808F, .183F, -.355F, -121, -64, -3},
			{5.85F, .746F, .146F, -.429F, -120, -67, 0},
			{6.45F, .529F, .016F, -.571F, -111, -72, 0},
			// gen_crowbar.py에서 갈고리 굽의 가장 먼 지점
			SwingContact.key(HIT, .65F, -1.77F, 14.18F, false),
			{7.8F, -.133F, -.273F, -.704F, -22, -81, 0},
			{8.55F, -.482F, -.36F, -.625F, 49, -85, 0},
			{9.35F, -.762F, -.439F, -.495F, 99, -88, 0},
			{10.1F, -.815F, -.487F, -.46F, 113, -85, 2},
			{11.55F, -.456F, -.444F, -.574F, 88, -76, 7},
			{12.85F, -.044F, -.404F, -.601F, 44, -77, 9},
			{14.55F, .154F, -.341F, -.554F, -13, -22, -6},
			rest(END)
	};
	// 시선은 오른쪽에서 힘을 모으고 타격 때 중앙을 지나 왼쪽까지 따라간다.
	private static final float[][] VIEW = {
			{0, 0, 0, 0}, {2, .14F, .82F, -.43F},
			{4.6F, -.35F, 3.85F, -1.59F}, {5.35F, -1.3F, 4.25F, -1.88F},
			{6.15F, -.91F, 3.1F, -1.52F}, {HIT, 0, 0, 0},
			{8.05F, .95F, -4.15F, 1.78F}, {9.25F, 1.64F, -5.75F, 2.21F},
			{10.6F, 1.47F, -5.12F, 1.91F}, {13.25F, .55F, -1.77F, .68F},
			{END, 0, 0, 0}
	};

	// 상체 회전, 팔 높이, 몸통에 대한 양손의 좌우 각도
	private static final float[][] ARM = {
			{0, 0, -84, 0}, {2, 10, -78, 5}, {5.25F, 52, -88, 22},
			{HIT, -2, -65, -5}, {9.35F, -55, -48, -24}, {12.5F, -23, -51, -9}, {END, 0, -84, 0}
	};

	private CrowbarAnim() {}

	static float view(float tick, int channel) { return BatAnim.sample(VIEW, tick, channel); }
	static float pose(float tick, int channel) { return BatAnim.sample(ARC, tick, channel); }


	static float bodyTurn(float tick, float mirror) {
		return mirror * BatAnim.sample(ARM, tick, 1) * RAD;
	}

	static Quaternionf shoulder(float tick, float mirror, float pitch) {
		float angle = BatAnim.sample(ARM, tick, 2) * RAD + .46F * pitch;
		return new Quaternionf().rotationY(mirror * BatAnim.sample(ARM, tick, 3) * RAD)
				.rotateX(Math.clamp(angle, -2.28F, -.63F)).rotateZ(-mirror * .59F);
	}

	// 팔과 아이템의 기본 회전을 제거해 대기 중 봉은 어깨 쪽으로, 갈고리(-X)는 정면으로 향하게 한다.
	static Quaternionf wrist(float tick, float mirror) {
		float weight = guardWeight(tick);
		if (weight == 0) return new Quaternionf();
		Quaternionf guard = BatAnim.raisedGuard(mirror).rotateY(90 * RAD);
		// ItemInHandLayer의 회전과 gen_crowbar.py의 3인칭 표시 각도
		Quaternionf display = new Quaternionf().rotationX(-90 * RAD).rotateY(180 * RAD).rotateX(-60 * RAD);
		Quaternionf correction = shoulder(0, mirror, 0).conjugate().mul(guard).mul(display.conjugate());
		return new Quaternionf().slerp(correction, weight);
	}

	static float hookTurn(float guard, float mirror) {
		return (mirror < 0 ? (float) Math.PI : 0) - mirror * 65 * RAD * guard;
	}

	static float guardWeight(float tick) {
		float u = Math.clamp(Math.max(1 - tick / 3, (tick - 13) / (END - 13)), 0, 1);
		return u * u * (3 - 2 * u);
	}
}
