package com.ballistic.client.impact;

import com.ballistic.client.impact.BlockImpactEffects.Surface;
import com.ballistic.client.impact.BlockImpactEffects.TerrainParticles;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A spinning fracture mesh that shares the block-atlas particle batch. */
final class ImpactChip extends Particle {
    private static final int[][] TRIANGLES = {
            {0, 1, 4}, {1, 2, 4}, {2, 3, 4}, {3, 0, 4},
            {1, 0, 5}, {2, 1, 5}, {3, 2, 5}, {0, 3, 5}
    };
    private static final Vector3f LIGHT = new Vector3f(-0.45F, 0.85F, 0.30F).normalize();
    private final Vector3f[] mesh;
    private final Vector3f[] points = new Vector3f[6];
    private final Vector3f normal = new Vector3f();
    private final Vector3f edge = new Vector3f();
    private final Quaternionf rotation = new Quaternionf();
    private final float[] uvs = new float[8];
    private final Vector3f spin;
    private final Vector3f angles;
    private final float radius;
    private final int tint;
    private final boolean spark;
    private float tumble = 1F;

    ImpactChip(ClientLevel level, Vec3 position, Vec3 velocity, Surface surface, float radius,
            float thickness, int color, boolean spark) {
        super(level, position.x, position.y, position.z);
        this.spark = spark;
        this.radius = radius;
        this.tint = spark ? color : multiply(surface.tint(), color);
        setParticleSpeed(velocity.x, velocity.y, velocity.z);
        setSize(radius * 1.6F, radius * 1.6F);
        lifetime = spark ? 4 + random.nextInt(4) : 11 + random.nextInt(9);
        float w = radius * (0.68F + random.nextFloat() * 0.39F);
        float h = radius * (0.60F + random.nextFloat() * 0.44F);
        float depth = radius * thickness;
        mesh = new Vector3f[]{
                new Vector3f(w, 0, 0), new Vector3f(w * 0.17F, h, 0),
                new Vector3f(-w * 0.82F, h * 0.12F, 0), new Vector3f(-w * 0.09F, -h, 0),
                new Vector3f(w * 0.18F, h * 0.20F, depth), new Vector3f(-w * 0.20F, -h * 0.15F, -depth)
        };
        for (int i = 0; i < points.length; i++) points[i] = new Vector3f();
        float offsetU = (random.nextFloat() - 0.5F) * 0.17F;
        float offsetV = (random.nextFloat() - 0.5F) * 0.17F;
        for (int corner = 0; corner < 4; corner++) {
            float s = offsetU + ((corner & 1) == 0 ? -radius : radius);
            float t = offsetV + ((corner & 2) == 0 ? -radius : radius);
            uvs[2 * corner] = surface.u(s, t);
            uvs[2 * corner + 1] = surface.v(s, t);
        }
        angles = new Vector3f(random.nextFloat() * 6F, random.nextFloat() * 6F, random.nextFloat() * 6F);
        spin = new Vector3f((random.nextFloat() - 0.5F) * 1.65F,
                (random.nextFloat() - 0.5F) * 1.65F, (random.nextFloat() - 0.5F) * 1.65F);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (++age >= lifetime) {
            remove();
            return;
        }
        yd -= spark ? 0.017 : 0.054;
        var velocity = new Vec3(xd, yd, zd);
        var movement = spark ? velocity : Entity.collideBoundingBox(CollisionContext.empty(), velocity, getBoundingBox(), level, List.of());
        setPos(x + movement.x, y + movement.y, z + movement.z);
        xd *= Math.abs(movement.x - velocity.x) > 1e-6 ? -0.28 : 0.87;
        yd *= Math.abs(movement.y - velocity.y) > 1e-6 ? -0.24 : 0.87;
        zd *= Math.abs(movement.z - velocity.z) > 1e-6 ? -0.28 : 0.87;
        if (movement.y > velocity.y + 1e-6) {
            xd *= 0.60;
            zd *= 0.60;
            tumble *= 0.72F;
        }
        angles.fma(tumble, spin);
    }

    void extract(TerrainParticles buffer, Vec3 eye, float partialTick) {
        float px = (float) (Mth.lerp(partialTick, xo, x) - eye.x);
        float py = (float) (Mth.lerp(partialTick, yo, y) - eye.y) + radius * 0.55F;
        float pz = (float) (Mth.lerp(partialTick, zo, z) - eye.z);
        float step = (partialTick - 1F) * tumble;
        rotation.rotationXYZ(angles.x + spin.x * step, angles.y + spin.y * step, angles.z + spin.z * step);
        float scale = Math.clamp((lifetime - age - partialTick) / (spark ? 2F : 4F), 0F, 1F);
        if (scale <= 0F) return;
        for (int i = 0; i < mesh.length; i++) points[i].set(mesh[i]).rotate(rotation).mul(scale);
        int light = spark ? LightCoordsUtil.FULL_BRIGHT : getLightCoords(partialTick);
        for (int[] triangle : TRIANGLES) {
            var a = points[triangle[0]];
            var b = points[triangle[1]];
            var c = points[triangle[2]];
            normal.set(b).sub(a).cross(edge.set(c).sub(a)).normalize();
            float shade = spark ? 1F : 0.48F + 0.52F * Math.max(0, normal.dot(LIGHT));
            emit(buffer, a, px, py, pz, 0, shade, light);
            emit(buffer, b, px, py, pz, 1, shade, light);
            emit(buffer, c, px, py, pz, 2, shade, light);
            emit(buffer, c, px, py, pz, 2, shade, light);
        }
    }

    private void emit(TerrainParticles buffer, Vector3f point, float px, float py, float pz,
            int uv, float shade, int light) {
        buffer.vertex(px + point.x, py + point.y, pz + point.z, uvs[2 * uv],
                uvs[2 * uv + 1], tint, shade, 1F, light);
    }

    private static int multiply(int a, int b) {
        int r = (a >> 16 & 255) * (b >> 16 & 255) / 255;
        int g = (a >> 8 & 255) * (b >> 8 & 255) / 255;
        int blue = (a & 255) * (b & 255) / 255;
        return r << 16 | g << 8 | blue;
    }

    @Override public ParticleRenderType getGroup() { return ParticleRenderType.NO_RENDER; }
}
