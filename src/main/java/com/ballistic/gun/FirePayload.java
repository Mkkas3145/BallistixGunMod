package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 클라이언트 → 서버: 주 손의 총을 한 발 쐈다.
 * shotId 는 이 탄의 번호 (나중에 맞았다고 알릴 때 쓴다), pellet 은 산탄총에서 한 번에 나간 알 가운데 몇 번째인가 (보통 총은 0), aiming 은 정조준 여부,
 * origin 은 탄이 떠난 자리(눈), direction 은 떠난 방향 (탄퍼짐과 영점이 이미 들어 있다).
 * 탄은 쏜 사람의 화면에서 날아가고 맞는다. 서버는 이 값들이 말이 되는지 보고 기록해 둔다 (GunFire).
 */
public record FirePayload(int shotId, int pellet, boolean aiming, Vec3 origin, Vec3 direction) implements CustomPacketPayload {
	public static final Type<FirePayload> TYPE = new Type<>(Ballistic.id("fire"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FirePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, FirePayload::shotId,
			ByteBufCodecs.VAR_INT, FirePayload::pellet,
			ByteBufCodecs.BOOL, FirePayload::aiming,
			Vec3.STREAM_CODEC, FirePayload::origin,
			Vec3.STREAM_CODEC, FirePayload::direction,
			FirePayload::new);

	@Override
	public Type<FirePayload> type() {
		return TYPE;
	}
}
