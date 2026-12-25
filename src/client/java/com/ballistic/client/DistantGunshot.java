package com.ballistic.client;

import com.ballistic.Ballistic;
import com.ballistic.gun.GunFire;
import net.minecraft.client.Minecraft;
import com.ballistic.client.sound.FilteredSound;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 남이 쏜 총성. 거리에 따라 크기만 줄지 않고 소리 자체가 달라진다. 소리 파일은 가까이서 녹음한 것 하나를 그대로 쓴다.
 * <ul>
 * <li><b>음색</b>: 공기는 높은 소리를 먼저 먹는다. 가까이서는 "탕!" 하고 날카롭던 총성이 멀리서는 높은 소리가 다 빠진 "툭" 이 된다.
 * 소리가 재생되는 순간, 소리 데이터를 주파수마다 그 거리에서 줄어드는 만큼 걸러서 낸다 (GunshotFilter, AirAbsorption).</li>
 * <li><b>지연</b>: 소리는 초속 343m 로 온다. 멀리서 쏜 총성은 그만큼 늦게 들린다 (600블록이면 약 1.7초).
 * 탄은 그보다 훨씬 빠르므로, 먼 곳에서 쏜 탄은 총성보다 먼저 도착한다.</li>
 * <li><b>크기</b>: 멀수록 작아지되, 들리는 거리의 끝에서 완전히 사라진다. 보통 총성은 600블록, 소음기를 단 총성은 150블록.</li>
 * </ul>
 * 소리는 쏜 자리에서 나므로 방향은 그대로 느껴진다.
 */
public final class DistantGunshot {
	/** 음속 (블록/초). */
	private static final double SPEED_OF_SOUND = 343.0;
	/** 크기가 줄어드는 빠르기: 크기 = (1 + 거리 / REFERENCE) ^ -FALLOFF. 실제(거리에 반비례)보다 완만하다: 게임에서 들려야 하므로. */
	private static final float REFERENCE = 24.0F;
	private static final float FALLOFF = 0.6F;
	private static final float SUPPRESSED_REFERENCE = 12.0F;
	private static final float SUPPRESSED_FALLOFF = 0.8F;
	/** 들리는 거리의 끝에서 이 비율만큼의 구간에 걸쳐 완전히 사라진다. */
	private static final float FADE_SHARE = 0.15F;

	private DistantGunshot() {
	}

	/** from 에서 gun 을 쐈다. 듣는 사람까지의 거리에 맞는 총성을 낸다. */
	public static void play(Minecraft minecraft, Vec3 from, Identifier gun, boolean suppressed) {
		if (minecraft.level == null || minecraft.player == null || !gun.getNamespace().equals(Ballistic.MOD_ID)) {
			return;
		}
		Vec3 ears = minecraft.gameRenderer.mainCamera().position();
		float distance = (float) ears.distanceTo(from);
		float reach = (float) (suppressed ? GunFire.SUPPRESSED_GUNSHOT_DISTANCE : GunFire.GUNSHOT_DISTANCE);
		if (distance >= reach) {
			return;
		}
		float volume = (float) Math.pow(1.0F + distance / (suppressed ? SUPPRESSED_REFERENCE : REFERENCE),
				-(suppressed ? SUPPRESSED_FALLOFF : FALLOFF));
		volume *= Math.clamp((reach - distance) / (reach * FADE_SHARE), 0.0F, 1.0F);
		if (volume < 0.003F) {
			return;
		}
		RandomSource random = minecraft.player.getRandom();
		float pitch = 0.97F + random.nextFloat() * 0.06F;
		FilteredSound sound = new FilteredSound(Ballistic.id("gun." + gun.getPath() + (suppressed ? ".fire_suppressed" : ".fire")),
				SoundSource.PLAYERS, Math.min(volume, 1.0F), pitch, from.x, from.y, from.z, distance);
		int delay = (int) Math.round(distance / SPEED_OF_SOUND * 20.0);
		if (delay <= 0) {
			minecraft.getSoundManager().play(sound);
		} else {
			minecraft.getSoundManager().playDelayed(sound, delay);
		}
	}
}
