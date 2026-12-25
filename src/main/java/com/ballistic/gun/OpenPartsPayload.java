package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 클라이언트 → 서버: 내 인벤토리의 이 칸에 있는 총의 파츠 화면을 열어 달라. */
public record OpenPartsPayload(int slot) implements CustomPacketPayload {
	public static final Type<OpenPartsPayload> TYPE = new Type<>(Ballistic.id("open_parts"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenPartsPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, OpenPartsPayload::slot,
			OpenPartsPayload::new);

	@Override
	public Type<OpenPartsPayload> type() {
		return TYPE;
	}
}
