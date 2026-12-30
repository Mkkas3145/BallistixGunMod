package com.ballistic.world;

import com.ballistic.Ballistic;
import java.util.List;
import java.util.Random;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** A snapshot, not a spawn animation. Late observers join the same flight in progress. */
public record FlockPayload(Identifier dimension, long cell, long seed, List<Vec3> perches,
		long launch, Vec3 direction, int duration) implements CustomPacketPayload {
	public static final Type<FlockPayload> TYPE = new Type<>(Ballistic.id("crow_flock"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FlockPayload> CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, FlockPayload::dimension,
			ByteBufCodecs.LONG, FlockPayload::cell,
			ByteBufCodecs.LONG, FlockPayload::seed,
			Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(12)), FlockPayload::perches,
			ByteBufCodecs.LONG, FlockPayload::launch,
			Vec3.STREAM_CODEC, FlockPayload::direction,
			ByteBufCodecs.VAR_INT, FlockPayload::duration, FlockPayload::new);

	@Override public Type<FlockPayload> type() { return TYPE; }

	public FlockPayload forget() {
		return new FlockPayload(dimension, cell, seed, List.of(), -1, Vec3.ZERO, 0);
	}

	// The server samples exactly the paths rendered by clients. No per-frame random numbers.
	public record Bird(Vec3 perch, double delay, double speed, double spread, double phase, double scale) {
		public Vec3 position(Vec3 direction, double seconds) {
			double t = seconds - delay;
			if (t <= 0) return perch;
			double stride = t - .8 * (1 - Math.exp(-1.25 * t));
			// A short horizontal vector means an obstructed takeoff. Gain height before turning out.
			if (direction.horizontalDistanceSqr()<.5) {
				double cruise = Math.max(0,t-1.65);
				stride = cruise - .8 * (1 - Math.exp(-1.25*cruise));
			}
			double forward = speed * stride;
			double side = spread * stride + .65 * (Math.sin(1.7*t + phase) - Math.sin(phase)) * Math.min(1,t);
			double height = 6.2 * (1 - Math.exp(-1.36*t)) + (direction.y + .48*Math.sin(phase))*t
					+ (.14*Math.sin(t*4 + phase) + .045*Math.sin(t*26 + phase))*Math.min(1,t);
			return perch.add(direction.x*forward - direction.z*side, height, direction.z*forward + direction.x*side);
		}
	}

	public Bird[] birds() {
		Random rng = new Random(seed);
		Bird[] birds = new Bird[perches.size()];
		for (int i=0; i<birds.length; i++) {
			birds[i] = new Bird(perches.get(i), i==0 ? 0 : .05 + rng.nextDouble()*.48,
					9 + rng.nextDouble()*2.6, rng.nextDouble()*2.8 - 1.4, rng.nextDouble()*2*Math.PI,
					.89 + rng.nextDouble()*.2);
		}
		return birds;
	}
}
