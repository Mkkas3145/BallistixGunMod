package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 클라이언트 → 서버: 한 발씩 넣는 재장전을 일찍 끝낸다 (재장전 중에 방아쇠를 당겼다).
 * rounds 는 다 합쳐 넣을 탄 수: 지금 넣고 있는 한 발까지만 넣고 닫는다.
 */
public record ReloadStopPayload(int rounds) implements CustomPacketPayload {
	public static final Type<ReloadStopPayload> TYPE = new Type<>(Ballistic.id("reload_stop"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ReloadStopPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, ReloadStopPayload::rounds, ReloadStopPayload::new);

	@Override
	public Type<ReloadStopPayload> type() {
		return TYPE;
	}
}
