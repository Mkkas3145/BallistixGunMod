package com.ballistic.gun;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * 탄도. 탄은 즉시 도달하지 않고 실제로 날아간다: 총구 속도로 떠나서, 공기저항으로 느려지고, 중력으로 떨어진다.
 * 단위는 블록(= 미터)과 초다. 쏜 사람의 화면, 보는 사람의 화면, 서버의 검증이 모두 이 계산 하나를 쓴다.
 * <ul>
 * <li>공기저항: 속도의 제곱에 비례해 느려진다 (감속 = drag × 속도²). 그래서 속도는 날아간 거리에 따라 e^(-drag × 거리) 로 준다.
 * drag 는 총(탄)마다 다르다: 5.56mm 는 300m 에서 총구 속도의 약 2/3, 7.62×39mm 는 약 3/5 가 남는다.</li>
 * <li>낙차: 초당 9.81 블록씩 아래로 빨라진다. 100블록에서 몇 cm, 300블록에서 1블록 가까이 떨어진다.</li>
 * <li>영점: 조준기는 100블록에 맞춰져 있다. 탄은 조준선보다 아주 조금 위로 떠나서 100블록에서 조준선과 만난다.
 * 그보다 멀면 조준점 아래에 맞는다.</li>
 * </ul>
 * 계산은 1/80초씩 끊어서 한다 (서버 한 틱에 네 번). 그 한 토막이 곧은 선분이고, 블록과 엔티티에 맞았는지는 토막마다 본다.
 */
public final class Ballistics {
	/** 중력 가속도 (블록/초²). */
	public static final double GRAVITY = 9.81;
	/** 한 토막의 시간 (초). */
	public static final double STEP = 1.0 / 80.0;
	/** 탄이 날아가는 가장 긴 시간 (초). 이 뒤에는 사라진다. */
	public static final double MAX_SECONDS = 4.0;
	/** 영점 거리 (블록). */
	public static final double ZERO_DISTANCE = 100.0;
	/** 속도가 줄어도 피해는 이 비율 아래로 내려가지 않는다. */
	private static final float MIN_DAMAGE_SCALE = 0.4F;

	private static final Map<Long, Double> ZERO_ANGLES = new ConcurrentHashMap<>();

	/** 날아가는 탄 하나의 상태. */
	public static final class Bullet {
		public Vec3 position;
		public Vec3 velocity;
		public final double drag;
		/** 떠난 뒤 지난 시간 (초) 과 날아간 거리 (블록). */
		public double seconds;
		public double travelled;
		/** 맞았거나 사라졌다. */
		public boolean spent;
		public int windows;
		private @Nullable BlockPos passed;

		public Bullet(Vec3 position, Vec3 velocity, double drag) {
			this.position = position;
			this.velocity = velocity;
			this.drag = drag;
		}
	}

	/** 탄이 멈춘 곳과 맞은 대상. entity 는 맞지 않았으면 null, block 은 맞지 않았으면 MISS. */
	public record Impact(Vec3 end, @Nullable Entity entity, BlockHitResult block) {
	}

	private Ballistics() {
	}

	/** 영점을 맞추려면 조준선보다 몇 도 위로 쏴야 하는가. */
	public static double zeroAngle(double speed, double drag) {
		long key = Double.doubleToLongBits(speed) * 31L + Double.doubleToLongBits(drag);
		return ZERO_ANGLES.computeIfAbsent(key, k -> {
			// 수평으로 쏴서 영점 거리에서의 낙차를 잰다. 그만큼 올려 쏘면 된다 (각도가 아주 작아서 이것으로 충분하다)
			Bullet bullet = new Bullet(Vec3.ZERO, new Vec3(speed, 0.0, 0.0), drag);
			while (bullet.position.x < ZERO_DISTANCE && bullet.seconds < MAX_SECONDS) {
				bullet.position = advance(bullet);
			}
			return Math.toDegrees(Math.atan2(-bullet.position.y, bullet.position.x));
		});
	}

	/** 이 시선(조준선)으로 쏠 때 탄이 떠나는 방향. 영점만큼 조준선보다 위다. */
	public static Vec3 launchDirection(float pitch, float yaw, double speed, double drag) {
		return Vec3.directionFromRotation(pitch - (float) zeroAngle(speed, drag), yaw);
	}

	/** 밀착 사격 때 총구가 벽이나 대상을 지나치면 첫 충돌면 바로 앞에서 출발한다. */
	public static Vec3 clearMuzzle(Level level, Entity shooter, Vec3 eye, Vec3 muzzle) {
		BlockHitResult wall = level.clip(new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, CollisionContext.empty()));
		boolean blocked = wall.getType() != HitResult.Type.MISS;
		Vec3 end = blocked ? wall.getLocation() : muzzle;
		for (Entity entity : targets(level, shooter, eye, end)) {
			Vec3 at = entry(entity.getBoundingBox().inflate(entity.getPickRadius()), eye, end);
			if (at != null) {
				end = at;
				blocked = true;
			}
		}
		return blocked ? beforeContact(eye, end) : muzzle;
	}

	static Vec3 beforeContact(Vec3 eye, Vec3 contact) {
		double reach = Math.max(0.0, eye.distanceTo(contact) - 0.025);
		return eye.add(contact.subtract(eye).normalize().scale(reach));
	}

	private static java.util.List<Entity> targets(Level level, @Nullable Entity shooter, Vec3 from, Vec3 end) {
		return level.getEntities(shooter, new AABB(from, end).inflate(1.0),
				candidate -> !candidate.isSpectator() && candidate.isPickable() && candidate.isAlive());
	}

	static @Nullable Vec3 entry(AABB box, Vec3 from, Vec3 end) {
		return box.contains(from) ? from : box.clip(from, end).orElse(null);
	}

	/** 한 토막만큼 속도와 시간을 진행시키고, 그 끝의 위치를 돌려준다 (위치는 아직 옮기지 않는다. 맞았는지 본 뒤에 옮긴다). */
	public static Vec3 advance(Bullet bullet) {
		double speed = bullet.velocity.length();
		Vec3 acceleration = bullet.velocity.scale(-bullet.drag * speed).add(0.0, -GRAVITY, 0.0);
		bullet.velocity = bullet.velocity.add(acceleration.scale(STEP));
		bullet.seconds += STEP;
		return bullet.position.add(bullet.velocity.scale(STEP));
	}

	/**
	 * 한 토막을 날린다. 무엇인가에 맞았으면 그 결과를, 아니면 null 을 돌려준다. 맞았거나 수명이 다했으면 bullet.spent 가 된다.
	 * shooter 는 맞지 않는다 (없으면 null). 불러오지 않은 곳으로 들어간 탄은 거기서 사라진다.
	 */
	public static @Nullable Impact step(Level level, @Nullable Entity shooter, Bullet bullet) {
		Vec3 from = bullet.position;
		Vec3 to = advance(bullet);
		if (bullet.seconds > MAX_SECONDS || to.y < -256.0 || !level.hasChunkAt(BlockPos.containing(to))) {
			bullet.spent = true;
			return null;
		}
		return trace(level,shooter,bullet,from,to);
	}

	private static @Nullable Impact trace(Level level,@Nullable Entity shooter,Bullet bullet,Vec3 from,Vec3 to) {
		BlockHitResult block=WindowImpact.trace(level,from,to,bullet.passed,null);
		Vec3 end = block.getType() != HitResult.Type.MISS ? block.getLocation() : to;
		Entity hit = null;
		Vec3 hitAt = null;
		double nearest = from.distanceToSqr(end);
		for (Entity entity : targets(level, shooter, from, end)) {
			Vec3 at = entry(entity.getBoundingBox().inflate(entity.getPickRadius()), from, end);
			if (at != null && from.distanceToSqr(at) <= nearest) {
				nearest = from.distanceToSqr(at);
				hit = entity;
				hitAt = at;
			}
		}
		if (hit != null) {
			end = hitAt;
		}
		if (shooter instanceof net.minecraft.world.entity.player.Player player && bullet.windows<8
				&& WindowImpact.chipsInPath(player,from,end,false)) bullet.windows++;
		bullet.travelled += from.distanceTo(end);
		bullet.position = end;
		if (hit==null && block.getType()==HitResult.Type.BLOCK && bullet.windows<8
				&& WindowImpact.paneHit(level,block)
				&& (level.isClientSide() || shooter instanceof net.minecraft.server.level.ServerPlayer player
						&& WindowImpact.breakAt(player,block,false,bullet.velocity))) {
			bullet.passed=block.getBlockPos().immutable();
			bullet.windows++;
			// Finish this same time slice. Even a wall just behind the pane must stop the shot.
			return end.distanceToSqr(to)<1.0E-12?null:trace(level,shooter,bullet,end,to);
		}
		if (hit != null || block.getType() != HitResult.Type.MISS) {
			bullet.spent = true;
			return new Impact(end, hit, block);
		}
		return null;
	}

	/**
	 * 지금 속도에서의 피해 비율. 총의 사거리(range) 까지는 온전하고, 그보다 멀어서 더 느려진 만큼 줄어든다.
	 */
	public static float damageScale(double muzzleSpeed, double drag, double range, double speed) {
		double atRange = muzzleSpeed * Math.exp(-drag * range);
		return (float) Math.clamp(speed / atRange, MIN_DAMAGE_SCALE, 1.0);
	}
}
