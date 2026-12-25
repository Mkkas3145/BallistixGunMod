package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 주 손의 총을 재장전하기 시작한다. */
public record ReloadPayload() implements CustomPacketPayload {
	public static final Type<ReloadPayload> TYPE = new Type<>(Ballistic.id("reload"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ReloadPayload> CODEC = StreamCodec.unit(new ReloadPayload());

	@Override
	public Type<ReloadPayload> type() {
		return TYPE;
	}
}
