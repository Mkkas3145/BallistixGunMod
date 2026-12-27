package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 누군가 화염 방사기를 뿜고 있다 (뿜는 엔티티). 뿜는 동안 2틱에 한 번쯤 온다.
 * 받은 쪽은 그 사람의 분사구에서 불줄기를 제 화면에서 날리고 그린다 (FlameStream). 소식이 끊기면 불줄기도 끊긴다.
 */
public record FlamePayload(int shooterId) implements CustomPacketPayload {
	public static final Type<FlamePayload> TYPE = new Type<>(Ballistic.id("flame"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FlamePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, FlamePayload::shooterId,
			FlamePayload::new);

	@Override
	public Type<FlamePayload> type() {
		return TYPE;
	}
}
