package com.ballistic.client.sound;

import com.ballistic.ModSounds;
import com.ballistic.item.BandageItem;
import com.ballistic.item.ModItems;
import com.ballistic.item.MedicalSupplyItem;
import net.minecraft.sounds.SoundEvent;
import com.ballistic.item.PillItem;
import net.minecraft.world.item.Item;
import com.ballistic.client.render.MedicalAnim;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

public final class MedicalSounds {
	private static final Map<Player, MedicalSounds> ACTIVE = new IdentityHashMap<>();
	private final ArrayList<SimpleSoundInstance> clips = new ArrayList<>(1 + BandageItem.TURNS);
	private Item item;
	private int lastTick = -1;
	/** 소리 시각을 적은 시간표가 실제 사용 시간보다 몇 배 빠르게 흐르는가 (구급 상자류). */
	private float pace = 1;

	private MedicalSounds() {}

	public static void tick(Minecraft mc) {
		if (mc.isPaused()) return;
		ACTIVE.entrySet().removeIf(entry -> {
			Player player = entry.getKey();
			if (mc.level != null && player.level() == mc.level && !player.isRemoved() && using(player)) return false;
			entry.getValue().stop(mc);
			return true;
		});
		if (mc.level == null || mc.player == null) return;
		for (Player player : mc.level.players()) {
			if (using(player)) ACTIVE.computeIfAbsent(player, ignored -> new MedicalSounds()).update(mc, player);
		}
	}

	private static boolean using(Player player) {
		return player.isAlive() && player.isUsingItem() && MedicalAnim.isMedical(player.getUseItem().getItem());
	}

	private void stop(Minecraft mc) {
		for (var clip : clips) mc.getSoundManager().stop(clip);
		clips.clear();
	}

	// 감는 녹음의 강한 마찰음은 시작 0.204초 뒤에 온다. 각 바퀴의 중간에 맞춘다.
	static int cue(int tick) {
		int first = BandageItem.WRAP_START + BandageItem.TURN_TICKS / 2 - 4;
		return Math.clamp(1 + Math.floorDiv(tick - first, BandageItem.TURN_TICKS), 0, BandageItem.TURNS);
	}

	private int wrapCue(int tick) {
		// 지혈대 당김과 조임봉 회전의 정점(24.5, 34.5, 44.5틱)에 마찰음을 맞춘다.
		if (item == ModItems.TOURNIQUET) return tick < 20 ? 0 : tick < 30 ? 1 : tick < 40 ? 2 : 3;
		return item == ModItems.BANDAGE ? cue(tick) : 0;
	}

	private void soundAt(Minecraft mc, Player player, int tick, int at, SoundEvent event, float volume, float pitch) {
		at = Math.round(at / pace);
		if (lastTick >= at || tick < at || tick > at + 2) return;
		SimpleSoundInstance sound = player == mc.player
				? new SimpleSoundInstance(event.location(), SoundSource.PLAYERS, volume, pitch, RandomSource.create(),
						false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true)
				: new SimpleSoundInstance(event, SoundSource.PLAYERS, volume, pitch, RandomSource.create(),
						player.getX(), player.getEyeY(), player.getZ());
		clips.add(sound);
		mc.getSoundManager().play(sound);
	}

	private void injection(Minecraft mc, Player p, int t) {
		boolean local = p == mc.player;
		soundAt(mc,p,t,9,local ? ModSounds.MEDICAL_UNCLIP_LOCAL : ModSounds.MEDICAL_UNCLIP,.54F,1.18F);
		soundAt(mc,p,t,24,local ? ModSounds.MEDICAL_PRESS_LOCAL : ModSounds.MEDICAL_PRESS,.42F,1.17F);
		soundAt(mc,p,t,137,local ? ModSounds.MEDICAL_SNAP_LOCAL : ModSounds.MEDICAL_SNAP,.42F,1.22F);
	}

	private void supply(Minecraft mc, Player p, int t, MedicalSupplyItem.Kind kind) {
		boolean local = p == mc.player;
		pace = kind.injection() ? 1 : MedicalAnim.supplyPace(kind);
		var cloth = local ? ModSounds.BANDAGE_WRAP_LOCAL : ModSounds.BANDAGE_WRAP;
		var start = local ? ModSounds.BANDAGE_START_LOCAL : ModSounds.BANDAGE_START;
		var unclip = local ? ModSounds.MEDICAL_UNCLIP_LOCAL : ModSounds.MEDICAL_UNCLIP;
		var snap = local ? ModSounds.MEDICAL_SNAP_LOCAL : ModSounds.MEDICAL_SNAP;
		switch (kind) {
			case SPLINT -> {
				soundAt(mc,p,t,9,start,.62F,1);
				soundAt(mc,p,t,26,snap,.54F,1);
				soundAt(mc,p,t,42,cloth,.84F,1);
				soundAt(mc,p,t,56,cloth,.76F,1);
			}
			case ADRENALINE, STEROID, MORPHINE -> injection(mc, p, t);
			// 구급 상자는 붕대와 약병 뚜껑 녹음만 원래 재생 속도로 사용한다.
			case FIRST_AID_POUCH -> {
				soundAt(mc,p,t,18,unclip,.44F,1);
				soundAt(mc,p,t,46,start,.82F,1);
				soundAt(mc,p,t,69,cloth,.68F,1);
				soundAt(mc,p,t,89,cloth,.61F,1);
				soundAt(mc,p,t,142,snap,.45F,1);
			}
			case FIELD_MEDKIT -> {
				soundAt(mc,p,t,20,unclip,.54F,1);
				soundAt(mc,p,t,33,unclip,.49F,1);
				soundAt(mc,p,t,55,start,.63F,1);
				soundAt(mc,p,t,74,cloth,.76F,1);
				soundAt(mc,p,t,91,cloth,.74F,1);
				soundAt(mc,p,t,134,snap,.52F,1);
				soundAt(mc,p,t,143,snap,.56F,1);
			}
			case TRAUMA_KIT -> {
				// 지퍼 열기 / 받침 / 드레싱 꺼내기 / 누르기 / 받침 넣기 / 지퍼 잠그기. 녹음만, 원래 재생 속도로 쓴다.
				soundAt(mc,p,t,20,start,.72F,1);
				soundAt(mc,p,t,62,unclip,.44F,1);
				soundAt(mc,p,t,79,start,.65F,1);
				soundAt(mc,p,t,114,cloth,.54F,1);
				soundAt(mc,p,t,164,snap,.42F,1);
				soundAt(mc,p,t,179,cloth,.69F,1);
			}
		}
	}

	private void update(Minecraft mc, Player player) {
		int tick = player.getTicksUsingItem();
		Item current = player.getUseItem().getItem();
		if (tick < lastTick || item != current) {
			item = current;
			stop(mc);
			lastTick = -1;
		}
		pace = 1;
		if (item instanceof com.ballistic.item.DrinkItem drink) {
			// 음료는 삼킬 때마다 바닐라의 마시는 소리만 낸다.
			for (int at : MedicalAnim.gulps(drink.kind)) {
				soundAt(mc, player, tick, at, net.minecraft.sounds.SoundEvents.GENERIC_DRINK.value(), .5F, 1);
			}
			if (drink.kind.container == com.ballistic.item.DrinkItem.Container.PET) {
				// 페트병 뚜껑은 약병 뚜껑을 열고 닫는 녹음을 원래 재생 속도로 쓴다 (뚜껑이 빠지는 23틱, 다시 얹는 62틱).
				boolean local = player == mc.player;
				soundAt(mc, player, tick, 21, local ? ModSounds.MEDICAL_UNCLIP_LOCAL : ModSounds.MEDICAL_UNCLIP, .5F, 1);
				soundAt(mc, player, tick, 61, local ? ModSounds.MEDICAL_SNAP_LOCAL : ModSounds.MEDICAL_SNAP, .5F, 1);
			}
		} else if (item instanceof com.ballistic.item.FoodItem food) {
			// 음식은 한 입마다 바닐라의 먹는 소리만 낸다.
			for (int at : com.ballistic.client.render.FoodAnim.bites(food.kind.pack)) {
				soundAt(mc, player, tick, at, net.minecraft.sounds.SoundEvents.GENERIC_EAT.value(), .6F, 1);
			}
		} else if (item == ModItems.TRANSFUSION_KIT) {
			injection(mc, player, tick);
		} else if (item instanceof MedicalSupplyItem supply) {
			supply(mc, player, tick, supply.kind);
		} else {
			int cue = wrapCue(tick);
			if ((lastTick < 0 && tick <= 1) || cue > wrapCue(lastTick)) {
				boolean local = player == mc.player;
				SoundEvent event;
				if (item instanceof PillItem) event = local ? ModSounds.PAINKILLER_LOCAL : ModSounds.PAINKILLER;
				else if (cue == 0) event = local ? ModSounds.BANDAGE_START_LOCAL : ModSounds.BANDAGE_START;
				else event = local ? ModSounds.BANDAGE_WRAP_LOCAL : ModSounds.BANDAGE_WRAP;
				soundAt(mc, player, tick, tick, event, 1, 1);
			}
		}
		lastTick = tick;
	}
}
