package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.item.TransfusionItem;
import com.ballistic.item.MedicalSupplyItem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.ballistic.client.render.MedicalAnim.Feel;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;

import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;
import static com.ballistic.client.render.ReloadAnim.key;

final class TransfusionAnim {
	private static ItemQuads source, body, plunger, fluid;

	/*
	 * 주사는 한 번에 밀고 끝나지 않는다:
	 *  - 찌르기 전에 주사기를 살짝 뒤로 뺐다가, 점점 빨라지며 찔러 넣는다. 조금 깊이 들어갔다가 제자리로 물러난다.
	 *  - 피스톤은 처음에 뻑뻑해서 잠깐 버티다가 풀리고, 같은 빠르기로 밀리다가, 끝에서 남은 것을 꾹 눌러 짠다.
	 *  - 뺄 때는 잠깐 누른 채 있다가 곧게 뽑는다.
	 */
	/** 바늘이 들어간 정도 (0 = 대기, 1 = 꽂힘). */
	private static final Track EXTEND = new Track(
			key(0, 0), key(17, 0), key(20.5F, Ease.SMOOTH, -.14F), key(24, Ease.IN, 1.05F), key(27, Ease.OUT, 1),
			key(138, 1), key(140, Ease.SMOOTH, 1.03F), key(143, Ease.ACCEL, .4F), key(146, Ease.OUT, 0));
	/** 피스톤이 눌린 정도. */
	private static final Track PRESS = new Track(
			key(0, 0), key(30, 0), key(33, Ease.OUT, .012F), key(36, Ease.ACCEL, .06F), key(122, Ease.LINEAR, .92F),
			key(127, Ease.OUT, .95F), key(134, Ease.IN, 1), key(160, 1));
	/*
	 * 덮개를 엄지로 튕겨 벗기는 순간 손목이 돌고, 찌르는 순간 두 손이 앞으로 실린다. 누르는 동안에는 몸이 조금씩
	 * 숙어 들어가다가 마지막에 꾹 눌리고, 뽑는 순간 반대로 들린다.
	 */
	static final Feel FEEL = Feel.of(TransfusionItem.DURATION, new float[][] {
			{9, 1, -.6F, 1.6F, 0, 9, 12}, {24, -1.4F, .3F, .8F, -.005F, 8, 10}, {34.5F, .4F, 0, 0, 0, 10, 14},
			{134, -.8F, 0, .4F, -.002F, 9, 12}, {143, 1.2F, -.3F, -.8F, .004F, 8, 10}},
			rig(0), raise(6),
			rig(9, Ease.IN, .004F, .004F, 0, .6F, 1, 1.8F), rig(13, Ease.OUT), rig(17),
			rig(20.5F, Ease.SMOOTH, 0, .004F, .01F, .8F, 0, 0),
			rig(24, Ease.IN, 0, -.008F, -.016F, -1.6F, 0, .6F), rig(28, Ease.OUT, 0, -.003F, -.006F, -.6F, 0, .2F),
			rig(34, Ease.SMOOTH, 0, -.004F, -.006F, -.8F, 0, .3F),
			rig(124, Ease.LINEAR, 0, -.008F, -.01F, -1.4F, 0, .6F),
			rig(134, Ease.IN, 0, -.013F, -.012F, -2.1F, 0, .8F), rig(139, Ease.SMOOTH, 0, -.008F, -.008F, -1.2F, 0, .4F),
			rig(143, Ease.IN, 0, .008F, .012F, 1.4F, 0, -.6F), rig(148, Ease.OUT), rig(160));

	private TransfusionAnim() {}

	private static float lift(Motion m) {
		return m.weight * ease(m.tick / 18) * ease((TransfusionItem.DURATION - m.tick) / 16);
	}

	private static float extend(Motion m) {
		return m.weight * EXTEND.sample(m.tick);
	}

	static float[] cameraShake(Motion m) {
		float reach = extend(m);
		float press = PRESS.sample(m.tick) * reach;
		return new float[]{.82F * lift(m) + reach * .76F + press * .22F,
				-.27F * reach, -.6F * lift(m) + .31F * press};
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, Motion m) {
		boolean right = m.hand.asArm(state.mainArm) == HumanoidArm.RIGHT;
		var hand = right ? model.rightArm : model.leftArm;
		var support = right ? model.leftArm : model.rightArm;
		float side = right ? 1 : -1;
		float raise = lift(m), reach = extend(m);
		if (m.item instanceof MedicalSupplyItem) {
			hand.xRot = Mth.lerp(raise,hand.xRot,-1.47F + .22F * reach);
			hand.yRot = Mth.lerp(raise,hand.yRot,-side * (.31F + .36F * reach));
			hand.zRot = Mth.lerp(raise,hand.zRot,side * .32F);
			support.xRot = Mth.lerp(raise,support.xRot,-1.15F);
			support.yRot = Mth.lerp(raise,support.yRot,side * .52F);
			support.zRot *= 1 - raise;
			return;
		}
		float pitch = Math.clamp(model.head.xRot, -.9F, .9F);
		hand.xRot = Mth.lerp(raise, hand.xRot, pitch - 1.3F - .29F * reach);
		hand.yRot = Mth.lerp(raise, hand.yRot, model.head.yRot - side * .26F);
		hand.zRot *= 1 - raise;
		support.xRot = Mth.lerp(raise, support.xRot, pitch - 1.37F - .17F * reach);
		support.yRot = Mth.lerp(raise, support.yRot, model.head.yRot + side * .17F);
		support.zRot *= 1 - raise;
	}

	// gen_transfusion.py의 피스톤과 액체 단면을 따로 움직인다.
	private static void split(ItemQuads quads) {
		if (source == quads) return;
		var fixed = new ArrayList<BakedQuad>();
		var moving = new ArrayList<BakedQuad>();
		var liquid = new ArrayList<BakedQuad>();
		for (var q : quads.all()) {
			float a = q.position0().y() * 16, b = q.position2().y() * 16;
			float lo = Math.min(a,b), hi = Math.max(a,b);
			if (lo < 1 || (lo > 5.76F && hi < 6.175F)) moving.add(q);
			else if (lo > 6.17F && hi < 10.89F) liquid.add(q);
			else fixed.add(q);
		}
		body = ItemQuads.split(fixed);
		plunger = ItemQuads.split(moving);
		fluid = ItemQuads.split(liquid);
		source = quads;
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		var stack = mc.player.getItemInHand(m.hand);
		var layers = (ItemStackRenderStateAccessor) visible;
		var display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		var model = new ItemStackRenderState();
		mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
		var parts = (ItemStackRenderStateAccessor) model;
		if (parts.ballistic$activeLayerCount() == 0) return;
		var layer = parts.ballistic$layers()[0];
		var quads = ((LayerRenderStateAccessor) layer).ballistic$quads();
		split(quads);

		HumanoidArm hand = m.hand.asArm(avatar.mainArm);
		float side = hand == HumanoidArm.RIGHT ? 1 : -1;
		float t = m.tick, raise = lift(m), reach = extend(m);
		float press = m.weight * PRESS.sample(t);
		float travel = press * 4.58F / 16;
		var shift = display.translation();
		var rot = display.rotation();
		float rad = Mth.PI / 180;
		Vector3f rest = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z());
		Quaternionf idle = new Quaternionf().rotationXYZ(rot.x() * rad, side * rot.y() * rad, side * rot.z() * rad);
		// 바늘 끝을 조준점으로 보내고, 누르는 동안에는 몸통을 고정한다.
		Vector3f axis = new Vector3f(-side * .53F, .34F, -.78F).normalize();
		boolean self = m.item instanceof MedicalSupplyItem;
		TreatmentArm forearm = null;
		if (self) {
			Vector3f palm = new Vector3f(-side * .42F,-.84F,-.54F).lerp(new Vector3f(side * .18F,-.135F,-.74F),raise);
			forearm = TreatmentArm.of(avatar,hand.getOpposite(),palm,-.15F);
			axis = forearm.rotation().transform(new Vector3f(-side * .80F,-.76F,.52F).normalize());
		}
		Quaternionf aim = new Quaternionf().rotationTo(new Vector3f(0,1,0), axis).rotateY(side * .35F);
		float scale = Mth.lerp(raise, display.scale().x(), self ? .46F : .60F);
		Vector3f pos = new Vector3f(axis).mul(-.30F - .16F * (1 - reach)).add(0,0,-1.04F);
		if (self) {
			// 손에서 어깨까지의 중앙에 바늘 끝을 고정한다.
			var section = forearm.section();
			pos = forearm.point(side * section.halfWidth(0),section.halfDepth(0) * .72F,.31F)
					.fma(-.23F + .022F - .11F * (1-reach),axis);
		}
		boolean refill = stack.getCount() > 1 || mc.player.hasInfiniteMaterials();
		float exit = m.weight * ease((t - 144) / 10);
		pos = new Vector3f(rest).lerp(pos, raise).add(0, -.75F * exit, 0);
		Quaternionf rotation = new Quaternionf(idle).slerp(aim, raise);
		layer.setQuads(body);
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);
		layer.setQuads(plunger);
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, travel);
		layer.setQuads(fluid);
		pose.pushPose();
		pose.translate(pos.x, pos.y, pos.z);
		pose.rotate(rotation);
		pose.scale(scale, scale, scale);
		pose.translate(0, travel * 2.88F / 4.70F, 0);
		pose.scale(1, 1 - travel * 16 / 4.70F, 1);
		model.submit(pose, collector, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
		layer.setQuads(quads);
		if (t > 154 && refill && m.weight == 1) {
			rest.y -= .75F * m.weight * (1 - ease((t - 154) / 6));
			MedicalAnim.draw(model, pose, collector, light, rest, idle, display.scale().x(), 0);
		}
		Vector3f thumb = rotation.transform(new Vector3f(0, scale * (travel - .48F), 0)).add(pos);
		thumb.add(side * .072F, -.04F, .018F);
		Vector3f brace = rotation.transform(new Vector3f(0, -.09F, 0)).add(pos);
		brace.add(-side * .112F, -.102F, 0);
		if (self) forearm.draw(pose,collector,light,avatar,0);
		arm(pose, collector, light, avatar, hand, thumb, raise);
		if (!self) arm(pose, collector, light, avatar, hand.getOpposite(), brace, raise * ease((t - 4) / 14));
	}

	static void arm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			HumanoidArm arm, Vector3f grip, float weight) {
		arm(pose, collector, light, avatar, arm, grip, weight, 0);
	}

	static void arm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			HumanoidArm arm, Vector3f grip, float weight, float twist) {
		float side = arm == HumanoidArm.RIGHT ? 1 : -1;
		Vector3f palm = new Vector3f(side * .51F, -.85F, -.52F).lerp(grip, weight);
		Vector3f shoulder = new Vector3f(side * .57F, -.42F, -.03F).sub(palm);
		pose.pushPose();
		pose.translate(palm.x, palm.y, palm.z);
		pose.rotate(new Quaternionf().rotationTo(new Vector3f(0,0,1), shoulder).rotateZ(side * (.24F + twist * weight)));
		BandageAnim.arm(pose, collector, light, avatar, arm);
		pose.popPose();
	}
}
