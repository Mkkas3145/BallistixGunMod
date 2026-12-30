package com.ballistic.gun;

import com.ballistic.ModComponents;
import com.ballistic.ModDamage;
import com.ballistic.ModSounds;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.WeakHashMap;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 서버 쪽 사격 처리. 판정은 섞어 쓴다 (하이브리드):
 * <ul>
 * <li>탄은 쏜 사람의 화면에서 날아가고, 무엇에 맞았는지도 그 화면이 정한다. 그래서 쏜 사람이 본 대로 맞는다.</li>
 * <li>서버는 그 보고가 가능한 일인지만 본다. 쏠 수 있는 상태였는가, 연사 속도 안인가, 떠난 자리와 방향이 그 사람의 것인가,
 * 맞았다는 자리가 그 탄의 궤적 위인가, 그 사이에 벽이 없는가, 탄이 거기까지 갈 시간이 지났는가, 대상이 정말 그 근처에 있는가.
 * 어긋나면 그 명중은 버린다.</li>
 * <li>머리에 맞으면 피해가 두 배다. 머리인지는 맞은 높이로 가린다 (대상의 눈높이 바로 아래부터 위).</li>
 * </ul>
 */
public final class GunFire {
	/** 쏜 자리에서 이 거리(블록) 안에 있는 플레이어에게 탄을 알린다 (탄이 보이는 거리). */
	private static final double TRACER_VIEW_DISTANCE = 400.0;
	/** 총성이 들리는 가장 먼 거리 (블록): 보통 총성과 소음기를 단 총성. 거리에 따라 소리가 어떻게 바뀌는지는 클라이언트가 정한다. */
	public static final double GUNSHOT_DISTANCE = 600.0;
	public static final double SUPPRESSED_GUNSHOT_DISTANCE = 150.0;
	/** 연사 속도 제한에서 한꺼번에 허용하는 여유 발수 (패킷이 틱 사이에 몰려 도착하는 것을 감안). */
	private static final float RATE_BURST = 3.0F;

	// ---- 검증의 허용 오차. 지연과 보간 때문에 서버가 아는 것과 쏜 사람이 본 것은 조금씩 다르다
	/** 탄이 떠난 자리가 서버가 아는 눈 위치에서 벗어나도 되는 거리 (블록). */
	private static final double ORIGIN_SLACK = 4.0;
	/** 탄이 떠난 방향이 서버가 아는 시선에서 벗어나도 되는 각도의 코사인 (틱 사이에 돌린 시선은 서버가 아직 모른다). */
	private static final double DIRECTION_SLACK_COS = Math.cos(Math.toRadians(40.0));
	/** 맞았다는 자리가 궤적에서 벗어나도 되는 거리 (블록). */
	private static final double PATH_SLACK = 0.75;
	/** 맞았다는 자리가 대상의 몸(서버가 아는 자리)에서 벗어나도 되는 거리 (블록). 달리는 대상과 지연을 감안한다. */
	private static final double TARGET_SLACK = 3.0;
	/** 탄이 닿기까지 걸리는 시간보다 이만큼(초) 일찍 온 보고까지는 받는다 / 이만큼 늦은 보고까지 받는다. */
	private static final double EARLY_SLACK = 0.35;
	private static final double LATE_SLACK = 2.0;
	/** 머리에 맞으면 피해가 이만큼 곱해진다. */
	public static final float HEADSHOT_MULTIPLIER = 2.0F;
	/** 머리의 아랫선: 눈높이에서 키의 이 비율만큼 아래 (사람이면 턱쯤이다). 그 위에 맞으면 머리다. */
	private static final double HEAD_BELOW_EYE = 0.08;
	/** 머리에 맞았다고 인정하려면, 맞았다는 자리가 서버가 다시 날려 본 궤적에서 이 거리(블록) 안이어야 한다. */
	private static final double HEADSHOT_PATH_SLACK = 0.3;
	/** 한 사람이 날려 둘 수 있는 탄의 수. */
	private static final int MAX_SHOTS = 96;

	/** 플레이어별 연사 속도 제한 상태. */
	private static final Map<ServerPlayer, RateLimit> RATE_LIMITS = new WeakHashMap<>();
	/** 플레이어별로 아직 날아가는 중인 탄들 (맞았다는 보고를 기다린다). */
	private static final Map<ServerPlayer, java.util.ArrayDeque<Shot>> SHOTS = new WeakHashMap<>();

	private static final class RateLimit {
		long lastTick;
		float budget = RATE_BURST;
	}

	/** 쏜 탄 하나의 기록: 번호, 떠난 자리와 속도, 그 총의 수치, 쏜 시각 (틱). */
	private record Shot(int id, Vec3 origin, Vec3 velocity, double muzzleSpeed, double drag, double range, float damage, long tick,
			net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, Ballistics.Bullet replay) {
	}

	private GunFire() {
	}

	public static void fire(ServerPlayer player, FirePayload shot) {
		if (player.isSpectator() || !player.isAlive()) {
			return;
		}
		GunStats stats = GunStats.get(player.getMainHandItem()).orElse(null);
		if (stats == null) {
			return;
		}
		// 재장전 중이거나 탄창이 비었으면 쏘지 못한다
		ItemStack gun = player.getMainHandItem();
		int loaded = GunReload.loaded(gun);
		if (GunReload.isReloading(player)) {
			return;
		}
		ServerLevel level = player.level();
		if (shot.pellet() > 0 && !Flamethrower.is(gun)) {
			// 산탄총: 한 번에 나간 알 가운데 둘째부터. 탄을 쓰지 않고 연사 제한도 받지 않는다. 방금 쏜 그 한 발의 것이어야 한다
			Volley volley = VOLLEYS.get(player);
			long tick = level.getGameTime();
			if (volley == null || tick - volley.tick > 2 || shot.pellet() != volley.count || volley.count >= GunStats.pellets(gun.getItem())) {
				return;
			}
			volley.count++;
			launch(player, level, gun, stats, shot, tick, true);
			return;
		}
		if (loaded <= 0) {
			return;
		}
		// 연사 속도 제한: 틱마다 연사 속도만큼 차오르는 발수 안에서만 쏠 수 있다.
		// 클라이언트는 실제 시간 간격으로 쏘기 때문에 한 틱에 두 발이 올 수도, 한 발도 안 올 수도 있다.
		long now = level.getGameTime();
		RateLimit limit = RATE_LIMITS.computeIfAbsent(player, p -> new RateLimit());
		limit.budget = Math.min(limit.budget + (now - limit.lastTick) * stats.shotsPerTick(), RATE_BURST);
		limit.lastTick = now;
		if (limit.budget < 1.0F) {
			return;
		}
		limit.budget -= 1.0F;
		gun.set(ModComponents.AMMO, loaded - 1);
		if (Flamethrower.is(gun)) {
			// 화염 방사기: 탄이 나가지 않는다. 방금 쓴 연료 한 단위만큼 불줄기를 이어 뿜는다
			Flamethrower.spray(player, now);
			return;
		}
		BarrelHeat.fire(gun, stats, now);
		com.ballistic.world.CrowFlocks.noise(level, player.getEyePosition(), com.ballistic.item.GunItem.suppressed(gun) ? 16 : 66);
		Volley volley = VOLLEYS.computeIfAbsent(player, p -> new Volley());
		volley.tick = now;
		volley.count = 1;
		launch(player, level, gun, stats, shot, now, false);
	}

	/** 산탄총의 한 발: 쏜 시각과, 그 한 발에서 지금까지 받은 알의 수. */
	private static final class Volley {
		long tick;
		int count;
	}

	private static final Map<ServerPlayer, Volley> VOLLEYS = new WeakHashMap<>();

	/** 탄 하나를 기록하고 다른 플레이어에게 알린다. extra 면 산탄총의 둘째 알부터다 (총성과 불빛은 첫 알이 낸다). */
	private static void launch(ServerPlayer player, ServerLevel level, ItemStack gun, GunStats stats, FirePayload shot, long now, boolean extra) {
		// 떠난 자리와 방향은 쏜 사람의 화면 것을 쓴다. 다만 서버가 아는 눈 위치·시선에서 너무 벗어나면 서버의 값으로 바꾼다
		Vec3 eye = player.getEyePosition();
		Vec3 from = finite(shot.origin()) && shot.origin().distanceToSqr(eye) <= ORIGIN_SLACK * ORIGIN_SLACK
				? Ballistics.clearMuzzle(level, player, eye, shot.origin()) : eye;
		Vec3 look = player.getLookAngle();
		Vec3 direction = finite(shot.direction()) && shot.direction().lengthSqr() > 1.0E-6 ? shot.direction().normalize() : look;
		if (direction.dot(look) < DIRECTION_SLACK_COS) {
			direction = Ballistics.launchDirection(player.getXRot(), player.getYRot(), stats.muzzleVelocity(), stats.drag());
		}
		Vec3 velocity = direction.scale(stats.muzzleVelocity());
		java.util.ArrayDeque<Shot> shots = SHOTS.computeIfAbsent(player, p -> new java.util.ArrayDeque<>());
		shots.removeIf(old -> (now - old.tick()) / 20.0 > Ballistics.MAX_SECONDS + LATE_SLACK);
		while (shots.size() >= MAX_SHOTS) {
			shots.removeFirst();
		}
		shots.addLast(new Shot(shot.shotId(), from, velocity, stats.muzzleVelocity(), stats.drag(), stats.range(), stats.damage(), now,level.dimension(),new Ballistics.Bullet(from,velocity,stats.drag())));

		// 다른 플레이어에게 탄을 알린다. 각자 제 화면에서 탄을 날리고, 쏜 자리까지의 거리에 맞는 총성을 낸다
		// (쏜 사람은 이미 제 화면에서 날리고 있고, 총성도 정확한 시점에 스테레오로 직접 튼다).
		// 총성이 들리는 거리까지 보낸다: 보통 총성은 탄이 보이는 거리보다 훨씬 멀리 간다
		boolean suppressed = com.ballistic.item.GunItem.suppressed(gun);
		double reach = Math.max(TRACER_VIEW_DISTANCE, suppressed ? SUPPRESSED_GUNSHOT_DISTANCE : GUNSHOT_DISTANCE);
		TracerPayload tracer = new TracerPayload(player.getId(), eye, from, velocity, stats.drag(),
				net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(gun.getItem()), suppressed, extra);
		for (ServerPlayer viewer : level.players()) {
			if (viewer != player && viewer.distanceToSqr(from) < reach * reach) {
				ServerPlayNetworking.send(viewer, tracer);
			}
		}
	}

	// Only replay traces that intersect glazing. Repeated notifications resume the
	// saved simulation and cannot break glass twice along an already checked path.
	public static void glass(ServerPlayer player,int id,int step) {
		if (com.ballistic.world.SpawnZone.contains(player.level())) return;
		var shots=SHOTS.get(player);
		if (shots==null || !player.isAlive() || player.isSpectator()) return;
		ServerLevel level=player.level();
		for (var shot:shots) {
			if (shot.id()!=id || !shot.dimension().equals(level.dimension())) continue;
			double elapsed=(level.getGameTime()-shot.tick())/20.0;
			double requested=step*Ballistics.STEP;
			if (step<1 || requested>Ballistics.MAX_SECONDS || elapsed<requested-EARLY_SLACK
					|| elapsed>requested+LATE_SLACK) return;
			var replay=shot.replay();
			while (!replay.spent && replay.seconds+Ballistics.STEP*.5<requested)
				Ballistics.step(level,player,replay);
			return;
		}
	}

	private static boolean finite(Vec3 v) {
		return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
	}

	/** 쏜 사람이 "내 탄이 이 엔티티에 맞았다"고 알려 왔다. 가능한 일이면 피해를 준다. */
	public static void hit(ServerPlayer player, HitPayload report) {
		if (com.ballistic.world.SpawnZone.contains(player.level())) return;
		java.util.ArrayDeque<Shot> shots = SHOTS.get(player);
		if (shots == null || !player.isAlive() || !finite(report.position())) {
			return;
		}
		Shot shot = null;
		for (java.util.Iterator<Shot> iterator = shots.iterator(); iterator.hasNext();) {
			Shot candidate = iterator.next();
			if (candidate.id() == report.shotId()) {
				shot = candidate;
				iterator.remove();          // 탄 하나는 한 번만 맞는다
				break;
			}
		}
		if (shot == null || !shot.dimension().equals(player.level().dimension())) {
			return;
		}
		ServerLevel level = player.level();
		Entity target = level.getEntity(report.entityId());
		String refused = refusal(level, player, shot, target, report.position());
		if (refused != null) {
			com.ballistic.Ballistic.LOGGER.debug("Refused hit from {}: {}", player.getScoreboardName(), refused);
			return;
		}
		Vec3 hit = report.position();
		float scale = Ballistics.damageScale(shot.muzzleSpeed(), shot.drag(), shot.range(), verifiedSpeed);
		// 머리에 맞았는가: 맞은 높이가 대상의 머리 아랫선보다 위. 맞았다는 자리를 그대로 믿지는 않는다: 그 자리가 서버가
		// 다시 날려 본 궤적에 바싹 붙어 있어야 한다 (몸통을 맞히고 높이만 올려 보고하는 것을 막는다)
		if (target instanceof LivingEntity living && verifiedOffPath <= HEADSHOT_PATH_SLACK
				&& hit.y >= living.getEyeY() - living.getBbHeight() * HEAD_BELOW_EYE) {
			scale *= HEADSHOT_MULTIPLIER;
		}
		boolean bleeds = target instanceof LivingEntity && !(target instanceof ArmorStand);
		float before = target instanceof LivingEntity living ? living.getHealth() + living.getAbsorptionAmount() : 0.0F;
		// 총알 피해 유형은 넉백이 없고 피해 쿨다운을 무시한다 (ModDamage 참고)
		target.hurtServer(level, level.damageSources().source(ModDamage.BULLET, player), shot.damage() * scale);
		if (bleeds && ((LivingEntity) target).getHealth() + ((LivingEntity) target).getAbsorptionAmount() < before) {
			// 실제로 피해를 입었을 때만 피가 튄다. 맞은 자리에서 탄이 온 쪽으로 조금 띄운다
			Vec3 outward = verifiedDirection.scale(-1.0);
			BloodPayload blood = new BloodPayload(hit.add(outward.scale(0.055)), outward, player.getRandom().nextLong(), target.getId());
			// 본인 피격 효과도 3인칭에서는 보여야 하므로 시점 판정은 클라이언트에서 한다.
			// 핏방울과 혈흔의 64블록 제한은 받는 쪽(BloodEffects)에서 건다.
			for (ServerPlayer viewer : level.players()) {
				ServerPlayNetworking.send(viewer, blood);
			}
		}
	}

	/** 검증을 통과한 명중에서 탄의 속도와 방향 (refusal 이 채운다. 서버 스레드에서만 쓴다). */
	private static double verifiedSpeed;
	private static Vec3 verifiedDirection = Vec3.ZERO;
	/** 검증을 통과한 명중에서, 맞았다는 자리가 궤적에서 벗어난 거리 (블록). */
	private static double verifiedOffPath;

	/** 이 명중 보고를 받을 수 없는 까닭. 받을 수 있으면 null. */
	private static @Nullable String refusal(ServerLevel level, ServerPlayer player, Shot shot, @Nullable Entity target, Vec3 hit) {
		if (target == null || target == player || !target.isAlive() || target.isSpectator() || !target.isPickable()) {
			return "no such target";
		}
		if (!target.getBoundingBox().inflate(TARGET_SLACK).contains(hit)) {
			return "target is not there";
		}
		// 기록해 둔 탄을 다시 날려 본다: 맞았다는 자리가 궤적 위에 있어야 하고, 거기까지 가는 길에 벽이 없어야 한다
		Ballistics.Bullet bullet = new Ballistics.Bullet(shot.origin(), shot.velocity(), shot.drag());
		while (bullet.seconds < Ballistics.MAX_SECONDS) {
			Vec3 from = bullet.position;
			double before = bullet.seconds;
			Vec3 to = Ballistics.advance(bullet);
			Vec3 segment = to.subtract(from);
			// 맞았다는 자리에서 이 토막에 내린 수선의 발. 발이 토막의 끝을 넘어가면 그 자리는 다음 토막의 것이다
			// (끝점으로 잘라서 견주면 한 토막 앞에서 미리 "여기다" 하고, 궤적에서 벗어난 거리가 실제보다 크게 잡힌다)
			double foot = hit.subtract(from).dot(segment) / segment.lengthSqr();
			double along = Math.clamp(foot, 0.0, 1.0);
			Vec3 closest = from.add(segment.scale(along));
			boolean here = foot <= 1.0 && closest.distanceToSqr(hit) <= PATH_SLACK * PATH_SLACK;
			Vec3 until = here ? closest : to;
			if (from.distanceToSqr(until) > 1.0E-6 && WindowImpact.trace(level,from,until,null,null).getType() != HitResult.Type.MISS) {
				return "wall in the way";
			}
			if (here) {
				double flight = before + along * Ballistics.STEP;
				double elapsed = (level.getGameTime() - shot.tick()) / 20.0;
				if (elapsed < flight - EARLY_SLACK || elapsed > flight + LATE_SLACK) {
					return "wrong time (flight " + flight + "s, elapsed " + elapsed + "s)";
				}
				verifiedSpeed = bullet.velocity.length();
				verifiedDirection = bullet.velocity.normalize();
				verifiedOffPath = closest.distanceTo(hit);
				return null;
			}
			bullet.position = to;
		}
		return "not on the path";
	}
}
