package com.ballistic.client.render;

import java.util.HashMap;
import java.util.Map;

import com.ballistic.client.AimState;
import com.ballistic.client.AmmoState;
import com.ballistic.gun.PosePayload;
import com.ballistic.gun.ReloadTiming;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

/**
 * 총을 든 플레이어의 3인칭 자세와 모션 (자기 자신의 3인칭 시점과 다른 플레이어 모두).
 * 총은 주 손에 붙어 팔이 향하는 쪽을 가리키므로, 팔의 각도가 곧 총구의 방향이다.
 * <ul>
 * <li>평소: 두 팔로 총을 앞으로 들고 시선을 따라 겨눈다 (총구가 조금 낮다). 받치는 쪽 어깨가 앞으로 나온다.</li>
 * <li>정조준: 총을 눈높이로 올리고 몸을 더 튼다.</li>
 * <li>달리기: 총구를 반대 손 쪽 아래로 숙여 몸 앞에 가로질러 든다.</li>
 * <li>재장전: 받치는 손이 탄창으로 가서 뽑아 내리고, 새 탄창을 올려 꽂고 친다. 빈 총이면 노리쇠 멈치를 친다.</li>
 * <li>사격: 발마다 두 팔이 뒤로 밀리며 총구가 튄다.</li>
 * <li>꺼내기: 내려 둔 팔에서 총을 든 자세로 올라온다.</li>
 * </ul>
 * 자기 자신은 화면의 상태를 그대로 쓰고, 다른 플레이어는 서버가 알려 준 것(정조준, 재장전 시작, 사격)을 쓴다.
 */
public final class ThirdPersonPose {
	/** 자세 {주 팔 올림, 주 팔 안쪽 틀기, 받치는 팔 올림, 받치는 팔 안쪽 틀기 (라디안), 시선 따라가기 (0~1), 몸 틀기 (라디안)}. */
	private static final float[] HIP = {-1.40F, 0.28F, -1.34F, 0.52F, 1.0F, 0.26F};
	private static final float[] AIM = {-1.57F, 0.12F, -1.50F, 0.62F, 1.0F, 0.40F};
	private static final float[] SPRINT = {-0.85F, 0.78F, -0.98F, 0.30F, 0.15F, 0.10F};
	/** 재장전 중 주 팔: 총구를 조금 들고 안쪽으로 당겨 탄창 쪽이 받치는 손에 가깝게 한다. */
	private static final float RELOAD_MAIN_RAISE = -0.14F;
	private static final float RELOAD_MAIN_INWARD = 0.14F;

	/** 받치는 팔이 재장전 중에 가는 곳 {올림, 안쪽 틀기}. */
	private static final float[] ON_MAG = {-1.02F, 0.44F};
	private static final float[] AT_BELT = {-0.22F, 0.08F};
	private static final float[] MAG_TAP = {-1.12F, 0.44F};
	private static final float[] ON_CATCH = {-1.30F, 0.62F};

	private static final float AIM_RATE = 12.0F;
	private static final float SPRINT_RATE = 7.0F;
	/** 쏜 뒤 이 시간(초) 동안은 달리기 자세로 가지 않는다. */
	private static final float SPRINT_AFTER_SHOT = 0.30F;
	private static final float DRAW_SECONDS = 0.38F;
	/** 사격 반동: 총구 들림(라디안), 팔이 뒤로 밀림(px), 잦아드는 시간(초). */
	private static final float RECOIL_RAISE = 0.045F;
	private static final float RECOIL_BACK = 1.0F;
	private static final float RECOIL_DECAY = 0.055F;

	private static final long LONG_AGO = Long.MIN_VALUE / 2;

	private static final class Info {
		boolean aiming;
		long reloadStart = LONG_AGO;
		long reloadNanos = 1L;
		boolean reloadFromEmpty;
		long lastShot = LONG_AGO;
		Item item;
		long switched = LONG_AGO;
		float aim;
		float sprint;
		long updated = LONG_AGO;
	}

	private static final Map<Integer, Info> INFOS = new HashMap<>();

	private ThirdPersonPose() {
	}

	private static Info info(int entityId) {
		if (INFOS.size() > 512) {
			INFOS.clear();
		}
		return INFOS.computeIfAbsent(entityId, id -> new Info());
	}

	/** 누군가(자기 자신 포함) 한 발 쐈다. */
	public static void onShot(int entityId) {
		info(entityId).lastShot = System.nanoTime();
	}

	/** 서버가 알려 준 다른 플레이어의 상태. */
	public static void onPose(PosePayload payload) {
		if (payload.kind()==PosePayload.THROW) {
			ThrowAnim.remote(payload);
			return;
		}
		Info info = info(payload.entityId());
		if (payload.kind() == PosePayload.AIM) {
			info.aiming = payload.value() != 0;
		} else if (payload.kind() == PosePayload.RELOAD) {
			info.reloadStart = System.nanoTime();
			info.reloadNanos = Math.max(1, payload.value() / 2) * 50_000_000L;
			info.reloadFromEmpty = (payload.value() & 1) != 0;
		}
	}

	static float scopeAlignment(int id) {
		Info info = INFOS.get(id);
		if (info == null || !info.aiming || info.item == null) return 0;
		long now = System.nanoTime();
		if (now-info.reloadStart < info.reloadNanos || now-info.switched < DRAW_SECONDS*1e9) return 0;
		return smooth(Math.max(0,(info.aim-.55f)/.45f));
	}

	public static void apply(HumanoidModel<?> model, AvatarRenderState state) {
		if (ThrowAnim.thirdPerson(model,state)) return;
		if (MedicalAnim.thirdPerson(model, state)) return;
		if (BatAnim.usesMeleePose(state)) {
			BatAnim.thirdPerson(model, state);
			return;
		}
		if (state.isSpectator || state.isFallFlying || state.isVisuallySwimming || state.swimAmount > 0.0F || state.isUsingItem
				|| GunRefs.get(state.getMainHandItemStack()).isEmpty()) {
			Info known = INFOS.get(state.id);
			if (known != null) {
				// 총을 들고 있지 않다는 것을 기억해 둔다 (다시 들면 꺼내는 모션을 한다)
				known.item = null;
				known.updated = System.nanoTime();
			}
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Entity entity = minecraft.level == null ? null : minecraft.level.getEntity(state.id);
		Player player = entity instanceof Player p ? p : null;
		boolean local = player != null && player == minecraft.player;
		Info info = info(state.id);
		long now = System.nanoTime();

		// 손에 든 총이 바뀌었으면 꺼내는 중이다 (처음 보는 사람은 이미 들고 있던 것으로 본다)
		Item item = state.getMainHandItemStack().getItem();
		if (item != info.item) {
			if (info.updated != LONG_AGO && now - info.updated < 1_000_000_000L) {
				info.switched = now;
			}
			info.item = item;
			info.reloadStart = LONG_AGO;
		}

		boolean aiming = local ? AimState.isAiming() : info.aiming;
		float reload;
		boolean fromEmpty;
		if (local) {
			reload = AmmoState.reloadProgress();
			fromEmpty = AmmoState.reloadFromEmpty();
		} else {
			float progress = (now - info.reloadStart) / (float) info.reloadNanos;
			reload = progress >= 0.0F && progress < 1.0F ? progress : -1.0F;
			fromEmpty = info.reloadFromEmpty;
		}
		float sinceShot = (now - info.lastShot) / 1.0E9F;
		boolean sprinting = player != null && player.isSprinting() && !player.isCrouching() && !player.getAbilities().flying && !aiming && reload < 0.0F && sinceShot > SPRINT_AFTER_SHOT;

		float dt = info.updated == LONG_AGO ? 1.0F : Math.clamp((now - info.updated) / 1.0E9F, 0.0F, 0.25F);
		info.updated = now;
		info.aim += ((aiming ? 1.0F : 0.0F) - info.aim) * (1.0F - (float) Math.exp(-dt * AIM_RATE));
		info.sprint += ((sprinting ? 1.0F : 0.0F) - info.sprint) * (1.0F - (float) Math.exp(-dt * SPRINT_RATE));

		// ---- 자세 섞기: 평소 → 정조준 → 달리기
		float[] pose = new float[6];
		float aim = smooth(info.aim);
		float sprint = smooth(info.sprint);
		for (int i = 0; i < 6; i++) {
			float held = Mth.lerp(aim, HIP[i], AIM[i]);
			pose[i] = Mth.lerp(sprint, held, SPRINT[i]);
		}
		float mainRaise = pose[0];
		float mainInward = pose[1];
		float offRaise = pose[2];
		float offInward = pose[3];

		// ---- 재장전: 받치는 손이 탄창을 갈아 끼운다
		if (reload >= 0.0F) {
			float busy = smooth(reload / 0.10F) * (1.0F - smooth((reload - 0.90F) / 0.10F));
			mainRaise += RELOAD_MAIN_RAISE * busy;
			mainInward += RELOAD_MAIN_INWARD * busy;
			float[] support = {offRaise, offInward};
			float[] hand = reloadHand(reload, fromEmpty, support);
			offRaise = hand[0];
			offInward = hand[1];
		}

		// ---- 달릴 때 발걸음에 맞춰 총이 흔들린다
		float stride = Mth.cos(state.walkAnimationPos * 0.6662F) * Math.min(state.walkAnimationSpeed, 1.0F) * sprint;
		mainRaise += stride * 0.09F;
		offRaise += stride * 0.09F;
		mainInward += stride * 0.05F;
		// 숨쉬기
		float breath = Mth.sin(state.ageInTicks * 0.067F) * 0.012F;
		mainRaise += breath;
		offRaise += breath;

		// ---- 사격 반동
		float recoil = sinceShot >= 0.0F && sinceShot < 0.5F ? (float) Math.exp(-sinceShot / RECOIL_DECAY) : 0.0F;
		mainRaise -= RECOIL_RAISE * recoil;
		offRaise -= RECOIL_RAISE * 0.8F * recoil;

		// ---- 모델에 적용 (꺼내는 중이면 바닐라의 내린 팔에서 섞어 올린다)
		float draw = smooth((now - info.switched) / (DRAW_SECONDS * 1.0E9F));
		boolean rightHanded = state.mainArm == HumanoidArm.RIGHT;
		float side = rightHanded ? 1.0F : -1.0F;
		ModelPart main = rightHanded ? model.rightArm : model.leftArm;
		ModelPart off = rightHanded ? model.leftArm : model.rightArm;
		float headPitch = model.head.xRot * pose[4];
		float headYaw = model.head.yRot;
		float bodyYaw = side * pose[5] * draw;

		setArm(main, mainRaise + headPitch, -side * mainInward + headYaw, draw);
		setArm(off, offRaise + headPitch, side * offInward + headYaw, draw);

		// 받치는 쪽 어깨가 앞으로 나오게 몸을 튼다 (바닐라가 팔을 휘두를 때 몸을 트는 것과 같은 방식)
		model.body.yRot += bodyYaw;
		float scale = state.ageScale;
		float back = RECOIL_BACK * recoil * draw;
		model.rightArm.z = Mth.sin(model.body.yRot) * 5.0F * scale + back;
		model.rightArm.x = -Mth.cos(model.body.yRot) * 5.0F * scale;
		model.leftArm.z = -Mth.sin(model.body.yRot) * 5.0F * scale + back;
		model.leftArm.x = Mth.cos(model.body.yRot) * 5.0F * scale;
		// 앉으면 몸통이 앞으로 숙는다 (윗끝을 축으로). 그 상태에서 몸을 틀면 몸통 아랫끝(골반)이 옆으로 돌아 나가는데,
		// 다리는 제자리에 있어서 몸통과 다리가 떨어져 보인다. 다리도 같은 축으로 돌려 골반 밑에 붙인다
		// (서 있을 때는 몸통이 곧아서 아랫끝이 제자리에서 돌 뿐이라 필요 없다)
		if (state.isCrouching && bodyYaw != 0.0F) {
			hip(model.rightLeg, bodyYaw);
			hip(model.leftLeg, bodyYaw);
		}
	}

	/** 다리의 붙는 자리를 몸통의 축 둘레로 돌리고, 다리도 같은 쪽을 보게 한다. */
	private static void hip(ModelPart leg, float yaw) {
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		float x = leg.x;
		float z = leg.z;
		leg.x = x * cos + z * sin;
		leg.z = -x * sin + z * cos;
		leg.yRot += yaw;
	}

	private static void setArm(ModelPart arm, float xRot, float yRot, float blend) {
		arm.xRot = Mth.lerp(blend, arm.xRot, xRot);
		arm.yRot = Mth.lerp(blend, arm.yRot, yRot);
		arm.zRot = Mth.lerp(blend, arm.zRot, 0.0F);
	}

	/** 재장전 진행도에서 받치는 팔의 {올림, 안쪽 틀기}. 시점은 1인칭 모션·소리와 같은 값(ReloadTiming)을 쓴다. */
	private static float[] reloadHand(float progress, boolean fromEmpty, float[] support) {
		float out = ReloadTiming.MAG_OUT;
		float in = ReloadTiming.MAG_IN;
		float tap = ReloadTiming.MAG_TAP;
		float release = ReloadTiming.BOLT_RELEASE;
		if (progress < out) {
			return mix(support, ON_MAG, progress / (out - 0.03F));
		}
		if (progress < out + 0.16F) {
			return mix(ON_MAG, AT_BELT, (progress - out) / 0.16F);
		}
		if (progress < in - 0.13F) {
			return AT_BELT;
		}
		if (progress < in) {
			return mix(AT_BELT, ON_MAG, (progress - (in - 0.13F)) / 0.13F);
		}
		if (progress < tap) {
			return mix(ON_MAG, MAG_TAP, (progress - in) / (tap - in));
		}
		if (!fromEmpty) {
			return mix(MAG_TAP, support, (progress - tap - 0.04F) / 0.20F);
		}
		if (progress < release) {
			return mix(MAG_TAP, ON_CATCH, (progress - tap) / (release - tap));
		}
		return mix(ON_CATCH, support, (progress - release - 0.03F) / 0.14F);
	}

	private static float[] mix(float[] from, float[] to, float amount) {
		float t = smooth(amount);
		return new float[] {Mth.lerp(t, from[0], to[0]), Mth.lerp(t, from[1], to[1])};
	}

	private static float smooth(float value) {
		float t = Math.clamp(value, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}
}
