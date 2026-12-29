package com.ballistic.client;

import com.ballistic.ModSounds;
import com.ballistic.gun.GunReload;
import com.ballistic.gun.GunStats;
import com.ballistic.gun.ReloadPayload;
import com.ballistic.gun.ReloadTiming;
import com.mojang.blaze3d.platform.InputConstants;
import com.ballistic.client.render.ReloadAnim;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * 클라이언트 쪽 장탄수와 재장전.
 * 장탄수의 기준은 서버(총 아이템에 저장)지만, 쏜 직후에는 서버 값이 늦게 오므로 화면에 쓸 값을 따로 센다.
 */
public final class AmmoState {
	/** 쏜 뒤 이 시간 동안은 서버가 보낸(늦은) 장탄수로 덮어쓰지 않는다. */
	private static final long SERVER_SETTLE_NANOS = 400_000_000L;

	private static final KeyMapping RELOAD_KEY = new KeyMapping("key.ballistic.reload", InputConstants.Type.KEYBOARD,
			InputConstants.KEY_R, KeyMapping.Category.GAMEPLAY);

	private static ItemStack trackedGun = ItemStack.EMPTY;
	private static int predicted;
	private static int lastServer;
	private static long lastShotNanos;

	private static boolean reloading;
	private static long reloadStartNanos;
	private static long reloadNanos;
	/** 이번 재장전의 시간표와, 그 소리들 중 이미 튼 것. */
	private static ReloadTiming.Profile profile;
	private static boolean[] cuePlayed = new boolean[0];
	private static boolean fromEmpty;

	private AmmoState() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(RELOAD_KEY);
	}

	public static void tick(Minecraft minecraft) {
		boolean pressed = false;
		while (RELOAD_KEY.consumeClick()) {
			pressed = true;
		}
		com.ballistic.client.render.ThrowAnim.tick(minecraft,pressed);
		if (pressed && minecraft.player != null && !com.ballistic.client.render.ThrowAnim.holding(minecraft.player)) {
			tryReload(minecraft.player);
		}
	}

	/** 매 프레임: 들고 있는 총에 맞춰 장탄수와 재장전 상태를 갱신한다. */
	public static void frame(Minecraft minecraft, LocalPlayer player, long now) {
		ItemStack gun = player.getMainHandItem();
		GunStats stats = GunStats.get(gun).orElse(null);
		if (stats == null) {
			trackedGun = ItemStack.EMPTY;
			reloading = false;
			return;
		}
		int server = GunReload.loaded(gun);
		// 장탄수가 바뀌면 서버가 새 ItemStack 을 보내므로, 같은 총인지는 아이템과 선택 칸으로 본다
		boolean sameGun = !trackedGun.isEmpty() && trackedGun.getItem() == gun.getItem() && trackedSlot == player.getInventory().getSelectedSlot();
		if (!sameGun) {
			reloading = false;
			predicted = server;
			lastServer = server;
		} else if (server != lastServer) {
			// 늘어났으면 재장전이 끝난 것, 쏘지 않고 있었으면 서버 값이 맞다
			if (server > lastServer || now - lastShotNanos > SERVER_SETTLE_NANOS) {
				predicted = server;
			}
			lastServer = server;
		} else if (now - lastShotNanos > SERVER_SETTLE_NANOS && !reloading) {
			predicted = server;
		}
		trackedGun = gun;
		trackedSlot = player.getInventory().getSelectedSlot();
		if (!sameGun) {
			com.ballistic.client.render.GunAnim.reset();
			reloadQueued = false;
		} else if (reloadQueued && !com.ballistic.client.render.GunAnim.pumping()) {
			reloadQueued = false;
			tryReload(player);
		}

		if (reloading) {
			float progress = (now - reloadStartNanos) / (float) reloadNanos;
			java.util.List<ReloadTiming.Cue> cues = profile.cues();
			for (int i = 0; i < cues.size(); i++) {
				ReloadTiming.Cue cue = cues.get(i);
				if (!cuePlayed[i] && (!cue.emptyOnly() || fromEmpty) && progress >= cue.progress() - lead(cue.lead())) {
					cuePlayed[i] = true;
					play(player, cue.soundLocal(), cue.volume(), cue.pitch());
				}
			}
			if (progress >= 1.0F) {
				reloading = false;
			}
		}
	}

	private static int trackedSlot = -1;
	/** 펌프가 끝나기를 기다리는 재장전이 있는가. */
	private static boolean reloadQueued;

	private static void play(LocalPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playLocalSound(player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
	}

	public static void tryReload(LocalPlayer player) {
		ItemStack gun = player.getMainHandItem();
		GunStats stats = GunStats.get(gun).orElse(null);
		if (stats == null || reloading || player.isSpectator() || !GunReload.canReload(player, gun, stats)
				|| predicted >= GunReload.full(gun, stats, predicted)) {
			return;
		}
		// 쏜 뒤 펌프를 당기는 중이면 그것이 끝난 뒤에 시작한다 (손이 펌프에 있다)
		if (com.ballistic.client.render.GunAnim.pumping()) {
			reloadQueued = true;
			return;
		}
		reloading = true;
		reloadStartNanos = System.nanoTime();
		// 걸리는 시간과 시간표는 총마다, 그리고 빈 총인지에 따라 다르다
		fromEmpty = predicted <= 0;
		reloadNanos = stats.reloadTicks(fromEmpty) * 50_000_000L;
		profile = stats.reload(fromEmpty);
		// 한 발씩 넣는 총: 넣을 수 있는 만큼만 넣고, 걸리는 시간도 그 수에 따른다 (서버의 GunReload.start 와 같은 계산)
		reloadRounds = 0;
		reloadBulk = false;
		reloadStartLoaded = predicted;
		int room = com.ballistic.item.GunItem.reloadCapacity(gun, stats, predicted) - predicted;
		reloadFill = player.hasInfiniteMaterials() ? room
				: Math.min(room, GunReload.reserve(player, stats.ammo()) * GunStats.ammoUnits(gun.getItem()));
		if (ReloadTiming.perRound(gun.getItem())) {
			int need = com.ballistic.item.GunItem.reloadCapacity(gun, stats, predicted) - predicted;
			reloadRounds = player.hasInfiniteMaterials() ? need : Math.min(need, GunReload.reserve(player, stats.ammo()));
			reloadBulk = ReloadTiming.bulk(gun.getItem(), predicted, reloadRounds, stats.magazineSize());
			reloadNanos = ReloadTiming.roundsTicks(gun.getItem(), reloadRounds, reloadBulk, fromEmpty) * 50_000_000L;
			profile = ReloadTiming.roundsProfile(gun.getItem(), reloadRounds, reloadBulk, fromEmpty);
		}
		cuePlayed = new boolean[profile.cues().size()];
		ClientPlayNetworking.send(new ReloadPayload());
	}

	/**
	 * 한 발씩 넣는 재장전을 일찍 끝낸다: 지금 넣고 있는 한 발까지만 넣고 닫는다 (아직 여는 중이면 첫 발까지).
	 * 재장전의 앞부분은 넣을 탄 수와 상관없이 같으므로, 넣을 탄 수만 줄이면 지금 시각에서 그대로 이어진다.
	 */
	private static void stopEarly(LocalPlayer player) {
		net.minecraft.world.item.Item gun = player.getMainHandItem().getItem();
		if (!ReloadTiming.perRound(gun) || reloadBulk || reloadRounds <= 1) {
			return;
		}
		ReloadTiming.RoundTimes times = ReloadTiming.times(gun);
		float seconds = (System.nanoTime() - reloadStartNanos) / 1.0E9F;
		float open = ReloadTiming.roundsOpen(gun, fromEmpty);
		int first = times.portLoad(fromEmpty) ? 1 : 0;         // 여는 부분에서 따로 넣는 첫 발
		int steps = seconds < open ? 1 - first : (int) ((seconds - open) / times.each()) + 1;
		int rounds = first + steps;
		if (rounds >= reloadRounds) {
			return;
		}
		reloadRounds = rounds;
		reloadNanos = ReloadTiming.roundsTicks(gun, rounds, false, fromEmpty) * 50_000_000L;
		profile = ReloadTiming.roundsProfile(gun, rounds, false, fromEmpty);
		// 소리의 시간표가 바뀌었다: 이미 지난 순간의 소리는 튼 것으로 친다
		float total = reloadNanos / 1.0E9F;
		cuePlayed = new boolean[profile.cues().size()];
		for (int i = 0; i < cuePlayed.length; i++) {
			ReloadTiming.Cue cue = profile.cues().get(i);
			cuePlayed[i] = cue.progress() * total - cue.lead() <= seconds;
		}
		ClientPlayNetworking.send(new com.ballistic.gun.ReloadStopPayload(rounds));
	}

	/** 초 단위 앞당김을 재장전 진행도로 바꾼다. */
	private static float lead(float seconds) {
		return seconds * 1.0E9F / reloadNanos;
	}

	/** 게임이 멈춰 있던 시간만큼 재장전 진행을 미룬다. */
	public static void onPaused(long nanos) {
		if (reloading) {
			reloadStartNanos += nanos;
		}
	}

	public static boolean isReloading() {
		return reloading;
	}

	/** 지금 쏠 수 있는 탄이 있는가. */
	public static boolean hasRound() {
		return !reloading && predicted > 0;
	}

	public static void onShot(long now) {
		predicted = Math.max(0, predicted - 1);
		lastShotNanos = now;
	}

	/** 빈 총의 방아쇠를 당겼다: 딸깍 소리를 내고, 탄약이 있으면 재장전한다. */
	public static void onDryFire(LocalPlayer player) {
		if (reloading) {
			// 한 발씩 넣는 재장전은 방아쇠를 당기면 일찍 끝낸다
			stopEarly(player);
			return;
		}
		if (hasRound()) {
			// 연료가 있지만 물속에서 점화되지 않은 경우
			play(player, SoundEvents.DISPENSER_FAIL, 0.6F, 1.8F);
		} else {
			play(player, ModSounds.DRY_FIRE, 0.8F, 1.0F);
		}
		tryReload(player);
	}

	public static int loaded() {
		return predicted;
	}

	/** 재장전 진행도 0~1, 재장전 중이 아니면 -1. */
	public static float reloadProgress() {
		if (!reloading) {
			return -1.0F;
		}
		return Math.clamp((System.nanoTime() - reloadStartNanos) / (float) reloadNanos, 0.0F, 1.0F);
	}

	/** 한 발씩 넣는 재장전에서 넣을 탄 수 (그런 총이 아니면 0) / 재장전을 시작할 때 들어 있던 탄 수 / 이번 재장전을 가리는 값. */
	public static int reloadRounds() {
		return reloadRounds;
	}

	public static int reloadStartLoaded() {
		return reloadStartLoaded;
	}

	public static long reloadId() {
		return reloadStartNanos;
	}

	/** 이번 재장전은 묶음(스피드로더)으로 한 번에 넣는가. */
	public static boolean reloadBulk() {
		return reloadBulk;
	}

	private static boolean reloadBulk;
	private static int reloadFill;

	/** 이번(또는 마지막) 재장전으로 들어가는 탄 수 (빈 자리와 가진 탄약 가운데 적은 쪽). */
	public static int reloadFill() {
		return reloadFill;
	}
	private static int reloadRounds;
	private static int reloadStartLoaded;

	/** 재장전에 걸리는 시간 (초). */
	public static float reloadSeconds() {
		return reloadNanos / 1.0E9F;
	}

	/** 이번(또는 마지막) 재장전의 시간표. 아직 한 번도 재장전하지 않았으면 null. */
	public static ReloadTiming.Profile reloadProfile() {
		return profile;
	}

	/** 이번 재장전이 빈 총에서 시작했는가 (장전손잡이를 당겨야 한다). */
	public static boolean reloadFromEmpty() {
		return fromEmpty;
	}
}
