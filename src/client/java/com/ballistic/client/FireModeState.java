package com.ballistic.client;

import com.ballistic.ModSounds;
import com.ballistic.client.render.FireModeAnim;
import com.ballistic.client.render.GunRefs;
import com.ballistic.client.render.SwapAnim;
import com.ballistic.gun.FireMode;
import com.ballistic.gun.FireModePayload;
import com.ballistic.gun.GunStats;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 발사 모드 바꾸기. 키를 누르면 조정간을 돌리는 짧은 동작을 하고, 조정간이 딸깍 걸리는 순간에 모드가 바뀐다.
 * 그 순간까지는 쏠 수 없다 (손이 조정간에 가 있다). 재장전하거나 무기를 바꾸면 그만두고, 걸리기 전이었으면 모드는 그대로다.
 */
public final class FireModeState {
	private static final KeyMapping MODE_KEY = new KeyMapping("key.ballistic.fire_mode", InputConstants.Type.KEYBOARD,
			InputConstants.KEY_B, KeyMapping.Category.GAMEPLAY);
	/** 서버가 바뀐 모드를 돌려줄 때까지 내가 고른 모드를 믿는 시간. */
	private static final long TRUST_NANOS = 2_000_000_000L;

	/** 소리 파일의 처음부터 딸깍하는 순간까지의 시간. */
	private static final long SOUND_LEAD_NANOS = 60_000_000L;

	private static boolean active;
	private static boolean sweep;
	private static long startNanos;
	private static long durationNanos;
	private static FireMode from = FireMode.AUTO;
	private static FireMode to = FireMode.AUTO;
	private static boolean applied;
	private static boolean soundPlayed;
	private static Item gunItem;
	private static int gunSlot;
	/** 서버의 답을 기다리는 동안 쓰는 모드 (없으면 null). */
	private static FireMode chosen;
	private static long chosenNanos;

	private FireModeState() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(MODE_KEY);
	}

	public static void tick(Minecraft minecraft) {
		boolean pressed = false;
		while (MODE_KEY.consumeClick()) {
			pressed = true;
		}
		LocalPlayer player = minecraft.player;
		if (!pressed || player == null || active || minecraft.gui.screen() != null) {
			return;
		}
		ItemStack gun = player.getMainHandItem();
		if (GunStats.get(gun).isEmpty() || FireMode.semiOnly(gun) || player.isSpectator() || !SwapAnim.ready() || AmmoState.isReloading()) {
			return;
		}
		InspectState.cancel();
		active = true;
		applied = false;
		soundPlayed = false;
		sweep = GunRefs.get(gun).map(refs -> refs.selector() != null && refs.selector().sweep()).orElse(false);
		startNanos = System.nanoTime();
		durationNanos = (long) (FireModeAnim.seconds(sweep) * 1.0E9F);
		from = mode(gun);
		to = from.next();
		gunItem = gun.getItem();
		gunSlot = player.getInventory().getSelectedSlot();
	}

	/** 매 프레임: 끊어야 하면 끊고, 조정간이 걸리는 순간에 모드를 바꾼다. 사격 처리보다 먼저 불린다. */
	public static void frame(Minecraft minecraft, LocalPlayer player, long now) {
		if (!active) {
			return;
		}
		ItemStack gun = player.getMainHandItem();
		if (gun.getItem() != gunItem || player.getInventory().getSelectedSlot() != gunSlot || AmmoState.isReloading()
				|| !SwapAnim.ready()) {
			active = false;
			return;
		}
		float progress = (now - startNanos) / (float) durationNanos;
		// 소리 파일에서 딸깍하는 순간이 조정간이 걸리는 순간에 오도록 그만큼 먼저 튼다
		if (!soundPlayed && progress >= FireModeAnim.click(sweep) - SOUND_LEAD_NANOS / (float) durationNanos) {
			soundPlayed = true;
			player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(), ModSounds.FIRE_SELECTOR,
					SoundSource.PLAYERS, 1.0F, 1.0F, false);
		}
		if (!applied && progress >= FireModeAnim.click(sweep)) {
			applied = true;
			chosen = to;
			chosenNanos = now;
			if (ClientPlayNetworking.canSend(FireModePayload.TYPE)) {
				ClientPlayNetworking.send(new FireModePayload(to.ordinal()));
			}
		}
		if (progress >= 1.0F) {
			active = false;
		}
	}

	/** 이 총의 지금 발사 모드. 방금 바꿨으면 서버의 답이 오기 전에도 바꾼 모드다. */
	public static FireMode mode(ItemStack gun) {
		FireMode stored = FireMode.of(gun);
		if (chosen != null) {
			if (stored == chosen || gun.getItem() != gunItem || System.nanoTime() - chosenNanos > TRUST_NANOS) {
				chosen = null;
			} else {
				return chosen;
			}
		}
		return stored;
	}

	/** 조정간을 돌리는 중이라 아직 쏠 수 없는가. */
	public static boolean blocksFire() {
		return active && !applied;
	}

	/** 진행도 0~1, 바꾸는 중이 아니면 -1. */
	public static float progress() {
		return active ? Math.clamp((System.nanoTime() - startNanos) / (float) durationNanos, 0.0F, 1.0F) : -1.0F;
	}

	public static boolean sweep() {
		return sweep;
	}

	/** 바꾸기 전 / 바꾼 뒤의 모드 (바꾸는 중에만 뜻이 있다). */
	public static FireMode from() {
		return from;
	}

	public static FireMode to() {
		return to;
	}
}
