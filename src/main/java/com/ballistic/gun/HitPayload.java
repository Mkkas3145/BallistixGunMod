package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** 클라이언트 → 서버: 내가 쏜 탄(shotId)이 이 엔티티의 이 자리에 맞았다. 서버가 가능한 일인지 검증한 뒤 피해를 준다 (GunFire.hit). */
public record HitPayload(int shotId, int entityId, Vec3 position) implements CustomPacketPayload {
	public static final Type<HitPayload> TYPE = new Type<>(Ballistic.id("hit"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HitPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, HitPayload::shotId,
			ByteBufCodecs.VAR_INT, HitPayload::entityId,
			Vec3.STREAM_CODEC, HitPayload::position,
			HitPayload::new);

	@Override
	public Type<HitPayload> type() {
		return TYPE;
	}
}
