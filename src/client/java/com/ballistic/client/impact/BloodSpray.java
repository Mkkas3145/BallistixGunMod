package com.ballistic.client.impact;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** One trajectory drives both the visible droplet and its first surface contact. */
final class BloodSpray {
    private static final int MAX_AGE = 24;

    private BloodSpray() {}

    static List<Drop> create(Vec3 origin, Vec3 forward, long seed) {
        Vec3 right = forward.cross(Math.abs(forward.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = forward.cross(right);
        var random = new Random(seed);
        var drops = new ArrayList<Drop>(20);
        double phase = random.nextDouble() * Math.TAU;
        // A few uneven fans, each with a leading bead and smaller trailing droplets.
        for (int fan = 0; fan < 7; fan++) {
            boolean through = fan < 3;
            boolean lateral = fan >= 5;
            double angle = phase + fan * 2.40 + random.nextDouble() * .9;
            double spread = fan == 0 ? .09 : through ? .25 + random.nextDouble() * .32
                    : lateral ? 1.6 + random.nextDouble() : .45 + random.nextDouble() * .62;
            double speed = through ? .81 + random.nextDouble() * .32 : .32 + random.nextDouble() * .21;
            int count = lateral ? 2 : through ? 3 : 3 + random.nextInt(2);
            for (int i = 0; i < count; i++) {
                double theta = angle + random.nextGaussian() * .19;
                double cone = spread * (.75 + random.nextDouble() * .55);
                Vec3 heading = forward.scale(through ? 1 : -1)
                        .add(right.scale(Math.cos(theta) * cone)).add(up.scale(Math.sin(theta) * cone)).normalize();
                double launch = speed * (1 - .16 * i) * (.88 + .24 * random.nextDouble());
                double size = i == 0 ? .043 + .025 * random.nextDouble() : .011 + .022 * random.nextDouble();
                drops.add(new Drop(origin, heading.scale(launch), size, random.nextInt()));
            }
        }
        return drops;
    }

    static final class Drop {
        private Vec3 previous;
        private Vec3 position;
        private Vec3 velocity;
        private final double drag;
        final double size;
        final int pattern;
        private int age;
        private BlockHitResult impact;

        private Drop(Vec3 origin, Vec3 velocity, double size, int pattern) {
            previous = position = origin;
            this.velocity = velocity;
            this.size = size;
            this.pattern = pattern;
            // Fine droplets lose speed faster. Units are blocks per game tick.
            drag = .71 + .22 * Math.sqrt(size / .068);
        }

        Vec3 position(float partialTick) { return previous.lerp(position, partialTick); }
        Vec3 velocity() { return velocity; }
        BlockHitResult impact() { return impact; }

        // Keep the last segment for one interpolation interval before replacing it with a stain.
        boolean advance(LevelReader level) {
            if (impact != null || ++age > MAX_AGE) return false;
            previous = position;
            Vec3 next = position.add(velocity).add(0, -.023, 0);
            if (!level.hasChunkAt(BlockPos.containing(next))
                    || !level.hasChunkAt(BlockPos.containing(next.x, position.y, position.z))
                    || !level.hasChunkAt(BlockPos.containing(position.x, position.y, next.z))) return false;
            var hit = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK) {
                position = hit.getLocation();
                double fraction = Math.min(1, position.distanceTo(previous) / Math.max(1e-6, next.distanceTo(previous)));
                velocity = velocity.add(0, -.046 * fraction, 0);
                impact = hit;
            } else {
                position = next;
                velocity = velocity.scale(drag).add(0, -.046, 0);
            }
            return true;
        }
    }
}
