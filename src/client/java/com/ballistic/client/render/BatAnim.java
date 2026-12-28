package com.ballistic.client.render;

import com.ballistic.client.BatSwing;
import com.ballistic.item.BatItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 양손과 방망이가 하나의 손잡이 좌표계를 쓴다. 왼손잡이는 자세 전체를 반사한다. */
public final class BatAnim {
	// gen_wooden_bat.py의 손잡이 중심에서 각 손까지의 거리. 1인칭 모델 배율은 0.6.
	private static final float GRIP = 2.9F * .6F / 16;
	private static final float HAND_SCALE = 1 / 1.5F;
	private static float[] guard(float tick) {
		// 손을 몸 가까이 두고 타격부를 카메라 쪽(+Z)으로 젖힌다.
		return new float[] {tick, .14F, -.30F, -.495F, 0, 14, -11};
	}

	// 틱, 손잡이 중심(눈 기준 블록), 좌우 회전, 앞으로 숙임, 손목 기울기
	private static final float LIFT_TICKS = 3.75F;
	private static final float LOW_POINT = 11.25F;
	private static final float RECOVERY_START = 14.5F;
	private static final float[][] KEYS = {
			guard(0),
			// 손잡이를 몸 쪽으로 살짝 당겨 힘을 모은 뒤 양팔로 들어 올린다.
			{1.25F, .145F, -.332F, -.47F, 0, 10, -13},
			{3.25F, .205F, -.095F, -.395F, -4, 13, -17},
			{5.65F, .215F, .545F, -.275F, -6, 26, -9},
			{7.2F, .16F, .62F, -.29F, -3, 34, -4},
			{8.05F, .112F, .38F, -.535F, 0, 17, 2},
			{BatItem.Timing.WOOD.contactTick, .078F, -.27F, -.735F, 2, -66, 4},
			// 타격 후 손이 먼저 멈추고 끝이 조금 더 내려간다. 낮은 자세에서 천천히 회수한다.
			{9.95F, .045F, -.59F, -.665F, 5, -111, 6},
			{LOW_POINT, .035F, -.675F, -.595F, 6, -128, 7},
			{13.6F, .055F, -.61F, -.55F, 4, -116, 4},
			{15.75F, .093F, -.485F, -.535F, 2, -76, -2},
			{17.9F, .132F, -.323F, -.505F, 0, -3, -9},
			{19.1F, .14F, -.291F, -.49F, 0, 15, -11},
			guard(BatItem.Timing.WOOD.swingTicks)
	};

	// 총기와 전환 시간을 공유하고 넣기와 꺼내기에는 각각 다른 궤적을 쓴다.
	private static final float LOWER = SwapAnim.LOWER_SECONDS * 20;
	private static final float DRAW = SwapAnim.DRAW_SECONDS * 20;
	private static final float READY = LOWER + DRAW;
	private static final float[][] STOW = {
			guard(0),
			{LOWER * .26F, .12F, -.348F, -.47F, 0, 10, -8},
			{LOWER * .62F, .062F, -.52F, -.448F, 2, -21, 13},
			{LOWER, .025F, -.845F, -.435F, 3, -67, 38}
	};

	// 들어 올리는 중간에만 손잡이가 안쪽으로 호를 그리고, 손목과 시선이 뒤따른다.
	// 시작과 끝에서 속도가 0이 되므로 대기 자세에서 다시 꺾이지 않는다.
	private static final float[] DRAW_START = {LOWER, .112F, -1.34F, -.435F, 0, -23, -8};

	private static float drawProgress(float swap) {
		return Math.clamp((swap - LOWER) / DRAW, 0, 1);
	}

	private static float drawPose(float swap, int channel, float ready) {
		// 기존 궤적은 유지하고 가속 구간을 중간으로 옮겨 끝에서 천천히 멈춘다.
		float progress = drawProgress(swap);
		float t = progress + progress * (1 - progress) * (.95F * progress - .22F);
		float left = 1 - t;
		float rise = 1 - left * left * left * (1 + 3 * t);
		float turn = smooth(t * t * (2 - t));
		float arc = 16 * t * t * left * left;
		float base = Mth.lerp(channel <= 3 ? rise : turn, DRAW_START[channel], ready);
		return base + arc * switch (channel) {
			case 1 -> -.035F;
			case 2 -> .13F * left;
			case 3 -> -.048F;
			case 4 -> -4F;
			case 6 -> 9F;
			default -> 0F;
		};
	}

	private static boolean puttingAway(float swap, boolean stowing) {
		return stowing || (lowering && swap < LOWER);
	}

	// 빠루의 좌우 움직임을 내리치기의 상하 움직임으로 돌린다.
	// 타격 전후의 속도는 그대로 두고 준비와 회수만 방망이 길이에 맞춘다.
	static float batView(float tick, int channel) {
		float contact = BatItem.Timing.WOOD.contactTick;
		float lead = contact - BatItem.Timing.CROWBAR.contactTick;
		float tail = BatItem.Timing.WOOD.swingTicks - BatItem.Timing.CROWBAR.swingTicks - lead;
		float time = tick - lead * smooth(tick / (contact - 2))
				- tail * smooth((tick - LOW_POINT) / (BatItem.Timing.WOOD.swingTicks - LOW_POINT));
		return switch (channel) {
			case 1 -> -CrowbarAnim.view(time, 2);
			case 2 -> -CrowbarAnim.view(time, 1);
			default -> CrowbarAnim.view(time, 3);
		};
	}

	/*
	 * ---- 타격의 충격과 회수의 여운. 키프레임 위에 더해지는 2차 동작이다 (재장전의 충격·스프링과 같은 생각):
	 *  - 맞은 순간: 무기가 휘두르던 방향의 반대로 튕기며 떨고, 화면도 같이 밀린다. 타격 정지(60 ms) 동안 이 떨림이 보인다.
	 *    무거운 무기일수록 크고 느리게 출렁인다.
	 *  - 대기 자세로 돌아온 뒤: 딱 멈추지 않고 무게에 끌려 조금 지나쳤다가 가라앉는다.
	 */
	private static final float[] KICK = new float[7];
	private static final float[] VIEW_KICK = new float[3];

	/** 타격 순간 자세가 움직이던 빠르기 (한 틱에). */
	private static float contactSpeed(BatItem.Timing timing, int channel, boolean view) {
		BatItem.Timing line = timing == BatItem.Timing.IRON ? BatItem.Timing.WOOD : timing;
		float a = line.contactTick - .3F, b = line.contactTick + .3F;
		return view ? (viewPose(timing, b, channel) - viewPose(timing, a, channel)) / .6F
				: (weaponPose(timing, b, channel) - weaponPose(timing, a, channel)) / .6F;
	}

	private static void kick(BatItem.Timing timing, float blend) {
		java.util.Arrays.fill(KICK, 0);
		float heft = BatSwing.heft(timing);
		float hit = BatSwing.hitSeconds();
		if (hit >= 0) {
			float shake = (.035F + .04F * heft) * ReloadAnim.impulse(hit, 10 - 4.5F * heft, 13 - 5 * heft);
			for (int i = 1; i <= 6; i++) KICK[i] -= contactSpeed(timing, i, false) * shake;
		}
		float settle = BatSwing.settleSeconds();
		if (settle < 1 && BatSwing.settleTiming() == timing) {
			heft = BatSwing.heft(timing);
			float wave = (float) (Math.exp(-(9 - 3.5F * heft) * settle) * Math.sin(2 * Math.PI * (3.4F - 1.3F * heft) * settle));
			KICK[2] += (.007F + .008F * heft) * wave;
			KICK[5] += (2 + 3 * heft) * wave;
			KICK[6] -= (1 + 1.5F * heft) * wave;
		}
		for (int i = 1; i <= 6; i++) KICK[i] *= 1 - blend;
	}

	private static float viewPose(BatItem.Timing timing, float t, int channel) {
		return switch (timing) {
			case FIELD_SHOVEL -> ShovelAnim.view(t, channel);
			case STEEL_PIPE -> PipeAnim.view(t, channel);
			case FIRE_AXE -> FireAxeAnim.view(t, channel);
			case SLEDGEHAMMER -> HammerAnim.view(t, channel);
			case KATANA -> KatanaAnim.view(t, channel);
			case KNIFE -> KnifeAnim.view(t, channel);
			case MACHETE -> MacheteAnim.view(t, channel);
			case CROWBAR -> CrowbarAnim.view(t, channel);
			default -> batView(t, channel);
		};
	}

	private static final float[] VIEW = new float[3];
	private static final float[] LAST_POSE = guard(0);
	private static final float[] FROM = guard(0);
	private static final float[] FROM_VIEW = new float[3];
	private static boolean lowering;
	private static boolean stowing;
	private static long swapStart = Long.MIN_VALUE / 2;

	private static float swapTime() {
		return (System.nanoTime() - swapStart) / 50_000_000F;
	}

	private static ItemStack outgoing = ItemStack.EMPTY;

	public static ItemStack visibleStack(ItemStack visible) {
		return lowering && swapTime() < LOWER ? outgoing : visible;
	}

	private static float lastEdge, fromEdge;
	private static float lastGuard = 1;
	private static float fromGuard;

	/** 휘두르거나 꺼내는 중에도 직전 프레임에서 바로 넣기 시작한다. */
	static void startSwap(Item previous, boolean puttingAway, long now) {
		swapStart = now;
		stowing = puttingAway;
		lowering = previous instanceof BatItem;
		outgoing = lowering ? previous.getDefaultInstance() : ItemStack.EMPTY;
		fromGuard = lastGuard;
		fromEdge = lastEdge;
		System.arraycopy(LAST_POSE, 0, FROM, 0, FROM.length);
		System.arraycopy(VIEW, 0, FROM_VIEW, 0, VIEW.length);
	}

	private static float transition(float swap) {
		return 1 - smooth(swap / LOWER);
	}

	// 장착/해제는 SwapAnim이 처리한다. 여기서는 공격 중의 시점만 더한다.
	public static float[] cameraShake() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isUsingItem() || !mc.player.isAlive()) return null;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float t = BatSwing.motionPhase(partial), swap = swapTime();
		if (t == 0 && (!lowering || swap >= LOWER)) {
			java.util.Arrays.fill(VIEW, 0);
			return null;
		}
		float mirror = mc.player.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
		float weight = swapWeight(t, swap, stowing);
		var timing = mc.player.getMainHandItem().getItem() instanceof BatItem item ? item.timing : BatItem.Timing.WOOD;
		for (int i = 0; i < 3; i++) {
			float view = viewPose(timing, t, i + 1);
			// 맞은 순간 화면이 휘두르던 방향의 반대로 밀렸다가 느리게 돌아온다. 무거운 무기는 고개까지 눌린다.
			float hit = BatSwing.hitSeconds();
			if (hit >= 0) {
				float heft = BatSwing.heft(timing);
				float wave = ReloadAnim.impulse(hit, 4.5F - 2 * heft, 8 - 3 * heft);
				view -= contactSpeed(timing, i + 1, true) * (.3F + .5F * heft) * wave;
				if (i == 0) view += (.35F + 1.1F * heft) * wave;
			}
			VIEW[i] = (1 - weight) * view * (i == 0 ? 1 : mirror);
		}
		if (lowering && swap < LOWER) {
			for (int i = 0; i < 3; i++) VIEW[i] += FROM_VIEW[i] * transition(swap);
		}
		return VIEW;
	}

	private static float smooth(float value) {
		float u = Math.clamp(value, 0, 1);
		return u * u * (3 - 2 * u);
	}

	static float swapWeight(float swing, float swap, boolean stowing) {
		if (stowing) return 1;
		return swap >= READY ? 0 : 1 - smooth(swing / LIFT_TICKS);
	}

	private BatAnim() {}

	static boolean usesMeleePose(AvatarRenderState state) {
		return state.getMainHandItemStack().getItem() instanceof BatItem
				&& !state.isSpectator && !state.isFallFlying && !state.isVisuallySwimming
				&& state.swimAmount == 0 && !state.isUsingItem;
	}

	/** 내 캐릭터는 1인칭과 같은 시계, 다른 플레이어는 서버에서 받은 팔 휘두르기를 따른다. */
	private static float thirdPersonTime(AvatarRenderState state, BatItem.Timing timing) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && state.id == mc.player.getId()
				? BatSwing.motionPhase(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false))
				: BatSwing.animationTime(state.swingAnimation * timing.swingTicks, timing, false);
	}

	public static void orientHeldItem(AvatarRenderState state, HumanoidArm hand, PoseStack pose) {
		if (hand != state.mainArm || !usesMeleePose(state)) return;
		var timing = ((BatItem) state.getMainHandItemStack().getItem()).timing;
		boolean crowbar = timing == BatItem.Timing.CROWBAR;
		float mirror = hand == HumanoidArm.RIGHT ? 1 : -1;
		float t = thirdPersonTime(state, timing);
		var arms = TwoHandPose.forWeapon(timing);
		Quaternionf wrist = timing.oneHanded() ? BladeArmPose.wrist(state, t, mirror)
				: arms != null ? arms.wrist(t, mirror) : thirdPersonWrist(t, mirror, crowbar);
		pose.rotateAround(wrist,
				-mirror / 16, 10F / 16, -2F / 16);
	}

	static void thirdPerson(HumanoidModel<?> model, AvatarRenderState state) {
		boolean right = state.mainArm == HumanoidArm.RIGHT;
		float mirror = right ? 1 : -1;
		var arm = right ? model.rightArm : model.leftArm;
		var timing = ((BatItem) state.getMainHandItemStack().getItem()).timing;
		float t = thirdPersonTime(state, timing);

		boolean crowbar = timing == BatItem.Timing.CROWBAR;
		if (timing.oneHanded()) {
			BladeArmPose.thirdPerson(model, state, t, mirror);
			return;
		}
		var arms = TwoHandPose.forWeapon(timing);
		float yaw = .55F * model.head.yRot + (arms != null ? arms.bodyTurn(t, mirror)
				: crowbar ? CrowbarAnim.bodyTurn(t, mirror) : 0);
		Quaternionf local = arms != null ? arms.shoulder(t, mirror, model.head.xRot)
				: crowbar ? CrowbarAnim.shoulder(t, mirror, model.head.xRot) : shoulderRotation(t, mirror, model.head.xRot);
		Vector3f grip = arms != null ? supportGrip(local, mirror, arms.wrist(t, mirror), new Vector3f(0, 0, 5.8F * .65F))
				: supportGrip(local, mirror, crowbar, t);
		float forward = shoulderAdvance(grip.z);
		var support = right ? model.leftArm : model.rightArm;
		model.body.yRot = yaw;
		Vector3f pivot = new Vector3f(-mirror * 5, 0, -forward).rotateY(yaw);
		Vector3f other = new Vector3f(mirror * 5, 0, -forward).rotateY(yaw);
		arm.x = pivot.x;
		arm.z = pivot.z;
		support.x = other.x;
		support.z = other.z;

		Vector3f angles = new Quaternionf().rotationY(yaw).mul(local).getEulerAnglesZYX(new Vector3f());
		arm.xRot = angles.x;
		arm.yRot = angles.y;
		arm.zRot = angles.z;
		Vector3f goal = grip.rotateY(yaw).add(arm.x - support.x, arm.y - support.y, arm.z - support.z);
		support.xRot = (float) Math.atan2(-Math.hypot(goal.x, goal.z), goal.y);
		support.yRot = (float) Math.atan2(-goal.x, -goal.z);
		support.zRot = 0;
		support.yScale = goal.length() / 10.0F;
	}

	// ItemInHandLayer의 손 기준점은 팔 좌표에서 (±1, 10, -2).
	static Vector3f supportGrip(Quaternionf shoulder, float mirror, boolean crowbar, float tick) {
		float gap = 5.8F * .65F;
		float along = crowbar ? .8660254F : .5F; // 3인칭 모델의 손잡이 각도: 빠루 60도, 방망이 30도
		float forward = crowbar ? .5F : .8660254F;
		Vector3f offset = new Vector3f(0, -gap * along, gap * forward);
		return supportGrip(shoulder, mirror, thirdPersonWrist(tick, mirror, crowbar), offset);
	}

	static Vector3f supportGrip(Quaternionf shoulder, float mirror, Quaternionf wrist, Vector3f offset) {
		wrist.transform(offset);
		return shoulder.transform(offset.add(-mirror, 10, -2));
	}

	static float shoulderAdvance(float gripZ) {
		// 몸통 앞면(-2)과 손 사이에 소매 두께와 손잡이 끝이 들어갈 공간을 둔다.
		// 팔을 거둘 때 어깨가 갑자기 멈추지 않게 두 제한값 사이를 완만하게 잇는다.
		float delta = gripZ + 3.8F;
		return 1.8F + .5F * (delta + (float) Math.sqrt(delta * delta + .09F));
	}

	static Quaternionf shoulderRotation(float tick, float mirror, float pitch) {
		float rest = limitShoulder(-1.12F + (pitch < 0 ? .55F : .92F) * pitch);
		float lift = (float) Math.toRadians(sample(Math.min(tick, LOW_POINT), 5));
		float swing = limitShoulder(-2.14F - 1.03F * lift + .45F * pitch);
		// 1인칭의 손목 반동을 어깨에 적용하면 대기 각도를 지나 다시 내려온다.
		// 최저점부터 시선에 맞는 대기 각도까지 한 방향으로 복귀한다.
		return new Quaternionf().rotationX(Mth.lerp(shoulderGuard(tick), swing, rest)).rotateZ(-mirror * .59F);
	}

	private static float shoulderGuard(float tick) {
		return tick < LOW_POINT ? guardWeight(tick)
				: smooth((tick - LOW_POINT) / (BatItem.Timing.WOOD.swingTicks - LOW_POINT));
	}

	static Quaternionf raisedGuard(float mirror) {
		float rad = (float) (Math.PI / 180);
		return new Quaternionf().rotationZ(-mirror * 11 * rad).rotateX(-168 * rad);
	}

	static Quaternionf thirdPersonWrist(float tick, float mirror, boolean crowbar) {
		if (crowbar) return CrowbarAnim.wrist(tick, mirror);
		float weight = shoulderGuard(tick);
		if (weight == 0) return new Quaternionf();
		// 방망이는 봉 축만 맞춰 나뭇결이나 장식이 손 안에서 비틀리지 않게 한다.
		Vector3f target = raisedGuard(mirror).transformPositiveY(new Vector3f());
		shoulderRotation(0, mirror, 0).transformInverse(target);
		Quaternionf correction = new Quaternionf().rotationTo(0, .5F, -.8660254F, target.x, target.y, target.z);
		return new Quaternionf().slerp(correction, weight);
	}

	private static float limitShoulder(float angle) {
		if (angle > -1.05F) return -1.05F + .48F * (float) Math.tanh((angle + 1.05F) / .48F);
		return Math.max(angle, -2.96F);
	}

	/** 키 사이 속도가 이어지게 보간한다. 준비와 복귀 끝은 정지 상태다. */
	static float sample(float tick, int channel) {
		return sample(KEYS, tick, channel);
	}

	static float sample(float[][] keys, float tick, int channel) {
		int i = 0;
		while (i < keys.length - 2 && keys[i + 1][0] < tick) i++;
		float[] a = keys[i], b = keys[i + 1];
		float dt = b[0] - a[0];
		float t = Math.clamp((tick - a[0]) / dt, 0, 1);
		float v0 = i == 0 ? 0 : (b[channel] - keys[i - 1][channel]) / (b[0] - keys[i - 1][0]);
		float v1 = i + 2 == keys.length ? 0 : (keys[i + 2][channel] - a[channel]) / (keys[i + 2][0] - a[0]);
		return Mth.lerp(t * t * (3 - 2 * t), a[channel], b[channel]) + dt * t * (1 - t) * ((1 - t) * v0 - t * v1);
	}

	// 꺼낼 때는 각 무기의 대기 자세로, 넣을 때는 직전 프레임부터 방망이의 궤적으로 이어 간다.
	static float swapChannel(float swap, boolean stowing, int channel, float ready) {
		if (!puttingAway(swap, stowing)) return drawPose(swap, channel, ready);
		float change = sample(STOW, swap, channel);
		if (lowering && swap < LOWER) change += (FROM[channel] - STOW[0][channel]) * transition(swap);
		return change;
	}

	static Quaternionf gripAxis(Quaternionf rotation) {
		return new Quaternionf().rotationTo(new Vector3f(0, 1, 0), rotation.transformPositiveY(new Vector3f()));
	}

	private static float weaponPose(BatItem.Timing timing, float t, int channel) {
		return switch (timing) {
			case KNIFE -> KnifeAnim.pose(t, channel, BatSwing.backhand());
			case MACHETE -> MacheteAnim.pose(t, channel, BatSwing.backhand());
			case FIELD_SHOVEL -> ShovelAnim.pose(t, channel);
			case STEEL_PIPE -> PipeAnim.pose(t, channel);
			case FIRE_AXE -> FireAxeAnim.pose(t, channel);
			case SLEDGEHAMMER -> HammerAnim.pose(t, channel);
			case KATANA -> KatanaAnim.pose(t, channel);
			case CROWBAR -> CrowbarAnim.pose(t, channel);
			default -> sample(t, channel);
		};
	}

	public static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState model, float partial, BatItem.Timing timing) {
		boolean crowbar = timing == BatItem.Timing.CROWBAR;
		boolean knife = timing == BatItem.Timing.KNIFE;
		boolean oneHanded = timing.oneHanded();
		boolean shovel = timing == BatItem.Timing.FIELD_SHOVEL;
		boolean axe = timing == BatItem.Timing.FIRE_AXE;
		boolean hammer = timing == BatItem.Timing.SLEDGEHAMMER;
		boolean katana = timing == BatItem.Timing.KATANA;
		float t = BatSwing.motionPhase(partial);
		float mirror = avatar.mainArm == HumanoidArm.LEFT ? -1 : 1;
		float swap = swapTime();
		float blend = swapWeight(t, swap, stowing);
		for (int i = 1; i <= 6; i++) {
			float swing = weaponPose(timing, t, i);
			LAST_POSE[i] = blend == 0 ? swing : Mth.lerp(blend, swing,
					swapChannel(swap, stowing, i, weaponPose(timing, 0, i)));
		}
		if (oneHanded || katana || hammer || axe || shovel) {
			float edge = weaponPose(timing, 0, 7);
			if (puttingAway(swap, stowing)) edge = Mth.lerp(transition(swap), edge, fromEdge);
			lastEdge = Mth.lerp(blend, weaponPose(timing, t, 7), edge);
		}
		if (shovel && blend == 0) lastEdge = ShovelAnim.alignStrike(t, LAST_POSE, lastEdge);
		if (axe && blend == 0) lastEdge = FireAxeAnim.alignStrike(t, LAST_POSE, lastEdge);
		// 충격과 여운은 그리는 자세에만 더한다 (전환이 이어받는 자세에는 남기지 않는다).
		kick(timing, blend);
		float x = LAST_POSE[1] + KICK[1], y = LAST_POSE[2] + KICK[2], z = LAST_POSE[3] + KICK[3];
		pose.pushPose();
		pose.translate(mirror * x, y, z);
		float radians = (float) (Math.PI / 180);
		Quaternionf rotation = new Quaternionf().rotationYXZ(mirror * (LAST_POSE[4] + KICK[4]) * radians,
				(LAST_POSE[5] + KICK[5]) * radians, mirror * (LAST_POSE[6] + KICK[6]) * radians);
		float rest = switch (timing) {
			case FIELD_SHOVEL -> ShovelAnim.guardWeight(t);
			case STEEL_PIPE -> 0;
			case FIRE_AXE -> FireAxeAnim.guardWeight(t);
			case SLEDGEHAMMER -> HammerAnim.guardWeight(t);
			case KATANA -> KatanaAnim.guardWeight(t);
			case CROWBAR -> CrowbarAnim.guardWeight(t);
			default -> guardWeight(t);
		};
		float guard = Mth.lerp(blend, rest, lowering ? Mth.lerp(transition(swap), 1, fromGuard) : 1);
		lastGuard = guard;
		// 손잡이가 화면 밑으로 내려가면 팔꿈치가 위로 딸려 올라오지 않게 손목을 푼다.
		float relax = blend * smooth((-.30F - y) / .16F);
		relax *= puttingAway(swap, stowing) ? smooth(swap / .55F) : 0;
		// 화면에 손이 보이기 전에 두 손으로 손잡이를 잡는다.
		float release = blend * supportRelease(swap, stowing);
		float phase = t - timing.contactTick;
		float turn = (crowbar || axe || shovel || katana || (oneHanded && (!knife || BatSwing.backhand()))) ? (1 - blend) * smooth(1 + phase / 1.7F) * smooth(1 - phase / .78F) : 0;
		if (oneHanded) {
			if (!avatar.isInvisible) {
				// 대기할 때는 팔을 화면 아래로 모으고, 베기 시작하면 팔꿈치를 바깥으로 연다.
				float tucked = Mth.lerp(blend, smooth(Math.max(1 - t / 2.5F, (t - timing.swingTicks + 4) / 4)), 1);
				// 주손은 대기 자세의 기울기를 공유하고, 베기 중에는 타격 회전으로 넘어간다.
				float roll = knife ? 0 : mirror * LAST_POSE[6] * radians * tucked;
				hand(pose, collector, light, avatar, avatar.mainArm, rotation, 0, mirror * x, y, z, 0, 0, 0, timing, tucked, turn, roll);
			}
		} else if (!avatar.isInvisible) {
			float spacing = Mth.lerp(guard, GRIP, katana ? .078F : .061F) * HAND_SCALE;
			// 갈고리의 방향만 바뀔 때 양팔이 손잡이 주위를 따라 돌지 않도록 한다.
			Quaternionf grip = (crowbar || katana) ? gripAxis(rotation) : rotation;
			hand(pose, collector, light, avatar, avatar.mainArm, grip, spacing, mirror * x, y, z, guard, relax, 0, timing, 0, turn, 0);
			hand(pose, collector, light, avatar, avatar.mainArm.getOpposite(), grip, -spacing, mirror * x, y, z, guard, relax, release, timing, 0, turn, 0);
		}
		if (oneHanded || katana || hammer || axe || shovel) {
			rotation.rotateY(mirror * lastEdge * radians + (mirror < 0 ? (float) Math.PI : 0));
		} else if (crowbar) {
			// 손잡이와 양팔은 그대로 두고 갈고리만 정면으로 돌린다.
			rotation.rotateY(CrowbarAnim.hookTurn(guard, mirror));
		}
		pose.rotate(rotation);
		model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	static float supportRelease(float swap, boolean stowing) {
		if (puttingAway(swap, stowing)) return smooth(swap / (LOWER * .725F));
		return 1 - smooth(drawProgress(swap) / .5F);
	}

	static float guardWeight(float tick) {
		float t = Math.clamp(Math.max(1 - tick / LIFT_TICKS,
				(tick - RECOVERY_START) / (BatItem.Timing.WOOD.swingTicks - RECOVERY_START)), 0, 1);
		return t * t * (3 - 2 * t);
	}

	record ArmPose(float yaw, float pitch, float length) {}

	static ArmPose armPose(float x, float y, float z, float gripY, float side, boolean main, boolean lateralSwing, float tucked) {
		float overhead = Math.clamp((gripY + .08F) / .57F, 0, 1);
		float dx = side * Mth.lerp(tucked, .46F + .24F * overhead, .25F) - x;
		float dz = -.04F - z;
		float dy = Mth.lerp(overhead, main ? .27F + .10F * tucked : .47F, -.28F) + y;
		if (lateralSwing) {
			// 빠루를 옆으로 당길 때 보조 팔꿈치는 낮게 유지하고 손잡이 쪽으로 모은다.
			float follow = smooth((-side * x - .08F) / .51F);
			dx = side * (.365F - .42F * follow) - x;
			dy = .52F + y;
			dz = -.095F - z;
		}
		return new ArmPose((float) Math.atan2(dx, dz), (float) Math.atan2(dy, Math.hypot(dx, dz)),
				(float) Math.sqrt(dx * dx + dy * dy + dz * dz));
	}

	static float guardYawDegrees(boolean main) {
		return main ? 14 : 60;
	}

	private static void hand(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			HumanoidArm arm, Quaternionf rotation, float spacing, float x, float y, float z, float guard, float relax, float release, BatItem.Timing timing, float tucked, float turn, float gripRoll) {
		boolean main = arm == avatar.mainArm;
		float side = arm == HumanoidArm.RIGHT ? 1 : -1;
		boolean katana = timing == BatItem.Timing.KATANA;
		// 카타나는 양손 간격과 좌우 오프셋 모두 손잡이 좌표계에서 회전시킨다.
		Vector3f offset = katana
				? rotation.transform(new Vector3f(side * .032F * HAND_SCALE * guard, spacing, 0))
				: rotation.transform(new Vector3f(0, spacing, 0)).add(side * .043F * HAND_SCALE * guard, 0, 0);
		offset.add(side * .14F * release, -.16F * release, .045F * release);
		boolean lateralSwing = !main && (katana || timing == BatItem.Timing.CROWBAR || timing == BatItem.Timing.FIRE_AXE
				|| timing == BatItem.Timing.FIELD_SHOVEL);
		ArmPose armPose = armPose(x + offset.x, y + offset.y, z + offset.z, y, side, main, lateralSwing, tucked);
		Quaternionf wrist = new Quaternionf().rotationYXZ(armPose.yaw(), armPose.pitch(), gripRoll);
		if (guard > 0) {
			// 양팔 전체가 검의 기울기를 따르되, 팔꿈치는 손잡이 축을 중심으로 서로 벌린다.
			float yaw = switch (timing) {
				case KATANA -> KatanaAnim.armYaw(main);
				// 대기 중 보조 팔이 화면 하단의 중앙 쪽으로 빠지게 한다.
				case FIELD_SHOVEL -> (float) Math.toRadians(main ? guardYawDegrees(true) : 48);
				default -> (float) Math.toRadians(guardYawDegrees(main));
			};
			Quaternionf gripRotation = new Quaternionf(rotation);
			if (relax > 0) gripRotation.slerp(new Quaternionf(), relax);
			wrist.slerp(gripRotation.rotateY(side * yaw), guard);
		}
		if (turn > 0) {
			// 팔꿈치 방향은 유지하고 손잡이를 팔의 단면에 투영해 손목을 돌린다.
			Vector3f axis = wrist.transformInverse(rotation.transformPositiveY(new Vector3f()));
			float roll = (float) Math.atan2(-axis.x, Math.max(0, axis.y));
			wrist.rotateZ(roll * turn * smooth(Math.abs(axis.x) / .2F));
		}
		float length = armPose.length();
		// 보조 팔이 옆으로 벌어질 때는 손 중앙부터 어깨까지의 길이로 계산한다.
		float guardScale = switch (timing) {
			case FIELD_SHOVEL -> Math.max(1.38F, length / (.70F * HAND_SCALE * (main ? 12 : 10) / 16));
			case SLEDGEHAMMER, FIRE_AXE -> Math.max(1.38F, length / (.70F * HAND_SCALE * 12 / 16));
			default -> 1.38F;
		};
		float scale = Mth.lerp(guard, Math.max(1, (length + .104F * HAND_SCALE) / (.83F * HAND_SCALE * 12 / 16)), guardScale);
		pose.pushPose();
		pose.translate(offset.x, offset.y, offset.z);
		pose.rotate(wrist);
		// 손의 중심을 유지한 채 소매 길이만 맞춘다.
		pose.scale(1, 1, scale);
		AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
		GunRefs.Hand grip = new GunRefs.Hand(new Vector3f(), new Vector3f(), HAND_SCALE * Mth.lerp(guard, .83F, .70F));
		GunHandRenderer.submitArm(pose, collector, light, renderer, avatar.skin.body().texturePath(), avatar, arm, grip);
		pose.popPose();
	}
}
