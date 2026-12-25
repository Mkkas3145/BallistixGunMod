package com.ballistic.gun;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import com.ballistic.ModComponents;
import com.ballistic.ModSounds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 서버 쪽 재장전. 모션에서 탄창을 꽂는 순간에 인벤토리의 탄약을 총으로 옮긴다 (그 뒤에 총을 바꿔도 장전된 채로 남는다).
 * 탄창을 꽂기 전에 총을 바꾸면 취소된다. 남은 동작(탄창 치기, 노리쇠 풀기)이 끝날 때까지는 쏠 수 없다.
 */
public final class GunReload {
	/** rounds 는 한 발씩 넣는 재장전에서 넣을 탄 수 (그런 총이 아니면 0), inserted 는 그중 이미 넣은 수, bulk 는 묶음으로 한 번에 넣는가. */
	private record Pending(Item gun, int slot, int startTick, int finishTick, int reloadTicks, boolean fromEmpty, boolean filled,
			ReloadTiming.Profile profile, int rounds, int inserted, boolean bulk) {
	}

	private static final Map<ServerPlayer, Pending> PENDING = new WeakHashMap<>();

	private GunReload() {
	}

	public static int loaded(ItemStack gun) {
		return gun.getOrDefault(ModComponents.AMMO, 0);
	}

	/** 인벤토리에 있는 탄약 수. */
	public static int reserve(Player player, Item ammo) {
		Inventory inventory = player.getInventory();
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(ammo)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	/**
	 * 재장전을 시작할 수 있는가 (탄창이 덜 찼고 탄약이 있다). 클라이언트도 같은 조건을 쓴다.
	 * 장전된 탄이 탄창 용량보다 적어야 한다: 탄창 용량만큼 차 있으면(빈 총을 재장전한 직후 등) 약실의 한 발을 더 얻으려고
	 * 곧바로 또 재장전할 수 없다. 쏴서 탄창이 줄어야 다시 할 수 있다.
	 */
	public static boolean canReload(Player player, ItemStack gun, GunStats stats) {
		return loaded(gun) < full(gun, stats, loaded(gun)) && (player.hasInfiniteMaterials() || reserve(player, stats.ammo()) > 0);
	}

	/**
	 * 장전된 탄이 이 수에 못 미쳐야 재장전할 수 있다. 쏜 적이 있으면 약실의 한 발까지 친 용량이고,
	 * 재장전하고 아직 쏘지 않았으면 탄창 용량이다 (갓 재장전한 총을 또 재장전해 한 발을 더 얻지 못하게).
	 */
	public static int full(ItemStack gun, GunStats stats, int loaded) {
		int capacity = com.ballistic.item.GunItem.reloadCapacity(gun, stats, loaded);
		return gun.has(ModComponents.RELOADED) ? Math.min(com.ballistic.item.GunItem.magazineSize(gun, stats), capacity) : capacity;
	}

	public static boolean isReloading(ServerPlayer player) {
		return PENDING.containsKey(player);
	}

	public static void start(ServerPlayer player) {
		ItemStack gun = player.getMainHandItem();
		GunStats stats = GunStats.get(gun).orElse(null);
		if (stats == null || player.isSpectator() || !player.isAlive() || PENDING.containsKey(player)
				|| !canReload(player, gun, stats)) {
			return;
		}
		// 클라이언트 시계와의 오차를 감안해 2틱 일찍 끝낸다 (클라이언트가 다시 쏠 때 탄이 이미 차 있도록)
		int now = player.level().getServer().getTickCount();
		// 걸리는 시간과 시간표는 총마다, 그리고 빈 총인지에 따라 다르다
		boolean empty = loaded(gun) <= 0;
		int ticks = stats.reloadTicks(empty);
		ReloadTiming.Profile profile = stats.reload(empty);
		// 한 발씩 넣는 총: 넣을 수 있는 만큼(빈 약실 수와 가진 탄약 가운데 적은 쪽)만 넣고, 걸리는 시간도 그 수에 따른다
		int rounds = 0;
		boolean bulk = false;
		if (ReloadTiming.perRound(gun.getItem())) {
			int need = com.ballistic.item.GunItem.reloadCapacity(gun, stats, loaded(gun)) - loaded(gun);
			rounds = player.hasInfiniteMaterials() ? need : Math.min(need, reserve(player, stats.ammo()));
			bulk = ReloadTiming.bulk(gun.getItem(), loaded(gun), rounds, stats.magazineSize());
			ticks = ReloadTiming.roundsTicks(gun.getItem(), rounds, bulk, empty);
			profile = ReloadTiming.roundsProfile(gun.getItem(), rounds, bulk, empty);
		}
		PENDING.put(player, new Pending(gun.getItem(), player.getInventory().getSelectedSlot(), now, now + Math.max(1, ticks - 2), ticks,
				empty, rounds > 0, profile, rounds, 0, bulk));
		PosePayload.broadcast(player, PosePayload.RELOAD, ticks * 2 + (empty ? 1 : 0));
	}

	/**
	 * 한 발씩 넣는 재장전을 일찍 끝낸다: 넣을 탄 수를 rounds 로 줄인다 (이미 넣은 수보다 적을 수는 없다).
	 * 남은 동작(지금 넣는 한 발, 닫기)은 그대로 제 시간만큼 걸린다.
	 */
	public static void stopEarly(ServerPlayer player, int rounds) {
		Pending pending = PENDING.get(player);
		if (pending == null || pending.rounds() <= 0 || pending.bulk() || rounds >= pending.rounds()
				|| rounds < Math.max(1, pending.inserted())) {
			return;
		}
		int ticks = ReloadTiming.roundsTicks(pending.gun(), rounds, false, pending.fromEmpty());
		PENDING.put(player, new Pending(pending.gun(), pending.slot(), pending.startTick(), pending.startTick() + Math.max(1, ticks - 2), ticks,
				pending.fromEmpty(), pending.filled(), ReloadTiming.roundsProfile(pending.gun(), rounds, false, pending.fromEmpty()),
				rounds, pending.inserted(), false));
	}

	public static void tick(MinecraftServer server) {
		if (PENDING.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		for (Iterator<Map.Entry<ServerPlayer, Pending>> iterator = PENDING.entrySet().iterator(); iterator.hasNext();) {
			Map.Entry<ServerPlayer, Pending> entry = iterator.next();
			ServerPlayer player = entry.getKey();
			Pending pending = entry.getValue();
			// 같은 총인지는 아이템 종류와 선택 칸으로 본다. ItemStack 객체는 인벤토리를 여닫을 때(특히 크리에이티브) 새것으로 바뀐다
			if (player.isRemoved() || !player.isAlive() || !player.getMainHandItem().is(pending.gun())
					|| player.getInventory().getSelectedSlot() != pending.slot()) {
				iterator.remove();
			} else {
				playSounds(player, pending, now - pending.startTick());
			}
			if (PENDING.get(player) != pending) {
				continue;
			}
			// 한 발씩 넣는 총: 탄이 들어가는 순간마다 한 발씩 는다
			while (pending.inserted() < pending.rounds()
					&& now - pending.startTick() >= Math.round(ReloadTiming.roundSeat(pending.gun(), pending.inserted(), pending.bulk(), pending.fromEmpty()) * 20.0F)) {
				fill(player, player.getMainHandItem(), 1);
				pending = new Pending(pending.gun(), pending.slot(), pending.startTick(), pending.finishTick(), pending.reloadTicks(),
						pending.fromEmpty(), true, pending.profile(), pending.rounds(), pending.inserted() + 1, pending.bulk());
				entry.setValue(pending);
			}
			// 탄창을 꽂는 순간 탄이 들어간다
			if (!pending.filled() && now - pending.startTick() >= ReloadTiming.tick(pending.profile().magIn(), 0.0F, pending.reloadTicks())) {
				fill(player, player.getMainHandItem(), Integer.MAX_VALUE);
				pending = new Pending(pending.gun(), pending.slot(), pending.startTick(), pending.finishTick(), pending.reloadTicks(),
						pending.fromEmpty(), true, pending.profile(), pending.rounds(), pending.inserted(), pending.bulk());
				entry.setValue(pending);
			}
			if (now >= pending.finishTick()) {
				iterator.remove();
				if (!pending.filled()) {
					fill(player, player.getMainHandItem(), Integer.MAX_VALUE);
				} else if (pending.inserted() < pending.rounds()) {
					fill(player, player.getMainHandItem(), pending.rounds() - pending.inserted());
				}
			}
		}
	}

	/** 재장전하는 사람 주변의 다른 플레이어에게 소리를 들려준다 (본인은 클라이언트에서 스테레오로 직접 튼다). */
	private static void playSounds(ServerPlayer player, Pending pending, int elapsed) {
		int ticks = pending.reloadTicks();
		for (ReloadTiming.Cue cue : pending.profile().cues()) {
			if ((!cue.emptyOnly() || pending.fromEmpty()) && elapsed == ReloadTiming.tick(cue.progress(), cue.lead(), ticks)) {
				play(player, cue.sound(), cue.volume(), cue.pitch());
			}
		}
	}

	private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	/** 탄약을 총으로 옮긴다. limit 는 한 번에 넣을 수 있는 가장 많은 수. */
	private static void fill(ServerPlayer player, ItemStack gun, int limit) {
		GunStats stats = GunStats.get(gun).orElse(null);
		if (stats == null) {
			return;
		}
		int loaded = loaded(gun);
		int capacity = com.ballistic.item.GunItem.reloadCapacity(gun, stats, loaded);
		int need = Math.min(capacity - loaded, limit);
		if (need <= 0) {
			return;
		}
		if (player.hasInfiniteMaterials()) {
			gun.set(ModComponents.AMMO, loaded + need);
			gun.set(ModComponents.RELOADED, net.minecraft.util.Unit.INSTANCE);
			return;
		}
		Inventory inventory = player.getInventory();
		int taken = 0;
		for (int slot = 0; slot < inventory.getContainerSize() && taken < need; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(stats.ammo())) {
				int take = Math.min(need - taken, stack.getCount());
				stack.shrink(take);
				taken += take;
			}
		}
		if (taken > 0) {
			gun.set(ModComponents.AMMO, loaded + taken);
			gun.set(ModComponents.RELOADED, net.minecraft.util.Unit.INSTANCE);
		}
	}
}
