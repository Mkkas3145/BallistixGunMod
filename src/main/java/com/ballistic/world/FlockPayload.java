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

/** A snapshot with both ends of the flight, so late observers see the same landing. */
public record FlockPayload(Identifier dimension, long cell, long seed, List<Vec3> perches,
		long launch, List<Vec3> landing, Vec3 arc, int duration, boolean alarmed) implements CustomPacketPayload {
	public static final Type<FlockPayload> TYPE = new Type<>(Ballistic.id("crow_flock"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FlockPayload> CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, FlockPayload::dimension,
			ByteBufCodecs.LONG, FlockPayload::cell,
			ByteBufCodecs.LONG, FlockPayload::seed,
			Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(12)), FlockPayload::perches,
			ByteBufCodecs.LONG, FlockPayload::launch,
			Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(12)), FlockPayload::landing,
			Vec3.STREAM_CODEC, FlockPayload::arc,
			ByteBufCodecs.VAR_INT, FlockPayload::duration,
			ByteBufCodecs.BOOL, FlockPayload::alarmed, FlockPayload::new);

	@Override public Type<FlockPayload> type() { return TYPE; }

	public static FlockPayload resting(Identifier dimension, long cell, long seed, List<Vec3> perches) {
		return new FlockPayload(dimension,cell,seed,perches,-1,List.of(),Vec3.ZERO,0,false);
	}

	public FlockPayload forget() { return resting(dimension,cell,seed,List.of()); }

	// Arc X/Z is the lateral bend. Y is an absolute cruising altitude shared by the flock.
	public record Bird(Vec3 perch, Vec3 target, Vec3 arc, double delay, double end,
			double phase, double scale, double spread) {
		public Vec3 position(double seconds) {
			if (seconds<=delay || end==0) return perch;
			if (seconds>=end) return target;
			double t = seconds-delay;
			double u = t/(end-delay);
			double progress = u*u*(3-2*u);
			double envelope = 4*progress*(1-progress);
			double sway = envelope*(spread + .48*Math.sin(1.8*t+phase));
			double dx = target.x-perch.x, dz = target.z-perch.z;
			double width = Math.max(1,Math.hypot(dx,dz));
			// Climb before moving past the canopy and brake over the destination.
			double ground = perch.y + (target.y-perch.y)*progress;
			double edge = Math.min(u,1-u);
			// Round off the vertical speed at both contacts.
			double ramp = Math.min(1,edge/.075);
			double h = 1-2*edge*ramp*(2-ramp);
			double lift = 1-h*h;
			double y = ground + (arc.y-ground)*lift + envelope*(.85*Math.cos(phase)
					+ .19*Math.sin(3*t+phase) + .045*Math.sin(24*t+phase));
			return new Vec3(perch.x+progress*dx+envelope*arc.x-sway*dz/width,
					y,perch.z+progress*dz+envelope*arc.z+sway*dx/width);
		}

		public Vec3 heading(double seconds) {
			return position(Math.min(end,seconds+.09)).subtract(position(Math.max(delay,seconds-.09)));
		}
	}

	public Bird[] birds() {
		Random identity = new Random(seed);
		Random flight = new Random(seed^launch);
		Bird[] birds = new Bird[perches.size()];
		for (int i=0; i<birds.length; i++) {
			Vec3 from=perches.get(i);
			Vec3 to=launch<0 ? from : landing.get(i);
			double delay=i==0 ? 0 : .04+flight.nextDouble()*(alarmed?.48:.93);
			double end=launch<0 ? 0 : duration*.05-1.05-flight.nextDouble()*.54;
			birds[i]=new Bird(from,to,arc,delay,end,identity.nextDouble()*Math.TAU,
					.89+identity.nextDouble()*.2,flight.nextDouble()*3.6-1.8);
		}
		return birds;
	}
}
