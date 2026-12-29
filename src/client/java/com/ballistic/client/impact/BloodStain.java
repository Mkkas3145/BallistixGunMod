package com.ballistic.client.impact;

import com.ballistic.client.impact.BlockImpactEffects.Surface;
import com.ballistic.client.impact.BlockImpactEffects.TerrainParticles;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 블록 면에 남는 혈흔. 가장자리가 들쭉날쭉한 얼룩을 면 위에 붙이고, 얼룩이 걸친 이웃 블록의 면까지 이어 그린다.
 * 서버에 저장하지 않고 각 클라이언트가 잠시 보여 준다.
 */
final class BloodStain extends Particle {
    /** 혈흔이 남아 있는 시간과 사라지는 데 걸리는 시간 (틱). */
    private static final int LIFETIME = 20 * 60 * 4;
    private static final int FADE_TICKS = 160;
    private static final double FACE_EPSILON = 0.002;
    private static final float MAX_FLOOR_SIZE = .48F;
    private static final int COLOR = 0x751116;

    /** 얼룩 하나의 자리와 모양. */
    record Mark(BlockPos block, Vec3 center, Direction face, float size, int pattern, float turn, float stretch, float opacity) {
        double radius() {
            double angle = turn * Math.TAU;
            double cos = Math.abs(Math.cos(angle)), sin = Math.abs(Math.sin(angle));
            return size * .5 * Math.max(cos * stretch + sin, sin * stretch + cos);
        }

        /** 바닥의 얼룩은 너무 커지지 않게 자른다. */
        Mark limited() {
            return face != Direction.UP || size <= MAX_FLOOR_SIZE ? this
                    : new Mark(block, center, face, MAX_FLOOR_SIZE, pattern, turn, stretch, opacity);
        }
    }

    final boolean ownHit;
    private final BlockPos block;
    private final BlockState state;
    private final BlockPos litSide;
    private final float opacity;
    private final Vec3 normal;
    /** 정점마다 {x, y, z (얼룩 중심 기준), 밝기, 덮는 정도}. 네 개씩 사각형 하나 (삼각형은 끝 점을 겹친다). */
    private final float[] vertices;
    private final Surface texture;
    private int light;
    /** 겹친 얼룩끼리 깜박이지 않도록 얼룩마다 면에서 띄우는 높이를 조금씩 다르게 한다. */
    private final float lift;

    BloodStain(ClientLevel level, Mark mark, Surface texture, int order, boolean ownHit) {
        super(level, mark.center().x, mark.center().y, mark.center().z);
        this.ownHit = ownHit;
        this.block = mark.block();
        this.state = level.getBlockState(block);
        this.texture = texture;
        this.opacity = mark.opacity();
        this.normal = mark.face().getUnitVec3();
        this.litSide = block.relative(mark.face());
        this.lift = 0.004F + (order & 63) * 0.00005F;
        this.lifetime = LIFETIME;
        this.light = LightCoordsUtil.getLightCoords(level, litSide);
        setBoundingBox(new AABB(mark.center(), mark.center()).inflate(mark.radius() + 0.02));

        var triangles = outline(mark);
        var u = surfaceU(mark.face());
        var v = surfaceV(mark.face());
        boolean reverse = u.cross(v).dot(normal) < 0;
        var out = new FloatArrayList();
        visitSurfaces(level, mark, (pos, surface) -> {
            var min = new Vec3(surface.minX, surface.minY, surface.minZ).subtract(mark.center());
            var max = new Vec3(surface.maxX, surface.maxY, surface.maxZ).subtract(mark.center());
            var clipped = clipTriangles(triangles, new Bounds(min.dot(u), max.dot(u), min.dot(v), max.dot(v)));
            for (int i = 0; i < clipped.size(); i += 3) {
                var a = clipped.get(i);
                var b = clipped.get(i + (reverse ? 2 : 1));
                var c = clipped.get(i + (reverse ? 1 : 2));
                put(out, u, v, a);
                put(out, u, v, b);
                put(out, u, v, c);
                put(out, u, v, c);
            }
        });
        vertices = out.toFloatArray();
    }

    boolean isEmpty() {
        return vertices.length == 0;
    }

    private static void put(FloatArrayList out, Vec3 u, Vec3 v, Corner corner) {
        out.add((float) (u.x * corner.x + v.x * corner.y));
        out.add((float) (u.y * corner.x + v.y * corner.y));
        out.add((float) (u.z * corner.x + v.z * corner.y));
        out.add(corner.shade);
        out.add(corner.coverage);
    }

    @Override
    public void tick() {
        if (++age >= lifetime || !level.hasChunkAt(block) || level.getBlockState(block) != state) {
            remove();
        } else if (age % 20 == 0) {
            light = LightCoordsUtil.getLightCoords(level, litSide);
        }
    }

    void extract(TerrainParticles buffer, Vec3 eye) {
        float px = (float) (x - eye.x + normal.x * lift);
        float py = (float) (y - eye.y + normal.y * lift);
        float pz = (float) (z - eye.z + normal.z * lift);
        float alpha = opacity * Math.min(1F, (lifetime - age) / (float) FADE_TICKS);
        float u = texture.u(0, 0), v = texture.v(0, 0);
        for (int i = 0; i < vertices.length; i += 5) {
            buffer.vertex(px + vertices[i], py + vertices[i + 1], pz + vertices[i + 2], u, v,
                    COLOR, vertices[i + 3], alpha * vertices[i + 4], light);
        }
    }

    static Vec3 surfaceU(Direction face) {
        return face.getAxis() == Direction.Axis.X ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
    }

    static Vec3 surfaceV(Direction face) {
        return face.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
    }

    /** 얼룩이 붙을 면(그 블록의 충돌 상자). 붙을 수 없으면 null. */
    static AABB surface(ClientLevel level, Mark mark) {
        var block = mark.block();
        if (!canStain(level, block, mark.face())) return null;
        var hit = mark.center();
        var normal = mark.face().getUnitVec3();
        var interior = hit.subtract(normal.scale(FACE_EPSILON));
        var exterior = hit.add(normal.scale(FACE_EPSILON));
        AABB surface = null;
        for (var local : level.getBlockState(block).getCollisionShape(level, block).toAabbs()) {
            var box = local.move(block);
            if (box.inflate(1e-5).contains(exterior)) return null;
            if (box.inflate(1e-5).contains(interior)) surface = box;
        }
        return surface;
    }

    /** 얼룩이 걸치는 범위 안에서, 같은 평면에 있는 면들을 찾아 준다. */
    private static void visitSurfaces(ClientLevel level, Mark mark, BiConsumer<BlockPos, AABB> visitor) {
        if (surface(level, mark) == null) return;
        var axis = mark.face().getAxis();
        var center = mark.center();
        double radius = mark.radius();
        var lo = BlockPos.containing(center.x - radius, center.y - radius, center.z - radius);
        var hi = BlockPos.containing(center.x + radius, center.y + radius, center.z + radius);
        var block = mark.block();
        int minX = axis == Direction.Axis.X ? block.getX() : lo.getX();
        int minY = axis == Direction.Axis.Y ? block.getY() : lo.getY();
        int minZ = axis == Direction.Axis.Z ? block.getZ() : lo.getZ();
        int maxX = axis == Direction.Axis.X ? minX : hi.getX();
        int maxY = axis == Direction.Axis.Y ? minY : hi.getY();
        int maxZ = axis == Direction.Axis.Z ? minZ : hi.getZ();
        boolean positive = mark.face().getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double plane = axis.choose(center.x, center.y, center.z);
        var footprint = new AABB(center, center).inflate(radius);
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    var pos = new BlockPos(x, y, z);
                    if (!canStain(level, pos, mark.face())) continue;
                    for (var local : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
                        var box = local.move(pos);
                        double boundary = positive ? box.max(axis) : box.min(axis);
                        if (Math.abs(boundary - plane) > FACE_EPSILON || !box.intersects(footprint)) continue;
                        visitor.accept(pos, box.intersect(footprint));
                    }
                }
            }
        }
    }

    private static boolean canStain(ClientLevel level, BlockPos block, Direction face) {
        if (!level.hasChunkAt(block) || !level.hasChunkAt(block.relative(face))) return false;
        var state = level.getBlockState(block);
        return state.getRenderShape() != RenderShape.INVISIBLE && state.getFluidState().isEmpty()
                && level.getFluidState(block.relative(face)).isEmpty();
    }

    /** 방울이 면을 스친 방향으로 끝이 가늘어지고 가장자리에서 작은 점들이 떨어져 나온다. */
    private static List<Triangle> outline(Mark mark) {
        var random = new Random(mark.block().asLong() ^ Long.rotateLeft(Double.doubleToLongBits(mark.center().x), 17)
                ^ Long.rotateLeft(Double.doubleToLongBits(mark.center().y), 31)
                ^ Double.doubleToLongBits(mark.center().z) ^ mark.pattern());
        int sides = mark.size() > .18F ? 22 : 10;
        var core = new Corner[sides];
        var rim = new Corner[sides];
        double lobes = random.nextDouble() * Math.TAU;
        double variation = random.nextDouble() * Math.TAU;
        double angle = mark.turn() * Math.TAU;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double halfWidth = mark.size() * .5 * mark.stretch(), halfHeight = mark.size() * .5;
        double glancing = Math.clamp((mark.stretch() - 1) / 1.75, 0, 1);
        for (int i = 0; i < sides; i++) {
            double t = i * Math.TAU / sides;
            double radius = .72 + .09 * Math.sin(t * 3 + lobes) + .06 * Math.cos(t * 5 + variation);
            radius += (random.nextDouble() - .5) * .24;
            if (sides > 10 && random.nextDouble() < .2) radius += .19;
            double heading = Math.cos(t);
            double x = heading * halfWidth * Math.min(1, radius + .31 * glancing * Math.pow(Math.max(0, heading), 6));
            double y = Math.sin(t) * halfHeight * Math.min(1, radius) * (1 - .52 * glancing * Math.max(0, heading));
            double edge = .94 - random.nextDouble() * .05;
            float shade = 1.05F + random.nextFloat() * .22F;
            core[i] = corner(x * edge, y * edge, cos, sin, shade, .96F);
            rim[i] = corner(x, y, cos, sin, shade * .93F, 0F);
        }
        var center = new Corner(0, 0, .83F, 1F);
        var triangles = new ArrayList<Triangle>(sides * 3);
        for (int i = 0; i < sides; i++) {
            int next = (i + 1) % sides;
            triangles.add(new Triangle(center, core[i], core[next]));
            triangles.add(new Triangle(core[i], rim[i], rim[next]));
            triangles.add(new Triangle(core[i], rim[next], core[next]));
        }
        if (sides > 10) {
            for (int i = 0; i < 5; i++) {
                double t = random.nextDouble() * Math.TAU * (1 - .72 * glancing);
                if ((i & 1) == 0) t = -t;
                double x = Math.cos(t) * .93, y = Math.sin(t) * .93;
                double r = .021 + random.nextDouble() * .045;
                var dot = corner(x * halfWidth, y * halfHeight, cos, sin, .9F, 1F);
                var prev = corner((x+r) * halfWidth, y * halfHeight, cos, sin, 1F, .68F);
                for (int j = 1; j <= 5; j++) {
                    double a = Math.TAU * j / 5;
                    var next = corner((x+r*Math.cos(a)) * halfWidth, (y+r*Math.sin(a)) * halfHeight, cos, sin, 1F, .68F);
                    triangles.add(new Triangle(dot, prev, next));
                    prev = next;
                }
            }
        }
        return triangles;
    }

    private static Corner corner(double x, double y, double cos, double sin, float shade, float coverage) {
        return new Corner(x * cos - y * sin, x * sin + y * cos, shade, coverage);
    }

    /** 삼각형들을 면의 범위 안으로 잘라 낸다 (블록 모서리 밖으로 얼룩이 삐져나오지 않게). */
    private static List<Corner> clipTriangles(List<Triangle> triangles, Bounds bounds) {
        var clipped = new ArrayList<Corner>();
        for (var triangle : triangles) {
            var a = triangle.a();
            var b = triangle.b();
            var c = triangle.c();
            if (bounds.contains(a) && bounds.contains(b) && bounds.contains(c)) {
                clipped.add(a);
                clipped.add(b);
                clipped.add(c);
                continue;
            }
            if (!bounds.intersects(triangle)) continue;
            var polygon = clip(List.of(a, b, c), true, bounds.minX(), true);
            polygon = clip(polygon, true, bounds.maxX(), false);
            polygon = clip(polygon, false, bounds.minY(), true);
            polygon = clip(polygon, false, bounds.maxY(), false);
            for (int i = 1; i + 1 < polygon.size(); i++) {
                clipped.add(polygon.getFirst());
                clipped.add(polygon.get(i));
                clipped.add(polygon.get(i + 1));
            }
        }
        return clipped;
    }

    private static List<Corner> clip(List<Corner> input, boolean horizontal, double limit, boolean lower) {
        if (input.isEmpty()) return input;
        var output = new ArrayList<Corner>(input.size() + 1);
        var previous = input.getLast();
        for (var current : input) {
            double a = (horizontal ? previous.x() : previous.y()) - limit;
            double b = (horizontal ? current.x() : current.y()) - limit;
            boolean wasInside = lower ? a >= 0 : a <= 0;
            boolean inside = lower ? b >= 0 : b <= 0;
            if (inside != wasInside) output.add(previous.lerp(current, a / (a - b)));
            if (inside) output.add(current);
            previous = current;
        }
        return output;
    }

    private record Bounds(double minX, double maxX, double minY, double maxY) {
        boolean contains(Corner corner) {
            return corner.x() >= minX && corner.x() <= maxX && corner.y() >= minY && corner.y() <= maxY;
        }

        boolean intersects(Triangle triangle) {
            var a = triangle.a();
            var b = triangle.b();
            var c = triangle.c();
            return Math.max(a.x(), Math.max(b.x(), c.x())) >= minX && Math.min(a.x(), Math.min(b.x(), c.x())) <= maxX
                    && Math.max(a.y(), Math.max(b.y(), c.y())) >= minY
                    && Math.min(a.y(), Math.min(b.y(), c.y())) <= maxY;
        }
    }

    private record Triangle(Corner a, Corner b, Corner c) {}

    private record Corner(double x, double y, float shade, float coverage) {
        Corner lerp(Corner other, double factor) {
            return new Corner(Mth.lerp(factor, x, other.x), Mth.lerp(factor, y, other.y),
                    Mth.lerp((float) factor, shade, other.shade), Mth.lerp((float) factor, coverage, other.coverage));
        }
    }

    @Override public ParticleRenderType getGroup() { return ParticleRenderType.NO_RENDER; }
}
