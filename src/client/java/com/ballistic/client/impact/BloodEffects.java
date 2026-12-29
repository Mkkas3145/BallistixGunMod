package com.ballistic.client.impact;

import com.ballistic.client.impact.BlockImpactEffects.Surface;
import com.ballistic.client.impact.BlockImpactEffects.TerrainParticles;
import com.ballistic.client.render.BloodMist;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** 피격 순간의 안개, 날아가는 방울과 처음 닿은 면의 혈흔. */
public final class BloodEffects {
    private static final int MAX_STAINS = 300;
    private static final int MAX_BURSTS = 20;
    private static final double STAIN_VIEW_DISTANCE = 64.0;
    private static final int DROPLET_COLOR = 0x8a1319;
    private static final List<BloodStain> STAINS = new ArrayList<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static int created;

    private BloodEffects() {}

    public static void bulletHit(ClientLevel level, Vec3 hit, Vec3 outward, long seed, boolean ownHit) {
        // The server sends a vector pointing back to the shooter.
        Vec3 forward = outward.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : outward.normalize().scale(-1);
        BloodMist.spawn(level, hit, forward, new java.util.Random(seed).nextFloat(), ownHit);
        var eye = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.pos;
        if (!level.hasChunkAt(BlockPos.containing(hit))
                || hit.distanceToSqr(eye) > STAIN_VIEW_DISTANCE * STAIN_VIEW_DISTANCE) return;
        if (BURSTS.size() >= MAX_BURSTS) BURSTS.removeFirst();
        BURSTS.add(new Burst(level, BlockImpactEffects.paleSurface(), ownHit, BloodSpray.create(hit, forward, seed)));
    }

    private record Burst(ClientLevel level, Surface texture, boolean ownHit, List<BloodSpray.Drop> drops) {
        boolean finished() {
            if (level != Minecraft.getInstance().level) return true;
            drops.removeIf(drop -> {
                if (drop.advance(level)) return false;
                if (drop.impact() != null) stain(level, drop.impact(), drop, texture, ownHit);
                return true;
            });
            return drops.isEmpty();
        }
    }

    private static void stain(ClientLevel level, BlockHitResult hit, BloodSpray.Drop drop,
                              Surface texture, boolean ownHit) {
        var face = hit.getDirection();
        var normal = face.getUnitVec3();
        var velocity = drop.velocity();
        double speed = velocity.length();
        double incidence = Math.min(1, Math.abs(velocity.dot(normal)) / Math.max(speed, 1e-6));
        var tangent = velocity.subtract(normal.scale(velocity.dot(normal)));
        var u = BloodStain.surfaceU(face);
        var v = BloodStain.surfaceV(face);
        float turn = tangent.lengthSqr() > .0004
                ? (float) (Math.atan2(tangent.dot(v), tangent.dot(u)) / Math.TAU)
                : (drop.pattern & 255) / 256F;
        float size = (float) (drop.size * (2.1 + 4.7 * Math.sqrt(speed * incidence)));
        float stretch = (float) (1 + (1 - incidence) * Math.min(1, speed * 2.7) * 1.75);
        float opacity = (float) Math.clamp(.65 + drop.size * 4 + speed * .13, .65, .98);
        var mark = new BloodStain.Mark(hit.getBlockPos().immutable(), hit.getLocation(), face, size, drop.pattern,
                turn, stretch, opacity).limited();
        if (BloodStain.surface(level, mark) == null) return;
        var stain = new BloodStain(level, mark, texture, created++, ownHit);
        if (stain.isEmpty()) return;
        if (STAINS.size() >= MAX_STAINS) STAINS.removeFirst();
        STAINS.add(stain);
    }

    static void tick() {
        BURSTS.removeIf(Burst::finished);
        STAINS.removeIf(stain -> {
            stain.tick();
            return !stain.isAlive();
        });
    }

    static void clear() {
        BURSTS.clear();
        STAINS.clear();
    }

    static boolean isEmpty() {
        return BURSTS.isEmpty() && STAINS.isEmpty();
    }

    static void extract(TerrainParticles stains, TerrainParticles spray, Frustum frustum, Vec3 eye,
                        boolean firstPerson, float partialTick) {
        for (var stain : STAINS) {
            if (firstPerson && stain.ownHit) continue;
            var box = stain.getBoundingBox();
            if (box.distanceToSqr(eye) > STAIN_VIEW_DISTANCE * STAIN_VIEW_DISTANCE) continue;
            if (frustum == null || frustum.isVisible(box.inflate(.15))) stain.extract(stains, eye);
        }
        for (var burst : BURSTS) {
            if (firstPerson && burst.ownHit) continue;
            for (var drop : burst.drops) {
                Vec3 point = drop.position(partialTick);
                if (frustum != null && !frustum.isVisible(new AABB(point, point).inflate(.26))) continue;
                int light = LightCoordsUtil.getLightCoords(burst.level, BlockPos.containing(point));
                drawDrop(spray, burst.texture, drop, point.subtract(eye), light);
            }
        }
    }

    // The head is round. Only the trailing half stretches with projected speed.
    private static final float[] ALONG = {1, .72F, 0, -.72F, -1, -.72F, 0, .72F};
    private static final float[] ACROSS = {0, .72F, 1, .39F, 0, -.39F, -1, -.72F};

    private static void drawDrop(TerrainParticles out, Surface texture, BloodSpray.Drop drop, Vec3 p, int light) {
        if (p.lengthSqr() < .01) return;
        var view = p.normalize();
        var velocity = drop.velocity();
        var projected = velocity.subtract(view.scale(view.dot(velocity)));
        double speed = projected.length();
        double radius = drop.size * .33;
        var along = (speed > .0001 ? projected : view.cross(Math.abs(view.y) > .9
                ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))).normalize().scale(radius);
        var across = along.cross(view);
        double tail = 1 + Math.min(3.2, speed * .13 / radius);
        float u = texture.u(0, 0), v = texture.v(0, 0);
        var glint = p.add(along.scale(.22)).add(across.scale(.30));
        var prev = p.add(along);
        for (int i = 1; i <= 8; i++) {
            int j = i & 7;
            var next = p.add(along.scale(ALONG[j] * (ALONG[j] < 0 ? tail : 1))).add(across.scale(ACROSS[j]));
            vertex(out, glint, u, v, 1.55F, light);
            vertex(out, prev, u, v, .78F + .22F * ACROSS[i-1], light);
            vertex(out, next, u, v, .78F + .22F * ACROSS[j], light);
            vertex(out, next, u, v, .78F + .22F * ACROSS[j], light);
            prev = next;
        }
    }

    private static void vertex(TerrainParticles out, Vec3 p, float u, float v, float shade, int light) {
        out.vertex((float) p.x, (float) p.y, (float) p.z, u, v, DROPLET_COLOR, shade, 1F, light);
    }
}
