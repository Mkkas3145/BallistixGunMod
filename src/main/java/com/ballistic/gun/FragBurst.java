package com.ballistic.gun;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 폭발 한 틱 안에서 파편 직격과 폭압을 계산한다. 화면에 그리는 불꽃과 독립적이다. */
final class FragBurst {
	private static final double RADIUS = 9;
	private static final double FRAGMENT_DAMAGE = 34;
	private static final double PRESSURE_DAMAGE = 8;
	private static final int SAMPLE_BITS = 8;
	private static final int SAMPLES = 1 << SAMPLE_BITS;

	private record Body(LivingEntity entity, AABB box) {}
	private record Exposure(double fragments, double pressure) {}

	static void apply(ServerLevel level, Grenade grenade, DamageSource damage) {
		Vec3 origin = grenade.getBoundingBox().getCenter();
		// 먼저 모든 충돌 상자를 고정해야 피격 순서나 사망에 따라 뒤쪽의 판정이 달라지지 않는다.
		var bodies = new ArrayList<Body>();
		for (var entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(RADIUS))) {
			if (entity.isAlive() && !entity.isSpectator()) bodies.add(new Body(entity, entity.getBoundingBox()));
		}
		for (var target : bodies) {
			Vec3 delta = target.box.getCenter().subtract(origin);
			double falloff = 1 - delta.length() / RADIUS;
			if (falloff <= 0) continue;
			var exposure = trace(level, grenade, origin, target, bodies);
			double fragments = FRAGMENT_DAMAGE * exposure.fragments * falloff * falloff;
			double pressure = PRESSURE_DAMAGE * exposure.pressure * falloff * falloff;
			// 무적 틱이 두 번째 피해를 무시하지 않도록 두 성분을 한 번에 적용한다.
			if (fragments + pressure > 0 && target.entity.hurtServer(level, damage, (float)(fragments + pressure))) {
				target.entity.push(delta.normalize().add(0, .18, 0).scale(.85 * falloff * exposure.pressure));
			}
		}
	}

	private static Exposure trace(ServerLevel level, Grenade grenade, Vec3 origin, Body target, List<Body> bodies) {
		AABB bounds = target.box.minmax(new AABB(origin, origin));
		var walls = new ArrayList<AABB>();
		for (var shape : level.getBlockCollisions(grenade, bounds)) walls.addAll(shape.toAabbs());
		var shields = new ArrayList<AABB>();
		for (var body : bodies) {
			// 기폭점과 겹치는 몸이 모든 방향의 파편을 차단하지 않도록 한다.
			if (body != target && bounds.intersects(body.box) && !body.box.contains(origin)) shields.add(body.box);
		}
		return sample(origin, target.box, walls, shields);
	}

	private static Exposure sample(Vec3 origin, AABB box, List<AABB> walls, List<AABB> shields) {
		if (walls.isEmpty() && shields.isEmpty()) return new Exposure(1, 1);

		// 폭발점 쪽을 향한 면에만 궤적을 배분한다. 가중치는 면적 × 면까지의 수직 거리.
		double dx = box.getXsize(), dy = box.getYsize(), dz = box.getZsize();
		double x = Math.clamp(origin.x, box.minX, box.maxX);
		double y = Math.clamp(origin.y, box.minY, box.maxY);
		double z = Math.clamp(origin.z, box.minZ, box.maxZ);
		double wx = Math.abs(x - origin.x) * dy * dz;
		double wy = Math.abs(y - origin.y) * dx * dz;
		double wz = Math.abs(z - origin.z) * dx * dy;
		double total = wx + wy + wz;
		if (total == 0) return new Exposure(1, 1);

		int fragments = 0, pressure = 0;
		for (int i = 0; i < SAMPLES; i++) {
			// Hammersley 배열로 가로와 세로 양쪽에서 같은 해상도를 얻는다.
			double u = (i + .5) * total / SAMPLES;
			int row = Integer.reverse(i) >>> (Integer.SIZE - SAMPLE_BITS);
			double v = (row + .5) / SAMPLES;
			Vec3 contact;
			if (u < wx) {
				contact = new Vec3(x, box.minY + dy * v, box.minZ + dz * (u / wx));
			} else if (u < wx + wz) {
				contact = new Vec3(box.minX + dx * ((u - wx) / wz), box.minY + dy * v, z);
			} else {
				contact = new Vec3(box.minX + dx * ((u - wx - wz) / wy), y, box.minZ + dz * v);
			}
			if (blocked(origin, contact, walls)) continue;
			pressure++;
			if (!blocked(origin, contact, shields)) fragments++;
		}
		return new Exposure((double)fragments / SAMPLES, (double)pressure / SAMPLES);
	}

	private static boolean blocked(Vec3 origin, Vec3 contact, List<AABB> obstacles) {
		for (var obstacle : obstacles) {
			if (Ballistics.entry(obstacle, origin, contact) != null) return true;
		}
		return false;
	}
}
