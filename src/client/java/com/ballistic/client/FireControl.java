package com.ballistic.client;

import com.ballistic.ModSounds;
import com.ballistic.client.impact.BlockImpactEffects;
import com.ballistic.client.render.GunAnim;
import com.ballistic.client.render.MuzzleLight;
import com.ballistic.client.render.GunRefs;
import com.ballistic.gun.Ballistics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.HumanoidArm;
import org.jspecify.annotations.Nullable;
import com.ballistic.gun.FirePayload;
import com.ballistic.gun.GunFire;
import com.ballistic.gun.GunStats;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 사격 조작과 반동. 매 프레임 호출되어 실제 시간으로 계산한다.
 * 틱(0.05초)은 연사 간격(800발/분 = 0.075초)과 맞지 않아서, 틱마다 쏘면 한 발·두 발이 번갈아 나가 들쭉날쭉해진다.
 */
public final class FireControl {
	// ---- 시점 반동
	/** 쌓인 반동을 시점에 옮기는 빠르기 (1/초). 클수록 한 발의 튐이 날카롭다. */
	private static final float VIEW_APPLY_RATE = 26.0F;
	/** 사격을 멈추면 올라간 시점 중 이만큼이 되돌아온다. */
	private static final float VIEW_RECOVER_FRACTION = 0.05F;
	private static final float VIEW_RECOVER_RATE = 6.0F;
	private static final long VIEW_RECOVER_DELAY_NANOS = 110_000_000L;

	// ---- 총 반동. 두 겹의 감쇠 스프링으로 만든다.
	// 1) 한 발의 충격(snap): 빠르고 짧게 튀었다 돌아온다. 어깨에 견착한 총처럼 주로 뒤로 곧게 밀린다.
	// 2) 연사 유지(hold): 쏘는 동안 총이 뒤로·위로 조금 밀려 있는 자세가 쌓이고, 멈추면 천천히 돌아온다.
	private static final float SPRING_STIFFNESS = 2200.0F;
	private static final float SPRING_DAMPING = 60.0F;
	private static final float HOLD_STIFFNESS = 120.0F;
	private static final float HOLD_DAMPING = 22.0F;
	/** 한 발의 충격을 총에 싣는 빠르기 (1/초). 한 프레임에 뚝 튀지 않고 약 0.015초에 걸쳐 실린다. */
	private static final float KICK_FEED_RATE = 70.0F;
	/** 한 발의 충격: 뒤로 밀림(블록/초), 총구 들림·좌우 틀어짐·기울어짐(도/초). */
	private static final float KICK_BACK = 13.95F;
	private static final float KICK_PITCH = 95.0F;
	private static final float KICK_YAW = 32.0F;
	private static final float KICK_ROLL = 60.0F;
	/** 좌우 틀어짐·기울어짐에서 무작위가 차지하는 비율. 나머지는 좌우로 번갈아 나와서 제어된 느낌을 준다. */
	private static final float KICK_RANDOMNESS = 0.35F;
	/** 연사 유지: 한 발마다 쌓이는 뒤로 밀림(블록/초), 총구 들림(도/초). */
	private static final float HOLD_BACK = 0.9F;
	private static final float HOLD_PITCH = 11.0F;
	/** 정조준 중 총 반동·화면 흔들림 배율 (1 = 평소와 같다). */
	private static final float AIM_KICK_SCALE = 1.0F;
	/** 정조준 중 총이 뒤로 밀리는 양의 배율. */
	private static final float AIM_BACK_SCALE = 0.5F;
	/** 총이 들리는 회전의 중심: 총 가운데에서 뒤쪽 아래(어깨 견착 부근), 블록 단위. */
	private static final float PIVOT_Y = -0.06F;
	private static final float PIVOT_Z = 0.55F;

	// ---- 사격 화면 흔들림: 한 발마다 시야가 위로 툭 차였다가 다음 발 전에 돌아온다 (조준 방향은 바뀌지 않는다).
	// 차이는 순간(약 0.006초), 돌아오는 것은 느리게(약 0.06초) 해서 톱니 모양이 된다. 발마다 "쿵, 쿵" 따로 읽힌다.
	// 위아래 대칭으로 출렁이게 하면(감쇠가 약하면) 떨림이 서로 지워져 화면이 흐려질 뿐 차이는 것이 느껴지지 않는다.
	private static final float VIEW_PUNCH_STIFFNESS = 5200.0F;
	private static final float VIEW_PUNCH_DAMPING = 115.0F;
	/** 충격을 화면에 싣는 빠르기 (1/초). */
	private static final float VIEW_PUNCH_FEED_RATE = 160.0F;
	/** 시야각 튐을 싣는 빠르기 (1/초). */
	private static final float FOV_PUNCH_FEED_RATE = 34.0F;
	/** 한 발의 충격 (도/초): 상하, 좌우, 기울어짐. 화면에서 각각 약 0.75°, 0.3°, 0.55° 튄다. */
	private static final float VIEW_PUNCH_PITCH = 127.0F;
	private static final float VIEW_PUNCH_YAW = 51.0F;
	private static final float VIEW_PUNCH_ROLL = 93.0F;

	// ---- 무게 층: 위의 날카로운 떨림 밑에 깔리는 느리고 큰 움직임. 총의 질량이 어깨와 상체를 미는 부분이다.
	// 연사 속도보다 느리게 출렁여서(초당 약 4.5번) 발마다 튀지 않고 쌓인다. 쏘는 동안 시야가 위로 밀려 올라가 버티고,
	// 좌우로 천천히 휘청이다가, 멈추면 한 번 가라앉으며 돌아온다.
	private static final float VIEW_HEAVY_STIFFNESS = 800.0F;
	private static final float VIEW_HEAVY_DAMPING = 30.0F;
	private static final float VIEW_HEAVY_FEED_RATE = 45.0F;
	/** 한 발이 미는 양 (도/초). 단발은 약 0.9° 들렸다 내려오고, 연사 중에는 약 0.85° 들린 채 버틴다. */
	private static final float VIEW_HEAVY_PITCH = 51.0F;
	private static final float VIEW_HEAVY_YAW = 30.0F;
	private static final float VIEW_HEAVY_ROLL = 52.0F;
	/** 사격 화면 흔들림 전체(날카로운 떨림 + 무게 층)의 배율. 위의 각도 설명은 이 배율을 곱하기 전 값이다. */
	private static final float VIEW_SHAKE_SCALE = 0.6F;
	/** 휘청이는 방향이 발마다 이어지는 정도. 클수록 한쪽으로 오래 쏠렸다가 넘어간다. */
	private static final float VIEW_HEAVY_PERSISTENCE = 0.72F;
	/** 한 발마다 시야각이 순간적으로 넓어졌다 돌아온다 (비율/초, 약 1.8%). 총성의 압력이 밀어내는 느낌. */
	private static final float FOV_PUNCH = 1.9F;
	private static final float FOV_PUNCH_STIFFNESS = 3600.0F;
	private static final float FOV_PUNCH_DAMPING = 62.0F;

	// ---- 상태에 따른 탄퍼짐 배율 (1 = 가만히 서서 쏠 때)
	/** 앉으면 이 배율로 줄어든다. */
	private static final float SPREAD_CROUCH = 0.7F;
	/** 걷는 속도로 움직일 때 더해지는 양 (달리면 더 커진다). */
	private static final float SPREAD_MOVE = 0.8F;
	/** 공중(점프·낙하)에 있을 때 더해지는 양. */
	private static final float SPREAD_AIRBORNE = 2.0F;
	/** 연사: 한 발마다 더해지는 양, 최대치, 초당 줄어드는 양. */
	private static final float SPREAD_PER_SHOT = 0.22F;
	private static final float SPREAD_BLOOM_MAX = 1.5F;
	private static final float SPREAD_BLOOM_DECAY = 3.5F;
	/** 자세가 바뀔 때 배율이 따라가는 빠르기 (1/초). */
	private static final float SPREAD_FOLLOW_RATE = 10.0F;
	/** 걷는 속도 (블록/틱). */
	private static final float WALK_SPEED = 0.2158F;

	private static float stanceSpread = 1.0F;
	private static float bloom;

	private static boolean triggerWasDown;
	/** 단발에서 당겼지만 아직 나가지 않은 한 발이 있는가. */
	private static boolean semiPending;
	/** 내가 쏜 탄에 붙이는 번호. */
	private static int nextShotId;
	private static long nextShotNanos;
	private static long lastShotNanos;
	private static long lastFrameNanos;
	/** 스프링을 여기까지 계산했다. */
	private static long springNanos;

	private static float pendingPitch;
	private static float pendingYaw;
	private static float recoverable;

	private static final Spring BACK = new Spring(SPRING_STIFFNESS, SPRING_DAMPING);
	private static final Spring PITCH = new Spring(SPRING_STIFFNESS, SPRING_DAMPING);
	private static final Spring YAW = new Spring(SPRING_STIFFNESS, SPRING_DAMPING);
	private static final Spring ROLL = new Spring(SPRING_STIFFNESS, SPRING_DAMPING);
	private static final Spring HOLD_BACK_SPRING = new Spring(HOLD_STIFFNESS, HOLD_DAMPING);
	private static final Spring HOLD_PITCH_SPRING = new Spring(HOLD_STIFFNESS, HOLD_DAMPING);
	/**
	 * 권총의 총구 들림 (gun/<총>.json 의 flip_hold 가 싣는다). 손목으로 받는 반동이다: 빠르게 들렸다가 곧바로 제자리로
	 * 채듯이 돌아온다 (약 0.06초에 꼭대기, 0.2초 안에 회복. 조금 지나쳤다 멎는다).
	 * 연사 유지용 스프링(HOLD_PITCH_SPRING)에 실으면 안 된다: 그것은 일부러 느리게 가라앉게 만든 것이라,
	 * 한 발짜리 들림을 실으면 끝까지 같은 빠르기로 스르르 내려오는 것처럼 보인다.
	 */
	private static final Spring FLIP_SPRING = new Spring(700.0F, 34.0F);
	/**
	 * 무거운 권총의 총구 들림 (gun/<총>.json 의 flip_slow 가 싣는다). 총이 무거워 손목이 한참 밀려 올라갔다가 천천히 내려온다:
	 * 약 0.07초에 꼭대기, 0.3초 남짓에 걸쳐 회복하고 지나치지 않는다 (임계 감쇠).
	 */
	private static final Spring FLIP_SLOW_SPRING = new Spring(196.0F, 28.0F);
	private static final Spring VIEW_PITCH = new Spring(VIEW_PUNCH_STIFFNESS, VIEW_PUNCH_DAMPING, VIEW_PUNCH_FEED_RATE);
	private static final Spring VIEW_YAW = new Spring(VIEW_PUNCH_STIFFNESS, VIEW_PUNCH_DAMPING, VIEW_PUNCH_FEED_RATE);
	private static final Spring VIEW_ROLL = new Spring(VIEW_PUNCH_STIFFNESS, VIEW_PUNCH_DAMPING, VIEW_PUNCH_FEED_RATE);
	private static final Spring VIEW_FOV = new Spring(FOV_PUNCH_STIFFNESS, FOV_PUNCH_DAMPING, FOV_PUNCH_FEED_RATE);
	private static final Spring HEAVY_PITCH = new Spring(VIEW_HEAVY_STIFFNESS, VIEW_HEAVY_DAMPING, VIEW_HEAVY_FEED_RATE);
	private static final Spring HEAVY_YAW = new Spring(VIEW_HEAVY_STIFFNESS, VIEW_HEAVY_DAMPING, VIEW_HEAVY_FEED_RATE);
	private static final Spring HEAVY_ROLL = new Spring(VIEW_HEAVY_STIFFNESS, VIEW_HEAVY_DAMPING, VIEW_HEAVY_FEED_RATE);
	private static final Spring[] SPRINGS = {BACK, PITCH, YAW, ROLL, HOLD_BACK_SPRING, HOLD_PITCH_SPRING, FLIP_SPRING, FLIP_SLOW_SPRING,
			VIEW_PITCH, VIEW_YAW, VIEW_ROLL, VIEW_FOV, HEAVY_PITCH, HEAVY_YAW, HEAVY_ROLL};
	/** 무게 층이 지금 쏠려 있는 방향 (-1..1). 발마다 조금씩 떠돈다. */
	private static float heavyYawSide;
	private static float heavyRollSide;
	/** 좌우 틀어짐이 번갈아 나오는 방향. */
	private static float kickSide = 1.0F;
	private static final float[] viewPunch = new float[3];

	private static final class Spring {
		private final float stiffness;
		private final float damping;
		float position;
		float velocity;
		/** 아직 총에 싣지 않은 충격. */
		float pending;

		private final float feedRate;

		Spring(float stiffness, float damping) {
			this(stiffness, damping, KICK_FEED_RATE);
		}

		Spring(float stiffness, float damping, float feedRate) {
			this.stiffness = stiffness;
			this.damping = damping;
			this.feedRate = feedRate;
		}

		void step(float dt) {
			float feed = this.pending * (1.0F - (float) Math.exp(-dt * this.feedRate));
			this.pending -= feed;
			this.velocity += feed;
			this.velocity += (-this.stiffness * this.position - this.damping * this.velocity) * dt;
			this.position += this.velocity * dt;
		}
	}

	private FireControl() {
	}

	/** 월드를 그리는 매 프레임 호출. */
	public static void frame(Minecraft minecraft) {
		// 렌더러 교체 모드가 직전 프레임의 손과 종료 콜백을 모두 생략한 경우.
		finishShots(null, null);
		long now = System.nanoTime();
		long sinceLastFrame = now - lastFrameNanos;
		float dt = Math.clamp(sinceLastFrame / 1.0E9F, 0.0F, 0.1F);
		lastFrameNanos = now;
		// 인벤토리에서 손이 숨겨진 프레임은 무기를 다시 꺼내는 조건에서 제외한다.
		if (minecraft.gui.screen() == null) com.ballistic.client.render.SwapAnim.frame();
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.isPaused()) {
			// 게임이 멈춘 동안에는 서버의 재장전도 멈춰 있으므로 화면의 재장전 시계도 그만큼 미룬다
			if (player != null && sinceLastFrame > 0L && sinceLastFrame < 3_600_000_000_000L) {
				AmmoState.onPaused(sinceLastFrame);
			}
			springNanos = now;
			return;
		}
		updateSpread(player, dt);
		AmmoState.frame(minecraft, player, now);
		InspectState.frame(minecraft, player, now);
		FireModeState.frame(minecraft, player, now);
		GunStats stats = GunStats.get(player.getMainHandItem()).orElse(null);
		if (stats != null && !player.isSpectator()) {
			boolean triggerDown = minecraft.gui.screen() == null && minecraft.mouseHandler.isMouseGrabbed()
					&& minecraft.options.keyAttack.isDown() && com.ballistic.client.render.SwapAnim.ready()
					// 달리기 자세에서는 총을 앞으로 든 뒤에야 쏠 수 있다 (방아쇠를 누르고 있으면 그동안 총이 올라온다)
					&& SprintState.readyToFire()
					// 조정간을 돌리는 손이 떨어질 때까지는 쏠 수 없다
					&& !FireModeState.blocksFire();
			long interval = (long) (60.0E9 / stats.roundsPerMinute());
			if (com.ballistic.gun.Flamethrower.is(player.getMainHandItem())) {
				// 화염 방사기: 당기고 있는 동안 불줄기를 잇고, 연료를 한 단위씩 쓴다. 물속에서는 불이 붙지 않는다
				semiPending = false;
				if (triggerDown && AmmoState.hasRound() && !player.isUnderWater()) {
					com.ballistic.client.render.FlameStream.hold(minecraft.level, player.getId(), true);
					pressure(dt, now);
					if (now - nextShotNanos > interval) {
						nextShotNanos = now;
					}
					for (int used = 0; used < 3 && now >= nextShotNanos && AmmoState.hasRound(); used++) {
						advanceSprings(nextShotNanos);
						spray(player, now);
						nextShotNanos += interval;
					}
				} else if (triggerDown && !triggerWasDown) {
					AmmoState.onDryFire(player);
				}
			} else if (triggerDown && !AmmoState.hasRound()) {
				// 빈 총: 방아쇠를 새로 당길 때 한 번만 딸깍
				if (!triggerWasDown) {
					AmmoState.onDryFire(player);
				}
			} else if (FireModeState.mode(player.getMainHandItem()) == com.ballistic.gun.FireMode.SEMI) {
				// 단발: 방아쇠를 새로 당길 때마다 한 발. 연사 속도보다 빨리 당긴 것은 잠깐 기억했다가 쏠 수 있게 되면 쏜다
				if (triggerDown && !triggerWasDown) {
					semiPending = true;
				}
				if (semiPending && now >= nextShotNanos && AmmoState.hasRound()) {
					semiPending = false;
					advanceSprings(now);
					shoot(minecraft, player, stats, now);
					nextShotNanos = now + interval;
				}
			} else if (triggerDown) {
				semiPending = false;
				// 쉬다가 누르면 바로 나간다. 누르고 있는 동안은 정확히 interval 간격으로 나간다.
				if (now - nextShotNanos > interval) {
					nextShotNanos = now;
				}
				// 프레임이 느려 밀린 발은 이번 프레임에 함께 쏜다 (최대 3발)
				for (int fired = 0; fired < 3 && now >= nextShotNanos && AmmoState.hasRound(); fired++) {
					// 총 반동은 프레임 시각이 아니라 실제 발사 시각에 맞춰 넣는다.
					// 프레임에 맞추면 발마다 최대 한 프레임씩 어긋나 움직임이 끊겨 보인다.
					advanceSprings(nextShotNanos);
					shoot(minecraft, player, stats, now);
					nextShotNanos += interval;
				}
			}
			triggerWasDown = triggerDown;
		} else {
			triggerWasDown = false;
			semiPending = false;
			recoverable = 0.0F;
		}

		pumpSounds(player, now);
		// 스프링은 작은 간격으로 나눠 적분해야 프레임이 느려도 튀지 않는다
		advanceSprings(now);
		applyViewRecoil(player, dt, now);
	}

	/** 마지막으로 쏜 펌프 샷건의 펌프 소리를 아직 틀지 않았는가: 당기는 소리, 미는 소리. */
	private static boolean pumpBackDue;
	private static boolean pumpForwardDue;
	/**
	 * 소리를 이만큼 일찍 튼다 (밀리초). 두 소리 파일(blockbench/shotgun_pump_*.wav)은 움직이기 시작하는 순간부터 담겨 있고
	 * 끝에 닿는 소리가 0.1초쯤에 난다: 펌프가 움직이는 시간과 같으므로 움직이기 시작할 때 틀면 맞는다.
	 */
	private static final float PUMP_BACK_LEAD_MS = 5.0F;
	private static final float PUMP_FORWARD_LEAD_MS = 0.0F;

	/** 쏜 뒤의 펌프질 소리를 제때 튼다. */
	private static void pumpSounds(LocalPlayer player, long now) {
		if (!pumpBackDue && !pumpForwardDue) {
			return;
		}
		var item = player.getMainHandItem();
		com.ballistic.client.render.GunRefs.Pump pump = com.ballistic.client.render.GunRefs.get(item).map(com.ballistic.client.render.GunRefs::pump).orElse(null);
		com.ballistic.gun.ReloadTiming.ShellSounds sounds = com.ballistic.gun.ReloadTiming.shells(item.getItem());
		if (pump == null || sounds == null) {
			pumpBackDue = false;
			pumpForwardDue = false;
			return;
		}
		float ms = (now - lastShotNanos) / 1.0E6F;
		if (pumpBackDue && ms >= pump.delayMs() - PUMP_BACK_LEAD_MS) {
			pumpBackDue = false;
			player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(), sounds.pumpBackLocal(), SoundSource.PLAYERS, 1.0F, 1.0F, false);
		}
		if (pumpForwardDue && ms >= pump.forwardMs() - PUMP_FORWARD_LEAD_MS) {
			pumpForwardDue = false;
			player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(), sounds.pumpForwardLocal(), SoundSource.PLAYERS, 1.0F, 1.0F, false);
		}
	}

	/** 펌프가 끝에 부딪히는 충격이 화면에 실린다 (도/초, 아래가 +). 사격의 무게 층과 같은 느린 스프링이 받는다. */
	public static void pumpJolt(float pitch) {
		HEAVY_PITCH.pending += pitch;
	}

	private static void advanceSprings(long until) {
		float dt = Math.clamp((until - springNanos) / 1.0E9F, 0.0F, 0.1F);
		springNanos = Math.max(springNanos, until);
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			for (Spring spring : SPRINGS) {
				spring.step(step);
			}
		}
	}

	private static void updateSpread(LocalPlayer player, float dt) {
		float speed = (float) Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) / WALK_SPEED;
		float target = 1.0F + Math.clamp(speed, 0.0F, 1.5F) * SPREAD_MOVE;
		boolean airborne = !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.isPassenger();
		if (airborne) {
			target += SPREAD_AIRBORNE;
		} else if (player.isCrouching()) {
			target *= SPREAD_CROUCH;
		}
		stanceSpread += (target - stanceSpread) * (1.0F - (float) Math.exp(-dt * SPREAD_FOLLOW_RATE));
		bloom = Math.max(0.0F, bloom - SPREAD_BLOOM_DECAY * dt);
	}

	/** 지금 상태(움직임·공중·앉기·연사)에 따른 탄퍼짐 배율. 조준선도 이 값을 쓴다. */
	public static float spreadMultiplier() {
		// 개머리판 파츠가 있으면 그만큼 줄어든다
		var player = Minecraft.getInstance().player;
		float parts = player == null ? 1.0F : com.ballistic.item.GunItem.spreadScale(player.getMainHandItem());
		return Math.min(stanceSpread + bloom, GunStats.MAX_SPREAD_MULTIPLIER) * parts;
	}

	private record PendingShot(LocalPlayer player, @Nullable GunRefs gun, GunStats stats, int id, int pellet,
			boolean aiming, boolean suppressed, Vec3 eye, Vec3 direction) {}
	private static final List<PendingShot> PENDING = new ArrayList<>();

	public static boolean awaitingMuzzle() {
		return !PENDING.isEmpty();
	}

	/** 현재 프레임에 그려진 총구로 발사한다. 3인칭이나 손이 숨겨졌을 때는 손 방향으로 위치를 추정한다. */
	public static void finishShots(@Nullable GunRefs rendered, @Nullable Vec3 muzzle) {
		if (PENDING.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		Vec3 from = null;
		for (PendingShot shot : PENDING) {
			LocalPlayer player = shot.player;
			if (mc.player != player || mc.level == null || player.level() != mc.level || !player.isAlive()) continue;
			if (shot.pellet == 0 || from == null) {
				Vec3 point = muzzle;
				if (point == null || shot.gun != rendered || !mc.options.getCameraType().isFirstPerson()
						|| !(point.distanceToSqr(shot.eye) < 9.0)) {
					Vec3 forward = player.getLookAngle();
					Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
					double side = (player.getMainArm() == HumanoidArm.LEFT ? -1 : 1) * (shot.aiming ? 0.035 : 0.20);
					point = shot.eye.add(forward.scale(0.75)).add(right.scale(side)).add(0, shot.aiming ? -0.07 : -0.20, 0);
				}
				from = Ballistics.clearMuzzle(mc.level, player, shot.eye, point);
				com.ballistic.client.render.GrenadeEffects.muzzle(shot.eye, from);
				if (!shot.suppressed) MuzzleLight.shot(mc.level, from);
			}
			// 기존 조준선의 영점 거리에서 만나게 한다. 근거리에서는 총구와 조준선 사이의 차이가 남는다.
			Vec3 direction = shot.eye.add(shot.direction.scale(Ballistics.ZERO_DISTANCE)).subtract(from).normalize();
			ClientPlayNetworking.send(new FirePayload(shot.id, shot.pellet, shot.aiming, from, direction));
			com.ballistic.client.render.BulletFlight.spawn(mc, player.getId(), shot.id, from,
					direction.scale(shot.stats.muzzleVelocity()), shot.stats.drag());
		}
		PENDING.clear();
	}

	private static void shoot(Minecraft minecraft, LocalPlayer player, GunStats stats, long now) {
		SprintState.onShot();
		RandomSource random = player.getRandom();
		boolean aiming = AimState.isAiming();
		float spread = (aiming ? stats.aimSpread() : stats.hipSpread()) * spreadMultiplier();
		bloom = Math.min(bloom + SPREAD_PER_SHOT, SPREAD_BLOOM_MAX);
		lastShotNanos = now;
		pumpBackDue = true;
		pumpForwardDue = true;
		AmmoState.onShot(now);

		// 총성·노리쇠·탄피·화염·예광탄은 서버 응답을 기다리지 않고 바로 낸다
		boolean suppressed = com.ballistic.item.GunItem.suppressed(player.getMainHandItem());
		player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(),
				suppressed ? stats.suppressedSoundLocal() : stats.fireSoundLocal(),
				SoundSource.PLAYERS, 1.0F, 0.97F + random.nextFloat() * 0.06F, false);
		GunAnim.onShot(random);
		com.ballistic.client.render.ThirdPersonPose.onShot(player.getId());
		// 발사 입력 때의 조준 방향과 탄퍼짐을 저장하고 이 프레임의 손 자세가 정해지면 발사한다.
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 eye = player.getEyePosition(partial);
		GunRefs gun = GunRefs.get(player.getMainHandItem()).orElse(null);
		// 산탄총은 한 번에 여러 알이 나간다: 알마다 따로 퍼지고, 따로 날아가 따로 맞는다
		int pellets = GunStats.pellets(player.getMainHandItem().getItem());
		for (int pellet = 0; pellet < pellets; pellet++) {
			float spreadPitch = Math.clamp((float) random.nextGaussian(), -3.0F, 3.0F) * spread;
			float spreadYaw = Math.clamp((float) random.nextGaussian(), -3.0F, 3.0F) * spread;
			Vec3 direction = com.ballistic.gun.Ballistics.launchDirection(player.getXRot() + spreadPitch, player.getYRot() + spreadYaw,
					stats.muzzleVelocity(), stats.drag());
			int shotId = nextShotId++ & 0x3FFFFFFF;
			PENDING.add(new PendingShot(player, gun, stats, shotId, pellet, aiming, suppressed, eye, direction));
		}

		// 시점 반동: 위로, 좌우로 조금
		// 손잡이 파츠가 있으면 그만큼 줄어든다
		float recoil = aiming ? stats.aimRecoil() : stats.hipRecoil();
		float[] grip = com.ballistic.item.GunItem.recoilScale(player.getMainHandItem());
		pendingPitch += recoil * grip[0];
		pendingYaw += (random.nextFloat() - 0.5F) * recoil * 0.6F * grip[1];

		// 총 반동
		float kick = aiming ? AIM_KICK_SCALE : 1.0F;
		// 좌우는 번갈아 치고 그 위에 무작위를 조금 얹는다
		kickSide = -kickSide;
		float side = kickSide * (1.0F - KICK_RANDOMNESS) + (random.nextFloat() * 2.0F - 1.0F) * KICK_RANDOMNESS;
		float tilt = kickSide * (1.0F - KICK_RANDOMNESS) + (random.nextFloat() * 2.0F - 1.0F) * KICK_RANDOMNESS;
		// 정조준 중에는 뒤로 밀리는 양을 줄인다 (눈이 총에 붙어 있어서, 그대로 밀리면 총이 눈을 지나친다). 총구 들림은 단발 전용 총이면 줄이지 않는다
		float back = aiming ? AIM_BACK_SCALE : 1.0F;
		BACK.pending += KICK_BACK * back;
		float heavy = 1.0F;
		// 손으로만 쥐는 총(권총)은 총구가 더 크게 들린다 (gun/<총>.json 의 muzzle_flip). 조준점이 튀는 양(반동 수치)과는 별개다
		GunRefs flipRefs = gun;
		float flip = flipRefs == null ? 1.0F : flipRefs.muzzleFlip();
		// 한 발이 묵직한 총 (gun/<총>.json 의 kick): 총이 더 세게 밀리고, 화면도 더 크게 차인다
		heavy = flipRefs == null ? 1.0F : flipRefs.kick();
		// 뒤로 밀리는 거리는 2.1배까지만 키운다 (약 0.3블록): 충격 배율 그대로 키우면 총이 눈을 지나쳐 뒤로 빠져서(0.4블록 넘게) 총 속이 화면을 덮고,
		// 1.4배로 묶으면 가볍게 느껴진다.
		// 묵직함은 총구 들림과 화면 충격이 낸다
		float backHeavy = Math.min(heavy, 2.1F);
		BACK.pending += KICK_BACK * back * (backHeavy - 1.0F);
		back *= backHeavy;
		kick *= heavy;
		// 좌우로 틀어지고 기우는 것은 그만큼 키우지 않는다: 묵직한 한 발은 곧게 뒤로·위로 밀어야지, 옆으로 흔들리면 가볍게 떨리는 것으로 보인다
		float sway = Math.min(heavy, 1.2F) / heavy;
		// 화면이 좌우로 흔들리고 기우는 것은 총보다 더 키운다 (총은 곧게 밀리되, 머리는 충격에 크게 흔들린다)
		float shake = Math.min(heavy, 2.4F) / heavy;
		float viewSide = side * shake;
		float viewTilt = tilt * shake;
		side *= sway;
		tilt *= sway;
		PITCH.pending += KICK_PITCH * kick * flip * (0.9F + random.nextFloat() * 0.2F);
		YAW.pending += KICK_YAW * kick * side;
		ROLL.pending += KICK_ROLL * kick * tilt;
		HOLD_BACK_SPRING.pending += HOLD_BACK * back;
		HOLD_PITCH_SPRING.pending += HOLD_PITCH * kick;
		FLIP_SPRING.pending += (flipRefs == null ? 0.0F : flipRefs.flipHold()) * kick;
		FLIP_SLOW_SPRING.pending += (flipRefs == null ? 0.0F : flipRefs.flipSlow()) * kick;
		// 화면 충격: 발마다 위로 차고, 좌우·기울어짐은 번갈아 치며 조금만 무작위를 섞는다 (좌-우-좌-우 박자가 보인다).
		VIEW_PITCH.pending -= VIEW_PUNCH_PITCH * kick * (0.8F + random.nextFloat() * 0.4F);
		VIEW_YAW.pending += VIEW_PUNCH_YAW * kick * (viewSide * 0.6F + (random.nextFloat() * 2.0F - 1.0F) * 0.4F * shake);
		VIEW_ROLL.pending += VIEW_PUNCH_ROLL * kick * (viewTilt * 0.6F + (random.nextFloat() * 2.0F - 1.0F) * 0.4F * shake);
		VIEW_FOV.pending += FOV_PUNCH * kick;
		// 무게 층: 위로는 늘 같은 쪽으로 밀고, 좌우·기울어짐은 방향이 천천히 떠돌며 휘청인다
		heavyYawSide = Math.clamp(heavyYawSide * VIEW_HEAVY_PERSISTENCE + (random.nextFloat() * 2.0F - 1.0F) * 0.75F, -1.0F, 1.0F);
		heavyRollSide = Math.clamp(heavyRollSide * VIEW_HEAVY_PERSISTENCE + (random.nextFloat() * 2.0F - 1.0F) * 0.75F, -1.0F, 1.0F);
		HEAVY_PITCH.pending -= VIEW_HEAVY_PITCH * kick * (0.85F + random.nextFloat() * 0.3F);
		HEAVY_YAW.pending += VIEW_HEAVY_YAW * kick * shake * heavyYawSide;
		HEAVY_ROLL.pending += VIEW_HEAVY_ROLL * kick * shake * heavyRollSide;
	}

	/**
	 * 화염 방사기의 연료 한 단위. 탄도 총성도 없다 (불줄기와 소리는 FlameStream 이 낸다).
	 * 총과 화면의 움직임도 여기서 싣지 않는다: 연료를 쓰는 박자(초당 10번)에 맞춰 툭툭 실으면 한 발씩 쏘는 것처럼 느껴진다 (pressure 참고).
	 */
	private static void spray(LocalPlayer player, long now) {
		SprintState.onShot();
		lastShotNanos = now;
		AmmoState.onShot(now);
		ClientPlayNetworking.send(new FirePayload(nextShotId++ & 0x3FFFFFFF, 0, AimState.isAiming(), player.getEyePosition(), player.getLookAngle()));
	}

	/**
	 * 화염 방사기를 뿜는 동안 프레임마다 불린다: 뿜는 압력이 끊김 없이 이어지는 힘으로 실린다.
	 * 방사기가 뒤로 밀리고 분사구가 조금 들린 채 버티고 (느린 스프링이 받아서 부드럽게 밀려 갔다가, 놓으면 천천히 돌아온다),
	 * 그 위에 불길이 일렁이듯 느리고 고르지 않게 흔들리고, 잘고 거친 떨림이 얹힌다. 박자에 맞춰 툭툭 치는 충격은 없다.
	 */
	/** 화염 방사기의 화면 반동: 뿜는 동안 조준이 위로 올라가는 빠르기 (도/초) 와, 좌우로 떠도는 빠르기의 최대 (도/초). */
	private static final float FLAME_CLIMB = 16.0F;
	private static final float FLAME_DRIFT = 9.0F;

	private static void pressure(float dt, long now) {
		// 정조준해도 지향 사격과 똑같이 밀리고 떨린다 (줄이지 않는다)
		float aim = 1.0F;
		// 버티는 밀림: 약 0.22블록 (초당 싣는 양 / 스프링의 세기)
		HOLD_BACK_SPRING.pending += 26.0F * aim * dt;
		HOLD_PITCH_SPRING.pending += 40.0F * dt;
		// 일렁임: 서로 맞지 않는 주기의 느린 물결 몇 개를 더한 것 (초당 2~6번). 총과 화면에 같은 결로 조금씩 실린다
		double seconds = now / 1.0E9;
		float a = (float) (Math.sin(seconds * 13.1) * 0.5 + Math.sin(seconds * 21.7 + 1.3) * 0.3 + Math.sin(seconds * 37.3 + 2.9) * 0.2);
		float b = (float) (Math.sin(seconds * 11.3 + 4.1) * 0.5 + Math.sin(seconds * 25.9 + 0.7) * 0.3 + Math.sin(seconds * 33.1 + 5.3) * 0.2);
		float c = (float) (Math.sin(seconds * 15.7 + 2.2) * 0.5 + Math.sin(seconds * 19.3 + 3.7) * 0.3 + Math.sin(seconds * 41.9 + 1.1) * 0.2);
		HEAVY_PITCH.pending += a * 200.0F * dt;
		HEAVY_YAW.pending += b * 170.0F * dt;
		HEAVY_ROLL.pending += c * 230.0F * dt;
		HOLD_BACK_SPRING.pending += a * 9.0F * aim * dt;
		HOLD_PITCH_SPRING.pending += b * 26.0F * dt;
		// 화면 반동: 뿜는 동안 조준이 실제로 조금씩 위로 밀려 올라가고 좌우로 천천히 떠돈다 (마우스로 눌러 잡아야 한다).
		// 다른 총처럼 조준 방향 자체가 움직인다. 한 발씩 튀지 않고 이어서 밀린다
		pendingPitch += FLAME_CLIMB * dt;
		pendingYaw += c * FLAME_DRIFT * dt;
		// 거친 떨림: 뿜는 압력이 방사기를 잘게 떨게 한다. 프레임마다 아무 쪽으로나 조금씩 민다 (박자가 없어서 한 발씩 쏘는 것처럼 느껴지지 않는다).
		// 빠른 스프링이 받으므로 느린 일렁임 위에 까슬까슬한 결이 얹힌다. 세기는 프레임 수와 상관없도록 시간의 제곱근에 맞춘다
		RandomSource random = Minecraft.getInstance().player.getRandom();
		float grain = (float) Math.sqrt(dt);
		BACK.pending += (float) random.nextGaussian() * 11.0F * aim * grain;
		PITCH.pending += (float) random.nextGaussian() * 17.0F * grain;
		YAW.pending += (float) random.nextGaussian() * 13.0F * grain;
		ROLL.pending += (float) random.nextGaussian() * 22.0F * grain;
		VIEW_PITCH.pending += (float) random.nextGaussian() * 85.0F * grain;
		VIEW_YAW.pending += (float) random.nextGaussian() * 70.0F * grain;
		VIEW_ROLL.pending += (float) random.nextGaussian() * 96.0F * grain;
	}

	private static void applyViewRecoil(LocalPlayer player, float dt, long now) {
		float share = 1.0F - (float) Math.exp(-dt * VIEW_APPLY_RATE);
		float pitch = pendingPitch * share;
		float yaw = pendingYaw * share;
		pendingPitch -= pitch;
		pendingYaw -= yaw;
		recoverable += pitch * VIEW_RECOVER_FRACTION;
		float pitchDelta = -pitch;
		if (now - lastShotNanos > VIEW_RECOVER_DELAY_NANOS && recoverable > 0.0F) {
			float back = recoverable * (1.0F - (float) Math.exp(-dt * VIEW_RECOVER_RATE));
			recoverable = recoverable < 0.01F ? 0.0F : recoverable - back;
			pitchDelta += back;
		}
		if (pitchDelta == 0.0F && yaw == 0.0F) {
			return;
		}
		// 마우스로 돌릴 때처럼 이전 틱 값도 함께 옮겨야 화면이 틱 사이 보간 없이 바로 따라온다
		float newPitch = Math.clamp(player.getXRot() + pitchDelta, -90.0F, 90.0F);
		player.xRotO += newPitch - player.getXRot();
		player.setXRot(newPitch);
		player.yRotO += yaw;
		player.setYRot(player.getYRot() + yaw);
	}

	/**
	 * 1인칭 총(과 팔)에 반동 자세를 적용한다. mirror 는 왼손잡이면 -1, aim 은 정조준 진행도 (0~1),
	 * backScale 은 뒤로 밀리는 양의 배율 (조준기가 눈에 가깝거나 배율이 있으면 1 보다 작다).
	 * 정조준 중에는 총이 앞뒤로만 밀리고 들리거나 틀어지지 않는다. 총이 돌아가면 조준기가 눈에서 어긋나
	 * 조준점이 창 가장자리로 밀려나고, 어깨에 견착한 총은 실제로도 거의 곧게 뒤로 밀린다.
	 */
	public static void applyGunKick(PoseStack poseStack, float mirror, float aim, float backScale) {
		poseStack.translate(0.0F, 0.0F, (BACK.position + HOLD_BACK_SPRING.position) * backScale);
		// 정조준 중에도 총구가 들리는 총이 있다 (aim_flip): 권총은 어깨에 대지 않으므로 조준한 채로도 들린다
		var holder = net.minecraft.client.Minecraft.getInstance().player;
		float aimFlip = holder == null ? 0.0F : com.ballistic.client.render.GunRefs.get(holder.getMainHandItem()).map(com.ballistic.client.render.GunRefs::aimFlip).orElse(0.0F);
		// 단발 전용 총(권총, 산탄총)은 정조준해도 들림을 줄이지 않는다: 지향 사격과 똑같이 들린다
		if (holder != null && com.ballistic.gun.FireMode.semiOnly(holder.getMainHandItem())) {
			aimFlip = 1.0F;
		}
		// 화염 방사기도 정조준해도 똑같이 들리고 틀어진다
		if (holder != null && com.ballistic.gun.Flamethrower.is(holder.getMainHandItem())) {
			aimFlip = 1.0F;
		}
		// 저격용 소총은 정조준하면 덜 들린다 (FireMode.registerAimFlip)
		Float steady = holder == null ? null : com.ballistic.gun.FireMode.aimFlip(holder.getMainHandItem());
		if (steady != null) {
			aimFlip = steady;
		}
		float turn = 1.0F - aim * (1.0F - aimFlip);
		if (turn <= 0.0F) {
			return;
		}
		org.joml.Vector3f pivot = holder == null ? null
				: com.ballistic.client.render.GunRefs.get(holder.getMainHandItem()).map(com.ballistic.client.render.GunRefs::flipPivot).orElse(null);
		float pivotY = pivot == null ? PIVOT_Y : pivot.y();
		float pivotZ = pivot == null ? PIVOT_Z : pivot.z();
		poseStack.translate(0.0F, pivotY, pivotZ);
		poseStack.rotateDegrees(Axis.XP, (PITCH.position + HOLD_PITCH_SPRING.position + FLIP_SPRING.position + FLIP_SLOW_SPRING.position) * turn);
		poseStack.rotateDegrees(Axis.YP, mirror * YAW.position * turn);
		poseStack.rotateDegrees(Axis.ZP, mirror * ROLL.position * turn);
		poseStack.translate(0.0F, -pivotY, -pivotZ);
	}

	/** 사격으로 시야각이 넓어진 배율 (1 = 그대로). */
	public static float fovPunch() {
		return 1.0F + Math.max(0.0F, VIEW_FOV.position);
	}

	/** 사격으로 화면이 튄 정도 {피치, 요, 롤} (도). 움직임이 없으면 null. */
	public static float[] viewPunch() {
		viewPunch[0] = (VIEW_PITCH.position + HEAVY_PITCH.position) * VIEW_SHAKE_SCALE;
		viewPunch[1] = (VIEW_YAW.position + HEAVY_YAW.position) * VIEW_SHAKE_SCALE;
		viewPunch[2] = (VIEW_ROLL.position + HEAVY_ROLL.position) * VIEW_SHAKE_SCALE;
		if (Math.abs(viewPunch[0]) + Math.abs(viewPunch[1]) + Math.abs(viewPunch[2]) < 0.002F) {
			return null;
		}
		return viewPunch;
	}
}
