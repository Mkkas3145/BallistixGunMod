package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.BandageAnim.ArmSection;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.ballistic.client.render.MedicalAnim.Feel;
import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;
import static com.ballistic.client.render.ReloadAnim.key;

final class TourniquetAnim {
	private static final Identifier STRAP = Ballistic.id("textures/item/tourniquet_strap.png");
	private static final float RAD = Mth.PI / 180;
	/*
	 * 한 손이 처음부터 끝까지 이어서 일한다 (동작마다 손이 붙어 있는 곳이 다르다):
	 *  0~9    지혈대를 든 손이 그대로 팔로 가져가 댄다.
	 *  9~20   띠 끝을 잡고 팔 밑으로 한 바퀴 돌려 버클로 가져온다. 띠는 손이 지나간 만큼만 감긴다.
	 *  20~29  띠 끝을 살짝 늦췄다가 바깥으로 잡아챈다 (띠 끝이 손까지 팽팽하게 이어진다). 놓으면 끝이 띠에 붙는다.
	 *  29~36  조임봉 한쪽 끝을 잡아 반의 반 바퀴 돌린다. 끝에서 조금 되튄다.
	 *  36~39  손을 떼어 반대쪽 끝으로 옮겨 잡는다.
	 *  39~46  한 번 더 돌린다. 더 뻑뻑하다.
	 *  46~53  봉을 걸쇠에 눌러 끼우고 손을 뗀다.
	 */
	private static final Track WRAP = new Track(key(0, 0), key(9, 0), key(13, Ease.ACCEL, .3F),
			key(17, Ease.LINEAR, .8F), key(20, Ease.OUT, 1));
	private static final Track PULL = new Track(key(0, 0), key(20, 0), key(21.5F, Ease.SMOOTH, -.12F),
			key(24.5F, Ease.IN, 1), key(27, Ease.OUT, .25F), key(29, Ease.SMOOTH, 0));
	private static final Track TURN = new Track(key(0, 0), key(29, 0), key(34.5F, Ease.GAIN, 92),
			key(36, Ease.OUT, 86), key(39, 86), key(44.5F, Ease.GAIN, 186), key(46, Ease.OUT, 180));
	private static final Track LOCK = new Track(key(0, 0), key(46, 0), key(49, Ease.IN, 1), key(53, Ease.OUT, 0));
	private static ItemQuads source, base, rod;
	/*
	 * 띠를 잡아채는 순간 감긴 팔이 통째로 끌려가고, 놓으면 되튄다. 조임봉은 돌릴수록 뻑뻑해서 두 번째 반 바퀴에서
	 * 팔이 더 크게 비틀리고, 끝으로 봉을 걸쇠에 눌러 끼우는 힘에 한 번 더 눌린다. 충격은 마찰음이 나는 때와 같다.
	 */
	static final Feel FEEL = Feel.of(com.ballistic.item.BandageItem.DURATION, new float[][] {
			{24.5F, -1.6F, 1, -2.4F, .006F, 7, 10}, {34.5F, 1, -.6F, -1.6F, 0, 8, 10},
			{44.5F, 1.4F, -.8F, -2.2F, .003F, 8, 9}, {49, .8F, 0, .6F, -.003F, 10, 12}},
			rig(0), raise(5), rig(9),
			// 손이 팔 밑을 돌아 나오는 동안 감기는 팔이 조금 들린다
			rig(14, Ease.SMOOTH, -.004F, .006F, 0, .8F, .4F, .8F), rig(20),
			rig(21.5F, Ease.SMOOTH, -.006F, .004F, 0, .5F, .8F, 1),
			rig(24.5F, Ease.IN, .02F, -.012F, .008F, -2, -2.5F, -4.5F),
			rig(27, Ease.OUT, -.004F, .004F, 0, .6F, .5F, 1), rig(29),
			rig(34.5F, Ease.IN, .004F, -.008F, .004F, -1.5F, 1.2F, -3), rig(37, Ease.OUT, 0, 0, 0, 0, 0, -1),
			rig(39, Ease.SMOOTH, 0, 0, 0, 0, 0, -.6F),
			rig(44.5F, Ease.IN, .006F, -.012F, .006F, -2.2F, 1.8F, -4.5F), rig(46.5F, Ease.OUT, 0, -.002F, 0, -.3F, 0, -1),
			rig(49, Ease.IN, -.004F, -.008F, 0, -1, 0, 1), rig(52, Ease.OUT), rig(60));

	private TourniquetAnim() {}

	static float angle(float t) {
		return TURN.sample(t) * RAD;
	}

	static float[] cameraShake(Motion m) {
		float t = m.tick;
		float hold = ease(t / 11) * ease((60 - t) / 9);
		float pull = PULL.sample(t - 1);
		float strain = Mth.sin(angle(t - 1) * 2);
		return new float[]{m.weight * (2.6F * hold + pull * .92F),
				m.weight * (-.6F * hold + .48F * pull - .19F * strain),
				m.weight * (-.81F * hold + .54F * strain + .63F * pull)};
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		var stack = mc.player.getItemInHand(m.hand);
		float t = m.tick;
		float raise = m.weight * ease(t / 10) * ease((60 - t) / 9);
		boolean refill = stack.getCount() > 1 || mc.player.hasInfiniteMaterials();
		float reach = (t > 55 && refill ? 1 : m.weight) * ease(t / 9);
		float turn = m.weight * angle(t);
		float pull = m.weight * PULL.sample(t);
		float strain = Mth.sin(2 * turn);
		Vector3f palm = new Vector3f(.16F - .33F * (1 - raise) - .04F * pull,
				-.12F - .62F * (1 - raise) - .032F * pull, -.62F + .10F * (1 - raise));
		Quaternionf left = new Quaternionf().rotationYXZ(-57 * RAD, (18 + 4 * pull) * RAD, (-8 + 7 * strain) * RAD);
		ArmSection section = ArmSection.of(avatar.skin.model(), avatar.showLeftSleeve);
		pose.pushPose();
		pose.translate(palm.x, palm.y, palm.z);
		pose.rotate(left);
		BandageAnim.arm(pose, collector, light, avatar, HumanoidArm.LEFT);
		float wrapped = m.weight * WRAP.sample(t);
		if (wrapped > 0) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(STRAP),
					(matrix, buffer) -> BandageAnim.wrap(matrix, buffer, light, wrapped, section, true));
		}
		pose.popPose();

		var layers = (ItemStackRenderStateAccessor) visible;
		var display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		float side = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		var shift = display.translation();
		var rot = display.rotation();
		var rest = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z());
		var idle = new Quaternionf().rotationXYZ(rot.x() * RAD, side * rot.y() * RAD, side * rot.z() * RAD);
		var model = new ItemStackRenderState();
		mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
		var parts = (ItemStackRenderStateAccessor) model;
		if (parts.ballistic$activeLayerCount() == 0) return;
		var layer = parts.ballistic$layers()[0];
		var quads = ((LayerRenderStateAccessor) layer).ballistic$quads();
		if (source != quads) {
			var split = quads.all().stream().collect(java.util.stream.Collectors.partitioningBy(q ->
					(q.position0().z() + q.position2().z()) * 8 >= 10.5F));
			base = ItemQuads.split(split.get(false));
			rod = ItemQuads.split(split.get(true));
			source = quads;
		}
		float scale = Mth.lerp(reach, display.scale().x(), .264F);
		Vector3f mount = left.transform(new Vector3f(section.centerX() + section.halfWidth(0) + .049F, 0, .225F)).add(palm);
		Vector3f pos = new Vector3f(rest).lerp(mount, reach);
		Quaternionf rotation = new Quaternionf(idle).slerp(new Quaternionf(left).rotateY(Mth.HALF_PI), reach);
		Quaternionf handle = new Quaternionf(rotation).rotateZ(turn);
		layer.setQuads(base);
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);
		layer.setQuads(rod);
		MedicalAnim.draw(model, pose, collector, light, pos, handle, scale, 0);
		layer.setQuads(quads);
		// 다음 지혈대는 사용한 띠가 팔과 함께 내려간 뒤 기본 위치로 올라온다.
		if (t > 55 && refill) {
			rest.y -= .65F * m.weight * (1 - ease((t - 55) / 5));
			MedicalAnim.draw(model, pose, collector, light, rest, idle, display.scale().x(), 0);
		}

		// ---- 오른손. 띠 끝을 쥐고 팔을 한 바퀴 돈다: 팔의 단면을 따라가고, 팔 뒤를 지날 때는 손목을 바깥으로 뺀다 (붕대와 같다).
		float angle = wrapped * 2 * Mth.PI;
		float cos = Mth.cos(angle), sin = Mth.sin(angle);
		float divisor = Math.max(Math.abs(cos), Math.abs(sin));
		float gap = .045F;
		Vector3f end = left.transform(new Vector3f(section.centerX() + section.halfWidth(0) * cos / divisor + gap * cos,
				section.halfDepth(0) * sin / divisor + gap * sin, .225F)).add(palm);
		// 잡아챌 때 띠 끝이 버클에서 손까지 팽팽하게 이어진다.
		Vector3f yank = new Vector3f(.125F, .05F, 0).mul(pull);
		Vector3f buckle = left.transform(new Vector3f(section.centerX() + section.halfWidth(0) + .012F, 0, .225F)).add(palm);
		float tail = m.weight * ease((t - 19.5F) / 1.5F) * ease((29 - t) / 2);
		if (tail > 0 && !avatar.isInvisible) {
			Vector3f across = left.transform(new Vector3f(0, 0, .04F));
			Vector3f tip = new Vector3f(end).add(yank).lerp(buckle, 1 - tail);
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(STRAP),
					(matrix, buffer) -> strip(matrix, buffer, light, buckle, tip, across));
		}
		float around = (1 - cos) * .5F;
		Vector3f strapHand = new Vector3f(end).add(yank).add(.161F + .042F * around, -.034F + .035F * sin, .012F);

		// 조임봉은 한쪽 끝을 잡아 돌리고, 손을 떼어 반대쪽 끝으로 옮겨 잡아 한 번 더 돌린다.
		float regrip = ease((t - 36) / 3);
		float hop = regrip * (1 - regrip) * 4;
		float lock = m.weight * LOCK.sample(t);
		Vector3f rodHand = handle.transform(new Vector3f(0, -.070F * (1 - 2 * regrip), .059F + .03F * hop)).add(pos);
		rodHand.add(.125F + .03F * hop - .022F * lock, -.021F + .012F * hop, .013F);
		float onStrap = ease((t - 8) / 2) * ease((29 - t) / 3);
		Vector3f grip = rodHand.lerp(strapHand, onStrap);
		Vector3f right = new Vector3f(.55F, -.8F, -.5F).lerp(grip, raise * ease(t / 7) * ease((56 - t) / 6));
		Vector3f shoulder = new Vector3f(.59F, -.40F, -.04F).sub(right);
		// 손목은 띠를 돌릴 때는 팔 둘레를 따라, 봉을 돌릴 때는 봉이 돈 만큼 같이 돈다.
		float twist = Mth.lerp(onStrap, .6F * (turn - Mth.PI * regrip * m.weight), .5F * sin);
		pose.pushPose();
		pose.translate(right.x, right.y, right.z);
		pose.rotate(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), shoulder).rotateZ(.26F + twist - .35F * pull));
		BandageAnim.arm(pose, collector, light, avatar, HumanoidArm.RIGHT);
		pose.popPose();
	}

	// 버클에서 손까지 이어지는 띠 끝. 어느 쪽에서 봐도 보이게 양면으로 그린다.
	private static void strip(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer out,
			int light, Vector3f from, Vector3f to, Vector3f across) {
		float length = from.distance(to);
		float u = Math.min(1, length / .54F);
		float[][] corners = {{from.x - across.x, from.y - across.y, from.z - across.z, 0, 0},
				{to.x - across.x, to.y - across.y, to.z - across.z, u, 0},
				{to.x + across.x, to.y + across.y, to.z + across.z, u, 1},
				{from.x + across.x, from.y + across.y, from.z + across.z, 0, 1}};
		for (int side = 0; side < 2; side++) {
			for (int i = 0; i < 4; i++) {
				float[] c = corners[side == 0 ? i : 3 - i];
				out.addVertex(pose, c[0], c[1], c[2]).setColor(-1).setUv(c[3], c[4])
						.setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light)
						.setNormal(pose, 0, side == 0 ? 1 : -1, 0);
			}
		}
	}
}
