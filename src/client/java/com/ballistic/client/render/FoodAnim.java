package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.MedicalAnim.Feel;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.item.FoodItem;
import com.ballistic.item.FoodItem.Pack;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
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

/**
 * 통조림과 간식의 먹는 동작. 음식마다 다른 것은 포장뿐이고, 포장마다 다른 것은 아래의 Style 값뿐이다.
 * 모델의 레이어는 gen_foods.py 의 순서를 따른다: 0 = 포장, 1 = 마개(뚜껑·덮개·윗단·윗포장), 2 이후 = 입으로 가는 것.
 *
 * 먹는 방식은 셋이다:
 *  - 집어 먹기 (상자·봉지): 든 손은 가슴 앞에 두고, 반대 손이 마개를 젖힌 뒤 한 개씩 집어 입으로 나른다. 입에 넣으면 사라진다.
 *  - 베어 먹기 (막대): 반대 손이 윗포장을 벗기고, 든 손이 그대로 입으로 가져가 세 번 베어 문다. 베어 문 만큼 짧아진다.
 *  - 대고 먹기 (통조림): 고리를 세워 당기면 뚜껑이 앞에서부터 말리듯 휘어 올라가며 열린다. 통을 입에 대고 기울여
 *    세 번 넘기고, 넘길 때마다 속의 내용물이 내려간다. 레이어는 0 = 통, 1 = 뚜껑, 2 = 내용물, 3 = 고리.
 */
public final class FoodAnim {
	private static final float RAD = Mth.PI / 180;

	/**
	 * open0~open1 = 마개를 젖히는 구간 (틱), swing = 다 젖힌 각도, hinge = 경첩 (모델 px), tip = 손가락이 걸리는 자리 (경첩에서, px).
	 * bites = 한 입을 시작하는 틱, span = 한 입에 걸리는 틱. piece = 집는 것의 중심 (px), tin = 통조림 (대고 먹기).
	 */
	private record Style(float open0, float open1, float swing, float hingeY, float hingeZ, float tipY, float tipZ,
			int[] bites, float span, boolean pick, Vector3f piece, boolean tin, float scale, float grip, Feel feel) {
		float lastEnd() {
			return bites[bites.length - 1] + span;
		}
	}

	private static float[][] hits(Style s) {
		float[][] hits = new float[1 + s.bites().length][];
		hits[0] = new float[] {s.open1() - 1, 1, .3F, -.8F, .003F, 9, 11};
		for (int i = 0; i < s.bites().length; i++) {
			hits[i + 1] = new float[] {s.bites()[i] + s.span() * (s.pick() ? .68F : .5F), -.6F, 0, i % 2 == 0 ? .3F : -.3F, 0, 9, 12};
		}
		return hits;
	}

	private static Style style(Pack pack, float open0, float open1, float swing, float hingeY, float hingeZ, float tipY, float tipZ,
			int[] bites, float span, boolean pick, Vector3f piece, boolean tin, float scale, float grip) {
		Style draft = new Style(open0, open1, swing, hingeY, hingeZ, tipY, tipZ, bites, span, pick, piece, tin, scale, grip, null);
		// 마개가 열리는 순간 손이 튀고, 한 입마다 고개와 손이 조금 실린다.
		var keys = new java.util.ArrayList<ReloadAnim.Key>();
		keys.add(rig(0));
		keys.add(raise(7));
		keys.add(rig(open0));
		keys.add(rig((open0 + open1) / 2, Ease.SMOOTH, 0, -.004F, 0, -.6F, 0, -.5F));
		keys.add(rig(open1 - 1, Ease.IN, .003F, .008F, .003F, 1.3F, 0, .9F));
		keys.add(rig(open1 + 3, Ease.OUT));
		for (int bite : bites) {
			float at = bite + span * (pick ? .68F : .5F);
			keys.add(rig(at - 3));
			keys.add(rig(at, Ease.OUT, 0, .004F, .003F, .8F, 0, 0));
			keys.add(rig(at + 3));
		}
		keys.add(rig(pack.ticks));
		Feel feel = Feel.of(pack.ticks, hits(draft), keys.toArray(ReloadAnim.Key[]::new));
		return new Style(open0, open1, swing, hingeY, hingeZ, tipY, tipZ, bites, span, pick, piece, tin, scale, grip, feel);
	}

	// 통조림: 뚜껑은 경첩으로 젖혀지지 않고 휘어서 열린다 (curl). 입에 댄 채로 세 번 넘긴다.
	private static final Style TIN = style(Pack.TIN, 13, 24, 0, 8, 5.2F, 0, 0,
			new int[] {40, 52, 64}, 12, false, new Vector3f(8, 8, 8), true, .6F, .225F);
	// 상자: 윗덮개를 뒤로 젖힌다.
	private static final Style BOX = style(Pack.BOX, 11, 17, -118 * RAD, 9, 6.2F, 0, 3.6F,
			new int[] {22, 36, 50}, 14, true, new Vector3f(8, 9.5F, 8), false, .58F, .225F);
	// 봉지: 윗단을 뜯어 뒤로 젖힌다.
	private static final Style BAG = style(Pack.BAG, 11, 17, -105 * RAD, 10, 7.6F, 1, .4F,
			new int[] {22, 36, 50}, 14, true, new Vector3f(8, 10.48F, 8), false, .62F, .23F);
	// 막대: 윗포장을 뒤로 벗겨 내린다.
	private static final Style BAR = style(Pack.BAR, 11, 19, -150 * RAD, 7.5F, 7.3F, 4.7F, .7F,
			new int[] {24, 40, 54}, 12, false, new Vector3f(8, 9.7F, 8), false, .6F, .17F);

	/*
	 * ---- 막대를 베어 먹는 흐름. 한 입마다 가슴까지 내렸다가 다시 올리면 기계처럼 보인다. 사람은 이렇게 먹는다:
	 *  - 입으로 가져가 문다 (30틱). 물고 나서 막대를 아래로 잡아채 끊어 낸다 (손목이 꺾이고 막대 끝이 입에서 떨어진다).
	 *  - 다 내리지 않는다. 턱 아래에 든 채로 씹다가, 삼키기 전에 다시 올려 문다 (46틱, 60틱).
	 *  - 마지막 한 입을 문 뒤에야 씹으면서 천천히 내린다.
	 * 베어 무는 시각은 bites + span / 2 와 같다 (조각이 사라지고 소리가 나는 때).
	 */
	/** 막대가 입에 가 있는 정도 (0 = 가슴 앞, 1 = 입). */
	private static final ReloadAnim.Track BAR_MOUTH = new ReloadAnim.Track(
			ReloadAnim.key(0, 0), ReloadAnim.key(21, 0), ReloadAnim.key(28, Ease.SMOOTH, 1), ReloadAnim.key(30.5F, 1),
			ReloadAnim.key(36, Ease.SMOOTH, .4F), ReloadAnim.key(40.5F, Ease.SMOOTH, .36F),
			ReloadAnim.key(44.5F, Ease.SMOOTH, 1), ReloadAnim.key(46.5F, 1),
			ReloadAnim.key(51.5F, Ease.SMOOTH, .42F), ReloadAnim.key(55, Ease.SMOOTH, .38F),
			ReloadAnim.key(58.5F, Ease.SMOOTH, 1), ReloadAnim.key(60.5F, 1),
			ReloadAnim.key(66, Ease.SMOOTH, .45F), ReloadAnim.key(74, Ease.SMOOTH, 0), ReloadAnim.key(80, 0));
	/** 물고 나서 막대를 잡아채 끊는 동작: 점점 세게 당기다 끊어지면 튕겨 돌아온다. */
	private static final ReloadAnim.Track BAR_TEAR = new ReloadAnim.Track(
			ReloadAnim.key(0, 0), ReloadAnim.key(29.5F, 0), ReloadAnim.key(31, Ease.IN, 1), ReloadAnim.key(34, Ease.OUT, 0),
			ReloadAnim.key(45.5F, 0), ReloadAnim.key(47, Ease.IN, 1), ReloadAnim.key(50, Ease.OUT, 0),
			ReloadAnim.key(59.5F, 0), ReloadAnim.key(61, Ease.IN, 1.1F), ReloadAnim.key(64, Ease.OUT, 0), ReloadAnim.key(80, 0));

	/** 씹는 리듬 (-1~1). 한 입을 물고 난 뒤 다음 입까지, 마지막은 내리는 동안 이어진다. */
	private static float chew(float t) {
		float amount = window(t, 31, 33, 41, 43) + window(t, 47, 49, 55, 57) + window(t, 61, 63, 72, 76);
		return amount * Mth.sin((t - 31) * Mth.TWO_PI / 4.5F);
	}

	private static boolean bar(Style s) {
		return !s.pick() && !s.tin();
	}

	private FoodAnim() {}

	private static Style style(Pack pack) {
		return switch (pack) {
			case TIN -> TIN;
			case BOX -> BOX;
			case BAG -> BAG;
			case BAR -> BAR;
		};
	}

	private static Style style(Motion m) {
		return style(((FoodItem) m.item).kind.pack);
	}

	static Feel feel(FoodItem.Kind kind) {
		return style(kind.pack).feel();
	}

	/** 씹는 소리가 나는 틱. */
	public static int[] bites(Pack pack) {
		Style s = style(pack);
		int[] at = new int[s.bites().length];
		for (int i = 0; i < at.length; i++) at[i] = Math.round(s.bites()[i] + s.span() * (s.pick() ? .68F : .5F));
		return at;
	}

	/*
	 * ---- 통조림 뚜껑의 휘어짐. 뚜껑은 뒤쪽 테두리(z = LID_BACK)에 붙어 있고, 고리가 있는 앞쪽부터 뜯긴다.
	 * 아직 붙어 있는 부분은 평평하고, 뜯긴 부분은 반지름 LID_CURL 의 원호를 따라 위로 말려 올라간다:
	 * 다 뜯기면 뚜껑 전체가 뒤 테두리 위로 둥글게 말려 서고, 입을 대는 앞쪽은 훤히 열린다.
	 */
	private static final float LID_BACK = 5.2F, LID_LENGTH = 5.6F, LID_CURL = 2.2F, LID_Y = 8;
	/** 고리의 리벳 (모델 px). 고리는 뚜껑의 이 자리에 붙어 같이 말려 올라간다. */
	private static final float RIVET_Y = 8.1F, RIVET_Z = 9.5F;

	/** 뜯긴 정도 peel 에서, 뚜껑 위의 한 점(모델 px)이 옮겨 가는 자리. */
	private static Vector3f curl(float x, float y, float z, float peel) {
		float along = z - LID_BACK, flat = (1 - peel) * LID_LENGTH;
		if (along <= flat) return new Vector3f(x, y, z);
		float angle = (along - flat) / LID_CURL, height = y - LID_Y;
		float sin = Mth.sin(angle), cos = Mth.cos(angle);
		return new Vector3f(x, LID_Y + LID_CURL * (1 - cos) + height * cos, LID_BACK + flat + LID_CURL * sin - height * sin);
	}

	private static float curlAngle(float z, float peel) {
		return Math.max(0, (z - LID_BACK - (1 - peel) * LID_LENGTH) / LID_CURL);
	}

	private static Vector3f curled(org.joml.Vector3fc p, float peel) {
		return curl(p.x() * 16, p.y() * 16, p.z() * 16, peel).div(16);
	}

	private static net.minecraft.client.resources.model.geometry.ItemQuads bend(
			net.minecraft.client.resources.model.geometry.ItemQuads flat, float peel) {
		var bent = new java.util.ArrayList<net.minecraft.client.resources.model.geometry.BakedQuad>();
		for (var q : flat.all()) {
			bent.add(new net.minecraft.client.resources.model.geometry.BakedQuad(curled(q.position0(), peel),
					curled(q.position1(), peel), curled(q.position2(), peel), curled(q.position3(), peel),
					q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo()));
		}
		return net.minecraft.client.resources.model.geometry.ItemQuads.split(bent);
	}

	/** 통조림을 입에 대고 있는 정도. */
	private static float atMouth(Style s, float t) {
		return window(t, s.bites()[0] - 9, s.bites()[0] - 2, s.lastEnd() + 1, s.lastEnd() + 9);
	}

	/** 통조림이 비어 간 정도 (0~1). 넘길 때마다 한 단씩 내려간다. */
	private static float emptied(Style s, float t) {
		float value = 0;
		for (int bite : s.bites()) value += ease((t - bite - s.span() * .35F) / 5);
		return value / s.bites().length;
	}

	/** 집는 것(과자)은 먹는 동안에만 보인다. 손에 들거나 인벤토리에 있을 때는 감춘다. */
	public static void seal(ItemStackRenderState state, Pack pack) {
		var layers = (ItemStackRenderStateAccessor) state;
		if (style(pack).pick() && layers.ballistic$activeLayerCount() > 2) {
			layers.ballistic$layers()[2].setLocalTransform(DrinkAnim.HIDDEN);
		}
	}

	private static float span(float t, float from, float to) {
		return Math.clamp((t - from) / (to - from), 0, 1);
	}

	/** 마개가 젖혀진 정도: 버티다가 뜯기며 넘어가 끝을 조금 지나쳤다가 선다. */
	private static float open(Style s, float t) {
		float u = span(t, s.open0(), s.open1());
		if (u < .3F) return .1F * (u / .3F) * (u / .3F);
		float v = (u - .3F) / .7F - 1;
		return .1F + .9F * (1 + 2.2F * v * v * v + 1.2F * v * v);
	}

	/** 한 입의 진행 (0 = 포장에서, 1 = 입에서). 집어 먹기는 집고-나르고-넣고-돌아오고, 베어 먹기는 가져갔다 뗀다. */
	private static float carry(Style s, float t) {
		float value = 0;
		for (int bite : s.bites()) {
			float u = (t - bite) / s.span();
			if (u <= 0 || u >= 1) continue;
			value = s.pick() ? ease((u - .22F) / .42F) * (1 - ease((u - .74F) / .26F))
					: ease(u / .42F) * (1 - ease((u - .58F) / .42F));
		}
		return value;
	}

	/** 지금까지 입에 넣은 횟수. */
	private static int eaten(Style s, float t) {
		int count = 0;
		for (int bite : s.bites()) if (t >= bite + s.span() * (s.pick() ? .68F : .5F)) count++;
		return count;
	}

	private static float window(float t, float a, float b, float c, float d) {
		return ease((t - a) / (b - a)) * (1 - ease((t - c) / (d - c)));
	}

	private static float hold(Motion m) {
		int ticks = ((FoodItem) m.item).kind.pack.ticks;
		return m.weight * ease(m.tick / 10) * ease((ticks - m.tick) / 8);
	}

	static float[] cameraShake(Motion m) {
		Style s = style(m);
		float h = hold(m), c = carry(s, m.tick);
		if (s.tin()) {
			// 통을 내려다보다가, 입에 대면 고개를 젖히고 넘길 때마다 조금 더 젖힌다.
			float mouth = atMouth(s, m.tick);
			return new float[] {h * (2.2F - 7.4F * mouth - .9F * c), h * (-.4F + .7F * mouth), h * (-.5F + 1.7F * mouth)};
		}
		if (bar(s)) {
			// 막대를 맞으러 고개를 들고, 끊어 낼 때 뒤로 살짝 젖혔다가, 씹는 동안 턱의 움직임이 화면에 실린다.
			float mouth = BAR_MOUTH.sample(m.tick), tear = BAR_TEAR.sample(m.tick), chew = chew(m.tick);
			return new float[] {h * (2.2F - 3.6F * mouth - 1.3F * tear + .45F * chew),
					h * (-.4F + .3F * mouth + .5F * tear), h * (-.5F + .9F * mouth - .8F * tear)};
		}
		// 포장을 내려다보다가, 한 입마다 고개를 들어 맞는다.
		return new float[] {h * (2.2F - (s.pick() ? 2.6F : 4.2F) * c), h * (-.4F + .3F * c), h * (-.5F + .9F * c)};
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state, Motion m) {
		Style s = style(m);
		boolean right = m.hand.asArm(state.mainArm) == HumanoidArm.RIGHT;
		float side = right ? 1 : -1;
		float lift = hold(m), c = carry(s, m.tick);
		float help = lift * helping(s, m.tick);
		var holding = right ? model.rightArm : model.leftArm;
		var other = right ? model.leftArm : model.rightArm;
		holding.xRot = Mth.lerp(lift, holding.xRot, -1.1F - (s.pick() ? 0 : s.tin() ? .8F * atMouth(s, m.tick)
				: .75F * BAR_MOUTH.sample(m.tick) - .12F * BAR_TEAR.sample(m.tick)));
		holding.yRot = Mth.lerp(lift, holding.yRot, -side * .42F);
		holding.zRot *= 1 - lift;
		other.xRot = Mth.lerp(help, other.xRot, -1.3F - (s.pick() ? .7F * c : 0));
		other.yRot = Mth.lerp(help, other.yRot, side * (.5F - .25F * c));
		other.zRot *= 1 - help;
	}

	/** 반대 손이 와 있는 정도: 마개를 젖힐 때, 그리고 집어 먹는 동안. */
	private static float helping(Style s, float t) {
		// 집어 먹을 때는 마개를 젖힌 손이 내려가지 않고 그대로 먹기까지 이어진다.
		if (s.pick()) return window(t, s.open0() - 7, s.open0() - 1, s.lastEnd(), s.lastEnd() + 6);
		return window(t, s.open0() - 7, s.open0() - 1, s.open1() + 1, s.open1() + 5);
	}

	private static void draw(ItemStackRenderState model, PoseStack pose, SubmitNodeCollector collector, int light,
			Vector3f pos, Quaternionf rot, float scale, Vector3f center) {
		pose.pushPose();
		pose.translate(pos.x, pos.y, pos.z);
		pose.rotate(rot);
		pose.scale(scale, scale, scale);
		pose.translate(-(center.x - 8) / 16, -(center.y - 8) / 16, -(center.z - 8) / 16);
		model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, Motion m, float equip) {
		var mc = Minecraft.getInstance();
		var stack = mc.player.getItemInHand(m.hand);
		Style s = style(m);
		float t = m.tick;
		float h = hold(m);
		float side = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		float open = m.weight * open(s, t);
		float carry = m.weight * carry(s, t);
		int eaten = eaten(s, t);
		var layers = (ItemStackRenderStateAccessor) visible;
		var display = layers.ballistic$activeLayerCount() == 0 ? ItemTransform.NO_TRANSFORM
				: ((LayerRenderStateAccessor) layers.ballistic$layers()[0]).ballistic$itemTransform();
		var shift = display.translation();
		var rot = display.rotation();

		// 든 손: 가슴 앞의 작업 자세. 베어 먹는 막대만 한 입마다 입으로 간다.
		float tear = bar(s) ? m.weight * BAR_TEAR.sample(t) : 0;
		float chew = bar(s) ? m.weight * chew(t) : 0;
		float toMouth = s.pick() ? 0 : s.tin() ? m.weight * atMouth(s, t) : m.weight * BAR_MOUTH.sample(t);
		float nod = s.pick() ? carry : 0;
		// 통조림은 입에 댄 채로 더 깊이 기울이고, 넘길 때마다 조금씩 더 세운다.
		float tilt = s.pick() ? 16 + 4 * nod : s.tin() ? 12 + 86 * toMouth + 5 * carry + 9 * emptied(s, t) * toMouth : 10 + 62 * toMouth - 16 * tear;
		Vector3f work = new Vector3f(side * .12F, -.17F + .012F * nod, -.56F).lerp(new Vector3f(side * .05F, -.07F, -.33F), toMouth);
		// 끊어 낼 때 막대가 아래·앞으로 채이고, 씹는 동안에는 든 손이 턱을 따라 아주 조금 흔들린다.
		work.add(side * .012F * tear, -.03F * tear + .003F * chew, -.02F * tear);
		Vector3f pos = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z()).lerp(work, h);
		Quaternionf rotation = new Quaternionf().rotationXYZ(rot.x() * RAD, side * rot.y() * RAD, side * rot.z() * RAD)
				.slerp(new Quaternionf().rotationXYZ(tilt * RAD,
						side * (-14 + 7 * tear) * RAD, side * (-4 + 6 * toMouth + 11 * tear) * RAD), h);
		float scale = Mth.lerp(h, display.scale().x(), s.scale());

		var model = new ItemStackRenderState();
		mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.NONE, mc.player);
		var parts = (ItemStackRenderStateAccessor) model;
		int count = parts.ballistic$activeLayerCount();
		if (count < 3) return;
		var all = parts.ballistic$layers();
		float peel = Math.min(1, open);
		if (s.tin() && count > 3) {
			// 고리가 먼저 서고, 그 고리를 당기는 만큼 뚜껑이 앞에서부터 말려 올라간다. 고리는 뚜껑에 붙어 따라간다.
			float stand = m.weight * ease((t - s.open0() + 5) / 4);
			if (peel > 0) all[1].setQuads(bend(((LayerRenderStateAccessor) all[1]).ballistic$quads(), peel));
			Vector3f rivet = curl(8, RIVET_Y, RIVET_Z, peel).div(16);
			all[3].setLocalTransform(new Matrix4f().translation(rivet.x, rivet.y, rivet.z)
					.rotateX(-curlAngle(RIVET_Z, peel) - 1.15F * stand).translate(-.5F, -RIVET_Y / 16, -RIVET_Z / 16));
			// 내용물은 속이 빈 통 안에서 바닥 가까이까지 내려간다.
			all[2].setLocalTransform(new Matrix4f().translation(0, -3.5F / 16 * m.weight * emptied(s, t), 0));
		} else {
			// 마개는 포장에 붙은 채 경첩을 축으로 젖혀진다.
			all[1].setLocalTransform(new Matrix4f().translation(0, s.hingeY() / 16, s.hingeZ() / 16)
					.rotateX(open * s.swing()).translate(0, -s.hingeY() / 16, -s.hingeZ() / 16));
		}
		if (s.tin()) {
			// (베어 문 조각이 없다)
		} else if (s.pick()) {
			all[2].setLocalTransform(DrinkAnim.HIDDEN);
		} else {
			// 베어 문 조각은 위에서부터 사라진다.
			for (int i = 0; i < eaten && 2 + i < count; i++) all[2 + i].setLocalTransform(DrinkAnim.HIDDEN);
		}
		MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);

		// 반대 손의 두 자리: 마개의 끝, 그리고 포장 속에서 입까지 오가는 길.
		Vector3f tip = s.tin()
				// 고리의 끝: 세운 고리를 쥐고 뚜껑이 말리는 길을 따라 뒤로 당긴다.
				? curl(8, RIVET_Y, RIVET_Z, peel).add(new Vector3f(0, .9F, .9F).rotateX(-curlAngle(RIVET_Z, peel))).sub(8, 8, 8).mul(scale / 16)
				: new Vector3f(0, s.hingeY() - 8, s.hingeZ() - 8)
						.add(new Vector3f(0, s.tipY(), s.tipZ()).rotateX(open * s.swing())).mul(scale / 16);
		Vector3f closure = rotation.transform(tip).add(pos);
		Vector3f inside = rotation.transform(new Vector3f(s.piece()).sub(8, 8, 8).mul(scale / 16)).add(pos);
		Vector3f mouth = new Vector3f(side * .02F, -.115F, -.3F);
		Vector3f bite = new Vector3f(inside).lerp(mouth, carry);
		bite.y += .05F * Mth.sin(carry * Mth.PI);
		float opening = window(t, s.open0() - 7, s.open0() - 1, s.open1() + 1, s.open1() + 5);
		float eating = s.pick() ? window(t, s.bites()[0] - 7, s.bites()[0] - 1, s.lastEnd(), s.lastEnd() + 6) : 0;
		// 집어 먹을 때는 마개를 젖힌 손이 그대로 포장 속으로 들어간다. 두 구간을 따로 두면 그 사이에 손이 내려갔다 올라온다.
		float help = m.weight * (s.pick() ? window(t, s.open0() - 7, s.open0() - 1, s.lastEnd(), s.lastEnd() + 6)
				: opening);
		// 마개의 끝에서 포장 속으로 옮겨 가는 정도.
		float reach = s.pick() ? ease((t - s.open1() - .5F) / (s.bites()[0] - s.open1() - .5F)) : 0;

		if (s.pick() && eating > 0) {
			// 과자는 집어서 입에 넣을 때까지만 보인다.
			float u = 0;
			for (int start : s.bites()) if (t > start && t < start + s.span()) u = (t - start) / s.span();
			boolean shown = u > .12F && u < .68F;
			if (shown) {
				all[0].setLocalTransform(DrinkAnim.HIDDEN);
				all[1].setLocalTransform(DrinkAnim.HIDDEN);
				all[2].setLocalTransform(new Matrix4f());
				Quaternionf held = new Quaternionf(rotation).rotateX(20 * RAD * carry);
				Vector3f at = new Vector3f(bite).lerp(new Vector3f(-side * .3F, -.6F, -.5F), 1 - Math.min(1, eating * 1.4F));
				draw(model, pose, collector, light, at, held, scale, s.piece());
			}
		}

		if (avatar.isInvisible) return;
		Vector3f grip = rotation.transform(new Vector3f(side * s.grip(), -.05F, -.012F)).add(pos);
		PainkillerAnim.arm(pose, collector, light, avatar, side, grip, h, -.18F + .12F * toMouth + .2F * tear, rotation);
		// 통조림 고리는 뚜껑이 열리기 전에 먼저 세우므로 손이 조금 일찍 온다.
		if (s.tin()) help = m.weight * window(t, s.open0() - 11, s.open0() - 5, s.open1() + 1, s.open1() + 6);
		if (help <= 0) return;
		Vector3f fingers = new Vector3f(closure).lerp(bite, reach).add(-side * .15F, .04F, .03F);
		fingers.x -= side * .10F * (1 - help);
		fingers.y -= .14F * (1 - help);
		PainkillerAnim.arm(pose, collector, light, avatar, -side, fingers, help, .36F - .4F * open * (1 - reach) + .3F * carry, rotation);
	}
}
