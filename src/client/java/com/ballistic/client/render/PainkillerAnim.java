package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.item.PillItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;

import com.ballistic.client.render.MedicalAnim.Feel;
import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;
import static com.ballistic.client.render.ReloadAnim.key;

final class PainkillerAnim {
	private static final float RAD = Mth.PI / 180;
	// 시간, 약병 중심, 기울기, 좌우, 회전, 카메라 피치/요/롤
	private static final float[][] KEYS = {
			{0,.36F,-.33F,-.62F,0,-25,-9,0,0,0},
			{10,.14F,-.17F,-.59F,5,-18,-6,1.7F,-.5F,-.6F},
			{16,.09F,-.14F,-.56F,9,-12,-4,2.2F,-.6F,-.8F},
			{24,.10F,-.16F,-.55F,6,-5,1,2.55F,-.2F,-.3F},
			{32,.13F,-.18F,-.58F,3,-14,-4,1.9F,-.4F,-.65F},
			{38,.18F,-.12F,-.51F,24,-11,-9,1.1F,.3F,.2F},
			{43,.16F,-.16F,-.48F,15,-8,-6,1.7F,.25F,.4F},
			{53,.09F,-.08F,-.34F,78,-10,2,-2.6F,.5F,1.1F},
			{60,.07F,.012F,-.32F,113,-12,6,-5.3F,.4F,1.4F},
			{64,.075F,-.01F,-.33F,105,-10,3,-4.65F,.22F,1.1F},
			{69,.11F,-.06F,-.4F,69,-9,0,-2.2F,.1F,.8F},
			{78,.12F,-.16F,-.55F,8,-12,-4,1.5F,-.3F,-.5F},
			{84,.09F,-.17F,-.56F,5,-15,-3,2,-.5F,-.7F},
			{91,.14F,-.18F,-.58F,3,-19,-5,1.45F,-.2F,-.3F},
			{100,.36F,-.33F,-.62F,0,-25,-9,0,0,0}
	};

	// 장전과 같은 가감속 곡선. 병목에서 먼저 빠진 다음에만 옆으로 옮긴다.
	private static final Track TURN = new Track(
			key(0, 0), key(13, 0), key(16, Ease.OUT, -.085F), key(22, Ease.ACCEL, .62F),
			key(24, Ease.LINEAR, .96F), key(26, Ease.OUT, 1), key(82, 1),
			key(87, Ease.ACCEL, .52F), key(89, Ease.LINEAR, 0), key(91, Ease.OUT, .045F), key(94, 0));
	private static final Track LIFT = new Track(
			key(0, 0), key(15, 0), key(24, Ease.ACCEL, .009F), key(27, Ease.OUT, .083F),
			key(32, .073F), key(76, .073F), key(79, Ease.ACCEL, .046F),
			key(82, Ease.LINEAR, .008F), key(89, 0));
	private static final Track CARRY = new Track(
			key(0, 0), key(26, 0), key(30, Ease.ACCEL, .34F), key(34, Ease.LINEAR, .85F),
			key(38, Ease.OUT, 1), key(68, 1), key(73, Ease.ACCEL, .61F),
			key(77, Ease.LINEAR, .10F), key(79, Ease.OUT, 0));
	// 분리와 체결 시 반대 손이 힘을 받는 순간, 병을 털 때의 짧은 손목 동작.
	private static final Track LOAD = new Track(
			key(0, 0), key(12, 0), key(14, Ease.IN, .45F), key(17, Ease.OUT, 0),
			key(23, Ease.ACCEL, -.52F), key(25, Ease.OUT, .9F), key(30, 0),
			key(79, 0), key(82, Ease.IN, .64F), key(85, Ease.OUT, 0),
			key(89, Ease.IN, .8F), key(93, Ease.OUT, 0));
	private static final Track SHAKE = new Track(
			key(0, 0), key(49, 0), key(52, -.42F), key(54, Ease.GAIN, 1),
			key(57, Ease.OUT, -.48F), key(60, Ease.GAIN, .87F), key(64, Ease.OUT, 0));

	/*
	 * 뚜껑이 병목에서 빠지는 순간 두 손이 벌어지며 튀고, 병을 털 때마다 손목의 반동이 팔에 실린다.
	 * 다시 닫을 때는 뚜껑을 눌러 맞춘 다음 돌려 조이는 힘에 병이 눌린다.
	 */
	static final Feel FEEL = Feel.of(PillItem.USE_TICKS, new float[][] {
			{25, 1.2F, .4F, -1, .003F, 9, 11}, {54, -1, 0, .5F, 0, 10, 12}, {60, -.8F, 0, -.4F, 0, 10, 12},
			{82, -1, -.3F, .8F, -.003F, 9, 11}, {91, .5F, .5F, -.8F, 0, 10, 13}},
			rig(0), raise(8), rig(14),
			rig(17, Ease.SMOOTH, 0, .002F, 0, .3F, 0, .6F),
			rig(25, Ease.IN, .004F, .01F, 0, 1.6F, 0, 1.2F), rig(28, Ease.OUT), rig(50),
			rig(54, Ease.IN, 0, -.01F, 0, -1.5F, 0, 0), rig(57, Ease.OUT, 0, .008F, 0, 1.2F, 0, 0),
			rig(60, Ease.IN, 0, -.008F, 0, -1, 0, 0), rig(64, Ease.OUT), rig(78),
			rig(82, Ease.IN, -.003F, -.008F, 0, -1.2F, 0, -.8F), rig(85, Ease.OUT), rig(88),
			rig(91, Ease.IN, 0, -.004F, 0, -.6F, 0, 1.2F), rig(94, Ease.OUT), rig(100));

	private PainkillerAnim() {}

	private static float view(float tick, int channel) {
		float body = BatAnim.sample(KEYS, tick, channel + 7);
		return switch (channel) {
			case 0 -> body + .65F * LOAD.sample(tick) - .98F * SHAKE.sample(tick);
			case 1 -> body - .27F * TURN.sample(tick);
			default -> body - .48F * LOAD.sample(tick) + .32F * SHAKE.sample(tick);
		};
	}

	static float[] cameraShake(Motion m) {
		// 카메라는 손의 동작보다 한 틱 늦게 따라오며 취소 시에도 같은 시간축을 쓴다.
		float[] view = new float[3];
		for (int i = 0; i < 3; i++) {
			view[i] = m.weight * (.22F * view(m.tick, i) + .56F * view(m.tick - 1, i)
					+ .22F * view(m.tick - 2, i)) * ease((PillItem.USE_TICKS - m.tick) / 4);
		}
		return view;
	}

	private static float hold(Motion m) {
		return m.weight * ease(m.tick / 12) * ease((PillItem.USE_TICKS - m.tick) / 10);
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, Motion m) {
		boolean right = m.hand.asArm(state.mainArm) == HumanoidArm.RIGHT;
		float side = right ? 1 : -1;
		float lift = hold(m);
		float tilt = (BatAnim.sample(KEYS, m.tick, 4) + 8 * SHAKE.sample(m.tick)) / 113;
		float open = CARRY.sample(m.tick);
		var bottle = right ? model.rightArm : model.leftArm;
		var cap = right ? model.leftArm : model.rightArm;
		bottle.xRot = Mth.lerp(lift, bottle.xRot, -1.15F - 1.02F * tilt);
		bottle.yRot = Mth.lerp(lift, bottle.yRot, -side * .44F);
		bottle.zRot *= 1 - lift;
		cap.xRot = Mth.lerp(lift, cap.xRot, -1.55F + open * .79F);
		cap.yRot = Mth.lerp(lift, cap.yRot, side * (.56F - open * .4F));
		cap.zRot = Mth.lerp(lift, cap.zRot, side * (.23F * TURN.sample(m.tick) - .14F * open));
		model.head.xRot -= lift * tilt * .36F;
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		var stack = mc.player.getItemInHand(m.hand);
		float t = m.tick;
		float h = hold(m);
		float load = LOAD.sample(t);
		float shake = SHAKE.sample(t);
		float side = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		var layers = (ItemStackRenderStateAccessor) visible;
		var display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		var shift = display.translation();
		var rot = display.rotation();
		Vector3f pos = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z());
		pos.lerp(new Vector3f(side * BatAnim.sample(KEYS,t,1), BatAnim.sample(KEYS,t,2) - .023F * load + .014F * shake, BatAnim.sample(KEYS,t,3) + .024F * shake), h);
		Quaternionf rotation = new Quaternionf().rotationXYZ(rot.x()*RAD,side*rot.y()*RAD,side*rot.z()*RAD)
				.slerp(new Quaternionf().rotationXYZ((BatAnim.sample(KEYS,t,4) + 8 * shake)*RAD,
						side*BatAnim.sample(KEYS,t,5)*RAD,side*(BatAnim.sample(KEYS,t,6) + 3 * load)*RAD),h);
		float scale = Mth.lerp(h, display.scale().x(), .29F);
		float twist = m.weight * TURN.sample(t);
		float lift = m.weight * LIFT.sample(t);
		float away = m.weight * CARRY.sample(t);
		// 분리 후 약병을 입으로 가져와도 뚜껑은 반대 손에 남아 있다.
		float dip = ease((t - 34) / 12) * ease((74 - t) / 9);
		Vector3f lid = rotation.transform(new Vector3f(0, scale * 5.5F / 16 + lift, 0)).add(pos);
		lid.lerp(new Vector3f(-side * (.28F + .055F * dip), -.105F - .13F * dip, -.51F + .045F * dip), away);
		lid.y += .077F * away * (1 - away) * 4;
		Quaternionf lidRot = new Quaternionf(rotation)
				.slerp(new Quaternionf().rotationXYZ(-.4F * dip, 0, side * (.42F + .32F * dip)), away)
				.rotateY(side * twist * .84F);

		var model = new ItemStackRenderState();
		mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
		var parts = (ItemStackRenderStateAccessor) model;
		if (parts.ballistic$activeLayerCount() == 0) return;
		var layer = parts.ballistic$layers()[0];
		ItemQuads quads = ((LayerRenderStateAccessor) layer).ballistic$quads();
		if (source != quads) {
			// 모델에서 뚜껑은 y=12부터 시작한다.
			var split = quads.all().stream().collect(java.util.stream.Collectors.partitioningBy(q ->
					(q.position0().y() + q.position2().y()) * 8 >= 12));
			body = ItemQuads.split(split.get(false));
			cap = ItemQuads.split(split.get(true));
			source = quads;
		}
		layer.setQuads(body);
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);
		layer.setQuads(cap);
		MedicalAnim.draw(model, pose, collector, light, lid, lidRot, scale, -5.5F / 16);
		layer.setQuads(quads);

		if (avatar.isInvisible) return;
		// 각 손의 접점은 병과 뚜껑의 로컬 좌표에 고정한다.
		Vector3f grip = rotation.transform(new Vector3f(side * .176F, -.068F, -.012F)).add(pos);
		arm(pose, collector, light, avatar, side, grip, h, -.18F + .16F * twist + .17F * shake, rotation);
		Vector3f fingers = lidRot.transform(new Vector3f(-side * .159F, .036F, -.082F)).add(lid);
		float grasp = m.weight * ease((t - 3) / 11) * ease((98 - t) / 7);
		fingers.x -= side * .10F * (1 - grasp);
		fingers.y += .085F * (1 - grasp);
		arm(pose, collector, light, avatar, -side, fingers, grasp, .36F - twist * .93F, lidRot);
	}

	private static ItemQuads source, body, cap;

	static void arm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			float side, Vector3f target, float weight, float roll, Quaternionf item) {
		Vector3f palm = new Vector3f(side*.53F,-.81F,-.54F).lerp(target,weight);
		Vector3f shoulder = new Vector3f(side*.57F,-.41F,-.04F).sub(palm);
		var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
		pose.pushPose();
		pose.translate(palm.x,palm.y,palm.z);
		Quaternionf wrist = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), shoulder);
		Vector3f axis = wrist.transformInverse(item.transformPositiveY(new Vector3f()));
		pose.rotate(wrist.rotateZ(side * roll - .42F * axis.x));
		GunHandRenderer.submitArm(pose,collector,light,renderer,avatar.skin.body().texturePath(),avatar,
				side > 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT,
				new GunRefs.Hand(new Vector3f(),new Vector3f(),.86F));
		pose.popPose();
	}
}
