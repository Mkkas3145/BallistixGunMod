package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import com.ballistic.client.render.MedicalAnim.Motion;
import com.ballistic.item.MedicalSupplyItem;
import com.ballistic.item.MedicalSupplyItem.Kind;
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

import com.ballistic.client.render.MedicalAnim.Feel;
import com.ballistic.client.render.ReloadAnim.Ease;

import static com.ballistic.client.render.MedicalAnim.ease;
import static com.ballistic.client.render.MedicalAnim.raise;
import static com.ballistic.client.render.MedicalAnim.rig;

/** 부품 순서와 경첩 위치는 gen_medical_supplies.py의 모델 좌표를 따른다. */
final class SupplyAnim {
	private static final float RAD = Mth.PI / 180;
	private final Kind kind;
	private final float t, weight, lift;
	private final Vector3f grip = new Vector3f(12, 7, 12);
	private final Vector3f support = new Vector3f(4, 4, 9);
	private final Matrix4f[] parts;
	private float pitch, yaw, roll, dip;

	private SupplyAnim(Motion m) {
		kind = ((MedicalSupplyItem)m.item).kind;
		t = m.tick * pace(kind);
		weight = m.weight;
		lift = weight * ease(t / 14) * ease((authored(kind) - t) / 13);
		parts = new Matrix4f[switch (kind) {
			case SPLINT -> 4;
			case FIRST_AID_POUCH -> 4;
			default -> 5;
		}];
		for (int i = 0; i < parts.length; i++) parts[i] = new Matrix4f();
		switch (kind) {
			case SPLINT -> splint();
			case FIRST_AID_POUCH -> pouch();
			case FIELD_MEDKIT -> field();
			case TRAUMA_KIT -> trauma();
			default -> throw new IllegalArgumentException("Unexpected supply " + kind);
		}
	}

	/*
	 * ---- 상자를 받친 손에 실리는 힘 (MedicalAnim.Feel). 부품이 움직이는 순간마다 반대로 밀리는 힘이 있다:
	 * 걸쇠가 튕겨 풀리면 그쪽 모서리가 들리고, 뚜껑이 넘어가면 상자가 뒤로 기울고, 끈을 잡아채면 팔이 끌려가고,
	 * 뚜껑을 닫아 치면 상자가 눌린다. 충격의 시각은 소리(MedicalSounds)와 같다.
	 */
	/** 끈을 잡아채 조이는 순간 / 놓으며 되튀는 순간. */
	private static final float[] YANK = {.014F, -.004F, 0, -.6F, -1.2F, -2.8F};
	private static final float[] REBOUND = {-.003F, 0, 0, 0, .3F, .6F};
	/** 동작 시간표의 길이 (틱). 실제 사용 시간이 이와 다르면 그 비율로 빠르거나 느리게 튼다. */
	static int authored(Kind kind) { return kind == Kind.SPLINT ? 80 : kind == Kind.TRAUMA_KIT ? 200 : 160; }
	static float pace(Kind kind) { return (float) authored(kind) / kind.ticks; }

	private static final Feel SPLINT = Feel.of(authored(Kind.SPLINT), new float[][] {
			{27, -1.6F, 0, 1, .004F, 9, 11}, {46, -.8F, .8F, -2, .004F, 7, 10}, {60, -.8F, .8F, -2, .004F, 7, 10}},
			rig(0), raise(6), rig(11),
			rig(20, Ease.SMOOTH, 0, .004F, 0, .6F, 0, -.8F),
			// 펼친 부목이 끝에서 턱 걸린다
			rig(27, Ease.IN, 0, -.012F, .004F, -2, 0, 1.5F), rig(30, Ease.OUT),
			rig(36, Ease.SMOOTH, 0, -.006F, 0, -.8F, 0, 0), rig(40),
			rig(46, Ease.IN, YANK), rig(49, Ease.OUT, REBOUND), rig(53),
			rig(60, Ease.IN, YANK), rig(63, Ease.OUT, REBOUND), rig(67), rig(80));
	private static final Feel POUCH = Feel.of(160, new float[][] {
			{18, 1, 0, .8F, .002F, 10, 12}, {46, .8F, 0, -.5F, 0, 8, 11},
			{138, -.8F, 0, .4F, -.002F, 9, 11}, {143, -1, 0, .6F, -.003F, 10, 12}},
			rig(0), raise(7), rig(13),
			rig(18, Ease.IN, 0, .006F, 0, 1, 0, .8F), rig(21, Ease.OUT),
			rig(28, Ease.SMOOTH, 0, .004F, 0, .8F, 0, 0), rig(36),
			rig(44), rig(50, Ease.OUT, 0, .01F, 0, 1.2F, 0, -.6F), rig(58),
			// 닦는 손을 따라 받친 팔이 앞뒤로 밀린다
			rig(70, Ease.SMOOTH, 0, -.006F, -.004F, -1, 0, .8F), rig(78, Ease.SMOOTH, 0, -.003F, .003F, -.4F, 0, -.5F),
			rig(86, Ease.SMOOTH, 0, -.006F, -.004F, -1, 0, .8F), rig(92, Ease.SMOOTH, 0, -.003F, .003F, -.4F, 0, -.5F),
			rig(100, Ease.SMOOTH, 0, -.006F, -.004F, -1, 0, .8F), rig(108), rig(132),
			rig(138, Ease.IN, 0, -.006F, 0, -.8F, 0, 0), rig(140, Ease.OUT, 0, -.002F, 0, -.2F, 0, 0),
			rig(143, Ease.IN, 0, -.008F, 0, -1, 0, .6F), rig(147, Ease.OUT), rig(160));
	private static final Feel FIELD = Feel.of(160, new float[][] {
			{20, .9F, .5F, .9F, .002F, 10, 12}, {33, .9F, -.5F, -.9F, .002F, 10, 12}, {55, .6F, 0, -.4F, 0, 8, 11},
			{87, -.8F, .6F, -1.6F, .003F, 7, 10}, {103.5F, -.8F, .6F, -1.6F, .003F, 7, 10},
			{129, -1.6F, 0, .5F, -.004F, 8, 10}, {135, -.8F, -.4F, -.7F, -.002F, 10, 12},
			{144, -.8F, .4F, .7F, -.002F, 10, 12}},
			rig(0), raise(7), rig(13), rig(17),
			rig(20, Ease.IN, -.004F, .005F, 0, .8F, .8F, 1), rig(23, Ease.OUT), rig(30),
			rig(33, Ease.IN, .004F, .005F, 0, .8F, -.8F, -1), rig(36, Ease.OUT),
			// 뚜껑이 넘어가는 무게에 상자가 뒤로 기운다
			rig(45, Ease.SMOOTH, 0, .006F, .004F, 1.3F, 0, 0), rig(52), rig(57),
			rig(62, Ease.OUT, 0, .008F, 0, 1, 0, -.5F), rig(69), rig(80),
			rig(87, Ease.IN, YANK), rig(90, Ease.OUT, REBOUND), rig(96),
			rig(103.5F, Ease.IN, YANK), rig(106, Ease.OUT, REBOUND), rig(112),
			rig(124, Ease.SMOOTH, 0, .004F, 0, .6F, 0, 0),
			rig(129, Ease.IN, 0, -.01F, 0, -1.6F, 0, 0), rig(132, Ease.OUT),
			rig(135, Ease.IN, .003F, -.005F, 0, -.6F, -.6F, -.8F), rig(138, Ease.OUT), rig(141),
			rig(144, Ease.IN, -.003F, -.005F, 0, -.6F, .6F, .8F), rig(147, Ease.OUT), rig(160));
	private static final Feel TRAUMA = Feel.of(200, new float[][] {
			{17, .5F, .4F, -.5F, 0, 10, 13}, {20, .4F, .5F, -.4F, 0, 9, 12}, {31, -.6F, -.8F, .8F, .002F, 9, 11},
			{44, .5F, -.7F, .6F, 0, 9, 12}, {59.5F, 1.2F, 0, -.3F, .003F, 6, 9}, {63, .7F, .5F, -.6F, 0, 10, 12},
			{80, .6F, 0, -.4F, 0, 9, 12}, {91, -1.1F, .3F, .6F, 0, 9, 11},
			{117, -1.6F, 0, .6F, -.004F, 7, 9}, {130, -1.9F, 0, -.6F, -.005F, 7, 9},
			{165.5F, -.7F, -.4F, .5F, -.002F, 10, 12}, {178, -1.5F, 0, .4F, -.004F, 8, 10},
			{187, -.5F, .6F, .5F, 0, 10, 13}},
			rig(0), raise(7), rig(13),
			// 지퍼를 끄는 손을 따라 가방이 돌아간다. 중간에 한 번 걸려서 되당겨진다
			rig(20, Ease.SMOOTH, -.004F, 0, 0, 0, .8F, -.6F), rig(30, Ease.OUT, .003F, 0, 0, 0, -.5F, .5F),
			rig(32, Ease.IN, -.003F, .002F, 0, .3F, .9F, -.9F), rig(44, Ease.OUT, .009F, 0, 0, 0, -1.4F, 1.3F),
			rig(48, Ease.OUT),
			// 뚜껑이 넘어가 떨어지는 무게에 가방이 뒤로 기운다
			rig(55, Ease.SMOOTH, 0, .004F, .002F, .8F, 0, 0), rig(59.5F, Ease.IN, 0, .008F, .006F, 1.9F, 0, 0),
			rig(63, Ease.OUT),
			rig(67, Ease.OUT, -.006F, .006F, 0, .6F, .8F, -.8F), rig(76),
			rig(82, Ease.OUT, 0, .008F, 0, 1, 0, -.5F), rig(87),
			// 드레싱을 털어 편다
			rig(91, Ease.IN, 0, -.008F, 0, -1.2F, 0, .8F), rig(95, Ease.OUT, 0, .003F, 0, .4F, 0, 0), rig(108),
			// 두 번 눌러 댄다. 두 번째가 더 깊고, 그대로 누른 채 쓸어 붙인다
			rig(117, Ease.IN, 0, -.016F, .004F, -2.4F, 0, .8F), rig(122, Ease.OUT, 0, -.004F, 0, -.6F, 0, 0),
			rig(130, Ease.IN, 0, -.02F, .004F, -2.9F, 0, -.8F), rig(136, Ease.OUT, 0, -.008F, 0, -1.1F, 0, 0),
			rig(142, Ease.SMOOTH, 0, -.008F, -.006F, -1.2F, 0, .5F), rig(150), rig(160),
			rig(165.5F, Ease.IN, .005F, -.004F, 0, -.5F, -.6F, .6F), rig(168, Ease.OUT), rig(173),
			rig(178, Ease.IN, 0, -.011F, 0, -1.8F, 0, 0), rig(181, Ease.OUT, .006F, 0, 0, 0, -1, 1),
			rig(187, Ease.OUT, -.006F, 0, 0, 0, 1.1F, -1.1F), rig(191, Ease.OUT), rig(200));

	private static final Feel SPLINT_FEEL = SPLINT.paced(pace(Kind.SPLINT)), POUCH_FEEL = POUCH.paced(pace(Kind.FIRST_AID_POUCH)),
			FIELD_FEEL = FIELD.paced(pace(Kind.FIELD_MEDKIT)), TRAUMA_FEEL = TRAUMA.paced(pace(Kind.TRAUMA_KIT));

	static Feel feel(Kind kind) {
		return switch (kind) {
			case SPLINT -> SPLINT_FEEL;
			case FIRST_AID_POUCH -> POUCH_FEEL;
			case FIELD_MEDKIT -> FIELD_FEEL;
			default -> TRAUMA_FEEL;
		};
	}

	private float ramp(float a, float b) { return Math.clamp((t - a) / (b - a), 0, 1); }
	private float step(float a, float b) { return ease((t - a) / (b - a)); }
	/** 점점 빨라져서 끝에서 탁 닿는다 (닫기·걸기). */
	private float in(float a, float b) { float u = ramp(a,b); return u * u * u; }
	/** 빠르게 출발해 천천히 멈춘다 (잡아채기·꺼내기). */
	private float out(float a, float b) { float u = 1 - ramp(a,b); return 1 - u * u * u; }
	/** 경첩: 빠르게 넘어가 끝을 조금 지나쳤다가 돌아온다. */
	private float back(float a, float b) { float u = ramp(a,b) - 1; return 1 + 2.2F * u * u * u + 1.2F * u * u; }
	/** 걸쇠·똑딱이: 용수철 힘으로 튕겨 풀리고 끝에서 한 번 출렁인다. */
	private float pop(float a, float b) {
		float u = ramp(a,b);
		return 1 - (float)Math.exp(-4 * u) * Mth.cos(7 * u) * (1 - u);
	}
	private float hold(float a, float b, float c, float d) { return weight * step(a,b) * (1 - step(c,d)); }

	private Matrix4f hinge(int i, float y, float z, float degrees) {
		return parts[i].translation(0,y/16,z/16).rotateX(degrees * RAD).translate(0,-y/16,-z/16);
	}

	private Vector3f point(int i, float x, float y, float z) {
		return parts[i].transformPosition(new Vector3f(x,y,z).div(16)).mul(16);
	}

	private void splint() {
		// 접힌 부목은 무게가 실리며 점점 빨리 펼쳐져 끝에서 턱 걸린다. 끈은 잡아채 조이고 천천히 놓는다.
		float unfold = ramp(12,27);
		float open = weight * unfold * unfold * (1 - step(74,76));
		float first = weight * out(41,46) * (1 - step(48,52)), second = weight * out(55,60) * (1 - step(62,66));
		pitch = 7 - 14 * open;
		yaw = -22 + 16 * open;
		roll = -16 - 49 * open;
		dip = .016F * (first + second);
		hinge(1,11.5F,8,-180 * open);
		parts[2].translate(.068F * first,0,.024F * first);
		parts[3].set(parts[1]).translate(.068F * second,0,-.024F * second);
		grip.set(point(1,9,5.4F,9)).lerp(point(2,8,7,8),step(28,40));
		grip.lerp(point(3,8,7,8),step(51,55));
		grip.z += 1.5F * hold(50,53,53,56);
		support.set(5,6,6);
	}

	private void pouch() {
		// 똑딱이는 튕겨 풀리고, 덮개는 젖혀져 끝에서 한 번 출렁인다. 닫을 때는 덮개를 쳐서 덮고 똑딱이를 눌러 끼운다.
		float snap = weight * pop(15,20) * (1 - in(140,144));
		float flap = weight * back(20,35) * (1 - in(126,139));
		float pull = weight * out(45,58) * (1 - step(114,124));
		float wipe = hold(66,74,76,85) - hold(85,93,96,105);
		float pat = hold(61,68,98,111);
		pitch = 14 + 9 * flap;
		yaw = -12 + 13 * pat;
		roll = -8 + 6 * flap + 4 * wipe;
		dip = .045F * pat + .012F * wipe;
		hinge(1,12.6F,6,-133 * flap);
		parts[2].set(parts[1]).translate(0,0,.065F * snap);
		parts[3].translate(0,.32F * pull,0).translate(.32F * pat,.10F * wipe,.21F * pat);
		grip.set(point(2,8,7,11.5F)).lerp(point(3,8,10,10), hold(32,45,122,131));
		support.set(5,5,8);
	}

	private void field() {
		// 걸쇠는 하나씩 튕겨 풀리고, 뚜껑은 넘어가 끝에서 출렁인다. 닫을 때는 뚜껑을 쳐서 닫고 걸쇠를 눌러 채운다.
		float a = weight * pop(16,22) * (1 - in(141,145)), b = weight * pop(29,35) * (1 - in(131,136));
		float open = weight * back(36,50) * (1 - in(117,130));
		float pick = hold(57,68,107,115);
		float wrap = 4 * Mth.PI * step(70,104);
		float winding = hold(66,74,99,108);
		// 취소할 때는 감은 횟수만큼 역회전하지 않고 가장 짧은 각도로 복귀한다.
		float turn = (float)Math.IEEEremainder(wrap, 2 * Mth.PI) * weight;
		pitch = 15 + 14 * open - 3 * pick;
		yaw = -9 + 15 * a - 9 * b;
		roll = 4 * (a-b) + 2 * winding * Mth.sin(wrap);
		dip = .023F * pick;
		hinge(1,8.94F,4,-106 * open);
		hinge(2,7.1F,12,125 * a);
		hinge(3,7.1F,12,125 * b);
		float cycle = Mth.sin(wrap) * winding;
		parts[4].translate(.16F * pick, .38F * pick + .082F * cycle,
				.15F * pick + .09F * winding * Mth.cos(wrap))
				.translate(.66F,.49F,.50F).rotateX(turn).translate(-.66F,-.49F,-.50F);
		grip.set(point(2,3.5F,9.3F,12.5F)).lerp(point(3,12.5F,9.3F,12.5F),hold(22,29,135,141));
		grip.lerp(point(1,11,9.6F,12),hold(34,38,129,133));
		grip.lerp(point(4,11,8,9),hold(48,57,115,120));
		support.set(4,4,8);
	}

	/*
	 * 대형 구급 가방 (시간표 200틱):
	 *  지퍼 손잡이를 젖혀 잡고 끈다. 중간에 한 번 걸려 되당겼다가 끝까지 연다 -> 뚜껑 앞단을 잡아 넘긴다 (끝에서는 손을 놓아
	 *  뚜껑이 제 무게로 넘어가 출렁인다) -> 받침을 들어 올려 옆으로 뺀다 -> 드레싱을 꺼내 한 번 털어 편다 -> 팔에 대고
	 *  두 번 누른 뒤 누른 채로 쓸어 붙인다 -> 드레싱·받침을 되돌리고, 뚜껑을 쳐서 닫고, 지퍼를 한 번에 잠근다.
	 */
	private float traumaPress() {
		return weight * (in(112,117) * (1 - step(120,124)) + in(125,130) * (1 - step(137,142)));
	}

	/** 드레싱을 누른 채 팔을 따라 쓸어 붙이는 정도 (-1~1). */
	private float traumaSmooth() {
		return weight * (step(131,135) - 2 * step(135,139) + step(139,142));
	}

	private float traumaFlick() {
		return weight * in(87,91) * (1 - out(91,97));
	}

	private void trauma() {
		float snag = step(30,32) * (1 - step(32,34));
		float unzip = weight * (.42F * out(20,30) - .035F * snag + .58F * out(34,44)) * (1 - out(178,187));
		// 손잡이는 잡는 동안에만 젖혀져 있다가 놓으면 떨어진다.
		float tab = weight * (pop(15,19) * (1 - step(44,48)) + step(175,178) * (1 - step(187,191)));
		float open = weight * back(46,60) * (1 - in(167,178));
		float rise = weight * out(62,68) * (1 - in(160,166));
		float slide = weight * step(66,75) * (1 - step(155,162));
		float pad = weight * out(78,86) * (1 - step(146,156));
		float flick = traumaFlick();
		float press = traumaPress();
		pitch = 13 + 16 * open - 4 * press;
		yaw = 9 - 18 * unzip + 10 * slide;
		roll = -5 + 9 * unzip - 5 * open + 2 * press;
		dip = .036F * press + .025F * rise;
		hinge(1,10,4,-112 * open);
		parts[2].set(parts[1]).translate(.67F * unzip,0,0)
				.translate(0,10.7F/16,12.3F/16).rotateX(-.7F * tab).translate(0,-10.7F/16,-12.3F/16);
		// 받침은 먼저 들리고 나서 옆으로 빠진다. 옮기는 동안 손 쪽이 들려 기운다.
		parts[3].translate(-.37F * slide,.13F * rise,0)
				.translate(.5F,.56F,.5F).rotateZ(.6F * slide * (1 - slide)).translate(-.5F,-.56F,-.5F);
		parts[4].set(parts[3]).translate(.41F * pad,.23F * pad - .10F * press + .05F * flick,.30F * pad)
				.translate(10.55F/16,9.35F/16,.5F).rotateX(-.95F * flick).translate(-10.55F/16,-9.35F/16,-.5F);
		grip.set(point(2,2.6F,9,12.5F)).lerp(point(1,8,10.8F,12),hold(44,48,56,60) + hold(164,168,176,179));
		grip.lerp(point(3,12,9,11),hold(58,63,160,166));
		grip.lerp(point(4,10,9,9),hold(76,80,150,156));
		support.set(4,4,10);
	}

	// 상자가 내려가도 꺼낸 물품의 좌표는 손과 팔을 기준으로 유지한다.
	private float treatment() {
		return switch (kind) {
			case FIRST_AID_POUCH -> hold(48,63,109,122);
			case FIELD_MEDKIT -> hold(59,70,105,115);
			case TRAUMA_KIT -> hold(98,110,146,156);
			case SPLINT -> hold(29,40,74,76);
			default -> 0;
		};
	}

	private float turns() {
		return kind == Kind.FIELD_MEDKIT ? weight * 2 * step(70,103) * (1 - step(108,115)) : 0;
	}

	private Vector3f treat(TreatmentArm arm, float side, Vector3f base, Quaternionf rot, float scale, float blend) {
		int i = parts.length - 1;
		boolean gauze = kind == Kind.FIELD_MEDKIT;
		boolean pad = kind == Kind.FIRST_AID_POUCH;
		Vector3f center = pad ? new Vector3f(8,10.5F,9.2F) : gauze ? new Vector3f(10.7F,7.8F,8.1F) : new Vector3f(10.55F,9.35F,8);
		float depth = arm.section().halfDepth(0);
		Vector3f target;
		Quaternionf face = new Quaternionf(arm.rotation());
		float pressure = 0;
		if (gauze) {
			float turns = turns();
			float angle = 4 * Mth.PI * step(70,103);
			float x = Mth.cos(angle), y = Mth.sin(angle);
			float edge = Math.max(Math.abs(x),Math.abs(y));
			target = arm.point(x * (arm.section().halfWidth(turns)/edge + .048F),
					y * (arm.section().halfDepth(turns)/edge + .048F),.128F + turns * .047F);
			face.rotateZ(angle - Mth.HALF_PI);
		} else if (pad) {
			// 물티슈를 팔꿈치 쪽으로 밀고 손목 쪽으로 되돌린다.
			float stroke = step(64,77) - step(79,91) + .65F * step(93,105);
			target = arm.point(.017F * side * Mth.sin(stroke * Mth.PI),depth + .023F,.17F + .21F * stroke);
			face.rotateX(-Mth.HALF_PI).rotateZ(.23F * (stroke - .5F));
		} else {
			pressure = traumaPress();
			target = arm.point(0,depth + .013F - .006F * pressure,.275F + .045F * traumaSmooth());
		}

		Vector3f from = new Vector3f(center).div(16);
		parts[i].transformPosition(from);
		Vector3f world = rot.transform(from.sub(.5F,.5F,.5F).mul(scale)).add(base).lerp(target,blend);
		Quaternionf start = new Quaternionf(rot).mul(parts[i].getNormalizedRotation(new Quaternionf()));
		Quaternionf finalRot = start.slerp(face,blend);
		Vector3f local = rot.transformInverse(new Vector3f(world).sub(base)).div(scale).add(.5F,.5F,.5F);
		parts[i].translation(local).rotate(new Quaternionf(rot).invert().mul(finalRot))
				.scale(1,1-.38F * pressure,1).translate(-center.x/16,-center.y/16,-center.z/16);
		Vector3f touch = arm.rotation().transform(new Vector3f(side * .045F,.128F - .014F * pressure,.016F));
		if (gauze) {
			// 팔 뒤를 지나는 구간에는 손목을 손끝 바깥으로 우회시킨다.
			float angle = 4 * Mth.PI * step(70,103);
			touch.set(.112F * side,.035F,-.13F * (1-Mth.cos(angle)));
			arm.rotation().transform(touch);
		}
		return world.add(touch);
	}

	static float[] cameraShake(Motion m) {
		SupplyAnim a = new SupplyAnim(m);
		return new float[]{a.lift * (a.pitch * .086F + a.dip * 17) + a.treatment() * 1.15F,
				a.lift * (8 - a.grip.x) * .12F, a.lift * a.roll * .037F};
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState avatar, Motion m) {
		SupplyAnim a = new SupplyAnim(m);
		boolean right = m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT;
		// 3인칭 아이템은 사용 손에 붙어 있으므로 반대편 팔이 부품을 조작한다.
		a.applyParts(right ? avatar.rightHandItemState : avatar.leftHandItemState);
		var holding = right ? model.rightArm : model.leftArm;
		var working = right ? model.leftArm : model.rightArm;
		float side = right ? -1 : 1;
		working.xRot = Mth.lerp(a.lift,working.xRot,-1.22F - .057F * (a.grip.y - 8));
		working.yRot = Mth.lerp(a.lift,working.yRot,side * (-.48F + .055F * (a.grip.x - 8)));
		working.zRot = Mth.lerp(a.lift,working.zRot,side * a.roll * .006F);
		holding.xRot = Mth.lerp(a.lift,holding.xRot,-1.13F + a.dip);
		holding.yRot = Mth.lerp(a.lift,holding.yRot,side * .47F);
		holding.zRot *= 1 - a.lift;
	}

	private void applyParts(ItemStackRenderState state) {
		var resolved = (ItemStackRenderStateAccessor) state;
		if (resolved.ballistic$activeLayerCount() != parts.length) return;
		for (int i = 1; i < parts.length; i++) resolved.ballistic$layers()[i].setLocalTransform(parts[i]);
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
		SupplyAnim a = new SupplyAnim(m);
		HumanoidArm hand = m.hand.asArm(avatar.mainArm);
		float side = hand == HumanoidArm.RIGHT ? 1 : -1;
		var shift = display.translation();
		var rot = display.rotation();
		Vector3f rest = new Vector3f(side * (.56F + shift.x()), -.52F - .6F * equip + shift.y(), -.72F + shift.z());
		Quaternionf idle = new Quaternionf().rotationXYZ(rot.x()*RAD,side*rot.y()*RAD,side*rot.z()*RAD);
		boolean splint = a.kind == Kind.SPLINT;
		float contact = a.treatment();
		float raise = splint ? a.weight * a.step(0,14) * (1 - a.step(74,76)) : a.lift;
		float scale = Mth.lerp(raise,display.scale().x(),splint ? .44F : .43F);
		Quaternionf rotation = idle.slerp(new Quaternionf().rotationXYZ(a.pitch*RAD,side*a.yaw*RAD,side*a.roll*RAD),raise);
		Vector3f pos = rest.lerp(new Vector3f(-.06F * side,-.19F - a.dip,-.75F), raise);
		Vector3f brace = rotation.transform(new Vector3f(a.support).sub(8,8,8).mul(scale / 16)).add(pos);
		brace.add(-side * .071F,-.073F,-.015F);
		float press = a.kind == Kind.TRAUMA_KIT ? a.dip : 0;
		Vector3f elbowPose = new Vector3f(side * .18F,-.15F - press,-.73F);
		float present = ease(contact * 1.28F);
		float lowerArm = splint ? a.hold(66,74,76,80) : 0;
		brace.lerp(elbowPose,present);
		brace.y -= .82F * lowerArm;
		TreatmentArm forearm = TreatmentArm.of(avatar,hand.getOpposite(),brace,-.13F);
		Vector3f touch = null;
		if (splint) {
			// 부목의 경첩을 팔뚝 중앙에 놓고 긴 축을 팔 방향과 일치시킨다.
			Quaternionf aligned = new Quaternionf(forearm.rotation()).rotateX(-Mth.HALF_PI);
			Vector3f seat = forearm.point(0,forearm.section().halfDepth(0) + .033F,.31F);
			seat.sub(aligned.transform(new Vector3f(0,3.5F * scale / 16,0)));
			pos.y -= .82F * lowerArm;
			pos.lerp(seat,contact);
			rotation.slerp(aligned,contact);
		} else if (contact > 0) {
			float lower = ease((contact - .37F) / .63F);
			pos.add(-side * .18F * lower,-.79F * lower,0);
			touch = a.treat(forearm,side,pos,rotation,scale,contact);
		}
		a.applyParts(model);
		// 사용한 부목은 팔과 같이 내려가고 다음 부목이 있을 때만 대기 자세로 올라온다.
		if (!splint || a.t < 76 || m.weight < 1 || stack.getCount() > 1 || mc.player.hasInfiniteMaterials()) {
			MedicalAnim.draw(model, pose, collector, light, pos, rotation, scale, 0);
		}
		float reach = Math.clamp((a.grip.y - 8) / 8, 0, 1);
		Vector3f palm = rotation.transform(a.grip.sub(8,8,8).mul(scale / 16)).add(pos);
		palm.add(side * (.074F + .014F * reach),-.043F - .034F * reach,.038F);
		if (splint) {
			palm.add(0,.145F * contact,.018F * contact);
			forearm.fasteners(pose,collector,light,avatar,a.hold(41,47,74,76),a.hold(55,61,74,76));
		}
		if (touch != null) palm.lerp(touch,ease(contact * 2));
		if (present > 0 && raise > 0) {
			brace.lerp(new Vector3f(-side * .51F,-.85F,-.52F),1-raise);
			// 상자를 받치던 손에서 처치 자세로 넘어갈 때 같은 팔 회전을 보간한다.
			var start = new Quaternionf().rotationTo(new Vector3f(0,0,1),
					new Vector3f(-side * .57F,-.42F,-.03F).sub(brace)).rotateZ(-side * .24F);
			forearm.rotation().set(start.slerp(forearm.rotation(),present));
			forearm.draw(pose,collector,light,avatar,a.turns());
		} else {
			TransfusionAnim.arm(pose,collector,light,avatar,hand.getOpposite(),brace,a.lift);
		}
		float turn = switch (a.kind) {
			case SPLINT -> .42F * (a.hold(41,47,48,52) + a.hold(55,61,62,66));
			case FIRST_AID_POUCH -> -.52F * a.hold(19,33,36,43) + .32F * a.hold(69,78,82,89);
			case FIELD_MEDKIT -> .54F * Mth.sin(4 * Mth.PI * a.step(70,104)) + .21F * reach;
			case TRAUMA_KIT -> .45F * a.hold(15,21,40,46) - .39F * a.hold(60,65,72,78) + .5F * a.traumaFlick();
			default -> 0;
		};
		TransfusionAnim.arm(pose, collector, light, avatar, hand, palm, raise, turn);
	}
}
