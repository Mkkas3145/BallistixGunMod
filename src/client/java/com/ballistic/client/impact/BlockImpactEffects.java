package com.ballistic.client.impact;

import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 총알이 블록에 맞았을 때의 파편과 탄흔. */
public final class BlockImpactEffects {
    private static final Identifier PALE_CHIP = Identifier.withDefaultNamespace("block/snow");
    private static final int MAX_CRATERS = 128;
    private static final List<ImpactChip> ACTIVE_CHIPS = new ArrayList<>();
    private static final List<ImpactCrater> ACTIVE_CRATERS = new ArrayList<>();
    private static final TerrainParticles FRAGMENTS = new TerrainParticles(SingleQuadParticle.Layer.OPAQUE_TERRAIN);
    private static final TerrainParticles CRATERS = new TerrainParticles(SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN);
    private static final TerrainParticles STAINS = new TerrainParticles(SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN);

    private BlockImpactEffects() {}

    /** 총알이 블록 면에 맞았다: 파편, 탄흔, 맞는 소리. */
    public static void bulletHit(ClientLevel level, net.minecraft.world.phys.BlockHitResult hit) {
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !level.hasChunkAt(hit.getBlockPos())) return;
        // The glass itself was handled during flight. A stopped round here hit the frame.
        if (com.ballistic.DamagedPane.window(level.getBlockState(hit.getBlockPos()))) return;
        var at = hit.getLocation();
        burst(level, at, hit.getDirection(), hit.getBlockPos());
        mark(level, at, hit.getDirection(), hit.getBlockPos());
        var sound = level.getBlockState(hit.getBlockPos()).getSounds(level);
        sound.hitSound().ifPresent(event -> level.playLocalSound(at.x, at.y, at.z, event.value(),
                net.minecraft.sounds.SoundSource.BLOCKS, 0.9F,
                sound.pitch() * (0.9F + level.getRandom().nextFloat() * 0.2F), false));
    }

    public static void burst(ClientLevel level, Vec3 hit, Direction face, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        burst(level, hit, face, pos, level.getBlockState(pos), 64, 1, 0.06F, Vec3.ZERO);
    }

    private static void burst(ClientLevel level, Vec3 hit, Direction face, BlockPos pos, BlockState state,
                              int count, float scale, float scatter, Vec3 pressure) {
        if (!level.hasChunkAt(pos)) return;
        var textureFace = face;
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) return;
        var material = Material.of(state.getSounds());
        var basis = Basis.of(face);
        var surface = Surface.onFace(level, pos, state, hit, textureFace, Basis.of(textureFace));
        var random = level.getRandom();
        var origin = hit.add(basis.normal.scale(0.055));
        Surface pale = material == Material.GLASS || material == Material.METAL
                ? paleSurface()
                : surface;
        for (int i = 0; i < count; i++) {
            float radius = ((i < Math.max(1, count / 12) ? 0.041F : 0.012F) + random.nextFloat() * 0.026F) * 2.25F * scale;
            var velocity = spread(basis, random, 0.12, 0.48, 0.70).scale(scale).add(pressure);
            double clearance = Math.max(0.055, radius * (face == Direction.DOWN ? 1.6 : 0.8) + 0.004);
            var spawn = hit.add(basis.normal.scale(clearance)).add(basis.offset((random.nextFloat() - 0.5) * scatter,
                    (random.nextFloat() - 0.5) * scatter));
            if (material == Material.GLASS) {
                ACTIVE_CHIPS.add(new ImpactChip(level, spawn, velocity, pale, radius, 0.27F, 0xb5d6dc, false));
            } else {
                ACTIVE_CHIPS.add(new ImpactChip(level, spawn, velocity, surface, radius,
                        material == Material.WOOD ? 0.40F : 0.75F, 0xffffff, false));
            }
        }

        if (material == Material.METAL) {
            for (int i = 0; i < (count == 64 ? 4 : 2); i++) {
                ACTIVE_CHIPS.add(new ImpactChip(level, origin, spread(basis, random, 0.32, 0.68, 0.65),
                        pale, 0.028F + random.nextFloat() * 0.016F, 0.22F, i == 0 ? 0xffeead : 0xffa140, true));
            }
        }
    }

    public static void tickChips() {
        BloodEffects.tick();
        ACTIVE_CHIPS.removeIf(chip -> {
            chip.tick();
            return !chip.isAlive();
        });
        boolean expiredCrater = ACTIVE_CRATERS.removeIf(crater -> {
            crater.tick();
            return !crater.isAlive();
        });
        if (expiredCrater) {
            for (var crater : ACTIVE_CRATERS) crater.resetDepthLayer();
            for (int i = 1; i < ACTIVE_CRATERS.size(); i++) {
                var crater = ACTIVE_CRATERS.get(i);
                for (int j = 0; j < i; j++) crater.layerAbove(ACTIVE_CRATERS.get(j));
            }
        }
    }

    public static void clearChips() {
        ACTIVE_CHIPS.clear();
        ACTIVE_CRATERS.clear();
        BloodEffects.clear();
    }

    public static void extract(ParticlesRenderState particles, Frustum frustum, Camera camera, float partialTick) {
        if (ACTIVE_CHIPS.isEmpty() && ACTIVE_CRATERS.isEmpty() && BloodEffects.isEmpty()) return;
        FRAGMENTS.clear();
        CRATERS.clear();
        STAINS.clear();
        var eye = camera.position();
        boolean firstPerson = !camera.isDetached() && camera.entity() == Minecraft.getInstance().player;
        BloodEffects.extract(STAINS, FRAGMENTS, frustum, eye, firstPerson, partialTick);
        for (var chip : ACTIVE_CHIPS) {
            if (frustum == null || frustum.isVisible(chip.getBoundingBox().inflate(.15))) {
                chip.extract(FRAGMENTS, eye, partialTick);
            }
        }
        for (var crater : ACTIVE_CRATERS) {
            if (frustum == null || frustum.isVisible(crater.getBoundingBox().inflate(.15))) {
                crater.extract(CRATERS, eye, partialTick);
            }
        }
        if (!FRAGMENTS.isEmpty()) particles.add(FRAGMENTS);
        // 혈흔을 먼저 넣어서 탄흔이 그 위에 그려지게 한다
        if (!STAINS.isEmpty()) particles.add(STAINS);
        if (!CRATERS.isEmpty()) particles.add(CRATERS);
    }

    static Surface paleSurface() {
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(QuadAtlas.BLOCK.getId());
        return Surface.center(atlas.getSprite(PALE_CHIP), 0xffffff);
    }

    public static void mark(ClientLevel level, Vec3 hit, Direction face, BlockPos pos) {
        if (ACTIVE_CRATERS.size() >= MAX_CRATERS || !level.hasChunkAt(pos)) return;
        var state = level.getBlockState(pos);
        if (!supportsMark(level, pos, state)) return;

        var basis = Basis.of(face);
        var surfaceHit = ImpactCrater.findSurface(level, pos, state, hit, basis, face);
        if (surfaceHit == null) return;
        float radius = 0.090F + level.getRandom().nextFloat() * 0.038F;
        var crater = new ImpactCrater(level, surfaceHit, pos, state, face, basis, radius);
        for (var older : ACTIVE_CRATERS) crater.layerAbove(older);
        ACTIVE_CRATERS.add(crater);
    }

    static boolean supportsMark(ClientLevel level, BlockPos pos, BlockState state) {
        return state.getRenderShape() == RenderShape.MODEL && !state.getCollisionShape(level, pos).isEmpty()
                && Material.of(state.getSounds()) != Material.GLASS;
    }

    private static Vec3 spread(Basis basis, RandomSource random, double minSpeed, double maxSpeed, double spread) {
        double tangentU = (random.nextFloat() - 0.5) * spread;
        double tangentV = (random.nextFloat() - 0.5) * spread;
        return basis.normal.scale(Mth.lerp(random.nextFloat(), minSpeed, maxSpeed))
                .add(basis.offset(tangentU, tangentV)).add(0, 0.035, 0);
    }

    static float channel(int rgb, int shift) {
        return ((rgb >>> shift) & 255) / 255F;
    }

    /** Terrain particle layers carry the original mesh through the particle pass, including shader packs. */
    static final class TerrainParticles extends QuadParticleRenderState {
        private final Set<SingleQuadParticle.Layer> layers;
        private final FloatArrayList positionsAndUvs = new FloatArrayList();
        private final IntArrayList colorsAndLight = new IntArrayList();

        TerrainParticles(SingleQuadParticle.Layer layer) {
            layers = Set.of(layer);
        }

        void vertex(float x, float y, float z, float u, float v, int rgb, float shade, float alpha, int light) {
            positionsAndUvs.add(x);
            positionsAndUvs.add(y);
            positionsAndUvs.add(z);
            positionsAndUvs.add(u);
            positionsAndUvs.add(v);
            colorsAndLight.add(ARGB.colorFromFloat(alpha, channel(rgb, 16) * shade,
                    channel(rgb, 8) * shade, channel(rgb, 0) * shade));
            colorsAndLight.add(light);
        }

        @Override public boolean isEmpty() { return positionsAndUvs.isEmpty(); }
        @Override public void clear() {
            positionsAndUvs.clear();
            colorsAndLight.clear();
        }
        @Override public Set<SingleQuadParticle.Layer> layers() { return layers; }

        @Override
        public void submit(SubmitNodeCollector collector, CameraRenderState camera) {
            if (!isEmpty()) collector.submitQuadParticleGroup(this);
        }

        @Override
        public void buildLayer(SingleQuadParticle.Layer layer, VertexConsumer output) {
            if (!layers.contains(layer)) return;
            for (int vertex = 0, attributes = 0; vertex < positionsAndUvs.size(); vertex += 5, attributes += 2) {
                output.addVertex(positionsAndUvs.getFloat(vertex), positionsAndUvs.getFloat(vertex + 1),
                                positionsAndUvs.getFloat(vertex + 2))
                        .setUv(positionsAndUvs.getFloat(vertex + 3), positionsAndUvs.getFloat(vertex + 4))
                        .setColor(colorsAndLight.getInt(attributes)).setLight(colorsAndLight.getInt(attributes + 1));
            }
        }
    }

    record Basis(Vec3 normal, Vec3 u, Vec3 v) {
        static Basis of(Direction face) {
            var normal = face.getUnitVec3();
            var u = face.getAxis().isVertical() ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(normal);
            return new Basis(normal, u, normal.cross(u));
        }

        Vec3 offset(double s, double t) {
            return u.scale(s).add(v.scale(t));
        }
    }

    record Surface(TextureAtlasSprite sprite, int tint, float u0, float v0,
                   float uAcross, float vAcross, float uUp, float vUp) {
        static Surface onFace(ClientLevel level, BlockPos pos, BlockState state, Vec3 hit, Direction face, Basis basis) {
            var minecraft = Minecraft.getInstance();
            var models = minecraft.getModelManager().getBlockStateModelSet();
            var parts = new ArrayList<BlockStateModelPart>();
            models.get(state).collectParts(RandomSource.create(state.getSeed(pos)), parts);
            var local = hit.subtract(Vec3.atLowerCornerOf(pos));
            var quads = new ArrayList<BakedQuad>();
            for (var part : parts) {
                quads.addAll(part.getQuads(face));
                quads.addAll(part.getQuads(null));
            }
            BakedQuad nearest = null;
            double bestDistance = Double.POSITIVE_INFINITY;
            for (var quad : quads) {
                if (quad.direction() != face) continue;
                double minU = Double.POSITIVE_INFINITY, minV = Double.POSITIVE_INFINITY;
                double maxU = Double.NEGATIVE_INFINITY, maxV = Double.NEGATIVE_INFINITY;
                double depthError = 0;
                for (int i = 0; i < 4; i++) {
                    var delta = position(quad, i).subtract(local);
                    double u = delta.dot(basis.u), v = delta.dot(basis.v);
                    minU = Math.min(minU, u);
                    maxU = Math.max(maxU, u);
                    minV = Math.min(minV, v);
                    maxV = Math.max(maxV, v);
                    depthError = Math.max(depthError, Math.abs(delta.dot(basis.normal)));
                }
                double gapU = Math.max(0, Math.max(minU, -maxU));
                double gapV = Math.max(0, Math.max(minV, -maxV));
                double distance = gapU + gapV + depthError;
                if (distance < bestDistance) {
                    nearest = quad;
                    bestDistance = distance;
                }
            }
            if (nearest == null) return center(models.getParticleMaterial(state).sprite(), 0xffffff);
            return project(nearest, local, basis, tint(minecraft, level, pos, state, nearest));
        }

        private static int tint(Minecraft minecraft, ClientLevel level, BlockPos pos, BlockState state, BakedQuad quad) {
            var info = quad.materialInfo();
            var source = info.isTinted() ? minecraft.getBlockColors().getTintSource(state, info.tintIndex()) : null;
            return source == null ? -1 : source.colorInWorld(state, level, pos);
        }

        static Surface center(TextureAtlasSprite sprite, int tint) {
            return new Surface(sprite, tint, sprite.getU(0.5F), sprite.getV(0.5F),
                    sprite.getU1() - sprite.getU0(), 0, 0, sprite.getV1() - sprite.getV0());
        }

        private static Surface project(BakedQuad quad, Vec3 hit, Basis basis, int tint) {
            var start = position(quad, 0);
            var a = position(quad, 1).subtract(start);
            var b = position(quad, 3).subtract(start);
            float sa = (float) a.dot(basis.u), ta = (float) a.dot(basis.v);
            float sb = (float) b.dot(basis.u), tb = (float) b.dot(basis.v);
            float determinant = sa * tb - sb * ta;
            var sprite = quad.materialInfo().sprite();
            if (Math.abs(determinant) < 1e-6F) return center(sprite, tint);
            float u = UVPair.unpackU(quad.packedUV(0)), v = UVPair.unpackV(quad.packedUV(0));
            float ua = UVPair.unpackU(quad.packedUV(1)) - u, va = UVPair.unpackV(quad.packedUV(1)) - v;
            float ub = UVPair.unpackU(quad.packedUV(3)) - u, vb = UVPair.unpackV(quad.packedUV(3)) - v;
            float us = (ua * tb - ub * ta) / determinant, vs = (va * tb - vb * ta) / determinant;
            float ut = (ub * sa - ua * sb) / determinant, vt = (vb * sa - va * sb) / determinant;
            var delta = hit.subtract(start);
            float s = (float) delta.dot(basis.u), t = (float) delta.dot(basis.v);
            return new Surface(sprite, tint, u + us * s + ut * t, v + vs * s + vt * t, us, vs, ut, vt);
        }

        private static Vec3 position(BakedQuad quad, int i) {
            var position = quad.position(i);
            return new Vec3(position.x(), position.y(), position.z());
        }

        float u(float s, float t) {
            float inset = (sprite.getU1() - sprite.getU0()) * 0.5F / sprite.contents().width();
            return Math.clamp(u0 + uAcross * s + uUp * t, sprite.getU0() + inset, sprite.getU1() - inset);
        }

        float v(float s, float t) {
            float inset = (sprite.getV1() - sprite.getV0()) * 0.5F / sprite.contents().height();
            return Math.clamp(v0 + vAcross * s + vUp * t, sprite.getV0() + inset, sprite.getV1() - inset);
        }
    }

    private enum Material {
        STONE, WOOD, GLASS, METAL;

        static Material of(Optional<ResourceKey<BlockSoundSet>> sounds) {
            var sound = sounds.orElse(null);
            if (sound == BlockSoundSets.GLASS) return GLASS;
            if (sound == BlockSoundSets.METAL || sound == BlockSoundSets.COPPER || sound == BlockSoundSets.NETHERITE_BLOCK) return METAL;
            if (sound == BlockSoundSets.WOOD || sound == BlockSoundSets.BAMBOO_WOOD || sound == BlockSoundSets.CHERRY_WOOD) return WOOD;
            return STONE;
        }
    }
}
