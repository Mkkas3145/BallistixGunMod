package com.ballistic.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 손 중심이 원점이고 +Z가 팔꿈치 방향이다. 피부와 소매의 표면을 같은 좌표로 계산한다. */
record TreatmentArm(Vector3f palm, Quaternionf rotation, BandageAnim.ArmSection section, HumanoidArm arm) {
	static TreatmentArm of(AvatarRenderState avatar, HumanoidArm arm, Vector3f palm, float tilt) {
		float side = arm == HumanoidArm.LEFT ? 1 : -1;
		var s = BandageAnim.ArmSection.of(avatar.skin.model(), arm == HumanoidArm.LEFT ? avatar.showLeftSleeve : avatar.showRightSleeve);
		var section = new BandageAnim.ArmSection(side * s.centerX(), s.widthRadius(), s.depthRadius());
		return new TreatmentArm(palm,new Quaternionf().rotationYXZ(-side * .99F,.32F,side * tilt),section,arm);
	}

	Vector3f point(float x, float y, float z) {
		return rotation.transform(new Vector3f(section.centerX()+x,y,z)).add(palm);
	}

	void fasteners(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			float lower, float upper) {
		if (lower <= 0 || avatar.isInvisible) return;
		pose.pushPose();
		pose.translate(palm.x,palm.y,palm.z);
		pose.rotate(rotation);
		var strap = RenderTypes.entityCutout(com.ballistic.Ballistic.id("textures/item/tourniquet_strap.png"));
		for (int i = 0; i < 2; i++) {
			float turns = i == 0 ? lower : upper;
			if (turns <= 0) continue;
			pose.pushPose();
			pose.translate(0,0,(i == 0 ? .428F : .192F) - .225F * .34F);
			pose.scale(1,1,.34F);
			collector.submitCustomGeometry(pose,strap,
					(matrix,buffer) -> BandageAnim.wrap(matrix,buffer,light,turns,section,true));
			pose.popPose();
		}
		pose.popPose();
	}

	void draw(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, float wraps) {
		pose.pushPose();
		pose.translate(palm.x,palm.y,palm.z);
		pose.rotate(rotation);
		BandageAnim.arm(pose,collector,light,avatar,arm);
		if (wraps > 0) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/block/white_wool.png")),
					(matrix, buffer) -> BandageAnim.wrap(matrix, buffer, light, wraps, section, false));
		}
		pose.popPose();
	}
}
