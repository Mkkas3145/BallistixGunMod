package com.ballistic.gun;

import com.ballistic.ModComponents;
import com.ballistic.item.GunItem;
import com.ballistic.item.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Visual heat load on this gun. Only a successful shot writes/syncs the component. */
public record BarrelHeat(float load, long tick) {
	public static final Codec<BarrelHeat> CODEC = RecordCodecBuilder.create(b -> b.group(
			Codec.floatRange(0, 1.5f).fieldOf("load").forGetter(BarrelHeat::load),
			Codec.LONG.fieldOf("tick").forGetter(BarrelHeat::tick)).apply(b, BarrelHeat::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, BarrelHeat> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, BarrelHeat::load, ByteBufCodecs.VAR_LONG, BarrelHeat::tick, BarrelHeat::new);

	public float at(double now) {
		return (float)(load * Math.exp(-Math.max(0, now - tick) / 180.0));
	}

	static void fire(ItemStack gun, GunStats stats, long now) {
		BarrelHeat previous = gun.get(ModComponents.BARREL_HEAT);
		float heat = previous == null ? 0 : previous.at(now);
		// Tune by cartridge, independent of magazine attachments or pellet count.
		float impulse = stats.ammo() == ModItems.AMMO_12G ? .095f
				: stats.muzzleVelocity() < 500 ? .029f
				: stats.roundsPerMinute() < 150 ? .12f
				: stats.roundsPerMinute() < 500 ? .057f : .036f;
		if (GunItem.suppressed(gun)) impulse *= 1.22f;
		gun.set(ModComponents.BARREL_HEAT, new BarrelHeat(Math.min(1.5f, heat + impulse), now));
	}
}
