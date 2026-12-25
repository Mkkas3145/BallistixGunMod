package com.ballistic.client.impact;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 피 방울의 궤적. 방울이 어느 면에 떨어지는지 찾아 혈흔 자리를 정한다. */
final class BloodSpray {
    private static final int SUBSTEPS = 3;
    private static final int MAX_AGE = 22;

    private BloodSpray() {}

    static List<Drop> create(Vec3 origin, Vec3 direction, long seed, float intensity) {
        var random = new Random(seed);
        var drops = new ArrayList<Drop>();
        var axis = direction.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0) : direction.normalize();
        var tangent = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        var bitangent = axis.cross(tangent);
        int heavy = intensity >= .65F ? 2 : 1;
        int count = Math.round(3 + 5 * intensity);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.TAU;
            boolean pooling = i < heavy;
            double spread = Math.sqrt(random.nextDouble()) * (pooling ? .18 : .46);
            Vec3 lateral = tangent.scale(Math.cos(angle) * spread).add(bitangent.scale(Math.sin(angle) * spread));
            Vec3 heading = pooling ? axis.scale(.22).add(0, -.63, 0)
                    : i == heavy ? axis.scale(-.4)
                    : i == heavy + 1 ? axis.scale(.55).add(0, .32, 0) : axis;
            double roll = random.nextDouble();
            double size = pooling ? .037 + roll * (.024 + .018 * intensity)
                    : .012 + Math.pow(roll, 1.7) * (.040 + .032 * intensity);
            double speed = (.14 + random.nextDouble() * .52) * (.72 + .35 * intensity);
            drops.add(new Drop(origin, heading.add(lateral).scale(speed), size, random.nextInt(3)));
        }
        return drops;
    }

    @FunctionalInterface
    interface Contact {
        void hit(BlockHitResult surface, Drop drop);
    }

    static final class Drop {
        private Vec3 position, velocity;
        private final double size;
        private final int pattern;
        private int age;

        private Drop(Vec3 position, Vec3 velocity, double size, int pattern) {
            this.position = position;
            this.velocity = velocity;
            this.size = size;
            this.pattern = pattern;
        }

        Vec3 velocity() { return velocity; }
        double size() { return size; }
        int pattern() { return pattern; }

        /** 궤적을 끝까지 한 번에 계산해서, 맞은 순간 바로 혈흔이 생기게 한다. */
        void traceImpact(Level level, Contact contact) {
            for (int step = 0; step < MAX_AGE; step++) {
                if (tick(level, contact)) return;
            }
        }

        private boolean tick(Level level, Contact contact) {
            if (++age > MAX_AGE) return true;
            double drag = .95 - .10 * (1 - Math.min(1, size / .085));
            for (int step = 0; step < SUBSTEPS; step++) {
                var next = position.add(velocity.scale(1.0 / SUBSTEPS));
                if (!level.hasChunkAt(BlockPos.containing(next.x, position.y, position.z))
                        || !level.hasChunkAt(BlockPos.containing(position.x, position.y, next.z))
                        || !level.hasChunkAt(BlockPos.containing(next))) return true;
                var hit = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.ANY, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    contact.hit(hit, this);
                    return true;
                }
                position = next;
                velocity = velocity.scale(drag).add(0, -.021, 0);
            }
            return false;
        }
    }
}
