package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuDataStorage.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 배율 스코프의 렌즈. 렌즈의 원 안에 스코프 배율로 확대된 장면과 조준선을 그린다.
 * 확대는 화면 전체의 시야각이 맡고(AimState.zoomFov) 렌즈는 화면을 늘리지 않고 보여 준다. 그래서 렌즈 안이 흐려지지 않는다.
 * <ol>
 * <li>스코프를 들여다보는 동안, 렌즈 너머로 보일 총 부품을 아예 그리지 않는다 ({@link ScopeView}, GunAnim 이 부른다).
 * 그러면 다 그려진 화면의 렌즈 자리에는 월드만 남는다.</li>
 * <li>총을 그리는 동안 조준선을 그리는 쪽이 렌즈의 자리를 알려 준다 ({@link #capture}).</li>
 * <li>총을 다 그린 뒤, 그 화면을 복사해서 렌즈의 원 안에 덧그린다 ({@link #render}).
 * 렌즈는 접안부 구멍의 입구를 통해 보이는 부분만 그리므로 구멍의 벽을 덮지 않는다.</li>
 * </ol>
 * 바닐라와 셰이더 모드(Iris)가 같은 방식을 쓴다. 셰이더 모드는 총을 화면 합성보다 먼저 그려서 "총이 없는 화면"이나
 * 총을 그린 깊이를 쓸 수 없는데, 이 방식은 둘 다 필요 없다. 그래서 바닐라에서 확인한 것이 셰이더에도 그대로 적용된다.
 * 둘이 다른 것은 총을 그리는 좌표계뿐이다: 바닐라는 카메라 회전이 들어간 좌표계, 셰이더 모드는 카메라 좌표계 그대로다.
 * <p>
 * 확대의 중심은 조준축이 가리키는 곳이라 조준선 아래에 보이는 것이 곧 탄이 나가는 방향이다.
 * 눈이 조준축에서 벗어나면 렌즈 전체가 어두워진다. 조준이 거의 끝난 뒤에만 상을 보여 준다 (그 전의 화면에는 총이 비치므로).
 */
public final class ScopeLens {
	/** 유니폼 블록 크기: mat4 + vec4 17개 + 주변의 방위별 개방도. */
	private static final int UNIFORM_BYTES = 16 * (4 + 17 + LensEnvironment.SECTORS);
	/** 렌즈를 조준면에서 적어도 이만큼(블록)은 총구 쪽에 둔다. */
	private static final float MIN_DEPTH = 0.0022F;
	private static final int RIM_POINTS = 24;
	/** 정조준 진행도가 이만큼 되면 렌즈 너머의 부품을 숨기고, 여기서부터 1 까지 상이 나타난다. */
	public static final float AIM_FROM = 0.8F;

	private static final RenderPipeline PIPELINE = register(RenderPipeline.builder()
			.withLocation(Ballistic.id("pipeline/scope_lens"))
			.withVertexShader(Ballistic.id("core/scope_lens"))
			.withFragmentShader(Ballistic.id("core/scope_lens"))
			.withBindGroupLayout(BindGroupLayout.builder()
					.withUniform("LensUniforms", UniformType.UNIFORM_BUFFER)
					.withUniform("Scene", UniformType.COMBINED_IMAGE_SAMPLER)
					.build())
			// 가장자리만 부드럽게 섞고 나머지는 덮어쓴다 (알파는 그대로 둔다)
			.withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
					BlendFactor.ZERO, BlendFactor.ONE)))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.build());

	private static DynamicGpuDataStorageMapped<DynamicGpuData> uniforms;
	private static TextureTarget scene;
	private static final Projection handProjection = new Projection();

	/** 이번 프레임에 그릴 렌즈 (capture 가 채운다). */
	private static boolean captured;
	private static final Matrix4f modelToPose = new Matrix4f();
	private static final Vector3f center = new Vector3f();
	private static final Vector3f eye = new Vector3f();
	private static float radius;
	private static float magnification;
	/** 렌즈가 조준면에서 총구 쪽으로 들어간 거리 (블록). */
	private static float depth;
	/** 렌즈를 들여다보는 구멍 입구의 반지름과, 조준면에서 총구 쪽으로 들어간 거리 (블록). 반지름이 0 이면 없다. */
	private static float apertureRadius;
	private static float apertureDepth;
	private static float distortion;
	private static final Vector3f glassUp = new Vector3f();
	private static final Vector3f glassSun = new Vector3f();
	private static final Vector3f glassEast = new Vector3f();
	private static final LensEnvironment environment = new LensEnvironment();
	private static float glassLight;
	/** 조준선의 모양과, 그 수치(모델 단위)를 지금 눈 거리에서의 모델 좌표 길이로 바꾸는 배율. 조준선이 없으면 null. */
	private static PartRefs.Reticle reticle;
	private static float reticleScale;
	/**
	 * 배율이 없는 조준기(레드도트·홀로그램)의 조준선만 그리는가. 이때는 렌즈가 없다: 화면은 그대로 두고 조준선만 얹는다.
	 * plainAlpha 는 조준선이 보이는 정도 (눈이 창 가장자리로 갈수록 사라진다).
	 */
	private static boolean plain;
	private static boolean extendToRim;
	private static float plainAlpha;
	/** 배율이 없는 조준기의 창 모양 (조준선 기준, 블록 단위): 반폭, 아랫변, 윗변, 모서리의 둥글기. 반폭이 0 이면 창이 없다. */
	private static final float[] plainWindow = new float[4];

	private static Boolean irisPresent;

	/** 마지막으로 받은 렌즈 자리에서, 눈이 조준축에서 벗어난 정도 (렌즈 반지름 대비)와 그 시각. */
	private static float offAxisRatio = Float.MAX_VALUE;
	private static float eyeBox = 1.0F;
	/** 모든 배율에 공통으로 적용하는 1080p 기준 주변 흐림 폭. */
	private static final float BLUR_PIXELS = 2.0F;
	private static long capturedNanos = Long.MIN_VALUE / 2;
	/** 눈이 조준축에서 이만큼(렌즈 반지름 대비) 안에 있어야 렌즈 너머가 보인다. 그 밖에서는 렌즈가 어둡다. */
	private static final float LOOK_THROUGH = 0.85F;

	private ScopeLens() {
	}

	/** 클래스를 일찍 불러서 파이프라인이 게임 시작 때 함께 컴파일되게 한다. */
	public static void init() {
	}

	private static RenderPipeline register(RenderPipeline pipeline) {
		try {
			return RenderPipelines.precompiled(pipeline, RenderPassLayouts.COLOR_ONLY);
		} catch (IllegalStateException tooLate) {
			return pipeline;
		}
	}

	/** 셰이더 모드(Iris)가 셰이더팩을 쓰는 중인가. 모드가 없으면 false. */
	public static boolean shaderPack() {
		return irisFlag("isShaderPackInUse");
	}

	static boolean shadowPass() {
		return irisFlag("isRenderingShadowPass");
	}

	private static boolean irisFlag(String method) {
		if (irisPresent == null) {
			irisPresent = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris");
		}
		if (!irisPresent) {
			return false;
		}
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object instance = api.getMethod("getInstance").invoke(null);
			return (Boolean) api.getMethod(method).invoke(instance);
		} catch (ReflectiveOperationException | RuntimeException e) {
			irisPresent = false;
			return false;
		}
	}

	/**
	 * 지금 눈이 스코프를 들여다보고 있는가: 눈이 조준축 가까이에 있어서 렌즈 너머가 보이는 상태.
	 * 재장전이나 둘러보기로 총이 돌아가 있으면 조준 중이어도 false 다. 직전 프레임에 받은 렌즈 자리로 판단한다.
	 */
	public static boolean lookingThrough() {
		return System.nanoTime() - capturedNanos < 150_000_000L && offAxisRatio < LOOK_THROUGH;
	}

	/**
	 * 총을 그리는 동안 호출: 이번 프레임의 렌즈 자리.
	 * pose 는 총 모델 좌표를 손을 그리는 좌표계로 옮기는 변환, sightPoint 는 조준면의 중심, eyePosition 은 눈의 위치
	 * (둘 다 모델 좌표, 블록 단위).
	 */
	public static void capture(Matrix4f pose, Vector3f sightPoint, Vector3f eyePosition, PartRefs.Lens lens,
			PartRefs.Reticle shape, float shapeScale, int lightCoords) {
		captured = true;
		plain = false;
		extendToRim = lens.variable();
		float px = 1.0F / 16.0F;
		float lensRadius = lens.radius() * px;
		// 2배의 허용 폭을 유지하고 고배율에서도 작은 호흡 흔들림으로 시야가 닫히지 않도록 제한한다.
		float selected = com.ballistic.client.AimState.scopeMagnification();
		float power = selected >= 1.0F ? selected : lens.magnification();
		float width = 1.0F / (float) Math.sqrt(1.0F + 0.3F * Math.max(0.0F, power - 2.0F));
		long now = System.nanoTime();
		float dt = (now - capturedNanos) * 1.0E-9F;
		float blend = dt > 0.15F ? 1.0F : (float) -Math.expm1(-dt / 0.08F);
		eyeBox += (width - eyeBox) * blend;
		var world = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState;
		float sunHeight = (float) Math.cos(world.skyRenderState.sunAngle);
		float sky = LightCoordsUtil.sky(lightCoords) / 15.0F;
		float lamp = LightCoordsUtil.block(lightCoords) / 15.0F;
		float daylight = smooth((sunHeight + 0.15F) / 0.45F);
		float light = Math.max(lamp, sky * (0.12F + 0.88F * daylight));
		glassLight += (light - glassLight) * blend;
		offAxisRatio = lensRadius > 0.0F
				? (float) Math.hypot(eyePosition.x() - sightPoint.x(), eyePosition.y() - sightPoint.y()) / (lensRadius * eyeBox) : Float.MAX_VALUE;
		capturedNanos = now;
		modelToPose.set(pose);
		center.set(sightPoint);
		eye.set(eyePosition);
		radius = lensRadius;
		magnification = lens.magnification();
		depth = Math.max(lens.depth() * px, MIN_DEPTH);
		apertureRadius = lens.apertureRadius() * px;
		apertureDepth = lens.apertureDepth() * px;
		distortion = lens.distortion();
		reticle = shape;
		// 조준선의 크기는 조준면에서 잰 값이다. 렌즈는 그보다 멀리 있으므로 같은 겉보기 크기가 되게 그만큼 키운다
		float behind = eyePosition.z() - sightPoint.z();
		reticleScale = behind > 1.0e-4F ? shapeScale * (behind + depth) / behind : shapeScale;
	}

	/**
	 * 총을 그리는 동안 호출: 배율이 없는 조준기의 조준선 자리. 스코프의 조준선과 같은 경로로, 총을 다 그린 뒤
	 * (셰이더 모드에서는 화면 합성까지 끝난 뒤) 화면에 직접 그린다. 총을 그리는 단계에서 그리면 셰이더팩의
	 * 색 보정·안개·번짐을 거치면서 흐려져서, 밝은 배경에서는 거의 안 보인다.
	 * windowRadius 는 조준선이 보이는 창의 반지름, alpha 는 보이는 정도, window 는 유리의 느낌을 그릴 창의 모양 (없으면 null).
	 */
	public static void capturePlain(Matrix4f pose, Vector3f sightPoint, Vector3f eyePosition, float windowRadius,
			PartRefs.Reticle shape, float shapeScale, float alpha, PartRefs.Window window) {
		captured = true;
		plain = true;
		extendToRim = false;
		plainAlpha = alpha;
		float px = 1.0F / 16.0F;
		plainWindow[0] = window == null ? 0.0F : window.halfWidth() * px;
		plainWindow[1] = window == null ? 0.0F : window.yMin() * px;
		plainWindow[2] = window == null ? 0.0F : window.yMax() * px;
		// 위 모서리와 아래 모서리의 둥글기를 한 칸에 같이 싣는다 (셰이더에 남는 칸이 없다): 2 미만의 부분이 위, 2 의 배수 부분이 아래
		plainWindow[3] = window == null ? 0.0F : window.corner() * px + 2.0F * Math.round(window.cornerBottom() * px * 4096.0F);
		modelToPose.set(pose);
		center.set(sightPoint);
		eye.set(eyePosition);
		radius = windowRadius;
		magnification = 1.0F;
		depth = 0.0F;
		apertureRadius = 0.0F;
		apertureDepth = 0.0F;
		distortion = 0.0F;
		reticle = shape;
		reticleScale = shapeScale;
	}

	private static float smooth(float value) {
		float t = Math.clamp(value, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	/** 조준선 수치 하나 (점, 원, 원 굵기, 눈금 시작, 눈금 끝, 눈금 굵기, 보정 눈금 간격·폭·굵기)를 모델 좌표 길이로. */
	private static float mark(int index) {
		PartRefs.Reticle shape = reticle;
		if (shape == null) {
			return 0.0F;
		}
		float value = switch (index) {
			case 0 -> shape.dot();
			case 1 -> shape.ring();
			case 2 -> shape.ringWidth();
			case 3 -> shape.tickIn();
			case 4 -> shape.tickOut();
			case 5 -> shape.tickWidth();
			case 6 -> shape.dropSpacing();
			case 7 -> shape.dropWidth();
			case 8 -> shape.dropThickness();
			case 9 -> shape.dropStart();
			case 10 -> shape.dropGrowth();
			case 11 -> shape.stemWidth();
			case 12 -> shape.chevronHeight();
			case 13 -> shape.chevronWidth();
			case 14 -> shape.chevronThickness();
			case 15 -> shape.tickUp();
			case 16 -> shape.stemStart();
			case 17 -> shape.sideSpacing();
			case 18 -> shape.sideHeight();
			case 19 -> shape.postStart();
			case 20 -> shape.postWidth();
			case 21 -> shape.milDot();
			default -> shape.litRadius();
		};
		return value * reticleScale;
	}

	/** 총을 다 그린 직후 호출 (셰이더 모드에서는 화면 합성까지 끝난 뒤다). */
	public static void render(CameraRenderState camera) {
		// 받아 둔 렌즈 자리는 이번 프레임에만 쓴다 (그리든 못 그리든 여기서 지운다)
		boolean hasLens = captured;
		captured = false;
		Minecraft minecraft = Minecraft.getInstance();
		var target = minecraft.gameRenderer.mainRenderTarget();
		if (!hasLens || !minecraft.options.getCameraType().isFirstPerson() || target.getColorTexture() == null
				|| target.getColorTextureView() == null || target.width <= 0 || target.height <= 0) {
			return;
		}
		// 눈이 렌즈 뒤쪽(접안부 쪽)에 있을 때만 보인다
		float lensZ = center.z() - depth;
		if (!(eye.z() > lensZ + 1.0e-4F) || !(magnification > 0.0F)) {
			return;
		}
		// 렌즈는 화면을 늘리지 않고 그대로 보여 준다. 확대는 화면 전체의 시야각이 맡는다 (AimState.zoomFov).
		// 그래서 렌즈 안이 원래 해상도 그대로 선명하고, 조준할 때나 휠로 배율을 바꿀 때 렌즈 안팎이 같은 속도로 함께 움직인다.
		// (예전에는 시야각이 덜 좁혀진 만큼을 렌즈가 당겨서 채웠는데, 그러면 배율을 올릴 때 렌즈 안만 즉시 확대되어 버린다)
		float lensZoom = 1.0F;
		// 총을 그릴 때와 같은 변환: 손의 투영 x (총을 그리는 좌표계 -> 눈 좌표계) x 총의 자세.
		// 바닐라는 총을 카메라 회전이 들어간 좌표계에서 그리므로 카메라 회전을 되돌리고,
		// 셰이더 모드는 눈 좌표계에서 그리되 걸음 흔들림만 투영 쪽에 따로 넣으므로 그것을 곱한다
		boolean shaders = shaderPack();
		handProjection.setupPerspective(0.05F, camera.depthFar, camera.hudFov, target.width, target.height);
		Matrix4f modelToClip = handProjection.getMatrix(new Matrix4f())
				.mul(shaders ? GunHandRenderer.handView() : camera.viewRotationMatrix).mul(modelToPose);
		// 상이 보이는 정도: 눈이 조준축에서 벗어날수록 렌즈 전체가 고르게 어두워진다
		float visible = 1.0F - smooth((offAxisRatio - 0.3F) / (LOOK_THROUGH - 0.3F));
		float aim = com.ballistic.client.AimState.progress(camera.cameraEntityPartialTicks);
		// 배율이 없는 조준기의 조준선은 조준 중이 아니어도 창 안에 눈이 있으면 보인다
		float image = plain ? plainAlpha : visible * smooth((aim - AIM_FROM) / (1.0F - AIM_FROM));
		float plainFlag = plain ? 1.0F : 0.0F;
		// 창의 모양은 배율 스코프가 쓰지 않는 칸에 실어 보낸다 (셰이더의 Aperture.xy, Look.yw)
		boolean windowed = plain && plainWindow[0] > 0.0F;
		float lookY = windowed ? plainWindow[1] : radius;
		float lookW = windowed ? plainWindow[2] : distortion;
		float apertureX = windowed ? plainWindow[0] : apertureRadius;
		float apertureY = windowed ? plainWindow[3] : center.z() - apertureDepth;
		// 화면에서 차지하는 범위를 잴 때는 창 전체를 덮는 반지름을 쓴다
		float reach = windowed
				? (float) Math.hypot(plainWindow[0], Math.max(Math.abs(plainWindow[1]), Math.abs(plainWindow[2]))) : radius;
		Matrix4f clipToModel = new Matrix4f(modelToClip).invert();

		// 렌즈가 화면에서 차지하는 범위
		float left = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = Float.MAX_VALUE, top = -Float.MAX_VALUE;
		Vector4f point = new Vector4f();
		for (int i = 0; i < RIM_POINTS; i++) {
			double angle = 2.0 * Math.PI * i / RIM_POINTS;
			point.set(center.x() + (float) Math.cos(angle) * reach * 1.05F, center.y() + (float) Math.sin(angle) * reach * 1.05F,
					lensZ, 1.0F);
			modelToClip.transform(point);
			if (!(point.w() > 1.0e-5F)) {
				return;
			}
			left = Math.min(left, point.x() / point.w());
			right = Math.max(right, point.x() / point.w());
			bottom = Math.min(bottom, point.y() / point.w());
			top = Math.max(top, point.y() / point.w());
		}
		left = Math.max(left, -1.0F);
		right = Math.min(right, 1.0F);
		bottom = Math.max(bottom, -1.0F);
		top = Math.min(top, 1.0F);
		if (!(right > left) || !(top > bottom)) {
			return;
		}
		// 조준축(눈을 지나 총과 나란한 선)이 렌즈 평면과 만나는 점: 조준선의 중심이 그려지는 자리
		point.set(eye.x(), eye.y(), lensZ, 1.0F);
		modelToClip.transform(point);
		if (!(point.w() > 1.0e-5F)) {
			return;
		}
		float axisX = point.x() / point.w();
		float axisY = point.y() / point.w();

		// 총까지 다 그려진 지금의 화면을 복사한다. 같은 화면을 읽으면서 쓸 수는 없으므로 복사본에서 읽는다
		if (scene == null) {
			scene = new TextureTarget("BALLISTIC scope scene", target.width, target.height, GpuFormat.RGBA8_UNORM, null);
		} else if (scene.width != target.width || scene.height != target.height) {
			scene.resize(target.width, target.height);
		}
		scene.copyColorFrom(target);
		if (scene.getColorTextureView() == null) {
			return;
		}

		var device = RenderSystem.getDevice();
		if (uniforms == null) {
			uniforms = new DynamicGpuDataStorageMapped<>("BALLISTIC scope lens uniforms", UNIFORM_BYTES, GpuBuffer.USAGE_UNIFORM, 2);
		}
		// 렌즈에 눈을 맞추는 동안만 주변을 흐린다. 조준선과 렌즈 안쪽은 원본에서 읽는다.
		float focus = plain ? 0.0F : visible * smooth((aim - 0.55F) / 0.45F);
		float blur = focus * BLUR_PIXELS * Math.clamp(target.height / 1080.0F, 0.6F, 2.0F);
		float reflection = plain ? 0.0F : (0.09F + 0.91F * glassLight) * (1.0F - smooth(aim));
		var sky = minecraft.gameRenderer.gameRenderState().levelRenderState.skyRenderState;
		if (reflection > 0 && minecraft.level != null) {
			// 월드 → 카메라 → 렌즈. 바닐라는 modelToPose에 이미 카메라의 역회전이 들어 있다.
			Matrix4f worldToLens = new Matrix4f(modelToPose).invert();
			if (shaders) worldToLens.mul(new Matrix4f(GunHandRenderer.handView()).invert()).mul(camera.viewRotationMatrix);
			float sunX = -(float) Math.sin(sky.sunAngle);
			float sunY = (float) Math.cos(sky.sunAngle);
			worldToLens.transformDirection(glassUp.set(0, 1, 0)).normalize();
			worldToLens.transformDirection(glassEast.set(1, 0, 0)).normalize();
			worldToLens.transformDirection(glassSun.set(sunX, sunY, 0)).normalize();
			environment.update(minecraft.level, camera.pos, sunX, sunY);
		}
		float boundsLeft = left, boundsRight = right, boundsBottom = bottom, boundsTop = top;
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "BALLISTIC scope lens", RenderPassLayouts.COLOR_ONLY,
				target.getColorTextureView())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE, pass.activeSubpass()));
			pass.setUniform("Scene", scene.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			var data = uniforms.writeData(buffer -> {
				var builder = Std140Builder.intoBuffer(buffer);
				builder.putMat4f(clipToModel)
					.putVec4(blur > 0 ? -1 : boundsLeft, blur > 0 ? -1 : boundsBottom,
							blur > 0 ? 1 : boundsRight, blur > 0 ? 1 : boundsTop)
					.putVec4(mark(17), mark(18), mark(15), mark(16))
					.putVec4(center.x(), center.y(), lensZ, radius)
					.putVec4(eye.x(), eye.y(), axisX, axisY)
					.putVec4(lensZoom, lookY, image, lookW)
					.putVec4(mark(0), mark(1), mark(2), mark(3))
					.putVec4(mark(4), mark(5), reticle == null ? 0.0F : (float) Math.toRadians(reticle.ringGap() * 0.5F),
							reticle == null ? 0.0F : reticle.dropCount())
					.putVec4(mark(6), mark(7), mark(8), mark(9))
					.putVec4(apertureX, apertureY, mark(10), mark(11))
					.putVec4(mark(12), mark(13), mark(14), reticle == null ? 0.0F : reticle.sideCount())
					.putVec4(mark(19), mark(20), reticle == null ? 0.0F : reticle.dropTaper(), mark(21))
					.putVec4(reticle == null ? 1.0F : reticle.color().x(), reticle == null ? 0.0F : reticle.color().y(),
							reticle == null ? 0.0F : reticle.color().z(), mark(22))
					.putVec4(reticle == null ? 1.0F : reticle.litColor().x(), reticle == null ? 0.0F : reticle.litColor().y(),
							reticle == null ? 0.0F : reticle.litColor().z(), plainFlag)
					.putVec4(blur / target.width, blur / target.height, plain ? 1.0F : 1.0F / eyeBox, extendToRim ? 1.0F : 0.0F)
					.putVec4(glassUp.x, glassUp.y, glassUp.z, reflection)
					.putVec4(glassSun.x, glassSun.y, glassSun.z, eye.z() - lensZ)
					.putVec4(glassEast.x, glassEast.y, glassEast.z, environment.sun() * sky.rainBrightness);
				environment.write(builder);
			});
			// (ViewportDepth 는 조준선에 쓴다: 좌우 눈금의 간격·높이, 위쪽 눈금 끝, 세로선 시작 자리)
			pass.setUniform("LensUniforms", data);
			pass.draw(6, 1, 0, 0);
		} finally {
			uniforms.endFrame();
		}
	}
}
