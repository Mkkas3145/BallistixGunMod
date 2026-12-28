package com.ballistic.client.render;

import com.ballistic.item.BandageItem;
import com.ballistic.item.DrinkItem;
import com.ballistic.item.FoodItem;
import com.ballistic.item.ModItems;
import com.ballistic.item.MedicalSupplyItem;
import com.ballistic.item.PillItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.ballistic.client.render.ReloadAnim.Ease;
import com.ballistic.client.render.ReloadAnim.Key;
import com.ballistic.client.render.ReloadAnim.Track;

import static com.ballistic.client.render.ReloadAnim.key;

public final class MedicalAnim {
	private MedicalAnim() {}

	/*
	 * ---- 처치 동작의 무게와 충격. 총기 재장전(ReloadAnim)과 같은 방식이다:
	 *  - 손과 물품 전체가 "자세" 키프레임을 스프링으로 따라간다. 살짝 늦게 따라오고 멈출 때 지나쳤다 돌아와서,
	 *    당기고 누르고 닫는 힘이 팔 전체에 실린 것처럼 보인다 (ReloadAnim 의 GUN_* 트랙과 follow).
	 *  - 걸쇠가 풀리고 끈이 조여지고 바늘이 들어가는 순간마다 짧게 튀고 잦아드는 충격이 더해진다 (소리 시점과 같다).
	 *  - 손으로 다루는 동안에는 미세한 잔떨림이 있다.
	 *  - 화면은 그 움직임과 충격을 두 번 걸러서 둥글게 따라간다.
	 * 모든 값은 사용 손이 오른손일 때 기준이다 (왼손이면 좌우를 뒤집는다).
	 */
	/** rig = 자세 {x, y, z (블록), 피치(먼 쪽이 위로 +), 요(먼 쪽이 왼쪽으로 +), 롤(오른쪽이 위로 +) (도)}, 시각은 사용 틱.
	 *  hits = 사건별 충격 {틱, 피치, 요, 롤 (도), 뒤로 밀림 (블록), 출렁이는 빠르기 (Hz), 잦아드는 빠르기}. */
	record Feel(Track rig, Track busy, float[][] hits, float pace) {
		static Feel of(int ticks, float[][] hits, Key... rig) {
			return new Feel(new Track(rig), new Track(key(0, 0), key(8, 1), key(ticks - 10, 1), key(ticks, 0)), hits, 1);
		}

		/** 시간표를 만든 길이와 실제 사용 시간이 다른 물품: 시간표를 pace 배로 빠르게 읽는다. */
		Feel paced(float pace) {
			return new Feel(rig, busy, hits, pace);
		}
	}

	static Key rig(float tick, Ease ease, float x, float y, float z, float pitch, float yaw, float roll) {
		return key(tick, ease, x, y, z, pitch, yaw, roll);
	}

	static Key rig(float tick, Ease ease, float[] pose) {
		return key(tick, ease, pose);
	}

	/** 기본 자세로 돌아온다. */
	static Key rig(float tick, Ease ease) {
		return key(tick, ease, 0, 0, 0, 0, 0, 0);
	}

	static Key rig(float tick) {
		return rig(tick, Ease.SMOOTH);
	}

	/** 처치를 시작하며 손을 들어 올릴 때 살짝 지나치는 자세. 모든 처치가 같은 동작으로 시작한다. */
	static Key raise(float tick) {
		return rig(tick, Ease.OUT, 0, .012F, .008F, 1.4F, -.8F, -1.2F);
	}

	private static final float STIFFNESS = 420, DAMPING = 19;
	/** 잔떨림 {피치, 요, 롤 (도), 위치 (블록)}: 손 / 화면. */
	private static final float[] HAND_IDLE = {.42F, .36F, .5F, .0022F};
	private static final float[] VIEW_IDLE = {.07F, .05F, .09F, 0};
	/** 화면이 받는 충격은 손과 반대로, 더 느리고 약하게 출렁인다. */
	private static final float VIEW_HIT = -.5F, VIEW_RATE = .45F;
	/** 화면이 자세의 회전을 따라가는 비율 {피치, 요, 롤}. 누르면 고개가 숙고, 당기면 그쪽으로 끌린다. */
	private static final float[] VIEW_FOLLOW = {-.25F, .2F, .15F};
	private static final float VIEW_SMOOTH_RATE = 16;
	/** 자세가 회전하는 중심: 두 손이 일하는 자리. */
	private static final float PIVOT_Y = -.2F, PIVOT_Z = -.62F;
	private static final float[] SHAKE = new float[6];

	private static Feel feel(Motion m) {
		if (m.item instanceof DrinkItem drink) return DrinkAnim.feel(drink.kind);
		if (m.item instanceof FoodItem food) return FoodAnim.feel(food.kind);
		if (m.item instanceof MedicalSupplyItem supply && !supply.kind.injection()) return SupplyAnim.feel(supply.kind);
		if (m.item == ModItems.TRANSFUSION_KIT || m.item instanceof MedicalSupplyItem) return TransfusionAnim.FEEL;
		if (m.item == ModItems.TOURNIQUET) return TourniquetAnim.FEEL;
		return m.item instanceof PillItem ? PainkillerAnim.FEEL : BandageAnim.FEEL;
	}

	/** out = {피치, 요, 롤 (도), x, y, z (블록)}. */
	private static void shake(Motion m, Feel feel, boolean view, float[] out) {
		float seconds = m.tick / 20;
		float busy = feel.busy().sample(m.tick * feel.pace());
		float[] idle = view ? VIEW_IDLE : HAND_IDLE;
		out[0] = ReloadAnim.noise(seconds, 0) * idle[0] * busy;
		out[1] = ReloadAnim.noise(seconds, 1.7F) * idle[1] * busy;
		out[2] = ReloadAnim.noise(seconds, 3.1F) * idle[2] * busy;
		out[3] = ReloadAnim.noise(seconds, 5.3F) * idle[3] * busy;
		out[4] = ReloadAnim.noise(seconds, 7.9F) * idle[3] * busy;
		out[5] = 0;
		float gain = view ? VIEW_HIT : 1, rate = view ? VIEW_RATE : 1;
		for (float[] hit : feel.hits()) {
			float value = gain * ReloadAnim.impulse((m.tick - hit[0] / feel.pace()) / 20, hit[5] * rate, hit[6] * rate);
			out[0] += hit[1] * value;
			out[1] += hit[2] * value;
			out[2] += hit[3] * value;
			out[5] += hit[4] * value;
		}
		for (int i = 0; i < 6; i++) out[i] *= m.weight;
	}

	public static boolean isMedical(Item item) {
		// 음료도 같은 틀을 쓴다: 한 번 눌러 시작하고, 취소하면 손이 대기 자세로 돌아간다.
		return item instanceof com.ballistic.item.TransfusionItem || item instanceof MedicalSupplyItem
				|| item instanceof BandageItem || item instanceof PillItem || item instanceof DrinkItem
				|| item instanceof FoodItem;
	}

	// 취소하면 마지막 사용 프레임을 고정하고 양팔과 카메라만 대기 자세로 복귀시킨다.
	static final class Motion {
		private static final float RETURN = 5;
		InteractionHand hand;
		Item item;
		float tick, weight;
		private float lastUse, previous = -1, resume;
		private boolean returning;
		private final float[] rigTarget = new float[6], rigPosition = new float[6], rigVelocity = new float[6];
		private final float[] viewShake = new float[6], viewStage = new float[3], view = new float[3], viewOut = new float[3];
		private long rigNanos, viewNanos;

		/** 자세 스프링을 지금 시각까지 진행시킨다. 한 프레임에 여러 번 불려도 된다. */
		float[] rig(Feel feel) {
			long now = System.nanoTime();
			float dt = rigNanos == 0 ? 0 : Math.clamp((now - rigNanos) / 1.0E9F, 0, .1F);
			rigNanos = now;
			feel.rig().sample(tick * feel.pace(), rigTarget);
			for (float remaining = dt; remaining > 0; remaining -= 1 / 240F) {
				float step = Math.min(remaining, 1 / 240F);
				for (int i = 0; i < 6; i++) {
					rigVelocity[i] += ((rigTarget[i] * weight - rigPosition[i]) * STIFFNESS - rigVelocity[i] * DAMPING) * step;
					rigPosition[i] += rigVelocity[i] * step;
				}
			}
			return rigPosition;
		}

		/** 취소로 동작이 사라지는 순간에 남은 출렁임이 끊기지 않게 한다. */
		float fade() {
			return Math.min(1, weight * 3);
		}

		float[] view(float[] base, Feel feel) {
			float[] pose = rig(feel);
			long now = System.nanoTime();
			float dt = viewNanos == 0 ? 0 : Math.clamp((now - viewNanos) / 1.0E9F, 0, .1F);
			viewNanos = now;
			shake(this, feel, true, viewShake);
			float blend = 1 - (float) Math.exp(-dt * VIEW_SMOOTH_RATE);
			for (int i = 0; i < 3; i++) {
				float target = base[i] + viewShake[i] + pose[3 + i] * VIEW_FOLLOW[i];
				viewStage[i] += (target - viewStage[i]) * blend;
				view[i] += (viewStage[i] - view[i]) * blend;
				viewOut[i] = view[i] * fade();
			}
			return viewOut;
		}

		void sample(float now, float use) {
			if (previous >= 0 && (use < 0 || use + .5F < previous)) returning = true;
			previous = use;
			if (returning) {
				float elapsed = now - lastUse;
				weight = 1 - ease(elapsed / RETURN);
				if (elapsed < RETURN) return;
				returning = false;
				resume = Math.clamp(use, 0, RETURN);
			}
			if (use < 0) {
				weight = 0;
				resume = 0;
				return;
			}
			// 복귀 도중 다시 누른 경우 사용 동작이 본격적으로 시작되기 전까지 사용 시각을 따라잡는다.
			if (use >= 10) resume = 0;
			tick = (use - resume) * 10 / (10 - resume);
			weight = 1;
			lastUse = now;
		}
	}

	private static final java.util.Map<Player, Motion> MOTIONS = new java.util.WeakHashMap<>();

	static Motion motion(Player player, float partial) {
		if (player == null) return null;
		boolean using = player.isUsingItem() && isMedical(player.getUseItem().getItem());
		Motion m = MOTIONS.get(player);
		if (!using && (m == null || !player.isAlive() || player.isUsingItem()
				|| player.getItemInHand(m.hand).getItem() != m.item)) {
			if (m != null) MOTIONS.remove(player);
			return null;
		}
		if (m == null || (using && m.item != player.getUseItem().getItem())) {
			m = new Motion();
			m.item = player.getUseItem().getItem();
			MOTIONS.put(player, m);
		}
		if (using) m.hand = player.getUsedItemHand();
		m.sample(player.tickCount + partial, using ? player.getTicksUsingItem(partial) : -1);
		if (m.weight > 0) return m;
		MOTIONS.remove(player);
		return null;
	}

	public static InteractionHand activeHand(float partial) {
		var player = Minecraft.getInstance().player;
		Motion m = motion(player, partial);
		return m == null ? null : m.hand;
	}

	static float ease(float t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	public static float[] cameraShake() {
		var mc = Minecraft.getInstance();
		Motion m = motion(mc.player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (m == null) return null;
		return m.view(lean(m), feel(m));
	}

	/** 처치마다 고개가 손 쪽으로 기우는 정도 {피치, 요, 롤} (도). */
	private static float[] lean(Motion m) {
		if (m.item instanceof DrinkItem) return DrinkAnim.cameraShake(m);
		if (m.item instanceof FoodItem) return FoodAnim.cameraShake(m);
		if (m.item instanceof MedicalSupplyItem supply && !supply.kind.injection()) return SupplyAnim.cameraShake(m);
		if (m.item == ModItems.TRANSFUSION_KIT || m.item instanceof MedicalSupplyItem) return TransfusionAnim.cameraShake(m);
		if (m.item == ModItems.TOURNIQUET) return TourniquetAnim.cameraShake(m);
		return m.item instanceof PillItem ? PainkillerAnim.cameraShake(m) : BandageAnim.cameraShake(m);
	}

	/** 구급 상자류의 시간표(소리 시각 포함)가 실제 사용 시간보다 몇 배 빠르게 흐르는가. */
	/** 음료를 삼키는 소리가 나는 틱. */
	public static int[] gulps(DrinkItem.Kind kind) {
		return DrinkAnim.gulps(kind.container);
	}

	public static float supplyPace(MedicalSupplyItem.Kind kind) {
		return SupplyAnim.pace(kind);
	}

	static boolean thirdPerson(HumanoidModel<?> model, AvatarRenderState state) {
		var mc = Minecraft.getInstance();
		if (state.isSpectator || mc.level == null || !(mc.level.getEntity(state.id) instanceof Player player)) return false;
		Motion m = motion(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (m == null) return false;
		if (m.item instanceof DrinkItem) DrinkAnim.thirdPerson(model, state, m);
		else if (m.item instanceof FoodItem) FoodAnim.thirdPerson(model, state, m);
		else if (m.item instanceof MedicalSupplyItem supply && !supply.kind.injection()) SupplyAnim.thirdPerson(model, state, m);
		else if (m.item == ModItems.TRANSFUSION_KIT || m.item instanceof MedicalSupplyItem) TransfusionAnim.thirdPerson(model, state, m);
		else if (m.item instanceof PillItem) PainkillerAnim.thirdPerson(model, state, m);
		else BandageAnim.thirdPerson(model, state, m);
		return true;
	}

	static void draw(ItemStackRenderState model, PoseStack pose, SubmitNodeCollector collector,
			int light, Vector3f pos, Quaternionf rot, float scale, float offset) {
		pose.pushPose();
		pose.translate(pos.x,pos.y,pos.z);
		pose.rotate(rot);
		pose.scale(scale,scale,scale);
		pose.translate(0,offset,0);
		model.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,0);
		pose.popPose();
	}

	public static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar,
			ItemStackRenderState visible, float partial, float equip) {
		Motion m = motion(Minecraft.getInstance().player, partial);
		if (m == null) return;
		Feel feel = feel(m);
		float[] rig = m.rig(feel);
		shake(m, feel, false, SHAKE);
		// 붕대와 지혈대는 어느 손에 들어도 왼팔에 감는다.
		float side = m.item instanceof BandageItem || m.hand.asArm(avatar.mainArm) == HumanoidArm.RIGHT ? 1 : -1;
		float fade = m.fade(), rad = (float) Math.PI / 180;
		pose.pushPose();
		pose.translate(side * (rig[0] * fade + SHAKE[3]), rig[1] * fade + SHAKE[4], rig[2] * fade + SHAKE[5]);
		pose.translate(0, PIVOT_Y, PIVOT_Z);
		pose.rotate(new Quaternionf().rotationYXZ(side * (rig[4] * fade + SHAKE[1]) * rad,
				(rig[3] * fade + SHAKE[0]) * rad, side * (rig[5] * fade + SHAKE[2]) * rad));
		pose.translate(0, -PIVOT_Y, -PIVOT_Z);
		if (m.item instanceof DrinkItem) DrinkAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else if (m.item instanceof FoodItem) FoodAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else if (m.item instanceof MedicalSupplyItem supply && !supply.kind.injection()) SupplyAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else if (m.item == ModItems.TRANSFUSION_KIT || m.item instanceof MedicalSupplyItem) TransfusionAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else if (m.item instanceof PillItem) PainkillerAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else if (m.item == ModItems.TOURNIQUET) TourniquetAnim.submit(pose, collector, light, avatar, visible, m, equip);
		else BandageAnim.submit(pose, collector, light, avatar, visible, m, equip);
		pose.popPose();
	}
}
