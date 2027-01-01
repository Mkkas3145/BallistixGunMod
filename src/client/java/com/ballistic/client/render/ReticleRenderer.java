package com.ballistic.client.render;

import java.util.function.Consumer;

import com.ballistic.Ballistic;
import com.ballistic.client.AimState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 조준기 파츠의 조준선 (레드도트의 점, 홀로그램의 원과 점). 모양은 파츠마다 다르고 그리는 방법은 같다.
 * <p>
 * 실제 광학 조준기처럼 그린다: 조준선은 유리에 붙은 그림이 아니라 총이 향하는 쪽 아주 먼 곳에 맺힌 상이다.
 * <ul>
 * <li>총이 흔들리거나 반동으로 틀어져도 조준선은 총구가 가리키는 방향에 머문다. 창 안에서는 움직여 보인다.</li>
 * <li>눈이 조준축에서 벗어나 그 방향이 창 밖으로 나가면 조준선은 보이지 않는다 (평소 자세에서는 안 보인다).</li>
 * <li>눈이 멀어져 창이 작게 보여도 조준선의 겉보기 크기는 그대로다.</li>
 * </ul>
 * 계산: 먼 곳의 점은 눈에서 총의 축과 나란한 방향에 보인다. 그 시선이 조준면과 만나는 곳은 모델 좌표에서
 * 눈과 x, y 가 같은 점이므로, 눈의 위치를 모델 좌표로 옮겨 그 자리에 조준선을 그리면 된다.
 * <p>
 * 그림(텍스처)을 쓰지 않고 원·고리·막대를 도형으로 직접 그린다. 텍스처는 화면에서 작게 줄거나 크게 늘어나면서
 * 뭉개지거나 계단이 지는데, 도형은 해상도가 아무리 높아도 가장자리가 또렷하다. 가장자리에는 화면 한 픽셀 폭으로만
 * 투명해지는 띠를 둘러 계단 없이 매끈하게 한다. 색만 쓰려고 흰색 한 장짜리 텍스처를 입힌다.
 * 음영·조명 없이 그리며, 1인칭 화면의 주 손 총 하나에만 쓰이므로 그릴 값을 정적으로 들고 있는다.
 */
public final class ReticleRenderer implements SpecialModelRenderer<Void> {
	public static final ReticleRenderer INSTANCE = new ReticleRenderer();

	private static final Identifier WHITE = Ballistic.id("textures/item/reticle_white.png");
	private static final float PX = 1.0F / 16.0F;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int RED = 255, GREEN = 44, BLUE = 36;
	/** 조준선이 창 가장자리에 다가가면 이 폭(모델 단위)에 걸쳐 사라진다. 가장자리에서 이만큼 안쪽에서 완전히 사라진다. */
	private static final float EDGE_FADE = 0.16F;
	private static final float EDGE_MARGIN = 0.10F;
	/**
	 * 조준선을 총과 함께 그리지 않고, 총을 다 그린 뒤 화면에 직접 그린다 (ScopeLens). 바닐라와 셰이더 모드가 같은 경로다.
	 * false 로 하면 예전 방식(총과 함께 그리기)으로 돌아간다.
	 */
	private static final boolean DIRECT = true;
	/** 원을 나누는 조각 수. */
	private static final int SEGMENTS = 64;

	private PartRefs.Reticle reticle;
	private PartRefs.Lens lens;
	private PartRefs.Window window;
	private final Vector3f center = new Vector3f();
	private float windowRadius;
	/** 조준선 크기의 기준이 되는 눈까지의 거리 (화면 블록 단위). */
	private float eyeDistance;

	private ReticleRenderer() {
	}

	public void set(GunRefs.Aim sight) {
		this.reticle = sight.reticle();
		this.lens = sight.lens();
		this.window = sight.window();
		this.center.set(sight.sightPoint()).mul(PX);
		this.windowRadius = sight.windowRadius() * PX;
		this.eyeDistance = sight.eyeDistance();
	}

	@Override
	public void submit(Void argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
			int overlayCoords, boolean hasFoil, int outlineColor) {
		PartRefs.Reticle shape = this.reticle;
		if (shape == null) {
			return;
		}
		// 눈의 위치를 모델 좌표로 옮긴다. 손을 그리는 좌표계에서 눈은 보통 원점이지만,
		// 셰이더 모드는 걸음 흔들림을 투영 쪽에 넣으므로 그만큼 보정한 변환을 쓴다 (GunHandRenderer.toEye)
		Matrix4f toView = GunHandRenderer.toEye(poseStack.last().pose());
		float viewScale = toView.getScale(new Vector3f()).x();
		Vector3f eye = toView.invert().transformPosition(new Vector3f());
		float dx = eye.x() - this.center.x();
		float dy = eye.y() - this.center.y();
		float offAxis = (float) Math.sqrt(dx * dx + dy * dy);
		float behind = eye.z() - this.center.z();
		if (behind <= 0.0F || !(viewScale > 0.0F)) {
			return;
		}
		// 겉보기 크기를 일정하게: 눈이 정조준 거리보다 멀면 그만큼 크게 그린다. 모양의 단위(모델 단위)도 여기서 블록으로 바꾼다
		float scale = PX * behind / (this.eyeDistance / viewScale);
		// 배율 스코프면 렌즈의 자리를 알려 주고 끝낸다. 총을 다 그린 뒤 그 안에 확대된 장면이 그려지고,
		// 조준선도 그때 함께 그려진다 (여기서 그리면 렌즈가 덮어 버린다)
		if (this.lens != null) {
			var camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
			float lensScale = scale * AimState.reticleScale(this.lens, camera.projectionMatrix.m11());
			ScopeLens.capture(poseStack.last().pose(), this.center, eye, this.lens, shape, lensScale, lightCoords);
			return;
		}
		// 조준선이 창틀에 닿기 전에 사라지도록, 조준선의 반지름만큼은 안쪽에서 끊는다
		float margin = Math.max(EDGE_MARGIN * PX, shape.radius() * scale);
		float alpha = Math.clamp((this.windowRadius - margin - offAxis) / (EDGE_FADE * PX), 0.0F, 1.0F);
		if (alpha <= 0.0F) {
			return;
		}
		// 조준선은 총을 다 그린 뒤 화면에 직접 그린다 (스코프의 조준선과 같은 경로). 여기서 총과 함께 그리면
		// 셰이더팩의 색 보정과 번짐을 거쳐 흐려진다. 자리만 알려 주고 끝낸다
		if (DIRECT) {
			ScopeLens.capturePlain(poseStack.last().pose(), this.center, eye, this.windowRadius, shape, scale, alpha, this.window);
			return;
		}
		// 화면 한 픽셀이 조준면에서 차지하는 길이 (모델 좌표). 가장자리를 이 폭만큼만 흐리게 한다
		Minecraft minecraft = Minecraft.getInstance();
		float handFov = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.hudFov;
		float pixel = (float) (2.0 * Math.tan(Math.toRadians(handFov * 0.5)) * behind / Math.max(1, minecraft.getWindow().getHeight()));
		float feather = pixel * 1.2F;
		float cx = eye.x();
		float cy = eye.y();
		float z = this.center.z();
		int solid = ARGB.color(Math.round(255.0F * alpha), RED, GREEN, BLUE);
		int clear = ARGB.color(0, RED, GREEN, BLUE);
		RenderType type = RenderTypes.eyes(WHITE);
		submitNodeCollector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
			// 모든 면은 뒤에서 본 쪽(쏘는 사람 쪽)을 향한다: 꼭짓점을 반시계 방향으로 넣는다
			if (shape.dot() > 0.0F) {
				float r = Math.max(shape.dot() * scale - feather * 0.5F, 0.0F);
				band(pose, buffer, cx, cy, z, 0.0F, r, solid, solid);
				band(pose, buffer, cx, cy, z, r, r + feather, solid, clear);
			}
			if (shape.ring() > 0.0F && shape.ringWidth() > 0.0F) {
				float inner = Math.max((shape.ring() - shape.ringWidth() * 0.5F) * scale + feather * 0.5F, 0.0F);
				float outer = Math.max((shape.ring() + shape.ringWidth() * 0.5F) * scale - feather * 0.5F, inner);
				band(pose, buffer, cx, cy, z, Math.max(inner - feather, 0.0F), inner, clear, solid);
				band(pose, buffer, cx, cy, z, inner, outer, solid, solid);
				band(pose, buffer, cx, cy, z, outer, outer + feather, solid, clear);
			}
			if (shape.tickOut() > shape.tickIn() && shape.tickWidth() > 0.0F) {
				float from = shape.tickIn() * scale;
				float to = shape.tickOut() * scale;
				float half = shape.tickWidth() * 0.5F * scale;
				for (int side = 0; side < 4; side++) {
					tick(pose, buffer, cx, cy, z, side, from, to, half, feather, solid, clear);
				}
			}
		});
	}

	/** 중심이 같은 두 원 사이의 고리 (안쪽 반지름이 0 이면 원판). 안쪽과 바깥쪽 가장자리의 색을 따로 준다. */
	private static void band(PoseStack.Pose pose, VertexConsumer buffer, float cx, float cy, float z, float inner, float outer,
			int innerColor, int outerColor) {
		if (!(outer > inner)) {
			return;
		}
		for (int i = 0; i < SEGMENTS; i++) {
			double a0 = 2.0 * Math.PI * i / SEGMENTS;
			double a1 = 2.0 * Math.PI * (i + 1) / SEGMENTS;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
			float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			vertex(pose, buffer, cx + c0 * inner, cy + s0 * inner, z, innerColor);
			vertex(pose, buffer, cx + c0 * outer, cy + s0 * outer, z, outerColor);
			vertex(pose, buffer, cx + c1 * outer, cy + s1 * outer, z, outerColor);
			vertex(pose, buffer, cx + c1 * inner, cy + s1 * inner, z, innerColor);
		}
	}

	/** 중심에서 바깥으로 뻗는 막대. side 는 0 = 오른쪽, 1 = 위, 2 = 왼쪽, 3 = 아래. 양옆 가장자리만 흐리게 한다. */
	private static void tick(PoseStack.Pose pose, VertexConsumer buffer, float cx, float cy, float z, int side, float from,
			float to, float half, float feather, int solid, int clear) {
		// 막대의 축(ax, ay)과 그 왼쪽 수직 방향(nx, ny)
		float ax = side == 0 ? 1.0F : side == 2 ? -1.0F : 0.0F;
		float ay = side == 1 ? 1.0F : side == 3 ? -1.0F : 0.0F;
		float nx = -ay;
		float ny = ax;
		float core = Math.max(half - feather * 0.5F, 0.0F);
		float[] across = {-core - feather, -core, core, core + feather};
		int[] colors = {clear, solid, solid, clear};
		for (int i = 0; i < 3; i++) {
			float w0 = across[i];
			float w1 = across[i + 1];
			vertex(pose, buffer, cx + ax * from + nx * w0, cy + ay * from + ny * w0, z, colors[i]);
			vertex(pose, buffer, cx + ax * to + nx * w0, cy + ay * to + ny * w0, z, colors[i]);
			vertex(pose, buffer, cx + ax * to + nx * w1, cy + ay * to + ny * w1, z, colors[i + 1]);
			vertex(pose, buffer, cx + ax * from + nx * w1, cy + ay * from + ny * w1, z, colors[i + 1]);
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, int color) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
	}

	@Override
	public Void extractArgument(ItemStack stack) {
		return null;
	}
}
