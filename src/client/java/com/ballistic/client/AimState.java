package com.ballistic.client;

import com.ballistic.ModComponents;
import com.ballistic.client.render.GunRefs;
import com.ballistic.client.render.PartRefs;
import net.minecraft.resources.Identifier;
import com.ballistic.client.render.SwapAnim;
import com.ballistic.gun.AimPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** 정조준 상태. 총을 주 손에 들고 우클릭하면 켜지고 다시 누르면 꺼진다. 클라이언트 표시 전용. */
public final class AimState {
	/** 조준 전환에 걸리는 틱 수. */
	private static final float TRANSITION_TICKS = 4.0F;
	/** 스코프의 공통 1배 기준은 기본 수직 시야각 70도다. */
	private static final double SCOPE_HALF_TAN = Math.tan(Math.toRadians(70.0 * 0.5));
	/**
	 * 배율 스코프는 조준에 더 오래 걸린다: 배율 1 마다 이만큼(틱) 더한다. 크고 무거운 스코프일수록 눈에 맞추는 데 시간이 든다.
	 * 기계식·레드도트·홀로그램 0.20초, 2배 0.22초, 3배 0.25초, 4배 0.27초, 6배 0.32초.
	 * 가변 배율 스코프는 지금 고른 배율이 아니라 최대 배율로 친다 (스코프 자체의 크기가 기준이다).
	 */
	private static final float TICKS_PER_MAGNIFICATION = 0.5F;
	/** 조준을 풀 때는 들어갈 때보다 빠르다 (걸리는 시간의 비율). */
	private static final float LOWER_TIME_SCALE = 0.75F;
	/** 들고 있는 총의 조준기로 조준에 들어가는 데 걸리는 틱 수. */
	private static float transitionTicks = TRANSITION_TICKS;
	/** 평소 / 정조준 때 걷기 흔들림과 시점 회전 흔들림에 곱하는 배율. */
	private static final float HIP_SWAY_SCALE = 0.5F;
	private static final float AIM_SWAY_SCALE = 0.1F;

	private static boolean aiming;
	private static boolean useWasDown;
	private static boolean sentAiming;
	private static float progress;
	private static float oldProgress;
	private static float fovScale = 1.0F;
	/** 들고 있는 총의 조준기 배율. 배율이 없는 조준기는 0 (그때는 fovScale 을 쓴다). */
	private static float magnification;
	private static float magnificationTarget;
	/** 화면 확대 스프링: 지금 배율의 로그와 그 속도, 마지막으로 계산한 시각. */
	private static float zoomLog;
	private static float zoomVelocity;
	private static long zoomNanos;
	/**
	 * 스프링의 빠르기 (조준 시간 동안 도는 라디안)와 감쇠비. 감쇠비 1 은 목표를 지나치지 않는 가장 빠른 움직임이다:
	 * 처음에 확 당겨 들어가고 끝에서 부드럽게 붙는다. 조준 시간의 약 2/3 지점에서 90% 에 닿는다.
	 */
	private static final float ZOOM_SPRING_TURNS = 6.0F;
	private static final float ZOOM_SPRING_DAMPING = 1.0F;
	/** 휠 한 칸에 바뀌는 배율. */
	private static final float MAGNIFICATION_STEP = 0.5F;
	/** 들고 있는 가변 배율 스코프 (없으면 null)와 그 배율 범위, 스코프마다 고른 배율. */
	private static Identifier variableSight;
	private static float minMagnification;
	private static float maxMagnification;
	private static final java.util.Map<Identifier, Float> CHOSEN = new java.util.HashMap<>();
	/** 지금 화면이 정조준으로 확대된 배율 (1 = 확대 없음). 시야각을 계산할 때마다 갱신된다. */
	private static float worldZoom = 1.0F;

	private AimState() {
	}

	public static void tick(Minecraft minecraft) {
		GunRefs refs = minecraft.player == null ? null : GunRefs.get(minecraft.player.getMainHandItem()).orElse(null);
		boolean useDown = minecraft.gui.screen() == null && minecraft.options.keyUse.isDown();
		if (refs == null) {
			aiming = false;
		} else {
			GunRefs.Aim sight = refs.aim(minecraft.player.getMainHandItem());
			fovScale = sight.fovScale();
			// 배율 스코프는 화면 전체를 그 배율만큼 확대한다 (렌즈 안을 원래 해상도로 보이게 하려고).
			// 가변 배율이면 휠로 고른 배율을 쓴다 (스코프 종류마다 기억한다. 처음에는 최대 배율)
			PartRefs.Lens lens = sight.lens();
			// 파츠(무거운 개머리판 등)에 따라 정조준 시간이 달라진다
			transitionTicks = (TRANSITION_TICKS
					+ (lens == null ? 0.0F : Math.max(lens.magnification() - 1.0F, 0.0F) * TICKS_PER_MAGNIFICATION))
					* com.ballistic.item.GunItem.aimTimeScale(minecraft.player.getMainHandItem());
			Identifier sightId = minecraft.player.getMainHandItem().get(ModComponents.SIGHT);
			if (lens == null) {
				variableSight = null;
				magnificationTarget = 0.0F;
			} else if (lens.variable() && sightId != null) {
				variableSight = sightId;
				minMagnification = lens.minMagnification();
				maxMagnification = lens.magnification();
				magnificationTarget = Math.clamp(CHOSEN.getOrDefault(sightId, maxMagnification), minMagnification, maxMagnification);
			} else {
				variableSight = null;
				magnificationTarget = lens.magnification();
			}
			// 총을 꺼내는 동안에는 조준할 수 없다
			if (useDown && !useWasDown && SwapAnim.ready()) {
				aiming = !aiming;
			}
		}
		useWasDown = useDown;
		// 다른 플레이어가 3인칭 자세를 볼 수 있도록 바뀔 때마다 서버에 알린다
		if (minecraft.player == null) {
			sentAiming = false;
		} else if (aiming != sentAiming && ClientPlayNetworking.canSend(AimPayload.TYPE)) {
			sentAiming = aiming;
			ClientPlayNetworking.send(new AimPayload(aiming));
		}
		oldProgress = progress;
		progress = Math.clamp(progress + (aiming ? 1.0F / transitionTicks
				: -1.0F / Math.max(transitionTicks * LOWER_TIME_SCALE, TRANSITION_TICKS)), 0.0F, 1.0F);
	}

	/** 조준을 푼다 (총을 바꿨을 때). */
	public static void cancel() {
		aiming = false;
	}

	public static boolean isAiming() {
		return aiming;
	}

	/** 0(평소) ~ 1(정조준), 부드럽게 보간된 값. */
	public static float progress(float partialTicks) {
		float linear = Mth.lerp(partialTicks, oldProgress, progress);
		return linear * linear * (3.0F - 2.0F * linear);
	}

	public static float swayScale(float partialTicks) {
		return Mth.lerp(progress(partialTicks), HIP_SWAY_SCALE, AIM_SWAY_SCALE);
	}

	public static float fovMultiplier(float partialTicks) {
		return Mth.lerp(progress(partialTicks), 1.0F, fovScale);
	}

	/**
	 * 정조준에 따라 좁힌 시야각 (도).
	 * <p>
	 * 화면 확대는 조준 진행도를 그대로 따라가지 않고 스프링으로 움직인다. 진행도대로 옮기면 일정한 속도로 밀려 들어가서
	 * 기계 같아 보인다. 스프링은 빠르게 당겨 들어가다가 목표에 가까워질수록 느려지며 붙는다 (쫀득한 느낌). 목표를 지나치지는 않는다.
	 * 조준을 풀 때와 휠로 배율을 바꿀 때도 같은 스프링을 탄다.
	 * <ul>
	 * <li>스프링은 배율의 로그를 움직인다. 2배에서 4배로 가는 것과 3배에서 6배로 가는 것이 같은 크기의 움직임이 되도록.</li>
	 * <li>빠르기는 조준에 걸리는 시간(배율이 높으면 길다)에 맞춘다.</li>
	 * <li>스코프는 공통 기준 시야각에서 배율을 적용한다. 그 밖의 조준기는 개인 시야각에 fovScale 을 곱한다.</li>
	 * </ul>
	 */
	public static float zoomFov(float fov, float partialTicks) {
		long now = System.nanoTime();
		float dt = Math.clamp((now - zoomNanos) / 1.0E9F, 0.0F, 0.1F);
		zoomNanos = now;
		magnification = magnificationTarget;
		double halfTan = Math.tan(Math.toRadians(fov * 0.5));
		// 개인 시야각이 스코프보다 좁으면 상대 배율이 1 미만이어야 같은 시야각에 도달한다.
		float target = 0.0F;
		if (aiming) {
			double aimedHalfTan = magnification >= 1.0F
					? SCOPE_HALF_TAN / magnification
					: Math.tan(Math.toRadians(fov * fovScale * 0.5));
			target = (float) Math.log(halfTan / aimedHalfTan);
		}
		// 스프링의 빠르기: 조준에 걸리는 시간 안에 목표 근처에 닿게
		float seconds = (aiming ? transitionTicks : Math.max(transitionTicks * LOWER_TIME_SCALE, TRANSITION_TICKS)) * 0.05F;
		float speed = ZOOM_SPRING_TURNS / seconds;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			zoomVelocity += ((target - zoomLog) * speed * speed - 2.0F * ZOOM_SPRING_DAMPING * speed * zoomVelocity) * step;
			zoomLog += zoomVelocity * step;
		}
		if (Math.abs(target - zoomLog) < 1.0E-4F && Math.abs(zoomVelocity) < 1.0E-3F) {
			zoomLog = target;
			zoomVelocity = 0.0F;
		}
		worldZoom = (float) Math.exp(zoomLog);
		return (float) Math.toDegrees(2.0 * Math.atan(halfTan / worldZoom));
	}

	/** 가변 스코프의 1초점면 조준선은 최대 배율에서 원본 크기다.
	 * 투영 행렬의 세로 배율은 1/tan(FOV/2)이므로 줌 전환 중에도 화면의 표적과 같은 비율로 변한다. */
	public static float reticleScale(PartRefs.Lens lens, float projectionY) {
		if (!lens.variable()) return 1.0F;
		double power = SCOPE_HALF_TAN * Math.abs(projectionY);
		return (float) (Math.clamp(power, lens.minMagnification(), lens.magnification()) / lens.magnification());
	}

	/** 지금의 조준기 배율 (가변 배율이면 휠로 고른 값). 배율이 없는 조준기는 0. */
	public static float scopeMagnification() {
		return magnification;
	}

	/** 가변 배율 스코프로 조준 중이면 고른 배율, 아니면 0. 화면 표시에 쓴다. */
	public static float variableMagnification() {
		return aiming && variableSight != null ? magnificationTarget : 0.0F;
	}

	/**
	 * 마우스 휠을 굴렸다. 가변 배율 스코프로 조준 중이면 배율을 바꾸고 true 를 돌려준다 (핫바가 넘어가지 않게).
	 * wheel 은 위로 굴리면 양수.
	 */
	public static boolean scroll(Minecraft minecraft, int wheel) {
		if (!aiming || variableSight == null || wheel == 0) {
			return false;
		}
		float chosen = Math.clamp(magnificationTarget + Math.signum(wheel) * MAGNIFICATION_STEP, minMagnification, maxMagnification);
		if (chosen != magnificationTarget && minecraft.player != null) {
			minecraft.player.playSound(net.minecraft.sounds.SoundEvents.SPYGLASS_USE, 0.35F, chosen > magnificationTarget ? 1.5F : 1.3F);
		}
		CHOSEN.put(variableSight, chosen);
		magnificationTarget = chosen;
		return true;
	}

	/** 지금 화면이 정조준으로 확대된 배율 (1 = 확대 없음). */
	public static float worldZoom() {
		return worldZoom;
	}

	/** 배율 스코프의 확대가 아직 화면에 남아 있는가 (조준을 푼 뒤에도 확대가 다 풀릴 때까지는 참이다). */
	private static boolean scopeZoomed;

	/**
	 * 마우스 감도에 곱할 값. 배율 스코프로 조준하는 동안에는 화면이 확대된 만큼 감도를 낮춰서,
	 * 마우스를 같은 만큼 움직이면 화면의 조준점도 같은 만큼 움직이게 한다. 그 밖에는 1.
	 * <p>
	 * 확대는 한순간에 되지 않고 스프링을 타고 들어가고 나온다 (zoomFov). 감도도 지금 화면에 실제로 걸려 있는 확대를 그대로
	 * 따라간다: 들어가는 동안 점점 낮아지고, 조준을 풀면 확대가 풀리는 만큼 점점 돌아온다. 조준을 푸는 순간 감도만 먼저
	 * 원래대로 튀면, 아직 확대된 화면이 마우스에 크게 휙 돌아간다.
	 */
	public static float sensitivityScale() {
		if (aiming) {
			scopeZoomed = magnification >= 1.0F;
		} else if (Math.abs(worldZoom - 1.0F) <= 0.001F) {
			scopeZoomed = false;
		}
		return scopeZoomed ? 1.0F / worldZoom : 1.0F;
	}
}
