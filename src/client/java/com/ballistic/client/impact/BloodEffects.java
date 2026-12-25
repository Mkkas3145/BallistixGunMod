package com.ballistic.client.impact;

import com.ballistic.client.impact.BlockImpactEffects.TerrainParticles;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 총알이 생물에 맞았을 때의 피: 맞은 자리에서 튀는 핏방울과, 방울이 떨어진 면에 남는 혈흔.
 */
public final class BloodEffects {
    /** 한꺼번에 남겨 두는 혈흔 수. 넘으면 오래된 것부터 지운다. */
    private static final int MAX_STAINS = 300;
    /** 이 거리(블록)보다 먼 혈흔은 그리지 않는다. */
    private static final double STAIN_VIEW_DISTANCE = 64.0;
    /** 맞은 자리에서 튀는 핏방울 수와 색. */
    private static final int DROPLETS = 14;
    private static final int DROPLET_COLOR = 0x8a1319;
    /** 한 번 맞았을 때 피가 튀는 세기 (0~1). */
    private static final float INTENSITY = .7F;

    /** 피 안개가 퍼져 나가는 빠르기 (블록/틱). */
    private static final double MIST_SPEED = .08;

    private static final List<BloodStain> STAINS = new ArrayList<>();
    private static int created;

    private BloodEffects() {}

    /** hit: 맞은 자리, outward: 쏜 쪽을 향한 방향, seed: 모든 클라이언트가 같은 혈흔을 만들기 위한 씨앗. */
    public static void bulletHit(ClientLevel level, Vec3 hit, Vec3 outward, long seed) {
        // 맞는 순간의 피 안개는 거리 제한 없이 낸다
        com.ballistic.client.render.BloodMist.spawn(level, hit, outward.scale(MIST_SPEED), new Random(seed).nextFloat());
        // 핏방울과 혈흔은 가까이(64블록 안)에서 맞았을 때만 만든다
        var eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.pos;
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(hit))
                || hit.distanceToSqr(eye) > STAIN_VIEW_DISTANCE * STAIN_VIEW_DISTANCE) return;
        droplets(level, hit, outward, seed);
        var texture = BlockImpactEffects.paleSurface();
        var turns = new Random(seed ^ 0x5DEECE66DL);
        for (var drop : BloodSpray.create(hit, outward, seed, INTENSITY)) {
            drop.traceImpact(level, (surface, flying) -> stain(level, surface, flying, turns, texture));
        }
    }

    /** 맞은 자리에서 튀는 핏방울: 대부분 쏜 쪽으로 퍼지고, 일부는 탄이 뚫고 나가는 쪽으로 튄다. */
    private static void droplets(ClientLevel level, Vec3 hit, Vec3 outward, long seed) {
        var random = new Random(seed ^ 0x9E3779B97F4A7C15L);
        var texture = BlockImpactEffects.paleSurface();
        var axis = outward.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : outward.normalize();
        var tangent = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        var bitangent = axis.cross(tangent);
        for (int i = 0; i < DROPLETS; i++) {
            boolean exit = i % 3 == 2;
            double angle = random.nextDouble() * Math.TAU;
            double spread = Math.sqrt(random.nextDouble()) * (exit ? .35 : .75);
            double speed = exit ? .22 + random.nextDouble() * .30 : .06 + random.nextDouble() * .20;
            var velocity = axis.scale(exit ? -1 : 1)
                    .add(tangent.scale(Math.cos(angle) * spread)).add(bitangent.scale(Math.sin(angle) * spread))
                    .normalize().scale(speed).add(0, .04, 0);
            float radius = .010F + (float) Math.pow(random.nextDouble(), 1.6) * .022F;
            BlockImpactEffects.addChip(new ImpactChip(level, hit, velocity, texture, radius, .55F, DROPLET_COLOR, false));
        }
    }

    private static void stain(ClientLevel level, BlockHitResult hit, BloodSpray.Drop drop, Random turns,
                              BlockImpactEffects.Surface texture) {
        var face = hit.getDirection();
        var normal = face.getUnitVec3();
        var velocity = drop.velocity();
        double speed = velocity.length();
        double incidence = Math.abs(velocity.dot(normal)) / Math.max(speed, 1e-6);
        // 비스듬히 맞을수록 얼룩이 진행 방향으로 길게 늘어난다
        var tangent = velocity.subtract(normal.scale(velocity.dot(normal)));
        var u = BloodStain.surfaceU(face);
        var v = BloodStain.surfaceV(face);
        float turn = tangent.lengthSqr() > .0004
                ? (float) (Math.atan2(tangent.dot(v), tangent.dot(u)) / Math.TAU)
                : turns.nextFloat();
        float size = (float) Math.clamp(drop.size() * (2.8 + 4.2 * Math.sqrt(speed * incidence)), .032, .96);
        float stretch = (float) (1 + (1 - incidence) * Math.min(1, speed * 2.7) * 1.15);
        float opacity = (float) Math.clamp(.5 + drop.size() * 4 + speed * .13, .52, .94);
        var mark = new BloodStain.Mark(hit.getBlockPos().immutable(), hit.getLocation(), face, size, drop.pattern(),
                turn, stretch, opacity).limited();
        if (BloodStain.surface(level, mark) == null) return;
        var stain = new BloodStain(level, mark, texture, created++);
        if (stain.isEmpty()) return;
        if (STAINS.size() >= MAX_STAINS) STAINS.removeFirst();
        STAINS.add(stain);
    }

    static void tick() {
        STAINS.removeIf(stain -> {
            stain.tick();
            return !stain.isAlive();
        });
    }

    static void clear() {
        STAINS.clear();
    }

    static boolean isEmpty() {
        return STAINS.isEmpty();
    }

    static void extract(TerrainParticles buffer, Frustum frustum, Vec3 eye) {
        for (var stain : STAINS) {
            var box = stain.getBoundingBox();
            if (box.distanceToSqr(eye) > STAIN_VIEW_DISTANCE * STAIN_VIEW_DISTANCE) continue;
            if (frustum == null || frustum.isVisible(box.inflate(.15))) stain.extract(buffer, eye);
        }
    }
}
