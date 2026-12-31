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

/** The cell is a population slot, not a spawn point. Flocks keep their identity when moving. */
public final class CrowFlocks {
	private static final Map<ServerLevel, CrowFlocks> LEVELS = new HashMap<>();
	private static final int CELL=64, VIEW=200;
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
			if (flock.snapshot.launch()<0 && flock.center.distanceToSqr(source)<=radius*radius)
				flock.depart(level,source);
		}
	}

	private void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (now%20==0) {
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
			if (data.launch()>=0 && now>=data.launch()+data.duration()) {
				// Existing viewers have already reached these exact endpoints.
				flock.rest(FlockPayload.resting(data.dimension(),data.cell(),data.seed(),data.landing()),now);
			}
			if (now%10==0) {
				flock.sync(level,false);
				if (flock.viewers.isEmpty() && now-flock.lastSeen>400) {
					it.remove();
					continue;
				}
			}
			if (flock.snapshot.launch()>=0 || flock.viewers.isEmpty() || now%3!=0) continue;
			flock.observe(level,now);
		}
	}

	private void populate(ServerLevel level, ServerPlayer player, int x, int z, long key) {
		var rng = new Random(level.getRandom().nextLong());
		int cx=x*CELL+6+rng.nextInt(CELL-12), cz=z*CELL+6+rng.nextInt(CELL-12);
		double dx=cx-player.getX(), dz=cz-player.getZ();
		if (dx*dx+dz*dz>96*96 || !available(level,cx,cz,32,null)) return;
		var site = new Terrain(level).site(cx,cz,6+rng.nextInt(5),rng);
		if (site.size()<4) return;
		var data=FlockPayload.resting(level.dimension().identifier(),key,rng.nextLong(),site);
		roosts.put(key,new Roost(data,level.getGameTime()));
	}

	private boolean available(ServerLevel level,int x,int z,int range,Roost moving) {
		if (SpawnZone.contains(level) && (Math.abs(x-DepotBuilder.CENTER)>62 || Math.abs(z)>62)) return false;
		if (level.getChunkSource().getChunkNow(x>>4,z>>4)==null) return false;
		for (var player:level.players()) {
			if (player.isSpectator() && moving!=null) continue;
			double dx=x-player.getX(), dz=z-player.getZ();
			if (dx*dx+dz*dz<range*range) return false;
		}
		for (var other:roosts.values()) {
			if (other==moving) continue;
			double dx=x-other.center.x, dz=z-other.center.z;
			if (dx*dx+dz*dz<22*22) return false;
		}
		return true;
	}

	private static boolean supported(ServerLevel level, BlockPos foot) {
		var below = level.getBlockState(foot.below());
		return below.getFluidState().isEmpty() && level.getBlockState(foot).isAir()
				&& (below.is(ModBlocks.OAK_LEAVES) || below.is(ModBlocks.PINE_NEEDLES)
				|| below.isFaceSturdy(level, foot.below(), Direction.UP));
	}

	/** Only lives while planning a flight. In the depot, skip the invisible ceiling. */
	private static final class Terrain {
		final ServerLevel level;
		final boolean depot;
		final Map<Long,Integer> heights=new HashMap<>();

		Terrain(ServerLevel level) {
			this.level=level;
			depot=SpawnZone.contains(level);
		}

		int surface(int x,int z) {
			long key=((long)x<<32)^(z&0xffffffffL);
			Integer cached=heights.get(key);
			if (cached!=null) return cached;
			var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
			if (chunk==null) return Integer.MIN_VALUE;
			int top=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,x&15,z&15)+1;
			if (depot) {
				var pos=new BlockPos.MutableBlockPos();
				top=DepotBuilder.FLOOR+DepotBuilder.CEILING;
				while (top>DepotBuilder.FLOOR && chunk.getBlockState(pos.set(x,top-1,z)).isAir()) top--;
			}
			heights.put(key,top);
			return top;
		}

		List<Vec3> site(int cx,int cz,int count,Random rng) {
			List<Vec3> points=new ArrayList<>();
			for (int i=0;i<56 && points.size()<count;i++) {
				int x=cx+rng.nextInt(9)-4, z=cz+rng.nextInt(9)-4;
				int y=surface(x,z);
				if (y<=level.getMinY() || (depot && y>DepotBuilder.FLOOR+18)) continue;
				if (!points.isEmpty() && Math.abs(y-points.getFirst().y)>3) continue;
				var foot=new BlockPos(x,y,z);
				if (!supported(level,foot)) continue;
				Vec3 point=Vec3.atBottomCenterOf(foot);
				if (!points.contains(point)) points.add(point);
			}
			return List.copyOf(points);
		}

		boolean clear(FlockPayload flight) {
			for (var bird:flight.birds()) {
				for (int tick=1;tick<flight.duration();tick++) {
					Vec3 p=bird.position(tick*.05);
					if (p==bird.perch() || p==bird.target()) continue;
					if (depot && (Math.abs(p.x-DepotBuilder.CENTER)>70 || Math.abs(p.z)>70
							|| p.y>DepotBuilder.FLOOR+DepotBuilder.CEILING-1)) return false;
					int top=surface((int)Math.floor(p.x),(int)Math.floor(p.z));
					if (top==Integer.MIN_VALUE || top>p.y) return false;
				}
			}
			return true;
		}
	}

	private final class Roost {
		final Set<ServerPlayer> viewers = new HashSet<>();
		final Random rng;
		Vec3 center, previous;
		FlockPayload snapshot;
		FlockPayload.Bird[] birds;
		long lastSeen, nextMove, retryAt;
		Vec3 pending;

		Roost(FlockPayload data,long now) {
			rng=new Random(data.seed());
			lastSeen=now;
			rest(data,now);
		}

		void rest(FlockPayload data,long now) {
			snapshot=data;
			birds=data.birds();
			center=average(data.perches());
			nextMove=now+900+rng.nextInt(1400);
		}

		void sync(ServerLevel level,boolean changed) {
			viewers.removeIf(player->!level.players().contains(player));
			long now=level.getGameTime();
			Vec3 focus=snapshot.launch()<0 ? center : birds[0].position((now-snapshot.launch())*.05);
			for (var player:level.players()) {
				if (player.position().distanceToSqr(focus)<=VIEW*VIEW) {
					lastSeen=now;
					if (viewers.add(player) || changed) ServerPlayNetworking.send(player,snapshot);
				} else if (viewers.remove(player)) {
					ServerPlayNetworking.send(player,snapshot.forget());
				}
			}
		}

		void observe(ServerLevel level,long now) {
			if (now<retryAt) return;
			if (pending!=null) {
				depart(level,pending);
				return;
			}
			for (var player:viewers) {
				if (player.isSpectator() || player.level()!=level) continue;
				double range=player.isCrouching()?3:player.isSprinting()?14:8;
				for (Vec3 point:snapshot.perches()) {
					if (player.getEyePosition().distanceToSqr(point)<range*range) {
						depart(level,player.position());
						return;
					}
				}
			}
			if (now%30==0) {
				for (Vec3 p:snapshot.perches()) {
					BlockPos foot=BlockPos.containing(p);
					if (level.getChunkSource().getChunkNow(foot.getX()>>4,foot.getZ()>>4)!=null
							&& !supported(level,foot)) {
						depart(level,p);
						return;
					}
				}
			}
			if (now>=nextMove) depart(level,null);
		}

		void depart(ServerLevel level,Vec3 source) {
			long now=level.getGameTime();
			if (now<retryAt) return;
			var terrain=new Terrain(level);
			boolean alarmed=source!=null;
			double away=alarmed ? Math.atan2(center.z-source.z,center.x-source.x) : rng.nextDouble()*Math.TAU;
			long launch=now+2+(alarmed?Math.round(center.distanceTo(source)*20/343):0);
			int count=birds.length;
			double sign=rng.nextBoolean()?1:-1;
			for (int attempt=0;attempt<20;attempt++) {
				// Start away from danger, then try progressively shorter routes in tight streets.
				double angle=away+sign*((attempt%2==0?1:-1)*.38*(attempt%16)+rng.nextDouble(-.2,.2));
				double length=alarmed && attempt<10 ? rng.nextDouble(40,72) : rng.nextDouble(16,36);
				int x=(int)Math.floor(center.x+length*Math.cos(angle));
				int z=(int)Math.floor(center.z+length*Math.sin(angle));
				if (previous!=null && Math.hypot(previous.x-x,previous.z-z)<16) continue;
				if (!available(level,x,z,alarmed?23:18,this)) continue;
				var site=terrain.site(x,z,count,rng);
				if (site.size()!=count) continue;
				var landing=assign(snapshot.perches(),site);
				var dest=average(landing);
				double distance=center.distanceTo(dest);
				int ticks=(int)Math.round(55+distance*(alarmed?1.92:2.55));
				double bend=rng.nextDouble(-.16,.16);
				double peak=Math.max(center.y,dest.y)+(alarmed?10:6)+rng.nextDouble()*3;
				for (int climb=0;climb<2;climb++) {
					Vec3 arc=new Vec3((center.z-dest.z)*bend,peak+climb*7,(dest.x-center.x)*bend);
					var path=new FlockPayload(snapshot.dimension(),snapshot.cell(),snapshot.seed(),
							snapshot.perches(),launch,landing,arc,ticks,alarmed);
					if (!terrain.clear(path)) continue;
					previous=center;
					center=dest;
					pending=null;
					snapshot=path;
					birds=path.birds();
					sync(level,true);
					return;
				}
			}
			// No safe, loaded landing site yet. Keep the flock visible and re-plan.
			retryAt=now+(alarmed?20:160);
			pending=source;
		}
	}

	private static Vec3 average(List<Vec3> points) {
		return points.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/points.size());
	}

	// Match relative positions so birds do not all cross the middle of the flock on approach.
	private static List<Vec3> assign(List<Vec3> from,List<Vec3> to) {
		Vec3 delta=average(to).subtract(average(from));
		var remaining=new ArrayList<>(to);
		var result=new ArrayList<Vec3>();
		for (Vec3 start:from) {
			Vec3 ideal=start.add(delta);
			int best=0;
			for (int i=1;i<remaining.size();i++)
				if (remaining.get(i).distanceToSqr(ideal)<remaining.get(best).distanceToSqr(ideal)) best=i;
			result.add(remaining.remove(best));
		}
		return List.copyOf(result);
	}
}
