package com.ballistic.client.render;

import com.ballistic.client.AirState;
import com.ballistic.client.CameraShake;
import com.ballistic.client.CrouchState;
import com.ballistic.client.FireControl;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1인칭에서 총을 쥔 두 팔을 그린다. 팔 위치와 크기는 모델에 넣어 둔 손 기준 메시
 * (ref_hand_right / ref_hand_left) 값을 그대로 따른다.
 */
public final class GunHandRenderer {

	private static final float PX = 1.0F / 16.0F;
	/** 팔 길이 12px 중 손 중심의 위치 (팔 피벗 기준 y, 손끝은 10). */
	private static final float HAND_CENTER_Y = 8.0F;
	/** 바닐라가 1인칭 팔에 주는 기울기 (AvatarRenderer.submitHand). */
	private static final float VANILLA_ARM_Z_ROT = 0.1F;

	/**
	 * 달리기 자세 (오른손잡이 기준): 두 손으로 쥔 채 총구를 반대 손 쪽 아래로 숙여 몸 앞에 가로질러 든다.
	 * 각도는 도, 이동은 블록 단위.
	 */
	private static final float SPRINT_YAW = 60.0F;     // 총구를 왼쪽으로
	private static final float SPRINT_PITCH = -19.0F;  // 총구를 아래로 숙임
	private static final float SPRINT_ROLL = -15.0F;   // 총 윗면을 몸 쪽으로 기울임
	private static final float SPRINT_SHIFT_X = -0.12F;
	private static final float SPRINT_SHIFT_Y = -0.085F;
	private static final float SPRINT_SHIFT_Z = 0.07F;

	private GunHandRenderer() {
	}

	/**
	 * 1인칭 총기 자세를 적용한다. 이 뒤에 그려지는 총과 팔에 함께 적용된다.
	 * <ol>
	 * <li>모델 display 한계를 넘는 추가 이동</li>
	 * <li>정조준: 가늠자 기준점이 화면 정중앙(눈앞 eyeDistance)에 오도록 이동</li>
	 * </ol>
	 * 바닐라가 1인칭 아이템에 주는 기본 위치(0.56, -0.52, -0.72)와 display 변환을 그대로 따라가서 구한다.
	 */
	public static void applyPose(PoseStack poseStack, GunRefs refs, GunRefs.Aim sight, boolean leftHanded, float aim,
			float sprint, float stride, float lowered) {
		float mirror = leftHanded ? -1.0F : 1.0F;
		if (aim > 0.0F) {
			holdTrueAim(poseStack, aim);
		}
		// 꺼내고 넣는 모션 (바닐라의 내렸다 올리기를 대신한다)
		SwapAnim.apply(poseStack, mirror, lowered);
		GunRefs.Display display = leftHanded ? refs.firstPersonLeft() : refs.firstPersonRight();
		Vector3f offset = refs.firstPersonOffset();
		poseStack.translate(mirror * offset.x(), offset.y(), offset.z());
		if (aim > 0.0F) {
			applyAim(poseStack, sight, display, offset, mirror, aim);
		}
		if (sprint > 0.0F) {
			applySprint(poseStack, refs.sprint(), mirror, sprint, stride);
		}
		CrouchState.apply(poseStack, mirror, aim);
		AirState.apply(poseStack, mirror, aim);
		ReloadAnim.applyGunPose(poseStack, mirror, aim);
		InspectAnim.applyGunPose(poseStack, mirror);
		FireModeAnim.applyGunPose(poseStack, mirror, aim);
		GunAnim.applyPumpPose(poseStack, refs, mirror, aim);
		// 사격 반동은 맨 마지막(총 자신의 좌표계)에 적용한다
		// 뒤로 밀리는 양: 조준기가 눈에 가까울수록 같은 거리도 크게 보인다.
		// 기계식 조준기에서 보이는 만큼만 보이도록 정조준 중에는 눈과의 거리 비율로 줄인다.
		// (배율로는 줄이지 않는다. 화면이 확대되는 것은 월드이고 총은 같은 크기로 그려지므로, 배율까지 나누면 너무 작아진다)
		float close = Math.min(sight.eyeDistance() / refs.aim().eyeDistance(), 1.0F);
		float backScale = 1.0F + (close - 1.0F) * aim;
		// 정조준에 들어가고 나올 때의 몸짓 (앞뒤로 당기는 양은 같은 이유로 줄인다)
		AimAnim.apply(poseStack, mirror, close);
		FireControl.applyGunKick(poseStack, mirror, aim, backScale);
	}

	/**
	 * 달리기 자세: 총을 몸 앞으로 비스듬히 숙여 들고 발걸음에 맞춰 흔든다.
	 * 팔을 젓는 대신 총 전체가 몸 앞에서 좌우로 오가는 것이 주된 움직임이다 (한 주기에 한 번 왕복).
	 * 걸음마다 조금 내려앉고, 앞뒤로는 흔들지 않는다. 회전 중심은 1인칭 아이템 기준점(총 가운데 부근)이다.
	 */
	private static void applySprint(PoseStack poseStack, GunRefs.Sprint own, float mirror, float sprint, float stride) {
		float step = (float) Math.sin(stride);          // 좌우: 한 주기에 한 번 왕복
		float bounce = (float) Math.abs(Math.cos(stride)); // 상하: 걸음마다 한 번
		if (own != null) {
			// 제 달리기 자세가 있는 총 (권총): 움직임의 짜임은 같고 자세와 폭만 다르다
			poseStack.translate(
					(mirror * own.shift().x() + step * own.sway()) * sprint,
					(own.shift().y() - bounce * own.bounce()) * sprint,
					own.shift().z() * sprint);
			poseStack.rotateDegrees(Axis.YP, mirror * own.yaw() * sprint);
			poseStack.rotateDegrees(Axis.XP, (own.pitch() - bounce * own.nod()) * sprint);
			poseStack.rotateDegrees(Axis.ZP, mirror * (own.roll() + step * own.lean()) * sprint);
			return;
		}
		poseStack.translate(
				(mirror * SPRINT_SHIFT_X + step * 0.13F) * sprint,
				(SPRINT_SHIFT_Y - bounce * 0.05F) * sprint,
				SPRINT_SHIFT_Z * sprint);
		// 옆으로 갈 때 총이 그쪽으로 조금 기운다. 총구가 앞뒤로 휘둘리는 회전은 넣지 않는다
		poseStack.rotateDegrees(Axis.YP, mirror * SPRINT_YAW * sprint);
		poseStack.rotateDegrees(Axis.XP, (SPRINT_PITCH - bounce * 1.2F) * sprint);
		poseStack.rotateDegrees(Axis.ZP, mirror * (SPRINT_ROLL + step * 5.5F) * sprint);
	}

	/**
	 * 정조준 중에는 총이 실제 조준 방향(탄이 나가는 곳)을 계속 가리키게 한다.
	 * 화면 흔들림은 카메라만 돌리고 조준 방향은 그대로 두는데, 총은 카메라에 붙어 그려지므로 그대로 두면 총도 함께 돌아가서
	 * 조준기의 점이 늘 화면 한가운데에 머문다 (실제 탄착과 어긋난다). 그래서 총을 눈을 중심으로 돌려,
	 * 화면에서 실제 조준 방향이 보이는 바로 그 자리에 총의 축이 오게 한다.
	 * <p>
	 * 주의할 점 두 가지 (둘 다 실제로 틀렸던 것):
	 * <ul>
	 * <li>이 시점의 poseStack 이 어떤 좌표계인지는 렌더러마다 다르다. 바닐라는 카메라의 회전이 이미 들어간 좌표계이고,
	 * 셰이더 모드(Iris)는 손을 따로 그려서 카메라 좌표계 그대로다 (눈이 원점인 것은 같다).
	 * 그래서 손을 그리기 시작할 때의 회전(B)을 기억해 두고, 카메라 좌표계에서 구한 회전을 그것으로 감싸서(B · R · B⁻¹) 넣는다.
	 * 카메라 회전으로 감싸면 바닐라에서만 맞고 셰이더에서는 엉뚱한 축으로 돌아가 조준점이 떨린다.</li>
	 * <li>손은 월드와 다른 시야각으로 그려진다. 정조준하면 월드가 확대되므로 같은 각도라도 화면에서 벌어지는 거리가 다르다.
	 * 각도가 아니라 화면 위치를 맞춰야 한다.</li>
	 * </ul>
	 */
	/** 손을 그리기 시작할 때 poseStack 에 들어 있던 회전: 카메라 좌표계를 poseStack 의 좌표계로 옮긴다. */
	private static final Quaternionf handBase = new Quaternionf();

	/**
	 * 손의 걸음 흔들림이 poseStack 이 아니라 투영 쪽에 들어가 있을 때 그 변환 (없으면 단위 행렬).
	 * 바닐라는 손을 그리는 poseStack 에 걸음 흔들림을 넣지만, 셰이더 모드(Iris)는 다른 poseStack 에 넣어 투영에 곱한다.
	 * 그 경우 poseStack 의 원점은 눈이 아니고, 눈에서 본 위치는 (이 변환 · poseStack) 으로 구해야 한다.
	 * 이것을 빼먹으면 걸을 때 조준점이 조준기 창 안에서 떨린다.
	 */
	private static final Matrix4f handView = new Matrix4f();
	/** 손을 그리기 시작할 때의 poseStack 변환 (눈 기준 좌표계를 poseStack 의 좌표계로 옮긴다). */
	private static final Matrix4f handStart = new Matrix4f();
	private static PoseStack bobStack;
	private static final Matrix4f bobMatrix = new Matrix4f();

	/** 손의 걸음 흔들림(bobView)이 적용된 직후 호출. */
	public static void onHandBob(PoseStack poseStack) {
		bobStack = poseStack;
		bobMatrix.set(poseStack.last().pose());
	}

	/** 1인칭 손을 그리기 시작할 때(아무 변환도 덧붙이기 전) 호출. */
	public static void captureBase(PoseStack poseStack) {
		// 걸음 흔들림을 받은 것이 지금 이 poseStack 이면 이미 들어 있다. 다른 것이면 투영 쪽에 들어간 것이다
		if (bobStack != null && bobStack != poseStack) {
			handView.set(bobMatrix);
		} else {
			handView.identity();
		}
		bobStack = null;
		handStart.set(poseStack.last().pose());
		// 카메라 좌표계 → poseStack 좌표계
		new Matrix4f(handView).invert().mul(poseStack.last().pose()).getNormalizedRotation(handBase);
	}

	/** 손의 걸음 흔들림이 투영 쪽에 들어가 있을 때 그 변환 (없으면 단위 행렬). 셰이더 모드에서 눈 기준 변환을 구할 때 쓴다. */
	public static Matrix4f handView() {
		return handView;
	}

	/** 손을 그리는 poseStack 의 변환을 눈(카메라) 기준 변환으로 바꾼다. */
	public static Matrix4f toEye(Matrix4f pose) {
		return new Matrix4f(handView).mul(pose);
	}

	private static void holdTrueAim(PoseStack poseStack, float aim) {
		if (CameraShake.pitch() == 0.0F && CameraShake.yaw() == 0.0F && CameraShake.roll() == 0.0F) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		var camera = minecraft.gameRenderer.mainCamera();
		var cameraState = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		Matrix4fc projection = cameraState.projectionMatrix;
		// 걸음 흔들림이 곱해져 있어도 행의 길이는 시야각만 남긴다 (조준선을 그릴 때와 같은 방법)
		float worldScale = (float) Math.sqrt(projection.m01() * projection.m01() + projection.m11() * projection.m11()
				+ projection.m21() * projection.m21());
		float handTan = (float) Math.tan(Math.toRadians(cameraState.hudFov * 0.5));
		if (!(worldScale > 0.0F) || !(handTan > 0.0F)) {
			return;
		}
		Quaternionf cameraRotation = new Quaternionf(camera.rotation());
		// 흔들림이 없었다면 카메라가 향했을 방향 = 실제 조준 방향
		float radians = (float) (Math.PI / 180.0);
		Vector3f trueAim = new Quaternionf()
				.rotationYXZ((float) Math.PI - (camera.yRot() - CameraShake.yaw()) * radians,
						-(camera.xRot() - CameraShake.pitch()) * radians, 0.0F)
				.transform(new Vector3f(0.0F, 0.0F, -1.0F));
		// 그 방향을 지금(흔들린) 카메라에서 본 것
		cameraRotation.conjugate(new Quaternionf()).transform(trueAim);
		if (!(trueAim.z() < 0.0F)) {
			return;
		}
		// 월드 화면에서의 위치와 손 화면에서의 위치가 같아지는 방향
		float ratio = handTan * worldScale;
		Vector3f onScreen = new Vector3f(trueAim.x() * ratio, trueAim.y() * ratio, trueAim.z()).normalize();
		Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, -1.0F), onScreen)
				.rotateZ(-CameraShake.roll() * radians);
		turn = new Quaternionf().slerp(turn, aim);
		// 카메라 좌표계의 회전을 poseStack 의 좌표계로 옮겨서, 눈(원점)을 중심으로 앞에 곱한다
		Quaternionf inPose = new Quaternionf(handBase).mul(turn).mul(handBase.conjugate(new Quaternionf()));
		poseStack.last().pose().mulLocal(new Matrix4f().rotation(inPose));
		poseStack.last().normal().mulLocal(new org.joml.Matrix3f().rotation(inPose));
	}

	private static void applyAim(PoseStack poseStack, GunRefs.Aim refsAim, GunRefs.Display display, Vector3f offset,
			float mirror, float aim) {
		// 가늠자 기준점의 위치 (추가 이동까지 적용된 현재 좌표계 기준)
		Vector3f sight = new Matrix4f()
				.translate(mirror * display.translation().x() * PX, display.translation().y() * PX, display.translation().z() * PX)
				.rotateXYZ(
						(float) Math.toRadians(display.rotation().x()),
						(float) Math.toRadians(mirror * display.rotation().y()),
						(float) Math.toRadians(mirror * display.rotation().z()))
				.scale(display.scale().x(), display.scale().y(), display.scale().z())
				.translate(-0.5F, -0.5F, -0.5F)
				.transformPosition(new Vector3f(refsAim.sightPoint()).mul(PX));
		// 카메라 기준 위치 = 바닐라 기본 위치 + 추가 이동 + sight
		float x = -(mirror * 0.56F + mirror * offset.x() + sight.x());
		float y = -(-0.52F + offset.y() + sight.y());
		float z = -refsAim.eyeDistance() - (-0.72F + offset.z() + sight.z());
		poseStack.translate(x * aim, y * aim, z * aim);
	}

	private static Matrix4fc shotView;

	/** 월드에만 적용된 걸음 흔들림까지 포함한 이번 프레임의 행렬. */
	public static void shotView(Matrix4fc matrix) {
		shotView = matrix;
	}

	/** 손과 월드의 투영이 달라도 총구가 같은 화면 좌표에 오도록 월드 공간으로 역투영한다. */
	private static void launchAtMuzzle(Matrix4f pose, GunRefs refs) {
		Minecraft mc = Minecraft.getInstance();
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		var target = mc.gameRenderer.mainRenderTarget();
		if (target.width <= 0 || target.height <= 0 || camera.projectionMatrix == null) return;
		Matrix4f hand = new Matrix4f(ScopeLens.shaderPack() ? handView : camera.viewRotationMatrix).mul(pose);
		Vector3f muzzle = hand.transformPosition(new Vector3f(refs.anim().muzzle()).mul(PX));
		if (!(muzzle.z < -0.05F)) return;
		Matrix4fc world = shotView != null ? shotView : new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
		Vector3f offset = muzzleOffset(muzzle, camera.hudFov, target.width, target.height, camera.projectionMatrix, world);
		FireControl.finishShots(refs, camera.pos.add(offset.x, offset.y, offset.z));
	}

	static Vector3f muzzleOffset(Vector3f muzzle, float handFov, int width, int height, Matrix4fc projection, Matrix4fc world) {
		float tan = (float) Math.tan(Math.toRadians(handFov * 0.5));
		float x = muzzle.x * height / (width * tan);
		float y = muzzle.y / tan;
		float z = projection.m22() * muzzle.z + projection.m32();
		return new Matrix4f(world).invert().transformProject(new Vector3f(x, y, z).div(-muzzle.z));
	}

	/** poseStack 은 아이템을 그리기 직전 상태(팔 위치·스윙 변환까지 적용된 상태)여야 한다. */
	public static void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
			AvatarRenderState avatar, HumanoidArm mainArm, GunRefs refs, ItemStack gun) {
		GunRefs.Hand leftRest = refs.leftHand(gun);
		AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
		Identifier skin = avatar.skin.body().texturePath();
		boolean leftHanded = mainArm == HumanoidArm.LEFT;
		GunRefs.Display display = leftHanded ? refs.firstPersonLeft() : refs.firstPersonRight();

		poseStack.pushPose();
		// 아이템 모델과 같은 display 변환 (ItemTransform.apply 와 동일한 순서)
		float mirror = leftHanded ? -1.0F : 1.0F;
		poseStack.translate(mirror * display.translation().x() * PX, display.translation().y() * PX, display.translation().z() * PX);
		poseStack.rotate(new Quaternionf().rotationXYZ(
				(float) Math.toRadians(display.rotation().x()),
				(float) Math.toRadians(mirror * display.rotation().y()),
				(float) Math.toRadians(mirror * display.rotation().z())));
		poseStack.scale(display.scale().x(), display.scale().y(), display.scale().z());
		poseStack.translate(-0.5F, -0.5F, -0.5F);

		// 화면에 그려진 총구의 자리 (눈 기준). 화염 방사기의 불줄기가 여기서 나간다
		if (refs.anim() != null) {
			if (FireControl.awaitingMuzzle()) launchAtMuzzle(poseStack.last().pose(), refs);
			BarrelEffects.hand(gun, refs, poseStack.last().pose());
			FlameStream.handNozzle(new Matrix4f(handStart).invert().mul(poseStack.last().pose())
					.transformPosition(new Vector3f(refs.anim().muzzle()).mul(PX)));
		}
		// 손잡이는 주 팔, 핸드가드는 반대 팔
		GunRefs.Hand rightRest = refs.rightHand();
		if (refs.pump() != null && refs.pump().bolt() != null) {
			// 볼트액션: 오른손이 노리쇠 손잡이로 가서 그것을 쥐고 움직인다
			float reach = GunAnim.boltReach(refs.pump());
			if (reach > 0.0F) {
				Vector3f at = refs.pump().handleAt(GunAnim.pumpPulled(refs.pump())).add(refs.pump().bolt().hand());
				// 손목에서 손잡이로 곧장 가지 않고 총 바깥으로 조금 돌아서 간다 (곧장 가면 손이 총몸을 뚫고 지나간다)
				float around = (float) Math.sin(Math.PI * reach) * 1.2F;
				rightRest = new GunRefs.Hand(new Vector3f(rightRest.center()).lerp(at, reach).add(around, -around * 0.5F, 0.0F),
						new Vector3f(rightRest.rotation()).lerp(refs.pump().bolt().handTurn(), reach), rightRest.armPixelScale());
			}
		}
		submitArm(poseStack, collector, lightCoords, renderer, skin, avatar, mainArm, FireModeAnim.rightHand(rightRest));
		// 펌프를 쥔 손은 펌프와 같이 앞뒤로 움직인다
		if (refs.pump() != null && refs.pump().bolt() == null) {
			float pulled = refs.pump().travel() * GunAnim.pumpPulled(refs.pump());
			leftRest = new GunRefs.Hand(new Vector3f(leftRest.center()).add(0.0F, 0.0F, pulled), leftRest.rotation(), leftRest.armPixelScale());
		}
		submitArm(poseStack, collector, lightCoords, renderer, skin, avatar, mainArm.getOpposite(),
				InspectAnim.leftHand(ReloadAnim.leftHand(SwapAnim.leftHand(leftRest))));
		poseStack.popPose();
	}

	static void submitArm(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
			AvatarRenderer<?> renderer, Identifier skin, AvatarRenderState avatar, HumanoidArm arm, GunRefs.Hand hand) {
		boolean right = arm == HumanoidArm.RIGHT;
		float side = right ? -1.0F : 1.0F;      // 팔 큐브 중심의 x (피벗 기준, px)

		poseStack.pushPose();
		poseStack.translate(hand.center().x() * PX, hand.center().y() * PX, hand.center().z() * PX);
		// 블록벤치와 같은 순서: 정점 기준으로 x → y → z 회전
		poseStack.rotateDegrees(Axis.ZP, hand.rotation().z());
		poseStack.rotateDegrees(Axis.YP, hand.rotation().y());
		poseStack.rotateDegrees(Axis.XP, hand.rotation().x());
		float scale = hand.armPixelScale();
		poseStack.scale(scale, scale, scale);
		// 팔 모델은 어깨(y=-2)에서 손끝(y=10)으로 +y 방향. 손끝이 총구 쪽(-z)을 향하도록 눕힌다.
		poseStack.rotateDegrees(Axis.XP, -90.0F);
		poseStack.translate(-side * PX, -HAND_CENTER_Y * PX, 0.0F);
		// 바닐라가 팔 파트에 넣는 피벗 이동과 기울기를 상쇄
		poseStack.rotate(Axis.ZP, right ? -VANILLA_ARM_Z_ROT : VANILLA_ARM_Z_ROT);
		poseStack.translate(right ? 5.0F * PX : -5.0F * PX, -2.0F * PX, 0.0F);

		if (right) {
			renderer.submitRightHand(poseStack, collector, lightCoords, skin, avatar.showRightSleeve);
		} else {
			renderer.submitLeftHand(poseStack, collector, lightCoords, skin, avatar.showLeftSleeve);
		}
		poseStack.popPose();
	}
}
