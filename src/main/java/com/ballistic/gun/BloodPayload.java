package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 총알이 생물에 맞아 피가 튄다 (맞은 자리, 쏜 쪽을 향한 방향, 난수 씨앗, 피격자 ID).
 * 씨앗이 같으면 모든 클라이언트에서 같은 자리에 혈흔이 생긴다.
 */
public record BloodPayload(Vec3 hit, Vec3 outward, long seed, int targetId) implements CustomPacketPayload {
	public static final Type<BloodPayload> TYPE = new Type<>(Ballistic.id("blood"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BloodPayload> CODEC = StreamCodec.composite(
			Vec3.STREAM_CODEC, BloodPayload::hit,
			Vec3.STREAM_CODEC, BloodPayload::outward,
			ByteBufCodecs.LONG, BloodPayload::seed,
			ByteBufCodecs.VAR_INT, BloodPayload::targetId,
			BloodPayload::new);

	@Override
	public Type<BloodPayload> type() {
		return TYPE;
	}
}
