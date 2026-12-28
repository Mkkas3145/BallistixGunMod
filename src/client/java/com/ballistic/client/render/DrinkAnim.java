package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.MedicalAnim.Feel;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Track;
import com.ballistic.item.DrinkItem;
import com.ballistic.item.DrinkItem.Container;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;
import static com.ballistic.client.render.ReloadAnim.key;

/**
 * 모든 음료의 마시는 동작. 음료마다 다른 것은 용기뿐이고, 용기마다 다른 것은 아래의 Style 값뿐이다.
 * 모델의 레이어는 gen_drinks.py 의 순서를 따른다: 0 = 몸통, 1 = 마개(뚜껑·지붕 앞판·고리), 2 = 열린 구멍.
 *
 * 동작의 뼈대는 셋이 같다: 들어 올린다 -> 반대 손으로 연다 -> 입으로 가져가 세 모금 마신다 -> 내린다.
 *  - 페트병: 뚜껑을 두 번에 나눠 돌려 따서 반대 손에 쥐고 있다가, 마신 뒤 다시 얹어 돌려 잠근다.
 *  - 우유팩: 앞쪽 박공을 벌려 주둥이를 당겨 낸다. 주둥이가 열린 채로 마신다.
 *  - 캔: 고리를 손가락으로 걸어 당겨 따고("칙") 도로 눕힌다.
 */
public final class DrinkAnim {
	private static final float RAD = Mth.PI / 180;

	/**
	 * keys = {틱, 용기 중심 x y z, 기울기, 좌우, 회전, 화면 피치·요·롤}.
	 * open = 마개가 열린 정도, lift = 뚜껑이 병목에서 들린 높이, carry = 뚜껑을 반대 손이 가져간 정도 (페트병만),
	 * load = 여닫을 때 손에 실리는 힘, gulp = 모금, help = 반대 손이 용기에 와 있는 정도.
	 */
	private record Style(float[][] keys, Track open, Track lift, Track carry, Track load, Track gulp, Track help,
			float scale, float closureY, float hingeY, float hingeZ, float swing, float twist, boolean opening,
			int[] gulps, Feel feel) {
	}

	private static final Track NONE = new Track(key(0, 0), key(1, 0));

	private static Track gulps(float first) {
		return new Track(key(0, 0), key(first - 1, 0), key(first + 1, Ease.OUT, 1), key(first + 3, .2F),
				key(first + 5, Ease.OUT, 1), key(first + 7, .2F), key(first + 9, Ease.OUT, 1), key(first + 12, 0));
	}

	private static final Style PET = new Style(new float[][] {
			{0, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0},
			{9, .13F, -.17F, -.58F, 6, -16, -5, 1.6F, -.5F, -.6F},
			{14, .10F, -.15F, -.56F, 8, -12, -4, 2.1F, -.6F, -.8F},
			{23, .10F, -.16F, -.55F, 5, -6, 0, 2.3F, -.2F, -.3F},
			{30, .14F, -.15F, -.52F, 20, -10, -6, 1.2F, .2F, .1F},
			{37, .09F, -.07F, -.38F, 82, -10, 2, -2.8F, .5F, 1},
			{42, .07F, -.005F, -.34F, 108, -12, 6, -5.6F, .4F, 1.4F},
			{52, .07F, .01F, -.34F, 121, -12, 6, -7.2F, .4F, 1.5F},
			{57, .10F, -.07F, -.42F, 60, -10, 1, -2, .1F, .6F},
			{62, .11F, -.16F, -.55F, 7, -12, -4, 1.6F, -.4F, -.6F},
			{66, .13F, -.18F, -.57F, 3, -18, -5, 1.2F, -.2F, -.3F},
			{70, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0}},
			// 반 바퀴 돌리고, 손을 고쳐 잡고, 나머지를 돌려 뺀다. 잠글 때는 한 번에 돌린다.
			new Track(key(0, 0), key(12, 0), key(16, Ease.OUT, .5F), key(18, .5F), key(22, Ease.ACCEL, .95F),
					key(23, Ease.OUT, 1), key(61, 1), key(64, Ease.ACCEL, .4F), key(66, Ease.LINEAR, 0),
					key(67, Ease.OUT, .04F), key(68.5F, 0)),
			new Track(key(0, 0), key(21, 0), key(24, Ease.ACCEL, .012F), key(26, Ease.OUT, .06F), key(58, .06F),
					key(60, Ease.ACCEL, .03F), key(61.5F, Ease.LINEAR, .004F), key(65, 0)),
			new Track(key(0, 0), key(25, 0), key(28, Ease.ACCEL, .4F), key(31, Ease.OUT, 1), key(55, 1),
					key(58, Ease.ACCEL, .55F), key(60.5F, Ease.OUT, 0)),
			new Track(key(0, 0), key(13, 0), key(15, Ease.IN, .5F), key(17, Ease.OUT, 0), key(22, Ease.ACCEL, -.5F),
					key(24, Ease.OUT, .8F), key(28, 0), key(60, 0), key(62, Ease.IN, .6F), key(64, Ease.OUT, 0),
					key(65.5F, Ease.IN, .5F), key(68, Ease.OUT, 0)),
			gulps(42),
			new Track(key(0, 0), key(3, 0), key(12, 1), key(62, 1), key(69, 0)),
			.4F, 14.4F, 0, 0, 0, 2.6F, false, new int[] {42, 46, 50},
			Feel.of(Container.PET.ticks, new float[][] {
					{15, .5F, .4F, -.6F, 0, 10, 12}, {24, 1.1F, .4F, -.9F, .003F, 9, 11},
					{43, -.6F, 0, .3F, 0, 9, 12}, {47, -.5F, 0, -.3F, 0, 9, 12}, {51, -.5F, 0, .3F, 0, 9, 12},
					{62, -.9F, -.3F, .7F, -.003F, 9, 11}, {66, .5F, .5F, -.7F, 0, 10, 13}},
					rig(0), raise(7), rig(12),
					rig(16, Ease.SMOOTH, 0, .002F, 0, .3F, 0, .6F),
					rig(24, Ease.IN, .004F, .009F, 0, 1.5F, 0, 1.1F), rig(27, Ease.OUT), rig(40),
					rig(43, Ease.OUT, 0, .004F, .004F, .8F, 0, 0), rig(45), rig(47, Ease.OUT, 0, .004F, .004F, .8F, 0, 0),
					rig(49), rig(51, Ease.OUT, 0, .005F, .004F, 1, 0, 0), rig(55), rig(59),
					rig(62, Ease.IN, -.003F, -.008F, 0, -1.2F, 0, -.8F), rig(64.5F, Ease.OUT), rig(70)));

	private static final Style CARTON = new Style(new float[][] {
			{0, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0},
			{9, .13F, -.17F, -.58F, 8, -16, -5, 1.7F, -.5F, -.6F},
			{14, .11F, -.16F, -.56F, 14, -12, -4, 2.3F, -.5F, -.7F},
			{20, .11F, -.17F, -.55F, 9, -8, -2, 2.1F, -.3F, -.4F},
			{26, .13F, -.15F, -.52F, 22, -10, -5, 1, .2F, .1F},
			{33, .09F, -.06F, -.38F, 78, -10, 2, -2.6F, .5F, 1},
			{38, .07F, .005F, -.34F, 100, -12, 6, -5.2F, .4F, 1.4F},
			{48, .07F, .02F, -.34F, 116, -12, 6, -7, .4F, 1.5F},
			{54, .11F, -.09F, -.46F, 42, -12, -1, -1, 0, .4F},
			{59, .2F, -.22F, -.58F, 6, -20, -6, .8F, -.1F, -.2F},
			{64, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0}},
			// 붙은 판이 버티다가 뜯어지며 한 번에 젖혀지고, 끝을 조금 지나쳤다가 선다.
			new Track(key(0, 0), key(12, 0), key(15, Ease.IN, .12F), key(17.5F, Ease.ACCEL, .86F),
					key(19, Ease.OUT, 1.08F), key(21.5F, 1), key(64, 1)),
			NONE, NONE,
			new Track(key(0, 0), key(12, 0), key(15, Ease.IN, .7F), key(18, Ease.OUT, -.5F), key(21, 0), key(64, 0)),
			gulps(38),
			new Track(key(0, 0), key(4, 0), key(11, 1), key(20, 1), key(26, 0), key(64, 0)),
			.4F, 10.6F, 9.5F, 10.3F, -55 * RAD, 0, true, new int[] {38, 42, 46},
			Feel.of(Container.CARTON.ticks, new float[][] {
					{17.5F, 1, .3F, -.8F, .003F, 9, 11}, {39, -.6F, 0, .3F, 0, 9, 12},
					{43, -.5F, 0, -.3F, 0, 9, 12}, {47, -.5F, 0, .3F, 0, 9, 12}},
					rig(0), raise(7), rig(12),
					rig(15, Ease.SMOOTH, 0, -.004F, 0, -.6F, 0, -.5F),
					rig(18, Ease.IN, .003F, .008F, .004F, 1.4F, 0, .9F), rig(21, Ease.OUT), rig(36),
					rig(39, Ease.OUT, 0, .004F, .004F, .8F, 0, 0), rig(41), rig(43, Ease.OUT, 0, .004F, .004F, .8F, 0, 0),
					rig(45), rig(47, Ease.OUT, 0, .005F, .004F, 1, 0, 0), rig(51), rig(64)));

	private static final Style CAN = new Style(new float[][] {
			{0, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0},
			{8, .12F, -.17F, -.57F, 10, -14, -4, 1.8F, -.5F, -.6F},
			{14, .11F, -.16F, -.56F, 16, -10, -3, 2.4F, -.4F, -.6F},
			{20, .12F, -.17F, -.56F, 8, -12, -4, 1.6F, -.3F, -.4F},
			{27, .08F, -.05F, -.37F, 84, -10, 3, -3, .4F, 1},
			{32, .07F, .005F, -.34F, 106, -12, 6, -5.6F, .4F, 1.4F},
			{43, .07F, .02F, -.34F, 122, -12, 6, -7.4F, .4F, 1.5F},
			{49, .11F, -.1F, -.46F, 40, -12, -1, -.8F, 0, .3F},
			{55, .2F, -.22F, -.58F, 6, -20, -6, .8F, -.1F, -.2F},
			{60, .36F, -.33F, -.62F, 0, -25, -9, 0, 0, 0}},
			// 고리는 버티다가 "칙" 하고 꺾여 올라오고, 손가락으로 도로 눌러 눕힌다.
			new Track(key(0, 0), key(11, 0), key(13, Ease.IN, .25F), key(14.5F, Ease.ACCEL, 1), key(16, 1),
					key(19, Ease.OUT, 0), key(60, 0)),
			NONE, NONE,
			new Track(key(0, 0), key(11, 0), key(13, Ease.IN, .6F), key(14.5F, Ease.IN, 1), key(17, Ease.OUT, -.3F),
					key(20, 0), key(60, 0)),
			gulps(32),
			new Track(key(0, 0), key(4, 0), key(10, 1), key(19, 1), key(24, 0), key(60, 0)),
			.38F, 12.6F, 12.56F, 8, 1.05F, 0, true, new int[] {32, 36, 40},
			Feel.of(Container.CAN.ticks, new float[][] {
					{14.5F, 1.2F, .3F, -.9F, .003F, 10, 12}, {33, -.6F, 0, .3F, 0, 9, 12},
					{37, -.5F, 0, -.3F, 0, 9, 12}, {41, -.5F, 0, .3F, 0, 9, 12}},
					rig(0), raise(6), rig(11),
					rig(13, Ease.SMOOTH, 0, .003F, 0, .5F, 0, .4F),
					rig(14.5F, Ease.IN, .002F, -.008F, 0, -1.3F, 0, -.8F), rig(18, Ease.OUT), rig(30),
					rig(33, Ease.OUT, 0, .004F, .004F, .8F, 0, 0), rig(35), rig(37, Ease.OUT, 0, .004F, .004F, .8F, 0, 0),
					rig(39), rig(41, Ease.OUT, 0, .005F, .004F, 1, 0, 0), rig(45), rig(60)));

	private DrinkAnim() {}

	private static Style style(Motion m) {
		return style(((DrinkItem) m.item).kind.container);
	}

	private static Style style(Container container) {
		return switch (container) {
			case PET -> PET;
			case CARTON -> CARTON;
			case CAN -> CAN;
		};
	}

	static Feel feel(DrinkItem.Kind kind) {
		return style(kind.container).feel();
	}

	/** 삼키는 소리가 나는 틱. */
	public static int[] gulps(Container container) {
		return style(container).gulps();
	}

	private static float view(Style s, float tick, int channel) {
		float body = BatAnim.sample(s.keys(), tick, channel + 7);
		float load = s.load().sample(tick), gulp = s.gulp().sample(tick);
		return switch (channel) {
			case 0 -> body + .6F * load - .7F * gulp;
			case 1 -> body - .2F * s.open().sample(tick) * (s.twist() != 0 ? 1 : 0);
			default -> body - .45F * load + .2F * gulp;
		};
	}

	static float[] cameraShake(Motion m) {
		Style s = style(m);
		int ticks = ((DrinkItem) m.item).kind.container.ticks;
		float[] view = new float[3];
		for (int i = 0; i < 3; i++) view[i] = m.weight * view(s, m.tick, i) * ease((ticks - m.tick) / 4);
		return view;
	}

	private static float hold(Motion m) {
		int ticks = ((DrinkItem) m.item).kind.container.ticks;
		return m.weight * ease(m.tick / 10) * ease((ticks - m.tick) / 8);
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, Motion m) {
		Style s = style(m);
		boolean right = m.hand.asArm(state.mainArm) == HumanoidArm.RIGHT;
		float side = right ? 1 : -1;
		float lift = hold(m);
		float tilt = (BatAnim.sample(s.keys(), m.tick, 4) + 4 * s.gulp().sample(m.tick)) / 113;
		float help = lift * s.help().sample(m.tick);
		float away = s.carry().sample(m.tick);
		var drink = right ? model.rightArm : model.leftArm;
		var other = right ? model.leftArm : model.rightArm;
		drink.xRot = Mth.lerp(lift, drink.xRot, -1.15F - 1.02F * tilt);
		drink.yRot = Mth.lerp(lift, drink.yRot, -side * .44F);
		drink.zRot *= 1 - lift;
		other.xRot = Mth.lerp(help, other.xRot, -1.55F + away * .79F);
		other.yRot = Mth.lerp(help, other.yRot, side * (.56F - away * .4F));
		other.zRot = Mth.lerp(help, other.zRot, side * (.2F * s.load().sample(m.tick) - .14F * away));
		model.head.xRot -= lift * tilt * .36F;
	}

	/** 그리지 않을 레이어: 용기 속의 보이지 않는 점으로 줄인다 (멀리 치우면 인벤토리 아이콘의 크기 계산이 틀어진다). */
	public static final Matrix4f HIDDEN = new Matrix4f().translation(.5F, .45F, .5F).scale(1.0E-4F);

	/** 따기 전에는 구멍이 없다. 손에 들거나 인벤토리에 있을 때는 구멍 레이어를 감춘다. */
	public static void seal(ItemStackRenderState state, Container container) {
		var layers = (ItemStackRenderStateAccessor) state;
		if (layers.ballistic$activeLayerCount() < 3) return;
		layers.ballistic$layers()[2].setLocalTransform(HIDDEN);
		// 우유팩의 주둥이는 열기 전에는 지붕 속에 접혀 있어 보이지 않는다.
		if (container == Container.CARTON) layers.ballistic$layers()[1].setLocalTransform(HIDDEN);
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		var stack = mc.player.getItemInHand(m.hand);
		Style s = style(m);
		float t = m.tick;
		float h = hold(m);
		float load = s.load().sample(t), gulp = s.gulp().sample(t);
		float side = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		var layers = (ItemStackRenderStateAccessor) visible;
		var display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		var shift = display.translation();
		var rot = display.rotation();
		float[][] keys = s.keys();
		Vector3f pos = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z());
		pos.lerp(new Vector3f(side * BatAnim.sample(keys, t, 1), BatAnim.sample(keys, t, 2) - .02F * load + .008F * gulp,
				BatAnim.sample(keys, t, 3) + .012F * gulp), h);
		Quaternionf rotation = new Quaternionf().rotationXYZ(rot.x() * RAD, side * rot.y() * RAD, side * rot.z() * RAD)
				.slerp(new Quaternionf().rotationXYZ((BatAnim.sample(keys, t, 4) + 4 * gulp) * RAD,
						side * BatAnim.sample(keys, t, 5) * RAD, side * (BatAnim.sample(keys, t, 6) + 3 * load) * RAD), h);
		float scale = Mth.lerp(h, display.scale().x(), s.scale());
		float open = m.weight * s.open().sample(t);
		float lift = m.weight * s.lift().sample(t);
		float away = m.weight * s.carry().sample(t);
		boolean detach = s.twist() != 0;

		var model = new ItemStackRenderState();
		mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
		var parts = (ItemStackRenderStateAccessor) model;
		int count = parts.ballistic$activeLayerCount();
		if (count < 2) return;
		var body = parts.ballistic$layers()[0];
		var closure = parts.ballistic$layers()[1];

		// 뚜껑(페트병)은 반대 손에 들려 따로 움직인다. 병을 입으로 가져가도 뚜껑은 그 손에 남는다.
		float up = (s.closureY() - 8) / 16;
		Vector3f lid = rotation.transform(new Vector3f(0, scale * up + lift, 0)).add(pos);
		float dip = ease((t - 32) / 10) * ease((60 - t) / 8);
		lid.lerp(new Vector3f(-side * (.28F + .055F * dip), -.105F - .13F * dip, -.51F + .045F * dip), away);
		lid.y += .07F * away * (1 - away) * 4;
		Quaternionf lidRot = new Quaternionf(rotation)
				.slerp(new Quaternionf().rotationXYZ(-.4F * dip, 0, side * (.42F + .32F * dip)), away)
				.rotateY(side * open * s.twist());

		if (detach) {
			closure.setLocalTransform(HIDDEN);
		} else if (s == CARTON) {
			// 주둥이는 앞 처마를 축으로, 접혀 서 있던 자리에서 앞으로 당겨져 나오며 펴진다 (모델은 다 펴진 모습이다).
			if (open > .02F) {
				closure.setLocalTransform(new Matrix4f().translation(.5F, s.hingeY() / 16, s.hingeZ() / 16)
						.rotateX((1 - open) * s.swing()).scale(.3F + .7F * Math.min(open, 1))
						.translate(-.5F, -s.hingeY() / 16, -s.hingeZ() / 16));
			}
		} else {
			// 고리는 몸통에 붙은 채 리벳을 축으로 젖혀진다.
			closure.setLocalTransform(new Matrix4f().translation(0, s.hingeY() / 16, s.hingeZ() / 16)
					.rotateX(open * s.swing()).translate(0, -s.hingeY() / 16, -s.hingeZ() / 16));
		}
		// 구멍은 마개가 열리기 시작한 뒤에만 보인다.
		if (count > 2 && s.opening() && (open >= .3F || t >= 16)) parts.ballistic$layers()[2].setLocalTransform(new Matrix4f());
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);
		if (detach) {
			body.setLocalTransform(HIDDEN);
			closure.setLocalTransform(new Matrix4f());
			MedicalAnim.draw(model, pose, collector, light, lid, lidRot, scale, -up);
		}

		if (avatar.isInvisible) return;
		// 용기를 쥔 손은 용기의 좌표에, 반대 손은 마개의 좌표에 고정한다.
		Vector3f grip = rotation.transform(new Vector3f(side * (detach ? .158F : .172F), -.06F, -.012F)).add(pos);
		PainkillerAnim.arm(pose, collector, light, avatar, side, grip, h, -.18F + .1F * gulp, rotation);
		float help = m.weight * s.help().sample(t);
		Vector3f fingers;
		Quaternionf frame;
		if (detach) {
			frame = lidRot;
			fingers = lidRot.transform(new Vector3f(-side * .159F, .036F, -.082F)).add(lid);
		} else {
			// 마개의 끝(지붕 앞판의 윗변, 고리의 끝)에 손가락을 건다.
			frame = rotation;
			Vector3f tip = new Vector3f(0, s.hingeY() - 8, s.hingeZ() - 8);
			// 우유팩: 주둥이의 끝 (다 펴졌을 때 앞으로 35도 들려 있다). 캔: 고리의 끝.
			Vector3f arm = s == CARTON
					? new Vector3f(0, 0, 1.6F * (.3F + .7F * Math.min(open, 1))).rotateX(-35 * RAD + (1 - open) * s.swing())
					: new Vector3f(0, 0, -1.7F).rotateX(open * s.swing());
			tip.add(arm).mul(scale / 16);
			fingers = rotation.transform(tip).add(pos).add(-side * .15F, .045F, .02F);
		}
		fingers.x -= side * .10F * (1 - help);
		fingers.y -= .12F * (1 - help);
		PainkillerAnim.arm(pose, collector, light, avatar, -side, fingers, help, .36F - open * (detach ? .93F : .45F), frame);
	}
}
