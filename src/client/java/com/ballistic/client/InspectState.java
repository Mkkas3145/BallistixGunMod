package com.ballistic.client;

import com.ballistic.ModSounds;
import com.ballistic.client.render.GunRefs;
import com.ballistic.client.render.InspectAnim;
import com.ballistic.client.render.SwapAnim;
import com.ballistic.gun.ReloadTiming;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * 총기 둘러보기. 키를 누르면 총을 들어 올려 이리저리 살펴보고 약실을 확인한다. 보여 주기만 하는 동작이라 클라이언트에서만 돈다.
 * 쏘거나, 조준하거나, 재장전하거나, 달리거나, 무기를 바꾸면 바로 그만둔다.
 */
public final class InspectState {
	/** 둘러보기 한 번에 걸리는 시간. */
	private static final long DURATION_NANOS = 4_600_000_000L;
	/** 장전손잡이를 놓아 노리쇠가 전진하는 소리의 크기와 높낮이 (빈 총 재장전 때보다 작고 가볍게). */
	private static final float RELEASE_VOLUME = 0.55F;
	private static final float RELEASE_PITCH = 1.1F;

	private static final KeyMapping INSPECT_KEY = new KeyMapping("key.ballistic.inspect", InputConstants.Type.KEYBOARD,
			InputConstants.KEY_G, KeyMapping.Category.GAMEPLAY);

	private static boolean active;
	private static long startNanos;
	private static boolean releasePlayed;

	private InspectState() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(INSPECT_KEY);
	}

	public static void tick(Minecraft minecraft) {
		boolean pressed = false;
		while (INSPECT_KEY.consumeClick()) {
			pressed = true;
		}
		LocalPlayer player = minecraft.player;
		if (pressed && player != null && !active && !interrupted(minecraft, player)) {
			active = true;
			startNanos = System.nanoTime();
			releasePlayed = false;
		}
	}

	/** 둘러볼 수 없는 상황인가. */
	private static boolean interrupted(Minecraft minecraft, LocalPlayer player) {
		return GunRefs.get(player.getMainHandItem()).isEmpty() || player.isSpectator() || !SwapAnim.ready()
				|| AmmoState.isReloading() || FireModeState.progress() >= 0.0F || AimState.isAiming() || (player.isSprinting() && !player.isCrouching() && !player.getAbilities().flying)
				|| (minecraft.gui.screen() == null && minecraft.options.keyAttack.isDown());
	}

	/** 매 프레임: 끊어야 하면 끊고, 때가 되면 소리를 낸다. 사격 처리보다 먼저 불린다. */
	public static void frame(Minecraft minecraft, LocalPlayer player, long now) {
		if (!active) {
			return;
		}
		if (interrupted(minecraft, player)) {
			cancel();
			return;
		}
		float progress = (now - startNanos) / (float) DURATION_NANOS;
		float lead = ReloadTiming.BOLT_RELEASE_LEAD * 1.0E9F / DURATION_NANOS;
		if (!releasePlayed && progress >= InspectAnim.RELEASE - lead) {
			releasePlayed = true;
			player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(), ModSounds.HK416_BOLT_RELEASE_LOCAL,
					SoundSource.PLAYERS, RELEASE_VOLUME, RELEASE_PITCH, false);
		}
		if (progress >= 1.0F) {
			active = false;
		}
	}

	public static void cancel() {
		if (active) {
			active = false;
			InspectAnim.onCancel(progressAt(System.nanoTime()));
		}
	}

	/** 진행도 0~1, 둘러보는 중이 아니면 -1. */
	public static float progress() {
		return active ? progressAt(System.nanoTime()) : -1.0F;
	}

	private static float progressAt(long now) {
		return Math.clamp((now - startNanos) / (float) DURATION_NANOS, 0.0F, 1.0F);
	}

	public static float seconds() {
		return DURATION_NANOS / 1.0E9F;
	}
}
