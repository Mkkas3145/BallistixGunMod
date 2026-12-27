package com.ballistic.client.render;

import java.util.List;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 사격 애니메이션: 노리쇠 왕복, 탄피 배출, 총구 화염.
 * 1인칭 합성 모델의 레이어(부품)마다 변환 행렬을 넣어서 움직인다. 한 발이 틱보다 짧아서 실제 시간(ms)으로 계산한다.
 */
public final class GunAnim {
	private static final float PX = 1.0F / 16.0F;
	/** 총구 화염 모델(hk416_muzzle_flash)이 그려진 총구의 자리 (모델 단위). */
	private static final Vector3f FLASH_MODEL_MUZZLE = new Vector3f(8.0F, 10.0F, -14.0F);
	/** 최근 사격 기록 수. 탄피 레이어 수와 같아야 동시에 날아가는 탄피를 모두 그릴 수 있다. */
	private static final int SHOTS = 4;

	/** 총구 화염이 보이는 시간 (0.01초). */
	private static final float FLASH_MS = 10.0F;
	/** 탄피가 보이는 시간 (초). 쏜 뒤 나오기까지의 시간은 총마다 다르다 (GunRefs.Anim.casingDelayMs). */
	private static final float CASING_LIFE = 0.28F;
	/** 탄피에 걸리는 중력 (모델 단위/초², 1 단위 ≈ 18mm). */
	private static final float CASING_GRAVITY = 540.0F;
	private static final float HIDDEN_SCALE = 0.001F;

	private static final long[] startMs = new long[SHOTS];
	private static final boolean[] flashDrawn = new boolean[SHOTS];
	private static final Vector3f[] casingVelocity = new Vector3f[SHOTS];
	private static final float[] casingSpin = new float[SHOTS];
	private static final float[] casingTumble = new float[SHOTS];
	private static int next;

	static {
		for (int i = 0; i < SHOTS; i++) {
			startMs[i] = Long.MIN_VALUE / 2;
			casingVelocity[i] = new Vector3f();
		}
	}

	private GunAnim() {
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** 한 발 쏠 때마다 호출. */
	public static void onShot(RandomSource random) {
		long now = now();
		long start = now;
		int i = next;
		next = (next + 1) % SHOTS;
		startMs[i] = start;
		flashDrawn[i] = false;
		// 오른쪽(+x) 위 뒤쪽으로 튀어나온다 (모델 단위/초)
		casingVelocity[i].set(95.0F + random.nextFloat() * 30.0F, 45.0F + random.nextFloat() * 25.0F,
				20.0F + random.nextFloat() * 25.0F);
		casingSpin[i] = (float) Math.toRadians(900.0F + random.nextFloat() * 700.0F);
		casingTumble[i] = (float) Math.toRadians(300.0F + random.nextFloat() * 500.0F);
	}

	/**
	 * 레이어별 변환을 넣는다. live 가 false 면(보조 손 등) 탄피와 화염을 숨기기만 한다.
	 * 레이어 구성이 기준점 데이터와 다르면(리소스팩이 모델을 바꾼 경우 등) 아무것도 하지 않는다.
	 * 기본 레이어 뒤에는 파츠 레이어가 붙는다: 조준기 파츠가 있으면 그 모델과 조준점 (sight 가 그 기준, 없으면 null).
	 * aim 은 정조준 진행도 (0~1), partOffset 은 조준기 파츠의 모델을 총 좌표로 옮기는 이동량 (모델 단위, 없으면 null).
	 */
	public static void apply(ItemStackRenderState state, GunRefs refs, boolean live, GunRefs.Aim sight, float aim,
			Vector3f partOffset, net.minecraft.world.item.ItemStack stack) {
		GunRefs.Anim anim = refs.anim();
		if (anim == null) {
			return;
		}
		ItemStackRenderStateAccessor accessor = (ItemStackRenderStateAccessor) state;
		List<String> names = anim.layers();
		int layerCount = accessor.ballistic$activeLayerCount();
		if (layerCount < names.size()) {
			return;
		}
		ItemStackRenderState.LayerRenderState[] layers = accessor.ballistic$layers();
		long now = now();
		// 이미 시작된 사격 중 가장 최근 것
		int latest = -1;
		for (int i = 0; i < SHOTS; i++) {
			if (startMs[i] <= now && (latest < 0 || startMs[i] > startMs[latest])) {
				latest = i;
			}
		}
		float sinceShot = live && latest >= 0 ? (float) (now - startMs[latest]) : Float.MAX_VALUE;

		// 스코프를 들여다보는 중인가. 이때는 렌즈 너머로 보일 총 부품을 그리지 않는다 (아래 ScopeView 참고)
		boolean throughScope = live && sight != null && sight.lens() != null && aim >= ScopeLens.AIM_FROM
				&& ScopeLens.lookingThrough();
		// 총의 레이어 뒤에 붙은 파츠 레이어들 (그리는 순간에 레이어를 보고 찾는다)
		GunParts.Layout layout = GunParts.layout(layers, layerCount, names.size(), stack, refs);
		Matrix4f matrix = new Matrix4f();
		int casingSlot = 0;
		int roundSlot = 0;
		int spentSlot = 0;
		int chamberSlot = 0;
		for (int i = 0; i < names.size(); i++) {
			switch (names.get(i)) {
				case "bolt" -> {
					matrix.translation(0.0F, 0.0F, anim.boltTravel() * PX
							* Math.max(boltPosition(sinceShot, anim.boltBackMs(), anim.boltReturnMs()),
									live ? Math.max(ReloadAnim.boltHeld(), InspectAnim.handlePull() / anim.boltTravel()) : 0.0F));
					// 슬라이드 위의 기계식 조준기 (따로 떼어 낸 레이어): 조준기 파츠가 없을 때만 있고, 슬라이드와 같이 움직인다
					if (refs.slideExtras() > 0 && !stack.has(com.ballistic.ModComponents.SIGHT)) {
						for (int k = 0; k < refs.slideExtras() && names.size() + k < layerCount; k++) {
							layers[names.size() + k].setLocalTransform(new Matrix4f(matrix));
						}
					}
					// 조준기 파츠가 슬라이드에 붙은 총 (권총): 그 파츠의 레이어도 슬라이드와 같은 만큼 움직인다
					if (refs.sightOnSlide() && layout.sightFirst() >= 0) {
						PartRefs part = PartRefs.get(refs.alias(stack.get(com.ballistic.ModComponents.SIGHT))).orElse(null);
						Matrix4f seat = part == null ? null : refs.partMatrix(part);
						if (seat != null) {
							Matrix4f moved = new Matrix4f(matrix).mul(seat);
							for (int k = 0; k < layout.sightCount(); k++) {
								layers[layout.sightFirst() + k].setLocalTransform(moved);
							}
							// 조준점과 유리창을 그리는 맨 끝 레이어도 같이 옮긴다. 이것만 제자리에 있으면 슬라이드가 물러난 동안
							// 창틀은 눈앞으로 다가오는데 유리창은 원래 자리에 남아, 틀 안에 작은 유리가 따로 떠 보인다
							if (layerCount - 1 >= layout.sightFirst() + layout.sightCount()) {
								layers[layerCount - 1].setLocalTransform(matrix);
							}
						}
					}
				}
				// 둘러보기 중 약실 확인: 장전손잡이를 당기면 노리쇠도 같은 거리만큼 끌려온다
				// 노리쇠가 뒤에 걸리면 장전손잡이도 같이 뒤에 걸려 있는 총이 있다 (handle_hold). 재장전 끝에 그것을 쳐서 푼다
				case "charging_handle" -> {
					GunRefs.Slap slap = refs.slap();
					if (slap != null && live) {
						// 당겨 걸어 두는 손잡이 (MP5): 뒤로 당겨지고, 끝에서 관의 축을 돌아 위의 홈에 걸린다 (손잡이는 왼쪽에 있다)
						matrix.translation(slap.axisX() * PX, slap.axisY() * PX,
										(InspectAnim.handlePull() + slap.travel() * ReloadAnim.handlePulled()) * PX)
								.rotateZ((float) Math.toRadians(-slap.lift() * ReloadAnim.handleLifted()))
								.translate(-slap.axisX() * PX, -slap.axisY() * PX, 0.0F);
					} else {
						matrix.translation(0.0F, 0.0F,
								live ? (InspectAnim.handlePull() + refs.handleHold() * ReloadAnim.boltHeld()) * PX : 0.0F);
					}
				}
				case "selector" -> {
					// 조정간은 지금 발사 모드의 자리에 가 있고, 바꾸는 중에는 그 사이를 돈다
					GunRefs.Selector selector = refs.selector();
					if (selector == null) {
						matrix.identity();
					} else {
						Vector3f pivot = selector.pivot();
						matrix.translation(0.0F, pivot.y() * PX, pivot.z() * PX)
								.rotateX((float) Math.toRadians(FireModeAnim.selectorAngle(stack, selector, live)))
								.translate(0.0F, -pivot.y() * PX, -pivot.z() * PX);
					}
				}
				case "magazine" -> {
					if (layout.magazineFirst() >= 0) {
						// 탄창 파츠가 달려 있다: 기본 탄창은 숨기고, 파츠의 레이어를 같은 움직임으로 움직인다
						// (파츠를 탄창 자리에 놓은 다음, 총 좌표에서 재장전 움직임을 준다)
						if (live) {
							ReloadAnim.magazine(matrix);
						} else {
							matrix.identity();
						}
						matrix.mul(layout.magazineMatrix());
						for (int part = 0; part < layout.magazineCount(); part++) {
							layers[layout.magazineFirst() + part].setLocalTransform(matrix);
						}
						hide(matrix, anim.muzzle());
					} else if (live) {
						ReloadAnim.magazine(matrix);
					} else {
						matrix.identity();
					}
				}
				// 회전식 권총의 탄: 약실마다 하나씩, 실린더와 같이 움직인다 (재장전 중에는 하나씩 들어간다)
				case "round" -> ReloadAnim.round(matrix, roundSlot++, live, false);
				// 쏘고 남은 빈 탄피 (뇌관이 찍혀 있다)와, 묶음 장전 때 탄을 물고 오는 묶음
				case "spent" -> ReloadAnim.round(matrix, spentSlot++, live, true);
				case "loader" -> ReloadAnim.loader(matrix, live);
				// 회전식 권총은 쏠 때 탄피가 나오지 않는다 (실린더에 남는다)
				case "casing" -> casing(matrix, anim, casingSlot++, now, live && refs.cylinder() == null);
				// 펌프 (와 거기 이어진 노리쇠): 쏜 뒤에, 그리고 빈 총 재장전의 끝에 뒤로 갔다 온다
				case "pump" -> {
					GunRefs.Pump pump = refs.pump();
					float pulled = live && pump != null ? pumpPulled(pump) : 0.0F;
					if (pump == null) {
						matrix.identity();
					} else if (pump.bolt() != null) {
						// 노리쇠: 손잡이를 총열 축 둘레로 올린 뒤에 뒤로 당긴다
						Vector3f axis = pump.bolt().axis();
						matrix.translation(axis.x() * PX, axis.y() * PX, pump.travel() * PX * pump.slide(pulled))
								.rotateZ((float) Math.toRadians(pump.bolt().turn() * pump.lift(pulled)))
								.translate(-axis.x() * PX, -axis.y() * PX, 0.0F);
					} else {
						matrix.translation(0.0F, 0.0F, pump.travel() * PX * pulled);
					}
				}
				// 꺾는 총: 총열 뭉치와, 약실에 든 셸들 (재장전할 때 총열이 꺾이고 셸이 튀어나오고 들어간다)
				case "barrels" -> ReloadAnim.barrels(matrix, live);
				case "chamber" -> ReloadAnim.chamber(matrix, chamberSlot++, live);
				// 재장전할 때 손에 들려 오는 셸
				case "shell" -> ReloadAnim.shell(matrix, live);
				// 볼트액션에 한 발씩 넣을 때 손에 들려 오는 탄
				case "single" -> ReloadAnim.single(matrix, live);
				case "muzzle_flash" -> {
					// 움직임 없이 그대로 켰다가 끈다. 한 프레임보다 짧은 시간이라, 발마다 적어도 한 프레임은 보이게 한다.
					// 스코프를 들여다보는 동안에는 화염을 그리지 않는다. 총구는 조준선보다 아래에 있어서 화염이 렌즈 안
					// 아래쪽에 크게 찍히는데, 실제 배율 스코프의 좁은 시야에는 자기 총구가 들어오지 않는다.
					// (화면이 확대돼도 총은 같은 크기로 그려지므로, 그대로 두면 확대된 풍경 위에 화염만 엄청나게 커 보인다)
					// 쐈다는 느낌은 주변이 밝아지는 것(MuzzleLight)과 반동이 준다
					// 소음기를 달았을 때도 화염은 없다
					if (throughScope || layout.hideFlash()) {
						if (latest >= 0) {
							flashDrawn[latest] = true;
						}
						hide(matrix, anim.muzzle());
					} else if (live && latest >= 0 && (sinceShot < FLASH_MS || !flashDrawn[latest])) {
						flashDrawn[latest] = true;
						// 화염 모델은 HK416 의 총구 자리에 그려져 있다. 총구가 다른 곳에 있는 총은 그만큼 옮긴다
						matrix.translation((anim.muzzle().x() - FLASH_MODEL_MUZZLE.x()) * PX, (anim.muzzle().y() - FLASH_MODEL_MUZZLE.y()) * PX,
								(anim.muzzle().z() - FLASH_MODEL_MUZZLE.z()) * PX);
						// 텍스처 색 그대로 나오도록 직접 그린다 (모델로 그리면 음영이 섞인다)
						layers[i].setupSpecialModel(MuzzleFlashRenderer.INSTANCE, null);
					} else {
						hide(matrix, anim.muzzle());
					}
				}
				default -> {
					continue;
				}
			}
			layers[i].setLocalTransform(matrix);
		}

		// 조준점: 파츠 레이어의 마지막. 눈이 조준축 근처에 있을 때만 보이는데, 그 판단은 그리는 쪽(ReticleRenderer)이 한다
		// (기본 레이어 뒤에는 기계식 조준기 또는 파츠 레이어들이 오고, 조준점용 빈 레이어는 그중 맨 마지막이다)
		// 스코프를 들여다보는 동안 렌즈로 보이는 범위 안에 있는 면을 아예 그리지 않는다. 그러면 다 그려진 화면의 렌즈 자리에는
		// 월드만 남고, 렌즈는 그 화면을 그대로 쓴다 (ScopeLens). 바닐라와 셰이더 모드가 같은 방식이다.
		// 눈이 실제로 조준축 위에 있을 때만 한다. 조준 중이어도 재장전처럼 총이 돌아가 있으면, 빼 버린 면의 자리가
		// 옆에서 그대로 드러나 총에 구멍이 난 것처럼 보인다 (그때는 렌즈가 어두워서 너머가 보이지도 않는다)
		if (throughScope) {
			ScopeView.clear(layers, layerCount, names.size(), layout.sightFirst(), layout.sightCount(), layout.offsets(),
					sight, refs, partOffset, layout.magazineFirst(), layout.magazineCount());
		} else {
			ScopeView.restore(layers, layerCount);
		}
		if (live && sight != null && sight.reticle() != null
				&& layout.sightFirst() >= 0 && layerCount - 1 >= layout.sightFirst() + layout.sightCount()) {
			ReticleRenderer.INSTANCE.set(sight);
			layers[layerCount - 1].setupSpecialModel(ReticleRenderer.INSTANCE, null);
		}
	}

	/** 펌프가 지금 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤): 쏜 뒤의 펌프질과 재장전 끝의 펌프질 가운데 큰 쪽. */
	public static float pumpPulled(GunRefs.Pump pump) {
		long now = now();
		float shot = 0.0F;
		for (int i = 0; i < SHOTS; i++) {
			if (startMs[i] <= now) {
				shot = Math.max(shot, pump.pulled((float) (now - startMs[i])));
			}
		}
		return Math.max(shot, ReloadAnim.pumpPulled());
	}

	/** 쏜 뒤 오른손이 노리쇠 손잡이로 가는 데 걸리는 시간 / 다 밀고 나서 손잡이를 떠나 돌아오는 시간 (밀리초). */
	private static final float BOLT_REACH_MS = 130.0F;
	private static final float BOLT_LEAVE_MS = 180.0F;

	/** 볼트액션: 오른손이 노리쇠 손잡이에 가 있는 정도 (0 = 쥐는 자리, 1 = 손잡이). 쏜 뒤의 조작과 재장전 가운데 큰 쪽. */
	public static float boltReach(GunRefs.Pump pump) {
		long now = now();
		float reach = ReloadAnim.boltReach();
		for (int i = 0; i < SHOTS; i++) {
			if (startMs[i] <= now) {
				reach = Math.max(reach, boltReachAt(pump, (float) (now - startMs[i])));
			}
		}
		return reach;
	}

	/** 쏘고 ms 밀리초 뒤에 오른손이 노리쇠 손잡이에 가 있는 정도. */
	public static float boltReachAt(GunRefs.Pump pump, float ms) {
		// 갈 때는 빨리 뻗어 손잡이에서 멎고(손이 닿자마자 올린다), 돌아올 때는 부드럽게 떠나 부드럽게 쥔다
		float in = 1.0F - Math.clamp((ms - (pump.delayMs() - BOLT_REACH_MS - 8.0F)) / BOLT_REACH_MS, 0.0F, 1.0F);
		float out = Math.clamp((ms - pump.totalMs() - 10.0F) / BOLT_LEAVE_MS, 0.0F, 1.0F);
		return Math.min(1.0F - in * in * in, 1.0F - out * out * (3.0F - 2.0F * out));
	}

	/** 지금 든 총이 쏜 뒤의 펌프질을 하는 중인가 (그동안에는 재장전을 시작하지 않는다). */
	public static boolean pumping() {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		GunRefs.Pump pump = player == null ? null : GunRefs.get(player.getMainHandItem()).map(GunRefs::pump).orElse(null);
		if (pump == null) {
			return false;
		}
		long now = now();
		for (int i = 0; i < SHOTS; i++) {
			if (startMs[i] <= now && now - startMs[i] < pump.totalMs()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 펌프질에 총이 받는 충격. 자세를 정해 놓고 그리로 옮기는 것이 아니라, 실제로 힘이 걸리는 순간에만 충격을 주고
	 * 그 뒤의 움직임은 스프링(어깨와 팔이 받치는 총의 무게)에 맡긴다:
	 * <ul>
	 * <li>펌프가 오가는 동안에는 총에 힘이 걸리지 않는다. 펌프는 관 위를 미끄러질 뿐이고, 그것을 움직이는 힘은 손에서 나온다.
	 * 그래서 총은 펌프를 따라 앞뒤로 오가지 않는다 (따라가게 하면 총이 펌프와 함께 흔들리는 것으로 보인다).</li>
	 * <li>펌프가 뒤끝에 부딪히는 순간, 달리던 펌프의 힘이 총에 실려 총이 어깨 쪽으로 밀린다.
	 * 앞끝에 부딪혀 닫히는 순간에는 반대로 앞으로 채인다. 닫히는 쪽이 더 세다 (용수철을 누르며 끝까지 민다).</li>
	 * <li>펌프는 총열 축보다 아래에 있어서, 뒤로 받는 충격에는 총구가 조금 들리고 앞으로 받는 충격에는 조금 숙는다.
	 * 옆으로는 힘이 걸리지 않는다: 돌리지도 기울이지도 않는다.</li>
	 * <li>충격을 받은 총은 초당 5번쯤의 느린 빠르기로 한 번 지나쳤다가 멎는다 (무거운 것이 받치는 팔 위에서 출렁이는 빠르기).
	 * 빠르게 여러 번 떨리면 가벼운 것이 떠는 것으로 보이고, 지나침 없이 솟았다 꺼지면 누가 밀었다 놓는 것으로 보인다.</li>
	 * <li>같은 순간 화면(머리)도 조금 따라 움직인다 (FireControl.pumpJolt): 총만 움직이고 화면이 가만히 있으면 총이 손안에서 따로 노는 것으로 보인다.</li>
	 * </ul>
	 */
	private static final float PUMP_STIFFNESS = 1100.0F;
	private static final float PUMP_DAMPING = 30.0F;
	/** 뒤끝에 부딪힐 때 / 닫힐 때 총이 받는 충격: 앞뒤 (블록/초, 뒤가 +), 총구 들림 (도/초, 위가 +). */
	private static final float PUMP_STOP_BACK = 1.0F;
	private static final float PUMP_STOP_PITCH = 26.0F;
	private static final float PUMP_SHUT_BACK = -1.35F;
	private static final float PUMP_SHUT_PITCH = -44.0F;
	/** 같은 순간 화면이 받는 충격 (도/초, 아래가 +). */
	private static final float PUMP_STOP_VIEW = -10.0F;
	private static final float PUMP_SHUT_VIEW = 16.0F;
	private static float pumpBack;
	private static float pumpBackVelocity;
	private static float pumpPitch;
	private static float pumpPitchVelocity;
	private static float pumpWas;
	/**
	 * 펌프질하는 동안 총을 왼쪽으로 살짝 기울인다 (도): 당기는 팔꿈치가 몸 쪽으로 내려오며 총이 그쪽으로 눕는다.
	 * 총열 축을 중심으로 기울이기만 한다: 총구는 제자리에 있다 (총구가 옆으로 돌아가면 비스듬히 당기는 것으로 보인다).
	 * 펌프를 그대로 따르지 않고 늦게, 부드럽게 따라간다.
	 */
	private static final float PUMP_TILT = 6.0F;
	private static final float PUMP_TILT_STIFFNESS = 380.0F;
	private static final float PUMP_TILT_DAMPING = 28.0F;
	/** 총열 축의 높이 (총 가운데에서, 블록). */
	private static final float PUMP_BORE_Y = 0.0875F;
	private static float pumpTilt;
	private static float pumpTiltVelocity;
	private static long pumpNanos;

	public static void applyPumpPose(com.mojang.blaze3d.vertex.PoseStack poseStack, GunRefs refs, float mirror, float aim) {
		GunRefs.Pump pump = refs.pump();
		if (pump == null) {
			return;
		}
		long nanos = System.nanoTime();
		float dt = Math.clamp((nanos - pumpNanos) / 1.0E9F, 0.0F, 0.1F);
		pumpNanos = nanos;
		// 펌프가 끝에 닿는 순간을 잡는다 (쏜 뒤의 펌프질과 재장전의 펌프질 모두)
		float pulled = pumpPulled(pump);
		if (pump.bolt() != null) {
			applyBoltPose(poseStack, pump, pulled, dt, mirror);
			return;
		}
		if (pulled >= 0.999F && pumpWas < 0.999F) {
			pumpBackVelocity += PUMP_STOP_BACK;
			pumpPitchVelocity += PUMP_STOP_PITCH;
			com.ballistic.client.FireControl.pumpJolt(PUMP_STOP_VIEW);
		} else if (pulled <= 0.001F && pumpWas > 0.001F) {
			pumpBackVelocity += PUMP_SHUT_BACK;
			pumpPitchVelocity += PUMP_SHUT_PITCH;
			com.ballistic.client.FireControl.pumpJolt(PUMP_SHUT_VIEW);
		}
		pumpWas = pulled;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			pumpBackVelocity += (-pumpBack * PUMP_STIFFNESS - pumpBackVelocity * PUMP_DAMPING) * step;
			pumpBack += pumpBackVelocity * step;
			pumpPitchVelocity += (-pumpPitch * PUMP_STIFFNESS - pumpPitchVelocity * PUMP_DAMPING) * step;
			pumpPitch += pumpPitchVelocity * step;
			pumpTiltVelocity += ((pulled - pumpTilt) * PUMP_TILT_STIFFNESS - pumpTiltVelocity * PUMP_TILT_DAMPING) * step;
			pumpTilt += pumpTiltVelocity * step;
		}
		if (pumpBack == 0.0F && pumpPitch == 0.0F && pumpTilt == 0.0F) {
			return;
		}
		poseStack.translate(0.0F, 0.0F, pumpBack);
		poseStack.rotateDegrees(com.mojang.math.Axis.XP, pumpPitch);
		poseStack.translate(0.0F, PUMP_BORE_Y, 0.0F);
		poseStack.rotateDegrees(com.mojang.math.Axis.ZP, mirror * PUMP_TILT * pumpTilt);
		poseStack.translate(0.0F, -PUMP_BORE_Y, 0.0F);
	}

	/*
	 * 볼트액션의 노리쇠 조작에 총이 받는 힘. 펌프와 같은 생각이다: 힘이 걸리는 순간에만 충격을 주고 나머지는 스프링에 맡긴다.
	 * 총은 어깨에 붙인 채이고 겨눈 곳을 떠나지 않는다 (크게 내리거나 돌리지 않는다).
	 *  - 손잡이를 쳐 올리는 순간: 오른쪽에 달린 손잡이를 밑에서 쳐 올리므로 총의 윗면이 왼쪽으로 넘어가려 한다. 손잡이가 올라가 있는
	 *    동안에는 그 손에 얹힌 힘으로 조금 기울어 있다 (총열 축 둘레로만; 총구는 제자리)
	 *  - 노리쇠가 뒤끝에 걸리는 순간: 총이 어깨 쪽으로 밀리고 총구가 조금 들린다
	 *  - 밀어 닫는 순간: 앞으로 채이고 총구가 숙는다. 이쪽이 더 세다
	 *  - 손잡이를 내리치는 순간: 기울었던 총이 튕기듯 바로 서고 총구가 조금 더 눌린다
	 */
	private static final float BOLT_STOP_BACK = 1.5F;
	private static final float BOLT_STOP_PITCH = 24.0F;
	private static final float BOLT_SHUT_BACK = -1.8F;
	private static final float BOLT_SHUT_PITCH = -34.0F;
	private static final float BOLT_STOP_VIEW = -8.0F;
	private static final float BOLT_SHUT_VIEW = 13.0F;
	/** 손잡이가 올라가 있는 동안 기운 각도 (도) / 쳐 올리는 순간과 내리치는 순간의 충격 (기운 정도/초) / 내리칠 때 총구가 눌리는 충격 (도/초). */
	private static final float BOLT_TILT = 5.0F;
	private static final float BOLT_LIFT_KICK = 9.0F;
	private static final float BOLT_LOWER_KICK = -7.0F;
	private static final float BOLT_LOWER_PITCH = -14.0F;
	private static float boltLiftWas;
	private static float boltSlideWas;

	private static void applyBoltPose(com.mojang.blaze3d.vertex.PoseStack poseStack, GunRefs.Pump pump, float pulled, float dt, float mirror) {
		float lift = pump.lift(pulled);
		float slide = pump.slide(pulled);
		if (lift >= 0.6F && boltLiftWas < 0.6F) {
			pumpTiltVelocity += BOLT_LIFT_KICK;
		} else if (lift <= 0.02F && boltLiftWas > 0.02F) {
			pumpTiltVelocity += BOLT_LOWER_KICK;
			pumpPitchVelocity += BOLT_LOWER_PITCH;
		}
		if (slide >= 0.999F && boltSlideWas < 0.999F) {
			pumpBackVelocity += BOLT_STOP_BACK;
			pumpPitchVelocity += BOLT_STOP_PITCH;
			com.ballistic.client.FireControl.pumpJolt(BOLT_STOP_VIEW);
		} else if (slide <= 0.001F && boltSlideWas > 0.001F) {
			pumpBackVelocity += BOLT_SHUT_BACK;
			pumpPitchVelocity += BOLT_SHUT_PITCH;
			com.ballistic.client.FireControl.pumpJolt(BOLT_SHUT_VIEW);
		}
		boltLiftWas = lift;
		boltSlideWas = slide;
		pumpWas = pulled;
		for (float remaining = dt; remaining > 0.0F; remaining -= 1.0F / 240.0F) {
			float step = Math.min(remaining, 1.0F / 240.0F);
			pumpBackVelocity += (-pumpBack * PUMP_STIFFNESS - pumpBackVelocity * PUMP_DAMPING) * step;
			pumpBack += pumpBackVelocity * step;
			pumpPitchVelocity += (-pumpPitch * PUMP_STIFFNESS - pumpPitchVelocity * PUMP_DAMPING) * step;
			pumpPitch += pumpPitchVelocity * step;
			pumpTiltVelocity += ((lift - pumpTilt) * PUMP_TILT_STIFFNESS - pumpTiltVelocity * PUMP_TILT_DAMPING) * step;
			pumpTilt += pumpTiltVelocity * step;
		}
		if (pumpBack == 0.0F && pumpPitch == 0.0F && pumpTilt == 0.0F) {
			return;
		}
		poseStack.translate(0.0F, 0.0F, pumpBack);
		poseStack.rotateDegrees(com.mojang.math.Axis.XP, pumpPitch);
		poseStack.translate(0.0F, PUMP_BORE_Y, 0.0F);
		poseStack.rotateDegrees(com.mojang.math.Axis.ZP, mirror * BOLT_TILT * pumpTilt);
		poseStack.translate(0.0F, -PUMP_BORE_Y, 0.0F);
	}

	/** 총을 바꿔 들면 이전 총의 사격 기록을 지운다 (새로 든 펌프 샷건이 남의 사격으로 펌프질하지 않게). */
	public static void reset() {
		for (int i = 0; i < SHOTS; i++) {
			startMs[i] = Long.MIN_VALUE / 2;
		}
	}

	/** 0(전진) ~ 1(완전 후퇴). */
	private static float boltPosition(float ms, float backMs, float returnMs) {
		if (ms < backMs) {
			return ms / backMs;
		}
		float back = (ms - backMs) / returnMs;
		return back < 1.0F ? 1.0F - back * back : 0.0F;
	}

	private static void casing(Matrix4f matrix, GunRefs.Anim anim, int slot, long now, boolean live) {
		float age = slot < SHOTS ? (now - startMs[slot] - anim.casingDelayMs()) / 1000.0F : -1.0F;
		if (!live || age < 0.0F || age > CASING_LIFE) {
			hide(matrix, anim.casingCenter());
			return;
		}
		Vector3f velocity = casingVelocity[slot];
		Vector3f start = anim.ejectPosition();
		matrix.translation(
				(start.x() + velocity.x() * age) * PX,
				(start.y() + velocity.y() * age - 0.5F * CASING_GRAVITY * age * age) * PX,
				(start.z() + velocity.z() * age) * PX)
				.rotateY(casingSpin[slot] * age)
				.rotateX(casingTumble[slot] * age);
		back(matrix, anim.casingCenter());
	}

	/** pivot(모델 단위)을 중심으로 하는 변환의 앞부분. 뒤에 회전·크기를 붙이고 back 으로 닫는다. */
	private static Matrix4f about(Matrix4f matrix, Vector3f pivot) {
		return matrix.translation(pivot.x() * PX, pivot.y() * PX, pivot.z() * PX);
	}

	private static void back(Matrix4f matrix, Vector3f pivot) {
		matrix.translate(-pivot.x() * PX, -pivot.y() * PX, -pivot.z() * PX);
	}

	/** 안 보이게: pivot 자리에서 아주 작게 줄인다 (총열·약실 안이라 가려진다). */
	private static void hide(Matrix4f matrix, Vector3f pivot) {
		about(matrix, pivot).scale(HIDDEN_SCALE);
		back(matrix, pivot);
	}
}
