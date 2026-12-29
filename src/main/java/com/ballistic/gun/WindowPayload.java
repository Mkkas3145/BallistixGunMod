package com.ballistic.gun;

import com.ballistic.Ballistic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** No client-controlled world position or block state. */
public record WindowPayload(boolean melee,int shotId,int step) implements CustomPacketPayload {
	public static final Type<WindowPayload> TYPE=new Type<>(Ballistic.id("window_impact"));
	public static final StreamCodec<RegistryFriendlyByteBuf,WindowPayload> CODEC=StreamCodec.composite(
			ByteBufCodecs.BOOL,WindowPayload::melee,ByteBufCodecs.VAR_INT,WindowPayload::shotId,
			ByteBufCodecs.VAR_INT,WindowPayload::step,WindowPayload::new);
	@Override public Type<WindowPayload> type() { return TYPE; }
}
