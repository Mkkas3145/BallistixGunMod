package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.item.BandageItem;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.client.render.MedicalAnim.Feel;
import com.ballistic.client.render.ReloadAnim.Ease;
import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BandageAnim {
	private static final Identifier CLOTH = Identifier.withDefaultNamespace("textures/block/white_wool.png");
	private static final float RAD = (float) Math.PI / 180;
	// 시간, 피치, 요, 롤
	private static final float[][] VIEW = {
			{0, 0, 0, 0}, {6, 1.7F, -.42F, -.65F}, {11, 3.1F, -.85F, -1.15F},
			{24, 2.6F, -.58F, -.72F}, {42, 2.9F, -.20F, -.36F},
			{47, 2.4F, -.1F, -.15F}, {50, 3.25F, -.58F, -.84F},
			{53, 2.7F, -.44F, -.52F}, {60, 0, 0, 0}
	};

	/*
	 * 감는 팔은 가만히 있지 않는다: 손이 팔 밑을 돌아 나오는 동안 조금 들리고, 한 바퀴를 다 감아 당겨 조이는 순간
	 * 당기는 쪽으로 끌려갔다가 되돌아온다. 마지막에는 끝을 눌러 붙이는 힘에 눌린다.
	 */
	private static final float[] TUG = {.012F, -.006F, .004F, -1.2F, -1.5F, -3};
	private static final float[] SLACK = {-.004F, .008F, 0, 1, .5F, 1.2F};
	static final Feel FEEL = Feel.of(BandageItem.DURATION, new float[][] {
			{21.5F, -1.2F, .8F, -1.8F, .004F, 7, 11}, {33.5F, -1.2F, .8F, -1.8F, .004F, 7, 11},
			{45.5F, -1.4F, .9F, -2.1F, .005F, 7, 11}, {50, 1.6F, 0, .8F, -.004F, 8, 10}},
			rig(0), raise(5), rig(10),
			rig(16, Ease.SMOOTH, SLACK), rig(21.5F, Ease.IN, TUG), rig(24, Ease.OUT),
			rig(28, Ease.SMOOTH, SLACK), rig(33.5F, Ease.IN, TUG), rig(36, Ease.OUT),
			rig(40, Ease.SMOOTH, SLACK), rig(45.5F, Ease.IN, TUG), rig(47.5F, Ease.OUT, 0, .004F, 0, .5F, 0, 0),
			rig(50, Ease.IN, 0, -.016F, .006F, -2.5F, 0, -1), rig(53, Ease.OUT, 0, .003F, 0, .5F, 0, 0),
			rig(57), rig(60));

	private BandageAnim() {}

	// 한 바퀴에 12틱. 팔 아래를 지날 때 빠르게 돌고, 한 바퀴를 다 감을 때마다 거의 멈춰서 당겨 조인다.
	private static float turns(float t) {
		float u = Math.clamp((t - BandageItem.WRAP_START) / BandageItem.TURN_TICKS, 0, BandageItem.TURNS);
		return u - .12F * Mth.sin(u * 2 * Mth.PI);
	}

	// 한 바퀴를 다 감은 자리에서 붕대를 팔 바깥으로 당겨 팽팽하게 한다.
	private static float taut(float wraps, float t) {
		int done = Math.round(wraps);
		if (done < 1) return 0;
		float off = (wraps - done) / .1F;
		return (float) Math.exp(-off * off) * (1 - ease((t - 46) / 3));
	}

	static float[] cameraShake(Motion m) {
		float t = m.tick;
		float angle = turns(t) * 2 * Mth.PI;
		float pull = Mth.sin(angle);
		float[] view = {BatAnim.sample(VIEW, t, 1) + .38F * pull,
				BatAnim.sample(VIEW, t, 2) + .24F * (1 - Mth.cos(angle)),
				BatAnim.sample(VIEW, t, 3) - .52F * pull};
		for (int i = 0; i < view.length; i++) view[i] *= m.weight;
		return view;
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, Motion m) {
		HumanoidArm hand = m.hand.asArm(state.mainArm);
		float t = m.tick;
		float lift = m.weight * ease(t / 9) * ease((BandageItem.DURATION - t) / 8);
		float angle = m.item == com.ballistic.item.ModItems.TOURNIQUET ? TourniquetAnim.angle(t) : turns(t) * 2 * Mth.PI;
		float side = hand == HumanoidArm.RIGHT ? 1 : -1;
		var working = hand == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
		var resting = hand == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
		resting.xRot = Mth.lerp(lift, resting.xRot, -1.14F + .06F * Mth.sin(angle));
		resting.yRot = Mth.lerp(lift, resting.yRot, side * .58F);
		resting.zRot *= 1 - lift;
		working.xRot = Mth.lerp(lift, working.xRot, -1.16F - .30F * Mth.sin(angle));
		working.yRot = Mth.lerp(lift, working.yRot, -side * (.52F + .17F * Mth.cos(angle)));
		working.zRot = Mth.lerp(lift, working.zRot, side * .14F * Mth.sin(angle));
	}

	public static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		ItemStack stack = mc.player.getItemInHand(m.hand);
		float t = m.tick;
		float weight = m.weight;
		// 대기와 사용 첫 프레임은 같은 좌표와 회전을 쓴다.
		boolean refill = stack.getCount() > 1 || mc.player.hasInfiniteMaterials();
		float next = refill ? ease((t - 56) / 4) : 0;
		float lift = ease(t / 9) * ease((60 - t) / 8);
		float raise = weight * lift;
		float reach = weight * ease(t / 10) * ease((57 - t) / 6);
		float pressure = ease((t - 46) / 4) * ease((54 - t) / 4);
		float press = weight * pressure;
		float wraps = turns(t);
		float angle = wraps * 2 * Mth.PI;
		float pull = Mth.sin(angle);
		float sway = pull * weight;
		Vector3f palm = new Vector3f(.13F - .36F * (1 - raise), -.147F - .52F * (1 - raise)
				- .018F * sway - .026F * press, -.57F + .12F * (1 - raise));
		Quaternionf held = new Quaternionf().rotationYXZ((-57 + 18 * (1 - lift)) * RAD,
				(25 + 3 * pull) * RAD, (-8 - 10 * pull + 6 * pressure) * RAD);
		Quaternionf left = new Quaternionf().rotationYXZ(-39 * RAD, 25 * RAD, -8 * RAD).slerp(held, weight);
		pose.pushPose();
		pose.translate(palm.x, palm.y, palm.z);
		pose.rotate(left);
		arm(pose, collector, light, avatar, HumanoidArm.LEFT);
		ArmSection section = ArmSection.of(avatar.skin.model(), avatar.showLeftSleeve);
		if (wraps > 0) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(CLOTH),
					(matrix, buffer) -> wrap(matrix, buffer, light, wraps, section, false));
		}
		pose.popPose();

		// 왼팔의 단면을 기준으로 붕대와 손이 같은 궤적을 따른다.
		float cos = Mth.cos(angle);
		float divisor = Math.max(Math.abs(cos), Math.abs(pull));
		float gap = .055F - .012F * wraps - .014F * press + .02F * weight * taut(wraps, t);
		Vector3f reel = left.transform(new Vector3f(
				section.centerX + section.halfWidth(wraps) * cos / divisor + gap * cos,
				section.halfDepth(wraps) * pull / divisor + gap * pull, .128F + .047F * wraps)).add(palm);
		float lower = weight * (ease((t - 51) / 5) - next);
		// 바닐라 applyItemArmTransform의 기준점에 현재 모델의 1인칭 변환을 적용한다.
		var layers = (ItemStackRenderStateAccessor) visible;
		ItemTransform display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		float side = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		var shift = display.translation();
		Vector3f rest = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * (equip + lower) + shift.y(), -.72F + shift.z());
		reel.lerp(rest, 1 - reach);
		float size = (.164F - .042F * wraps) * ease((50 - t) / 4);
		if (refill && t >= 56) size = .164F;
		size = Mth.lerp(ease(1 - weight), size, .164F);
		if (size > .001F) {
			var model = new ItemStackRenderState();
			mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
			pose.pushPose();
			pose.translate(reel.x, reel.y, reel.z);
			var rot = display.rotation();
			Quaternionf roll = new Quaternionf().rotationXYZ(rot.x() * RAD, side * rot.y() * RAD, side * rot.z() * RAD);
			pose.rotate(roll.slerp(held.rotateX(90 * RAD).rotateY(-angle * 2), reach));
			var scale = display.scale();
			float remaining = size / .164F;
			pose.scale(Mth.lerp(reach, scale.x() * remaining, size), Mth.lerp(reach, scale.y(), .155F),
					Mth.lerp(reach, scale.z() * remaining, size));
			model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		// 손이 팔 뒤를 지날 때는 왼손 끝을 돌아 나오도록 손목을 바깥쪽으로 뺀다.
		float around = reach * (1 - Mth.cos(angle)) * .5F;
		Vector3f offset = new Vector3f(.161F + .042F * around - .012F * wraps - .054F * press, -.034F + .035F * pull, .012F);
		// 대기 시 오른팔은 화면 아래로 빠지고, 왼팔을 들면서 붕대를 잡는다.
		Vector3f right = new Vector3f(.55F, -.80F, -.56F).lerp(reel.add(offset), raise);
		Vector3f shoulder = new Vector3f(.54F, -.39F + .10F * pull, -.025F).sub(right);
		pose.pushPose();
		pose.translate(right.x, right.y, right.z);
		Quaternionf wrist = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), shoulder).rotateZ((14 + 28 * pull - 20 * press) * RAD);
		pose.rotate(wrist);
		arm(pose, collector, light, avatar, HumanoidArm.RIGHT);
		pose.popPose();
	}

	static void arm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, HumanoidArm side) {
		if (avatar.isInvisible) return;
		var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
		GunHandRenderer.submitArm(pose, collector, light, renderer, avatar.skin.body().texturePath(), avatar, side,
				new GunRefs.Hand(new Vector3f(), new Vector3f(), 1.0F));
	}

	// GunHandRenderer는 왼팔 중심을 피벗 +1px로 잡는다. 슬림 팔은 -1..2px라 중심이 0.5px 안쪽이다.
	record ArmSection(float centerX, float widthRadius, float depthRadius) {
		static ArmSection of(PlayerModelType model, boolean sleeve) {
			boolean slim = model == PlayerModelType.SLIM;
			float outer = sleeve ? .25F : 0;
			return new ArmSection(slim ? -.5F / 16 : 0, ((slim ? 1.5F : 2) + outer) / 16, (2 + outer) / 16);
		}

		float halfWidth(float turns) { return widthRadius + .002F + .003F * turns; }
		float halfDepth(float turns) { return depthRadius + .002F + .003F * turns; }
	}

	// 팔의 네 면에 천을 연속해서 펼친다. 겹치는 바퀴마다 바깥으로 조금씩 밀어낸다.
	static void wrap(PoseStack.Pose pose, VertexConsumer out, int light, float turns, ArmSection section, boolean strap) {
		final float strapWidth = .134F;
		float end = 4 * turns + .5F;
		for (int i = 0; i < end; i++) {
			float from = i == 0 ? .5F : 0;
			float to = Math.min(1, end - i);
			float a = i * Mth.HALF_PI;
			float nx = Mth.cos(a), ny = Mth.sin(a);
			for (int j = 0; j < 4; j++) {
				float u = j == 1 || j == 2 ? to : from;
				float progress = (i + u - .5F) / 4;
				float v = j < 2 ? 0 : 1;
				float s = (float) Math.tan((u - .5F) * Mth.HALF_PI);
				float layer = strap ? 0 : progress;
				if (strap) {
					// 128×32 띠의 무늬 간격을 팔 둘레와 감긴 비율에 관계없이 일정하게 유지한다.
					float radius = (i & 1) == 0 ? section.halfDepth(0) : section.halfWidth(0);
					u = .5F + s * radius / (4 * strapWidth);
				}
				float z = strap ? .225F + strapWidth * (v - .5F) : .128F + .047F * progress + .078F * (v - .5F);
				out.addVertex(pose, section.centerX + (nx - ny * s) * section.halfWidth(layer),
						(ny + nx * s) * section.halfDepth(layer), z)
						.setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, 0);
			}
		}
	}
}
