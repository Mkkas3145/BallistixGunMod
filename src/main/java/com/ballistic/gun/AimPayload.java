package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 정조준을 시작했다 / 풀었다. 다른 플레이어에게 3인칭 자세를 보여 주는 데만 쓴다. */
public record AimPayload(boolean aiming) implements CustomPacketPayload {
	public static final Type<AimPayload> TYPE = new Type<>(Ballistic.id("aim"));
	public static final StreamCodec<RegistryFriendlyByteBuf, AimPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, AimPayload::aiming,
			AimPayload::new);

	@Override
	public Type<AimPayload> type() {
		return TYPE;
	}
}
