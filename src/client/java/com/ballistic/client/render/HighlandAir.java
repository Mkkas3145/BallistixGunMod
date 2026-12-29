package com.ballistic.client.render;

import com.ballistic.Ballistic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;

import java.util.Random;

public final class HighlandAir {
	private static final Identifier HIGHLANDS=Ballistic.id("highlands");
	private static final Random WIND=new Random();
	private HighlandAir() {}

	public static boolean active(ClientLevel level) {
		return level!=null && level.dimension().identifier().equals(HIGHLANDS);
	}

	public static void tick(Minecraft client) {
		var level=client.level;
		if (!active(level) || client.player==null || client.isPaused() || WIND.nextInt(3)!=0) return;
		double x=client.player.getX()+WIND.nextDouble(-9,9);
		double z=client.player.getZ()+WIND.nextDouble(-9,9);
		double y=client.player.getEyeY()+WIND.nextDouble(-1,4);
		var at=BlockPos.containing(x,y,z);
		if (!level.isEmptyBlock(at)) return;
		boolean outdoors=level.getBrightness(LightLayer.SKY,at)>9;
		if (outdoors && level.isRaining() || !outdoors && WIND.nextInt(4)!=0) return;
		level.addParticle(outdoors?ParticleTypes.WHITE_ASH:ParticleTypes.ASH,x,y,z,.012,-.003,.005);
	}
}
