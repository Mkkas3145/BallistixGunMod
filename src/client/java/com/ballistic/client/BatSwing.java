package com.ballistic.client;

import com.ballistic.item.BatItem;
import com.ballistic.gun.WindowImpact;
import com.ballistic.gun.WindowPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.phys.BlockHitResult;
import com.ballistic.item.BatItem.Timing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 입력과 타격 사이에는 대상을 고정하지 않는다. 휘두르는 중에 피하면 빗나간다. */
public final class BatSwing {
	private static final float HIT_STOP_TICKS = 1.2F; // 20 TPS 기준 60 ms
	private static Timing timing = Timing.WOOD;
	private static LocalPlayer owner;
	private static ItemStack held = ItemStack.EMPTY;
	private static int age;
	private static boolean connected;
	private static boolean backhand;
	private static int lastCut;
	private static Timing comboWeapon = Timing.WOOD;
	private static int comboSlot = -1;

	public static boolean backhand() {
		return owner != null && timing.alternatingCuts() && backhand;
	}

	private BatSwing() {}

	public static boolean holding(@Nullable LocalPlayer player) {
		return player != null && !player.isSpectator() && player.getMainHandItem().getItem() instanceof BatItem;
	}

	public static void begin(LocalPlayer player) {
		if (owner != null && age < timing.swingTicks - 1) return;
		if (player.isHandsBusy() || player.isUsingItem() || !player.isAlive()) return;
		if (!(player.getMainHandItem().getItem() instanceof BatItem bat)) return;
		timing = bat.timing;
		if (timing.alternatingCuts()) {
			int slot = player.getInventory().getSelectedSlot();
			backhand = timing == comboWeapon && slot == comboSlot
					&& player.tickCount - lastCut <= timing.swingTicks + 6 && !backhand;
			comboWeapon = timing;
			comboSlot = slot;
			lastCut = player.tickCount;
		}
		connected = false;
		owner = player;
		held = player.getMainHandItem();
		age = -1; // 입력을 받은 틱의 끝이 동작의 시작
	}

	/** 손, 방망이, 시점 연출만 멈춘다. 판정과 다음 공격은 실제 틱을 따른다. */
	public static float motionPhase(float partial) {
		if (owner == null) return 0;
		float t = Math.max(0, age + partial);
		// 철 방망이는 나무 방망이의 시간표로 옮겨져 나온다.
		Timing line = timing == Timing.IRON ? Timing.WOOD : timing;
		return pace(animationTime(t, timing, connected), line.contactTick, line.swingTicks);
	}

	/*
	 * 동작을 같은 빠르기로 틀면 준비·타격·회수가 한 덩어리로 밋밋하게 흘러간다. 시간의 흐름을 휘어서 힘이 실리게 한다:
	 * 준비는 느리게 시작해(힘을 모은다) 타격 순간에 가장 빠르고, 타격 뒤에는 그 빠르기로 지나갔다가 천천히 멎는다.
	 * 타격 시각은 그대로다 (판정·소리와 어긋나지 않는다). 타격 앞뒤의 빠르기는 같아서 그 순간에 끊기지 않는다.
	 */
	private static final float PACE = .35F, PACE_POWER = 2.2F;

	static float pace(float t, float contact, float end) {
		if (t <= contact) {
			float u = t / contact;
			return contact * ((1 - PACE) * u + PACE * (float) Math.pow(u, PACE_POWER));
		}
		float v = Math.min(1, (t - contact) / (end - contact));
		return contact + (end - contact) * ((1 - PACE) * v + PACE * (1 - (float) Math.pow(1 - v, PACE_POWER)));
	}

	private static long hitNanos = Long.MIN_VALUE / 2, endNanos = Long.MIN_VALUE / 2;
	private static Timing endTiming = Timing.WOOD;

	/** 이번 휘두르기가 맞은 뒤로 지난 시간 (초). 맞지 않았으면 음수. */
	public static float hitSeconds() {
		return owner != null && connected ? (System.nanoTime() - hitNanos) / 1.0E9F : -1;
	}

	/** 마지막 휘두르기를 끝까지 마친 뒤로 지난 시간 (초)과 그 무기. */
	public static float settleSeconds() {
		return (System.nanoTime() - endNanos) / 1.0E9F;
	}

	public static Timing settleTiming() {
		return endTiming;
	}

	/** 무기의 무게감 (0 = 칼, 1 = 대형 망치). 무거울수록 충격이 크고 느리게 출렁인다. */
	public static float heft(Timing profile) {
		return Math.clamp((profile.swingTicks - 10) / 16F, 0, 1);
	}

	/** 공통 동작은 나무 방망이 기준이다. 철은 준비와 회수에 각각 한 틱을 더 쓰고
	 * 타격 직전과 직후에는 원래 속도를 유지한다. */
	public static float animationTime(float tick, Timing profile, boolean hit) {
		float t = Math.clamp(tick, 0, profile.swingTicks);
		if (hit && t > profile.contactTick) {
			float resume = profile.contactTick + HIT_STOP_TICKS;
			if (t <= resume) return profile == Timing.IRON ? Timing.WOOD.contactTick : profile.contactTick;
			t -= HIT_STOP_TICKS * (1 - smooth((t - resume) / (profile.swingTicks - resume)));
		}
		if (profile != Timing.IRON) return t;
		float windup = profile.contactTick - Timing.WOOD.contactTick;
		float recovery = profile.swingTicks - Timing.WOOD.swingTicks - windup;
		float lift = smooth(t / (profile.contactTick - 2));
		float returnStart = profile.contactTick + 2.5F;
		float lower = smooth((t - returnStart) / (profile.swingTicks - returnStart));
		return t - windup * lift - recovery * lower;
	}

	private static float smooth(float t) {
		float u = Math.clamp(t, 0, 1);
		return u * u * (3 - 2 * u);
	}

	private static void clear() {
		owner = null;
		held = ItemStack.EMPTY;
	}

	private static final double CLOSE_REACH = 1.2;
	private static final double BELOW_SIGHT = .85;
	private static final double SIDE_MARGIN = .10;

	// 조준선이 가까운 대상의 머리 바로 위를 지날 때만 무기가 지나가는 높이까지 확인한다.
	static @Nullable Vec3 closeContact(Vec3 eye, Vec3 look, AABB box) {
		Vec3 center = box.getCenter().subtract(eye);
		if (center.x * look.x + center.z * look.z < 0) return null;
		Vec3 end = eye.add(look.scale(CLOSE_REACH));
		if (box.contains(eye)) return eye;
		Vec3 direct = box.clip(eye, end).orElse(null);
		if (direct != null) return direct;
		if (center.dot(look) < 0 || look.y > .25) return null;

		AABB sweep = box.inflate(SIDE_MARGIN, 0, SIDE_MARGIN).expandTowards(0, BELOW_SIGHT, 0);
		Vec3 point = sweep.contains(eye) ? eye : sweep.clip(eye, end).orElse(null);
		if (point == null) return null;
		// 보정된 상자가 아닌 실제 표면까지 거리와 시야를 검사한다.
		Vec3 contact = new Vec3(Math.clamp(point.x, box.minX, box.maxX),
				Math.clamp(point.y, box.minY, box.maxY), Math.clamp(point.z, box.minZ, box.maxZ));
		return eye.distanceToSqr(contact) <= CLOSE_REACH * CLOSE_REACH ? contact : null;
	}

	private static @Nullable LivingEntity closeTarget(LocalPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1);
		var level = player.level();
		LivingEntity closest = null;
		double best = Double.POSITIVE_INFINITY;
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(CLOSE_REACH))) {
			if (entity == player || !entity.isAlive() || entity.isSpectator() || !entity.isPickable()
					|| !entity.isAttackable() || player.isPassengerOfSameVehicle(entity)) continue;
			AABB box = entity.getBoundingBox();
			if (!player.isWithinAttackRange(held, box, 0)) continue;
			Vec3 contact = closeContact(eye, look, box);
			if (contact == null) continue;
			double distance = eye.distanceToSqr(contact);
			if (distance >= best) continue;
			if (distance > 0 && level.clip(new ClipContext(eye, contact, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
			closest = entity;
			best = distance;
		}
		return closest;
	}

	public static void tick(Minecraft mc) {
		// 내구도 동기화로 스택 객체가 교체돼도 같은 슬롯의 연속 베기는 이어진다.
		if (comboSlot >= 0 && (mc.player == null || mc.player.getInventory().getSelectedSlot() != comboSlot
				|| !(mc.player.getMainHandItem().getItem() instanceof BatItem item) || item.timing != comboWeapon
				|| mc.player.tickCount - lastCut > comboWeapon.swingTicks + 6)) {
			comboSlot = -1;
		}
		if (owner == null) return;
		LocalPlayer player = mc.player;
		if (player != owner || !holding(player) || !player.isAlive() || mc.gameMode == null
				|| player.isUsingItem() || player.isHandsBusy()
				|| !player.getMainHandItem().is(held.getItem())
				|| (age < timing.contactTick && player.getMainHandItem() != held)) {
			clear();
			return;
		}
		// 인벤토리를 열어도 시작한 공격은 원래 타격 틱까지 진행한다.
		if (mc.isPaused()) return;
		if (++age >= timing.swingTicks) {
			endNanos = System.nanoTime();
			endTiming = timing;
			clear();
			return;
		}
		if (age == timing.contactTick - 1) {
			float pitch = switch (timing) {
				case KNIFE -> backhand ? 1.53F : 1.7F;
				case MACHETE -> 1.28F;
				case KATANA -> 1.14F;
				case FIELD_SHOVEL -> 1.04F;
				case STEEL_PIPE -> .98F;
				case FIRE_AXE -> .82F;
				case SLEDGEHAMMER -> .61F;
				case IRON -> .73F;
				default -> .83F;
			};
			player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(),
					SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, timing == Timing.KNIFE ? .38F : .55F, pitch, false);
		}
		if (age != timing.contactTick || player.cannotAttackWithItem(held, 0)) return;
		Entity target = mc.hitResult instanceof EntityHitResult hit && hit.getEntity().isAlive()
				? hit.getEntity() : closeTarget(player);
		if (target != null) {
			connected = true;
			hitNanos = System.nanoTime();
			mc.gameMode.attack(player, target);
		} else {
			BlockHitResult block=timing.breaksGlass()?WindowImpact.swingTarget(player,timing):null;
			if (block!=null && WindowImpact.canStrike(player,block)
					&& ClientPlayNetworking.canSend(WindowPayload.TYPE)) {
				ClientPlayNetworking.send(new WindowPayload(true,0,0));
				connected=true;
				hitNanos=System.nanoTime();
			}
			player.resetAttackStrengthTicker();
		}
		player.swing(InteractionHand.MAIN_HAND, held.getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
	}
}
