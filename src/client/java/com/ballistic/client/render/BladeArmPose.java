package com.ballistic.client.render;

import com.ballistic.client.BatSwing;
import com.ballistic.item.BatItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 한손 무기의 3인칭 어깨와 손목이 같은 동작을 참조한다. */
record BladeArmPose(float[][] keys, boolean reverse) {
	private static final float RAD = (float) Math.PI / 180;
	private static final BladeArmPose PIPE = new BladeArmPose(PipeAnim.ARM, false);
	private static final BladeArmPose CUT = new BladeArmPose(MacheteAnim.ARM, false);
	private static final BladeArmPose RETURN = new BladeArmPose(MacheteAnim.ARM, true);
	private static final BladeArmPose STAB = new BladeArmPose(KnifeAnim.STAB_ARM, false);
	private static final BladeArmPose SLASH = new BladeArmPose(KnifeAnim.SLASH_ARM, false);

	private static BladeArmPose select(AvatarRenderState state) {
		var timing = ((BatItem) state.getMainHandItemStack().getItem()).timing;
		if (timing == BatItem.Timing.STEEL_PIPE) return PIPE;
		var player = Minecraft.getInstance().player;
		boolean second = player != null && state.id == player.getId() && BatSwing.backhand();
		if (timing == BatItem.Timing.KNIFE) {
			return second ? SLASH : STAB;
		}
		return second ? RETURN : CUT;
	}

	private Quaternionf shoulder(float t, float side) {
		float yaw = BatAnim.sample(keys, t, 2);
		return new Quaternionf().rotationY(side * (reverse ? -30 - yaw : yaw) * RAD)
				.rotateX(BatAnim.sample(keys, t, 3) * RAD);
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, float t, float side) {
		var pose = select(state);
		boolean reverse = pose.reverse;
		float yaw = .55F * model.head.yRot + side * (reverse ? -1 : 1) * BatAnim.sample(pose.keys, t, 1) * RAD;
		model.body.yRot = yaw;
		var arm = state.mainArm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
		var other = arm == model.rightArm ? model.leftArm : model.rightArm;
		Vector3f pivot = new Vector3f(-side * 5, 0, 0).rotateY(yaw);
		arm.x = pivot.x;
		arm.z = pivot.z;
		other.x = -pivot.x;
		other.z = -pivot.z;
		Vector3f angle = new Quaternionf().rotationY(yaw).rotateX(.52F * model.head.xRot)
				.mul(pose.shoulder(t, side)).getEulerAnglesZYX(new Vector3f());
		arm.xRot = angle.x;
		arm.yRot = angle.y;
		arm.zRot = angle.z;
	}

	static Quaternionf wrist(AvatarRenderState state, float t, float side) {
		var pose = select(state);
		boolean reverse = pose.reverse;
		float yaw = BatAnim.sample(pose.keys, t, 4);
		float edge = BatAnim.sample(pose.keys, t, 6) - 90;
		return pose.shoulder(t, side).conjugate()
				.rotateY(side * (reverse ? 24 - yaw : yaw) * RAD)
				.rotateX(BatAnim.sample(pose.keys, t, 5) * RAD)
				.rotateY((90 + side * (reverse ? -edge : edge)) * RAD)
				.rotateY(-180 * RAD).rotateX(90 * RAD);
	}
}
