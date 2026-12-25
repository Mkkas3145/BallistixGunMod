package com.ballistic.client.impact;

import com.mojang.blaze3d.systems.RenderSystem;
import com.ballistic.client.impact.BlockImpactEffects.Basis;
import com.ballistic.client.impact.BlockImpactEffects.Surface;
import com.ballistic.client.impact.BlockImpactEffects.TerrainParticles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A surface-aligned spall mark with a beveled rim and recessed-looking interior. */
final class ImpactCrater extends Particle {
    private static final int SEGMENTS = 8;
    private static final double PLANE_EPSILON = 1.0e-6;
    private static final double HIT_TOLERANCE = 0.035;
    private static final double OVERLAP_BASE_DEPTH = 0.004;
    private static final double OVERLAP_LAYER_STEP = 0.00025;
    private static final double OVERLAP_RELIEF_SCALE = 0.005;
    private final BlockPos block;
    private final BlockState state;
    private final List<Patch> patches = new ArrayList<>(1);
    private final BlockPos litSide;
    private final Vec3 normal;
    private final float radius;
    private int depthLayer = -1;

    ImpactCrater(ClientLevel level, Vec3 hit, BlockPos block, BlockState state, Direction face, Basis basis, float radius) {
        super(level, hit.x, hit.y, hit.z);
        this.block = block.immutable();
        this.state = state;
        this.radius = radius;
        normal = basis.normal();
        litSide = BlockPos.containing(hit.add(normal.scale(0.06)));
        setBoundingBox(new AABB(hit, hit).inflate(radius + 0.022));
        lifetime = 120 + random.nextInt(45);
        float start = random.nextFloat() * Mth.TWO_PI;
        var edge = new Point[SEGMENTS];
        var rim = new Point[SEGMENTS];
        var inner = new Point[SEGMENTS];
        for (int i = 0; i < SEGMENTS; i++) {
            float angle = start + Mth.TWO_PI * i / SEGMENTS;
            float extent = radius * (0.63F + random.nextFloat() * 0.37F);
            float u = Mth.cos(angle) * extent, v = Mth.sin(angle) * extent;
            float lip = 0.007F + random.nextFloat() * 0.011F;
            edge[i] = new Point(u, v, 0.002F, 0.94F, 0.04F);
            rim[i] = new Point(u * 0.66F, v * 0.66F, lip,
                    0.73F + 0.22F * Mth.sin(angle + 0.75F), 1F);
            inner[i] = new Point(u * 0.32F, v * 0.32F, 0.0035F,
                    0.35F + 0.12F * Mth.sin(angle - 0.75F), 1F);
        }
        var center = new Point(0, 0, 0.0035F, 0.20F, 1F);
        var polygons = new ArrayList<List<Point>>(SEGMENTS * 3);
        for (int i = 0; i < SEGMENTS; i++) {
            int j = (i + 1) % SEGMENTS;
            polygons.add(List.of(edge[i], edge[j], rim[j], rim[i]));
            polygons.add(List.of(rim[i], rim[j], inner[j], inner[i]));
            polygons.add(List.of(inner[i], inner[j], center));
        }
        var delta = hit.subtract(Vec3.atCenterOf(block));
        float originU = (float) delta.dot(basis.u()) + 0.5F;
        float originV = (float) delta.dot(basis.v()) + 0.5F;
        for (int v = Mth.floor(originV - radius); v <= Mth.floor(originV + radius); v++) {
            for (int u = Mth.floor(originU - radius); u <= Mth.floor(originU + radius); u++) {
                var offset = basis.offset(u, v);
                var target = block.offset((int) offset.x, (int) offset.y, (int) offset.z);
                if (!level.hasChunkAt(target)) continue;
                var targetState = level.getBlockState(target);
                if (!BlockImpactEffects.supportsMark(level, target, targetState)) continue;
                var exposed = exposedFace(level, target, targetState, hit, basis, face);
                if (exposed.isEmpty()) continue;
                var surface = Surface.onFace(level, target, targetState, hit, face, basis);
                for (var bounds : exposed.toAabbs()) {
                    addPatch(target, targetState, basis, surface, polygons, bounds, radius);
                }
            }
        }
    }

    static Vec3 findSurface(ClientLevel level, BlockPos pos, BlockState state, Vec3 hit, Basis basis, Direction face) {
        double nearest = HIT_TOLERANCE;
        Vec3 result = null;
        var local = hit.subtract(Vec3.atLowerCornerOf(pos));
        for (var box : state.getCollisionShape(level, pos).toAabbs()) {
            double shift = projectedMax(box, basis.normal()) - local.dot(basis.normal());
            if (Math.abs(shift) > nearest) continue;
            var candidate = hit.add(basis.normal().scale(shift));
            for (var bounds : exposedFace(level, pos, state, candidate, basis, face).toAabbs()) {
                if (bounds.minX <= PLANE_EPSILON && bounds.maxX >= -PLANE_EPSILON
                        && bounds.minY <= PLANE_EPSILON && bounds.maxY >= -PLANE_EPSILON) {
                    nearest = Math.abs(shift);
                    result = candidate;
                    break;
                }
            }
        }
        return result;
    }

    private static VoxelShape exposedFace(ClientLevel level, BlockPos pos, BlockState state, Vec3 hit,
                                          Basis basis, Direction face) {
        var local = hit.subtract(Vec3.atLowerCornerOf(pos));
        double depth = local.dot(basis.normal());
        var exposed = Shapes.empty();
        var occlusion = Shapes.empty();
        for (var box : state.getCollisionShape(level, pos).toAabbs()) {
            double front = projectedMax(box, basis.normal());
            if (Math.abs(front - depth) <= PLANE_EPSILON) {
                exposed = Shapes.or(exposed, projectedFace(box, local, basis));
            } else if (front > depth && projectedMin(box, basis.normal()) <= depth + PLANE_EPSILON) {
                occlusion = Shapes.or(occlusion, projectedFace(box, local, basis));
            }
        }
        double boundary = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        if (!exposed.isEmpty() && Math.abs(depth - boundary) <= PLANE_EPSILON) {
            var adjacent = pos.relative(face);
            if (level.hasChunkAt(adjacent)) {
                var adjacentHit = local.subtract(basis.normal());
                for (var box : level.getBlockState(adjacent).getCollisionShape(level, adjacent).toAabbs()) {
                    if (projectedMin(box, basis.normal()) <= depth - 1 + PLANE_EPSILON) {
                        occlusion = Shapes.or(occlusion, projectedFace(box, adjacentHit, basis));
                    }
                }
            }
        }
        return Shapes.join(exposed, occlusion, BooleanOp.ONLY_FIRST);
    }

    private static VoxelShape projectedFace(AABB box, Vec3 hit, Basis basis) {
        double u = hit.dot(basis.u()), v = hit.dot(basis.v());
        return Shapes.box(projectedMin(box, basis.u()) - u, projectedMin(box, basis.v()) - v, 0,
                projectedMax(box, basis.u()) - u, projectedMax(box, basis.v()) - v, 1);
    }

    private static double projectedMin(AABB box, Vec3 axis) {
        return axis.x * (axis.x < 0 ? box.maxX : box.minX)
                + axis.y * (axis.y < 0 ? box.maxY : box.minY)
                + axis.z * (axis.z < 0 ? box.maxZ : box.minZ);
    }

    private static double projectedMax(AABB box, Vec3 axis) {
        return -projectedMin(box, axis.scale(-1));
    }

    private void addPatch(BlockPos pos, BlockState state, Basis basis, Surface surface,
            List<List<Point>> polygons, AABB bounds, float radius) {
        var vertices = new ArrayList<Vertex>(SEGMENTS * 20);
        boolean firstProvokingVertex = "Vulkan".equals(RenderSystem.getDevice().getDeviceInfo().backendName());
        for (var original : polygons) {
            var polygon = original;
            if (bounds.minX > -radius) polygon = clip(polygon, true, (float) bounds.minX, true);
            if (bounds.maxX < radius) polygon = clip(polygon, true, (float) bounds.maxX, false);
            if (bounds.minY > -radius) polygon = clip(polygon, false, (float) bounds.minY, true);
            if (bounds.maxY < radius) polygon = clip(polygon, false, (float) bounds.maxY, false);
            if (polygon.size() < 3) continue;
            var first = vertex(basis, surface, polygon.getFirst());
            if (polygon.size() == 4) {
                addQuad(vertices, first, vertex(basis, surface, polygon.get(1)), vertex(basis, surface, polygon.get(2)),
                        vertex(basis, surface, polygon.getLast()), firstProvokingVertex);
            } else {
                for (int i = 1; i + 1 < polygon.size(); i++) {
                    var last = vertex(basis, surface, polygon.get(i + 1));
                    addQuad(vertices, first, vertex(basis, surface, polygon.get(i)), last, last, firstProvokingVertex);
                }
            }
        }
        if (!vertices.isEmpty()) patches.add(new Patch(pos, state, surface.tint(), vertices));
    }

    private static void addQuad(List<Vertex> vertices, Vertex a, Vertex b, Vertex c, Vertex d,
                                boolean firstProvokingVertex) {
        if (!firstProvokingVertex) {
            vertices.addAll(List.of(a, b, c, d));
            return;
        }
        // Complementary uses flat color. Keep the original GL last-vertex color on each Vulkan triangle.
        // The quad indices are (a,b,c) and (c,d,a). Cyclic rotation preserves both winding and geometry.
        vertices.addAll(List.of(c, a, b, b));
        if (d != c) vertices.addAll(List.of(a, c, d, d));
    }

    private static List<Point> clip(List<Point> polygon, boolean alongU, float edge, boolean keepAbove) {
        if (polygon.isEmpty()) return polygon;
        var output = new ArrayList<Point>(polygon.size() + 1);
        var previous = polygon.getLast();
        float distance = previous.distance(alongU, edge, keepAbove);
        for (var point : polygon) {
            float next = point.distance(alongU, edge, keepAbove);
            if (distance * next < 0) output.add(previous.lerp(point, distance / (distance - next)));
            if (next >= 0) output.add(point);
            previous = point;
            distance = next;
        }
        return output;
    }

    private static Vertex vertex(Basis basis, Surface surface, Point point) {
        var offset = basis.offset(point.u, point.v).add(basis.normal().scale(point.depth));
        return new Vertex((float) offset.x, (float) offset.y, (float) offset.z,
                surface.u(point.u, point.v), surface.v(point.u, point.v), point.shade, point.alpha);
    }

    @Override
    public void tick() {
        if (++age >= lifetime || !level.hasChunkAt(block) || level.getBlockState(block) != state) remove();
    }

    void resetDepthLayer() {
        depthLayer = -1;
    }

    void layerAbove(ImpactCrater older) {
        if (!normal.equals(older.normal)) return;
        double dx = x - older.x, dy = y - older.y, dz = z - older.z;
        double planeDistance = dx * normal.x + dy * normal.y + dz * normal.z;
        if (Math.abs(planeDistance) > PLANE_EPSILON) return;
        double reach = radius + older.radius;
        if (dx * dx + dy * dy + dz * dz >= reach * reach) return;

        older.depthLayer = Math.max(older.depthLayer, 0);
        depthLayer = Math.max(depthLayer, older.depthLayer + 1);
    }

    void extract(TerrainParticles buffer, Vec3 eye, float partialTick) {
        double px = x - eye.x, py = y - eye.y, pz = z - eye.z;
        float fade = Math.clamp((lifetime - age - partialTick) / 24F, 0F, 1F);
        int light = LightCoordsUtil.getLightCoords(level, litSide);
        for (var patch : patches) {
            if (level.getBlockState(patch.block) != patch.state) continue;
            for (var vertex : patch.vertices) {
                double shift = 0;
                if (depthLayer >= 0) {
                    // Keep each overlapping bevel within its own depth band, with newer marks in front.
                    double relief = vertex.x * normal.x + vertex.y * normal.y + vertex.z * normal.z;
                    shift = OVERLAP_BASE_DEPTH + depthLayer * OVERLAP_LAYER_STEP
                            - relief * (1 - OVERLAP_RELIEF_SCALE);
                }
                float shade = vertex.shade;
                buffer.vertex((float) (px + vertex.x + shift * normal.x),
                        (float) (py + vertex.y + shift * normal.y), (float) (pz + vertex.z + shift * normal.z), vertex.u, vertex.v,
                        patch.tint, shade, vertex.alpha * fade, light);
            }
        }
    }

    private record Point(float u, float v, float depth, float shade, float alpha) {
        float distance(boolean alongU, float edge, boolean keepAbove) {
            float distance = (alongU ? u : v) - edge;
            return keepAbove ? distance : -distance;
        }

        Point lerp(Point other, float t) {
            return new Point(Mth.lerp(t, u, other.u), Mth.lerp(t, v, other.v),
                    Mth.lerp(t, depth, other.depth), Mth.lerp(t, shade, other.shade), Mth.lerp(t, alpha, other.alpha));
        }
    }

    private record Vertex(float x, float y, float z, float u, float v, float shade, float alpha) {}
    private record Patch(BlockPos block, BlockState state, int tint, List<Vertex> vertices) {}

    @Override public ParticleRenderType getGroup() { return ParticleRenderType.NO_RENDER; }
}
