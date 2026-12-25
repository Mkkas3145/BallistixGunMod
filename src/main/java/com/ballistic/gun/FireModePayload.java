package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 들고 있는 총의 조정간을 이 발사 모드(FireMode 의 순서)로 돌렸다. */
public record FireModePayload(int mode) implements CustomPacketPayload {
	public static final Type<FireModePayload> TYPE = new Type<>(Ballistic.id("fire_mode"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FireModePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, FireModePayload::mode,
			FireModePayload::new);

	@Override
	public Type<FireModePayload> type() {
		return TYPE;
	}
}
