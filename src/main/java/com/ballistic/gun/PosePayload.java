package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * 서버 → 클라이언트: 다른 플레이어의 총기 자세가 바뀌었다 (3인칭 모션 표시용).
 * kind 가 AIM 이면 value 는 정조준 여부(0/1), RELOAD 면 재장전 시간(틱) × 2 + 빈 총 여부.
 */
public record PosePayload(int entityId, int kind, int value) implements CustomPacketPayload {
	public static final int AIM = 0;
	public static final int RELOAD = 1;
	public static final int THROW = 2;
	/** 이 거리(블록) 안의 플레이어에게만 알린다. */
	private static final double VIEW_DISTANCE = 128.0;
	private static final java.util.Set<ServerPlayer> AIMING =
			java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	public static void initTracking() {
		net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
			if (entity instanceof ServerPlayer p && p != viewer)
				ServerPlayNetworking.send(viewer, new PosePayload(p.getId(), AIM, AIMING.contains(p) ? 1 : 0));
		});
	}

	public static final Type<PosePayload> TYPE = new Type<>(Ballistic.id("pose"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PosePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PosePayload::entityId,
			ByteBufCodecs.VAR_INT, PosePayload::kind,
			ByteBufCodecs.VAR_INT, PosePayload::value,
			PosePayload::new);

	@Override
	public Type<PosePayload> type() {
		return TYPE;
	}

	/** 본인을 뺀 주변 플레이어에게 보낸다 (본인은 자기 화면의 상태를 그대로 쓴다). */
	public static void broadcast(ServerPlayer player, int kind, int value) {
		PosePayload payload = new PosePayload(player.getId(), kind, value);
		if (kind == AIM || kind == RELOAD) {
			if (kind == AIM) {
				if (value != 0) AIMING.add(player);
				else AIMING.remove(player);
			}
			for (ServerPlayer viewer : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(player))
				if (viewer != player) ServerPlayNetworking.send(viewer, payload);
			return;
		}
		for (ServerPlayer viewer : player.level().players()) {
			if (viewer != player && viewer.distanceToSqr(player) < VIEW_DISTANCE * VIEW_DISTANCE) {
				ServerPlayNetworking.send(viewer, payload);
			}
		}
	}
}
