package com.ballistic.client.hud;

import com.ballistic.client.AimState;
import com.ballistic.gun.GunStats;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4fc;

/**
 * 총을 들었을 때의 조준선: 가운데 점 + 탄퍼짐만큼 벌어지는 화살표 네 개.
 * 달리거나 정조준하거나 재장전하면 서서히 사라진다.
 */
public final class GunCrosshair {
    private static final float FADE_NANOS = 140_000_000F;
    private static final float MAX_OPACITY = 0.8F;
    private static final float DOT_RADIUS = 0.5F;
    /** 화살표가 가리키는 탄퍼짐 범위: 표준편차의 이 배수 (2면 탄의 약 95%가 안에 든다). */
    private static final float SPREAD_SIGMAS = 2.0F;
    private static final float ARM_RADIUS = 0.30F;
    private static final int ARM_ALPHA = 201;
    private static final float HEAD_LENGTH = 1.7F;
    private static final float HEAD_HALF_WIDTH = 0.80F;
    private static final float HEAD_GAP = 0.75F;
    private static final float OUTLINE_REFERENCE_LENGTH = 6F;
    private static final ArmVertex[] ARM_SHAFT = shaftOutline();
    private static final ArmVertex[] ARM_HEAD = outline(new float[][] {
            {OUTLINE_REFERENCE_LENGTH - HEAD_LENGTH, 0F},
            {OUTLINE_REFERENCE_LENGTH, -HEAD_HALF_WIDTH},
            {OUTLINE_REFERENCE_LENGTH, HEAD_HALF_WIDTH}
    }, 3);
    /** 팔의 안쪽 끝과 가운데 점 사이에 적어도 남기는 틈 (GUI px). */
    private static final float MIN_GAP = 1.0F;
    private static long lastFadeUpdate;
    private static float fadeProgress;

    private GunCrosshair() {}

    /** 화면 오른쪽 아래에 "장탄수 / 남은 탄약"을 쓴다. */
    private static void drawAmmo(GuiGraphicsExtractor graphics, Minecraft minecraft, LocalPlayer player, GunStats stats) {
        int loaded = com.ballistic.client.AmmoState.loaded();
        String reserve = player.hasInfiniteMaterials() ? "\u221e"
                : Integer.toString(com.ballistic.gun.GunReload.reserve(player, stats.ammo()));
        String text = loaded + " / " + reserve;
        var font = minecraft.font;
        int x = graphics.guiWidth() - 12 - font.width(text);
        int y = graphics.guiHeight() - 24;
        graphics.text(font, text, x, y, loaded == 0 ? 0xFFFF5555 : 0xFFFFFFFF, true);
        int line = y - 11;
        // 발사 모드
        var mode = net.minecraft.network.chat.Component.translatable(
                com.ballistic.client.FireModeState.mode(player.getMainHandItem()).key());
        graphics.text(font, mode, graphics.guiWidth() - 12 - font.width(mode), line, 0xFFC8C8C8, true);
        line -= 11;
        if (com.ballistic.client.AmmoState.isReloading()) {
            var label = net.minecraft.network.chat.Component.translatable("hud.ballistic.reloading");
            graphics.text(font, label, graphics.guiWidth() - 12 - font.width(label), line, 0xFFFFD75E, true);
            line -= 11;
        }
        // 가변 배율 스코프로 조준 중이면 지금 배율을 보여 준다
        float zoom = AimState.variableMagnification();
        if (zoom > 0.0F) {
            String number = zoom == Math.rint(zoom) ? Integer.toString((int) zoom) : String.format(java.util.Locale.ROOT, "%.1f", zoom);
            var label = net.minecraft.network.chat.Component.translatable("hud.ballistic.zoom", number);
            graphics.text(font, label, graphics.guiWidth() - 12 - font.width(label), line, 0xFFFFFFFF, true);
        }
    }

    /** 총을 들고 있으면 조준선을 그리고 true 를 돌려준다 (바닐라 조준선 대신). */
    public static boolean extract(GuiGraphicsExtractor graphics) {
        var minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        GunStats stats = player == null ? null : GunStats.get(player.getMainHandItem()).orElse(null);
        if (stats == null || player.isSpectator()) {
            fadeProgress = 0F;
            lastFadeUpdate = 0L;
            return false;
        }
        drawAmmo(graphics, minecraft, player, stats);
        if (!minecraft.options.getCameraType().isFirstPerson()) return true;

        long now = System.nanoTime();
        // (날면서 달리기 키를 누른 것은 달리기 자세가 아니므로 조준선을 그대로 둔다)
        boolean visible = !(player.isSprinting() && !player.isCrouching() && !player.getAbilities().flying) && !AimState.isAiming()
                && !com.ballistic.client.AmmoState.isReloading();
        if (lastFadeUpdate != 0L) {
            float step = (now - lastFadeUpdate) / FADE_NANOS;
            fadeProgress = Math.clamp(fadeProgress + (visible ? step : -step), 0F, 1F);
        }
        lastFadeUpdate = now;
        if (fadeProgress <= 0F) return true;
        float opacity = fadeProgress * fadeProgress * (3F - 2F * fadeProgress) * MAX_OPACITY;

        graphics.nextStratum();
        float cx = graphics.guiWidth() * .5F;
        float cy = graphics.guiHeight() * .5F;
        GuiGeometry.dot(graphics, cx, cy, DOT_RADIUS, Math.round(255 * opacity) << 24 | 0xFFFFFF);

        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float spread = Mth.lerp(AimState.progress(partialTick), stats.hipSpread(), stats.aimSpread())
                * com.ballistic.client.FireControl.spreadMultiplier();
        Matrix4fc projection = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
        // 걸음 흔들림이 이 행렬에 곱해져 있어도 행의 길이는 광학 배율만 남긴다
        float projectionY = (float) Math.sqrt(projection.m01() * projection.m01() + projection.m11() * projection.m11()
                + projection.m21() * projection.m21());
        if (!(projectionY > 0F) || !Float.isFinite(spread)) return true;
        var window = minecraft.getWindow();
        double focalLength = projectionY * window.getGuiScaledHeight() / 2.0;
        float length = armLength(window);
        float feather = armFeather(window);
        // 탄퍼짐이 0 인 것 (화염 방사기) 도 네 팔이 가운데 점과 서로에게 겹치지 않게 그만큼은 벌려 둔다.
        // 겹치면 반투명한 것이 포개져서 가운데만 더 진하게 보인다
        float gap = Math.max((float) (Math.tan(Math.toRadians(spread * SPREAD_SIGMAS)) * focalLength), DOT_RADIUS + feather + MIN_GAP);
        float extent = gap + length + 2;
        if (extent > Math.max(graphics.guiWidth(), graphics.guiHeight())) return true;
        int alpha = Math.round(ARM_ALPHA * opacity / MAX_OPACITY * (MAX_OPACITY / 0.8F) * 0.8F);
        GuiGeometry.submit(graphics, cx - extent, cy - extent, 2 * extent, 2 * extent, (mesh, pose) -> {
            arrowArm(mesh, pose, cx, cy, 1, 0, gap, length, feather, alpha);
            arrowArm(mesh, pose, cx, cy, 0, 1, gap, length, feather, alpha);
            arrowArm(mesh, pose, cx, cy, -1, 0, gap, length, feather, alpha);
            arrowArm(mesh, pose, cx, cy, 0, -1, gap, length, feather, alpha);
        });
        return true;
    }

    static float armLength(com.mojang.blaze3d.platform.Window window) {
        return Math.clamp(window.getGuiScaledHeight() / 60F, 6.5F, 9F) / 1.5F;
    }

    static float armFeather(com.mojang.blaze3d.platform.Window window) {
        return Math.min(0.65F * window.getGuiScaledHeight() / window.getHeight(), ARM_RADIUS * 1.5F);
    }

    private static ArmVertex[] shaftOutline() {
        float[][] points = new float[14][2];
        float outerCenter = OUTLINE_REFERENCE_LENGTH - HEAD_LENGTH - HEAD_GAP - ARM_RADIUS;
        for (int i = 0; i < points.length; i++) {
            boolean outer = i < 7;
            double angle = -Math.PI / 2 + (i % 7) * Math.PI / 6 + (outer ? 0 : Math.PI);
            points[i][0] = (outer ? outerCenter : ARM_RADIUS) + ARM_RADIUS * (float) Math.cos(angle);
            points[i][1] = ARM_RADIUS * (float) Math.sin(angle);
        }
        return outline(points, 7);
    }

    private static ArmVertex[] outline(float[][] points, int movingPoints) {
        ArmVertex[] outline = new ArmVertex[points.length];
        for (int i = 0; i < points.length; i++) {
            float[] previous = points[(i + points.length - 1) % points.length];
            float[] current = points[i];
            float[] next = points[(i + 1) % points.length];
            float beforeX = current[0] - previous[0];
            float beforeY = current[1] - previous[1];
            float afterX = next[0] - current[0];
            float afterY = next[1] - current[1];
            float beforeLength = (float) Math.hypot(beforeX, beforeY);
            float afterLength = (float) Math.hypot(afterX, afterY);
            float normalX = beforeY / beforeLength + afterY / afterLength;
            float normalY = -beforeX / beforeLength - afterX / afterLength;
            float miter = 1F + (beforeX * afterX + beforeY * afterY) / (beforeLength * afterLength);
            outline[i] = new ArmVertex(current[0], current[1], normalX / miter, normalY / miter,
                    i < movingPoints);
        }
        return outline;
    }

    private static void arrowArm(VertexConsumer mesh, Matrix3x2fc pose, float x, float y, float dx, float dy,
            float gap, float length, float feather, int alpha) {
        float edge = feather * 0.5F;
        float offset = length - OUTLINE_REFERENCE_LENGTH;
        drawOutline(mesh, pose, x, y, dx, dy, gap, offset, edge, (length - HEAD_LENGTH - HEAD_GAP) * 0.5F, ARM_SHAFT, alpha);
        drawOutline(mesh, pose, x, y, dx, dy, gap, offset, edge, length - HEAD_LENGTH / 3F, ARM_HEAD, alpha);
    }

    private static void drawOutline(VertexConsumer mesh, Matrix3x2fc pose, float x, float y, float dx, float dy,
            float gap, float offset, float edge, float center, ArmVertex[] outline, int alpha) {
        for (int i = 0; i < outline.length; i++) {
            var current = outline[i];
            var next = outline[(i + 1) % outline.length];
            // Flip winding for the GUI's inverted Y projection.
            point(mesh, pose, x, y, dx, dy, gap + center, 0F, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, next, -edge, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, -edge, alpha);
            point(mesh, pose, x, y, dx, dy, gap + center, 0F, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, -edge, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, next, edge, 0);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, edge, 0);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, -edge, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, -edge, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, next, -edge, alpha);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, next, edge, 0);
            outlinePoint(mesh, pose, x, y, dx, dy, gap, offset, current, -edge, alpha);
        }
    }

    private record ArmVertex(float along, float across, float normalAlong, float normalAcross, boolean outerCap) {}

    private static void outlinePoint(VertexConsumer mesh, Matrix3x2fc pose, float x, float y, float dx, float dy,
            float gap, float capOffset, ArmVertex vertex, float edge, int alpha) {
        float along = gap + vertex.along + (vertex.outerCap ? capOffset : 0F) + vertex.normalAlong * edge;
        float across = vertex.across + vertex.normalAcross * edge;
        point(mesh, pose, x, y, dx, dy, along, across, alpha);
    }

    private static void point(VertexConsumer mesh, Matrix3x2fc pose, float x, float y, float dx, float dy,
            float along, float across, int alpha) {
        mesh.addVertexWith2DPose(pose, x + dx * along - dy * across, y + dy * along + dx * across)
                .setColor(255, 255, 255, alpha);
    }
}
