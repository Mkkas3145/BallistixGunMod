package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 누군가 탄을 쐈다 (쏜 엔티티, 떠난 자리, 떠난 속도, 공기저항, 쏜 총, 소음기를 달았는가).
 * 받은 쪽은 같은 탄도 계산으로 그 탄을 제 화면에서 날리고 (예광탄, 탄착 효과, 스치는 소리),
 * 쏜 자리까지의 거리에 맞는 총성을 낸다 (DistantGunshot).
 * extra 면 산탄총에서 한 번에 나간 알 가운데 첫 알이 아닌 것이다: 탄만 날리고 총성과 불빛은 다시 내지 않는다.
 */
public record TracerPayload(int shooterId, Vec3 eye, Vec3 from, Vec3 velocity, float drag, Identifier gun, boolean suppressed, boolean extra)
		implements CustomPacketPayload {
	public static final Type<TracerPayload> TYPE = new Type<>(Ballistic.id("tracer"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TracerPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TracerPayload::shooterId,
			Vec3.STREAM_CODEC, TracerPayload::eye,
			Vec3.STREAM_CODEC, TracerPayload::from,
			Vec3.STREAM_CODEC, TracerPayload::velocity,
			ByteBufCodecs.FLOAT, TracerPayload::drag,
			Identifier.STREAM_CODEC, TracerPayload::gun,
			ByteBufCodecs.BOOL, TracerPayload::suppressed,
			ByteBufCodecs.BOOL, TracerPayload::extra,
			TracerPayload::new);

	@Override
	public Type<TracerPayload> type() {
		return TYPE;
	}
}
