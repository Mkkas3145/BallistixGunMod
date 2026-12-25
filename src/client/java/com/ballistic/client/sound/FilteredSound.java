package com.ballistic.client.sound;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * 먼 거리를 지나온 소리. 재생이 시작될 때, 소리 데이터가 그 거리를 지나온 것처럼 걸러져서 채널에 올라간다
 * (GunshotFilter, SoundEngineMixin).
 */
public final class FilteredSound extends SimpleSoundInstance {
	private final float distance;

	public FilteredSound(Identifier sound, SoundSource source, float volume, float pitch, double x, double y, double z, float distance) {
		// 거리에 따른 크기는 부르는 쪽이 이미 정했으므로 엔진의 거리 감쇠는 끈다. 자리는 그대로 주므로 방향은 느껴진다
		super(sound, source, volume, pitch, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, x, y, z, false);
		this.distance = distance;
	}

	/** 소리가 지나온 거리 (블록). */
	public float distance() {
		return this.distance;
	}
}
