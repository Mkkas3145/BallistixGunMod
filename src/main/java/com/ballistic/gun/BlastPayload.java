package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Use the same server origin for immediate smoke displacement and delayed sound. */
public record BlastPayload(Vec3 origin) implements CustomPacketPayload {
	public static final Type<BlastPayload> TYPE = new Type<>(Ballistic.id("blast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BlastPayload> CODEC =
			StreamCodec.composite(Vec3.STREAM_CODEC, BlastPayload::origin, BlastPayload::new);

	@Override
	public Type<BlastPayload> type() {
		return TYPE;
	}
}
