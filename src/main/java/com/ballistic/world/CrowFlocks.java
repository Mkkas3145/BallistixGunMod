package com.ballistic.world;

import com.ballistic.ModBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Ambient wildlife. One server record per occupied roost, no ticking entities or chunk tickets. */
public final class CrowFlocks {
	private static final Map<ServerLevel, CrowFlocks> LEVELS = new HashMap<>();
	private static final int CELL = 64, VIEW = 184, FLIGHT = 136;
	private final Map<Long, Roost> roosts = new HashMap<>();

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (!contains(level)) return;
			LEVELS.computeIfAbsent(level, l -> new CrowFlocks()).tick(level);
		});
		ServerLevelEvents.UNLOAD.register((server, level) -> LEVELS.remove(level));
	}

	public static boolean contains(Level level) {
		return level.dimension().equals(Highlands.WORLD) || SpawnZone.contains(level);
	}

	public static void noise(ServerLevel level, Vec3 source, double radius) {
		var state = LEVELS.get(level);
		if (state == null) return;
		for (var flock : state.roosts.values()) {
			if (flock.snapshot.launch() < 0 && flock.center.distanceToSqr(source) <= radius*radius)
				flock.startle(level, source);
		}
	}

	private void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (now % 10 == 0) {
			for (var player : level.players()) {
				if (player.isSpectator()) continue;
				int cx = Math.floorDiv(player.getBlockX(), CELL), cz = Math.floorDiv(player.getBlockZ(), CELL);
				for (int x=cx-1; x<=cx+1; x++) for (int z=cz-1; z<=cz+1; z++) {
					long key = ((long)x << 32) ^ (z & 0xffffffffL);
					if (!roosts.containsKey(key)) populate(level, player, x, z, key);
				}
			}
		}
		var it = roosts.values().iterator();
		while (it.hasNext()) {
			var flock = it.next();
			var data = flock.snapshot;
			if (data.launch() >= 0 && now >= data.launch()+data.duration()) {
				flock.viewers.clear();
				if (now >= data.launch()+1500+Math.floorMod(data.seed(),900)) it.remove();
				continue;
			}
			if (now % 10 == 0) {
				flock.sync(level, false);
				if (flock.viewers.isEmpty() && data.launch()<0) {
					it.remove();
					continue;
				}
			}
			if (data.launch() >= 0 || now % 3 != 0) continue;
			for (var player : flock.viewers) {
				if (player.isSpectator() || player.level()!=level) continue;
				double range = player.isCrouching() ? 3 : player.isSprinting() ? 14 : 8;
				if (player.getEyePosition().distanceToSqr(flock.center) > (range+6)*(range+6)) continue;
				for (Vec3 point : data.perches()) {
					if (player.getEyePosition().distanceToSqr(point) < range*range) {
						flock.startle(level, player.position());
						break;
					}
				}
				if (flock.snapshot.launch()>=0) break;
			}
			if (now % 30 == 0 && flock.snapshot.launch()<0) {
				for (Vec3 p : data.perches()) {
					BlockPos foot = BlockPos.containing(p);
					if (level.getChunkSource().getChunkNow(foot.getX()>>4,foot.getZ()>>4)!=null
							&& !supported(level, foot)) {
						flock.startle(level, p);
						break;
					}
				}
			}
		}
	}

	private void populate(ServerLevel level, ServerPlayer player, int x, int z, long key) {
		long salt = level.getSeed() ^ x*341873128712L ^ z*132897987541L;
		Random rng = new Random(salt);
		int cx = x*CELL + 10 + rng.nextInt(CELL-20), cz = z*CELL + 10 + rng.nextInt(CELL-20);
		double dx = cx-player.getX(), dz = cz-player.getZ();
		if (dx*dx+dz*dz > 96*96) return;
		boolean depot = SpawnZone.contains(level);
		if (depot && (Math.abs(cx-DepotBuilder.CENTER)>58 || Math.abs(cz)>58)) return;
		if (level.getChunkSource().getChunkNow(cx>>4,cz>>4)==null) return;
		List<Vec3> perches = new ArrayList<>();
		int count = 6+rng.nextInt(5);
		for (int i=0; i<32 && perches.size()<count; i++) {
			int px = cx + rng.nextInt(9)-4, pz = cz + rng.nextInt(9)-4;
			int y = surface(level, px, pz, depot);
			if (y <= level.getMinY() || (depot && y>DepotBuilder.FLOOR+18)) continue;
			if (!perches.isEmpty() && Math.abs(y-perches.getFirst().y)>2) continue;
			var foot = new BlockPos(px, y, pz);
			if (!supported(level, foot)) continue;
			var p = Vec3.atBottomCenterOf(foot);
			if (perches.contains(p)) continue;
			for (var other : level.players())
				if (!other.isSpectator() && other.position().distanceToSqr(p)<16*16) return;
			perches.add(p);
		}
		if (perches.size() < 4) return;
		roosts.put(key, new Roost(new FlockPayload(level.dimension().identifier(), key, rng.nextLong() ^ level.getGameTime(),
				List.copyOf(perches), -1, Vec3.ZERO, 0)));
	}

	private static boolean supported(ServerLevel level, BlockPos foot) {
		var below = level.getBlockState(foot.below());
		return below.getFluidState().isEmpty() && level.getBlockState(foot).isAir()
				&& (below.is(ModBlocks.OAK_LEAVES) || below.is(ModBlocks.PINE_NEEDLES)
				|| below.isFaceSturdy(level, foot.below(), Direction.UP));
	}

	// Never ask the generator for a chunk just to place wildlife. The depot has an invisible ceiling.
	private static int surface(ServerLevel level, int x, int z, boolean depot) {
		var chunk = level.getChunkSource().getChunkNow(x>>4, z>>4);
		if (chunk==null) return Integer.MIN_VALUE;
		if (!depot) return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,x&15,z&15)+1;
		var pos = new BlockPos.MutableBlockPos();
		for (int y=DepotBuilder.FLOOR+DepotBuilder.CEILING-1; y>=DepotBuilder.FLOOR; y--)
			if (!chunk.getBlockState(pos.set(x,y,z)).isAir()) return y+1;
		return Integer.MIN_VALUE;
	}

	private static final class Roost {
		final Vec3 center;
		final FlockPayload.Bird[] birds;
		final Set<ServerPlayer> viewers = new HashSet<>();
		FlockPayload snapshot;

		Roost(FlockPayload data) {
			snapshot = data;
			birds = data.birds();
			center = data.perches().stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/data.perches().size());
		}

		void sync(ServerLevel level, boolean changed) {
			viewers.removeIf(player -> !level.players().contains(player));
			Vec3 focus = snapshot.launch()<0 ? center : birds[0].position(snapshot.direction(),
					(level.getGameTime()-snapshot.launch())*.05);
			for (var player : level.players()) {
				if (player.position().distanceToSqr(focus) <= VIEW*VIEW) {
					if (viewers.add(player) || changed) ServerPlayNetworking.send(player,snapshot);
				} else if (viewers.remove(player)) {
					ServerPlayNetworking.send(player,snapshot.forget());
				}
			}
		}

		void startle(ServerLevel level, Vec3 source) {
			boolean depot = SpawnZone.contains(level);
			double away = Math.atan2(center.z-source.z,center.x-source.x);
			double sign = (snapshot.seed()&1)==0 ? 1 : -1;
			Vec3 best = Vec3.ZERO;
			int duration = 0;
			// Start away from the disturbance, then try banking around buildings or the depot wall.
			for (double offset : new double[]{.12,-.55,.86,-1.25,1.65,-2.1,2.55,Math.PI}) {
				double a = away+sign*offset;
				Vec3 dir = new Vec3(Math.cos(a), depot ? 1.15 : 2.65, Math.sin(a));
				int clear = clearance(level, depot, birds, dir);
				if (clear > duration) {
					duration = clear;
					best = dir;
				}
				if (duration==FLIGHT) break;
			}
			if (duration < 36) {
				// A narrow gap between roofs. Climb straight up before leaving sight.
				best = new Vec3(Math.cos(away)*.42, depot ? 1.15 : 3.6, Math.sin(away)*.42);
				duration = clearance(level,depot,birds,best);
			}
			long launch = level.getGameTime()+2+Math.round(center.distanceTo(source)*20/343);
			snapshot = new FlockPayload(snapshot.dimension(), snapshot.cell(), snapshot.seed(),
					snapshot.perches(), launch, best, duration);
			sync(level,true);
		}

		private static int clearance(ServerLevel level, boolean depot, FlockPayload.Bird[] birds, Vec3 dir) {
			for (int tick=2; tick<=FLIGHT; tick+=2) {
				for (var bird : birds) {
					Vec3 p = bird.position(dir, tick*.05);
					if (p==bird.perch()) continue;
					if (depot && (Math.abs(p.x-DepotBuilder.CENTER)>70 || Math.abs(p.z)>70
							|| p.y>DepotBuilder.FLOOR+DepotBuilder.CEILING-1)) return tick-2;
					int y = surface(level, (int)Math.floor(p.x), (int)Math.floor(p.z), depot);
					if (y>p.y) return tick-2;
				}
			}
			return FLIGHT;
		}
	}
}
