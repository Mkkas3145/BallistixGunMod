package com.ballistic.client.render;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.ballistic.Ballistic;
import com.ballistic.ModComponents;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * 총기 모델의 기준점 데이터 (assets/&lt;namespace&gt;/gun/&lt;item&gt;.json).
 * 좌표는 모델 단위(1/16 블록)이며 blockbench/gen_hk416.py 가 만들어 준다.
 */
public record GunRefs(Display firstPersonRight, Display firstPersonLeft, Vector3f firstPersonOffset, Aim aim,
		Map<String, Vector3f> mounts, Map<String, Vector3f> mountRotations, Hand rightHand, Hand leftHand, Anim anim,
		boolean rackReload, Selector selector, boolean pressReload, Vector3f reloadOffset, float reloadPush, Vector3f reloadTurn, boolean ownMagazine, Vector3f reloadShift,
		boolean carryReload, Vector3f reloadCatchOffset, float handleHold, Slap slap, float reloadTilt, float muzzleFlip,
		float aimFlip, boolean sightOnSlide, Map<Identifier, Identifier> partAlias,
		Vector3f flipPivot, float flipHold, int slideExtras, Sprint sprint, float flipSlow, Cylinder cylinder, Pump pump, float kick, Break breakAction) {
	/**
	 * 꺾는 총 (break). 레이어 "barrels" 가 hinge 를 지나는 가로축을 중심으로 open 도만큼 총구를 아래로 꺾는다.
	 * breech = 약실의 입 (셸이 튀어나오고 들어가는 자리), hand = 셸을 약실에 밀어 넣는 순간의 왼손 자리, turn = 그때 손의 방향.
	 * hand 는 총의 좌표 그대로다 (총열을 따라 꺾이지 않는다). 받치는 손은 총열(앞덮개)을 쥐고 있어 같이 꺾인다.
	 */
	public record Break(Vector3f hinge, float open, Vector3f breech, Vector3f hand, Vector3f turn) {
	}

	/**
	 * 펌프액션 (pump). 레이어 "pump" 가 쏜 뒤에 뒤로 갔다 온다: 쏘고 delayMs 뒤에 backMs 동안 travel (모델 단위) 만큼 당기고,
	 * holdMs 동안 머물렀다가 returnMs 동안 민다. 받치는 손이 같이 움직인다. 재장전은 셸을 한 발씩 밀어 넣는다 (ReloadAnim):
	 * port = 셸을 장전구에 밀어 넣는 순간의 왼손 자리, shell = 그때 셸의 가운데 (셸 레이어의 모델이 그려진 자리).
	 * eject = 빈 총의 첫 셸을 탄피 구멍에 떨어뜨리는 순간의 왼손 자리, ejectShell = 탄피 구멍 안에 놓인 셸의 가운데.
	 */
	public record Pump(float travel, float delayMs, float backMs, float holdMs, float returnMs, Vector3f port, Vector3f shell,
			Vector3f eject, Vector3f ejectShell, Bolt bolt) {
		/** 당겨진 정도 pulled 가운데 노리쇠 손잡이가 올라간 정도 (0~1). 볼트액션이 아니면 0. */
		public float lift(float pulled) {
			return this.bolt == null ? 0.0F : Math.clamp(pulled / this.bolt.lift(), 0.0F, 1.0F);
		}

		/** 당겨진 정도 pulled 가운데 뒤로 물러난 정도 (0~1). 볼트액션은 손잡이를 다 올린 뒤에야 물러난다. */
		public float slide(float pulled) {
			return this.bolt == null ? pulled : Math.clamp((pulled - this.bolt.lift()) / (1.0F - this.bolt.lift()), 0.0F, 1.0F);
		}

		/** 노리쇠 손잡이의 공이 지금 있는 자리 (모델 단위). */
		public Vector3f handleAt(float pulled) {
			Vector3f at = new Vector3f(this.bolt.handle()).sub(this.bolt.axis());
			at.rotateZ((float) Math.toRadians(this.bolt.turn() * lift(pulled)));
			return at.add(this.bolt.axis()).add(0.0F, 0.0F, this.travel * slide(pulled));
		}

		/** 쏜 뒤 ms 가 지났을 때 펌프가 당겨진 정도 (0 = 앞, 1 = 끝까지 뒤). */
		public float pulled(float ms) {
			float t = ms - this.delayMs;
			if (t <= 0.0F) {
				return 0.0F;
			}
			if (this.bolt != null) {
				return boltPulled(t);
			}
			if (t < this.backMs) {
				float u = t / this.backMs;
				return (float) Math.pow(u, 1.9);            // 잡아챈다: 점점 빨라져서 가장 빠를 때 끝에 턱 걸린다 (끝에서 느려지지 않는다)
			}
			t -= this.backMs + this.holdMs;
			if (t <= 0.0F) {
				return 1.0F;
			}
			if (t < this.returnMs) {
				float u = t / this.returnMs;
				return 1.0F - (float) Math.pow(u, 2.4);     // 세게 민다: 점점 빨라져서 가장 빠를 때 탁 닫힌다
			}
			return 0.0F;
		}

		/**
		 * 볼트액션의 한 번 조작 (t = 조작을 시작한 뒤의 밀리초). 동작마다 제 빠르기가 있다:
		 * 손잡이를 탁 쳐 올리고(빨리 출발해 끝에서 멎는다), 잡아채 당기고(점점 빨라져 끝에 턱 걸린다), 잠깐 머물렀다가,
		 * 세게 밀고(점점 빨라져 탁 닫힌다), 손잡이를 내리친다(점점 빨라져 멈치에 부딪힌다).
		 * 돌려주는 값은 lift / slide 가 다시 둘로 풀어 읽는다.
		 */
		private float boltPulled(float t) {
			float part = this.bolt.lift();
			if (t < this.bolt.liftMs()) {
				float u = 1.0F - t / this.bolt.liftMs();
				return part * (1.0F - u * u * u);
			}
			t -= this.bolt.liftMs();
			if (t < this.backMs) {
				return part + (1.0F - part) * (float) Math.pow(t / this.backMs, 1.7);
			}
			t -= this.backMs + this.holdMs;
			if (t <= 0.0F) {
				return 1.0F;
			}
			if (t < this.returnMs) {
				return part + (1.0F - part) * (1.0F - (float) Math.pow(t / this.returnMs, 2.0));
			}
			t -= this.returnMs;
			if (t < this.bolt.lowerMs()) {
				return part * (1.0F - (float) Math.pow(t / this.bolt.lowerMs(), 1.6));
			}
			return 0.0F;
		}

		/** 쏜 뒤 펌프(노리쇠)를 밀기 시작하는 시각 (밀리초). */
		public float forwardMs() {
			return this.delayMs + (this.bolt == null ? 0.0F : this.bolt.liftMs()) + this.backMs + this.holdMs;
		}

		/** 쏜 뒤 펌프가 다 돌아오기까지의 시간 (밀리초). */
		public float totalMs() {
			return forwardMs() + this.returnMs + (this.bolt == null ? 0.0F : this.bolt.lowerMs());
		}
	}

	/**
	 * 볼트액션 (pump 의 bolt). 레이어 "pump" 가 노리쇠다: 손잡이를 axis(총열 축) 둘레로 turn 도 올린 뒤에 뒤로 당긴다.
	 * lift = 당겨진 정도 가운데 손잡이를 올리는 데 쓰는 앞부분의 비율. 받치는 손은 가만히 있고, 오른손이 손잡이의 공(handle)을
	 * 쥐고 움직인다 (hand = 공에서 오른손의 중심까지, handTurn = 그때 손의 방향).
	 * liftMs, lowerMs = 쏜 뒤의 조작에서 손잡이를 올리는 시간과 내리는 시간 (당기고 미는 시간은 pump 의 back_ms, return_ms).
	 */
	public record Bolt(float turn, float lift, Vector3f axis, Vector3f handle, Vector3f hand, Vector3f handTurn, float liftMs, float lowerMs) {
	}

	/**
	 * 회전식 권총의 실린더 (cylinder). 탄창 레이어가 실린더다: 쏠 때마다 axis 둘레로 한 칸 돌고, 재장전할 때 crane 을 축으로
	 * swing 도만큼 왼쪽으로 젖혀진다. hand 는 실린더를 다루는 왼손의 자리 (모델 단위). 이것이 있으면 쏠 때 탄피가 나오지 않는다.
	 */
	public record Cylinder(Vector3f axis, Vector3f crane, float swing, Vector3f hand) {
	}

	/**
	 * 이 총에서 그 파츠를 대신하는 파츠 (part_alias). 없으면 그대로.
	 * 권총은 레드도트를 제 규격의 작은 모델로 보여 준다: 파츠의 기준점(part/<이름>.json)과 모델을 그 작은 것으로 바꿔 읽는다.
	 */
	public Identifier alias(Identifier part) {
		return part == null ? null : this.partAlias.getOrDefault(part, part);
	}

	/**
	 * 장전손잡이를 당겨 홈에 걸어 두었다가 쳐서 내리는 총 (MP5) 의 수치. 없으면 null.
	 * travel = 손잡이를 당기는 거리 (모델 단위), axisX·axisY = 손잡이가 도는 축 (총열과 나란한 관의 축),
	 * lift = 홈에 걸 때 위로 도는 각도 (도), hand = 손잡이가 앞에 있을 때 그것을 쥔 왼손의 자리.
	 */
	/**
	 * 이 총만의 달리기 자세 (sprint). 없으면 소총의 자세를 쓴다 (GunHandRenderer).
	 * 각도는 도 (오른손잡이 기준: yaw = 총구를 왼쪽으로, pitch = 음수면 총구를 아래로, roll = 음수면 윗면을 몸 쪽으로),
	 * shift 는 블록 단위의 이동 {오른쪽, 위, 뒤}. sway = 발걸음에 맞춰 좌우로 오가는 폭, bounce = 걸음마다 내려앉는 깊이 (블록),
	 * nod = 걸음마다 총구가 더 숙여지는 각도, lean = 옆으로 갈 때 그쪽으로 기우는 각도.
	 */
	public record Sprint(float yaw, float pitch, float roll, Vector3f shift, float sway, float bounce, float nod, float lean) {
	}

	public record Slap(float travel, float axisX, float axisY, float lift, Vector3f hand) {
	}

	/** 이 총에 지금 달린 조준기의 정조준 기준. 조준기 파츠가 없거나 이 총에 달 수 없으면 기계식 조준기의 것. */
	public Aim aim(ItemStack stack) {
		Aim sight = this.sight(stack);
		return sight == null ? this.aim : sight;
	}

	/** 지금 달린 조준기 파츠의 정조준 기준 (총 좌표계로 옮긴 값). 파츠가 없으면 null. */
	public Aim sight(ItemStack stack) {
		Identifier id = this.alias(stack.get(ModComponents.SIGHT));
		PartRefs part = id == null ? null : PartRefs.get(id).orElse(null);
		Vector3f offset = part == null ? null : this.partOffset(part);
		if (offset == null) {
			return null;
		}
		return new Aim(new Vector3f(part.sightPoint()).add(offset), part.eyeDistance(), part.fovScale(), part.reticle(),
				part.windowRadius(), part.lens(), part.window());
	}

	/** 지금 달린 조준기 파츠의 모델을 총 좌표로 옮기는 이동량 (모델 단위). 파츠가 없으면 null. */
	public Vector3f sightOffset(ItemStack stack) {
		Identifier id = this.alias(stack.get(ModComponents.SIGHT));
		PartRefs part = id == null ? null : PartRefs.get(id).orElse(null);
		return part == null ? null : this.partOffset(part);
	}

	/**
	 * 파츠 모델을 이 총의 장착 지점에 놓는 변환 (레이어의 변환과 같은 단위: 블록). 이 총에 그 자리가 없으면 null.
	 * 파츠의 mount 점이 총의 장착 지점에 오고, 그 자리가 기울어 있으면(mount_rotations; 예: 탄창 삽입구) 그 점을 축으로 돈다.
	 * 그래서 파츠 모델은 어느 총에 달리든 곧게 선 제 모양 하나로 충분하다.
	 */
	public org.joml.Matrix4f partMatrix(PartRefs part) {
		Vector3f mount = this.mounts.get(part.slot());
		if (mount == null) {
			return null;
		}
		float px = 1.0F / 16.0F;
		org.joml.Matrix4f matrix = new org.joml.Matrix4f().translation(mount.x() * px, mount.y() * px, mount.z() * px);
		Vector3f turn = this.mountRotations.get(part.slot());
		if (turn != null) {
			matrix.rotateXYZ((float) Math.toRadians(turn.x()), (float) Math.toRadians(turn.y()), (float) Math.toRadians(turn.z()));
		}
		return matrix.translate(-part.mount().x() * px, -part.mount().y() * px, -part.mount().z() * px);
	}

	/** 받치는 손의 자리. 손잡이 파츠가 달려 있으면 그 손잡이를 쥐는 자리, 없으면 핸드가드. */
	public Hand leftHand(ItemStack stack) {
		Identifier id = stack.get(ModComponents.GRIP);
		PartRefs part = id == null ? null : PartRefs.get(id).orElse(null);
		Vector3f offset = part == null || part.leftHand() == null ? null : this.partOffset(part);
		if (offset == null) {
			return this.leftHand;
		}
		return new Hand(new Vector3f(part.leftHand().center()).add(offset), part.leftHand().rotation(), this.leftHand.armPixelScale());
	}

	/** 파츠 모델을 이 총의 장착 지점으로 옮기는 이동량 (모델 단위). 이 총에 그 자리가 없으면 null. */
	public Vector3f partOffset(PartRefs part) {
		Vector3f mount = this.mounts.get(part.slot());
		return mount == null ? null : new Vector3f(mount).sub(part.mount());
	}

	/**
	 * 사격 애니메이션 데이터. layers 는 1인칭 합성 모델의 레이어 이름(순서대로),
	 * 나머지는 모델 단위: 노리쇠 후퇴 거리, 총구 위치, 탄피 모델의 중심, 탄피가 튀어나오는 위치.
	 */
	/** boltBackMs, boltReturnMs: 쏜 뒤 노리쇠(슬라이드)가 물러나는 시간과 돌아오는 시간 (밀리초). casingDelayMs: 쏜 뒤 탄피가 나오기까지의 시간. */
	public record Anim(List<String> layers, float boltTravel, Vector3f muzzle, Vector3f casingCenter, Vector3f ejectPosition,
			float boltBackMs, float boltReturnMs, float casingDelayMs) {
	}

	/**
	 * 정조준: 조준 기준점(모델 단위), 눈에서 그 점까지의 거리(블록), 시야각 배율.
	 * reticle 은 조준기 파츠가 띄우는 조준선의 모양, windowRadius 는 그것이 보이는 창의 반지름(모델 단위)이고,
	 * 기계식 조준기는 각각 null 과 0 이다. lens 는 배율 스코프의 렌즈이고, 배율이 없으면 null 이다.
	 */
	public record Aim(Vector3f sightPoint, float eyeDistance, float fovScale, PartRefs.Reticle reticle, float windowRadius,
			PartRefs.Lens lens, PartRefs.Window window) {
	}

	/** 아이템 모델의 display 변환 (translation 은 모델 단위). */
	public record Display(Vector3f translation, Vector3f rotation, Vector3f scale) {
	}

	/**
	 * 손 기준점: 손 중심 위치, 팔 방향을 정하는 회전([x, y, z] 도, x → y → z 순서로 적용),
	 * 팔 1픽셀의 크기(모델 단위). 팔 비율은 바닐라 그대로 둔다.
	 */
	/**
	 * 조정간: 레이어 "selector" 가 pivot 을 지나는 x 축을 중심으로 돈다. auto / semi 는 그 모드일 때의 각도 (도, 모델에 그려진 자리가 0).
	 * sweep 이면 오른쪽 면의 긴 레버라 손을 떼어 쓸어내린다 (AK 계열), 아니면 엄지로 돌린다 (FireModeAnim).
	 */
	public record Selector(Vector3f pivot, float auto, float semi, boolean sweep) {
		public float angle(com.ballistic.gun.FireMode mode) {
			return mode == com.ballistic.gun.FireMode.SEMI ? this.semi : this.auto;
		}
	}

	public record Hand(Vector3f center, Vector3f rotation, float armPixelScale) {
	}

	private static final Map<Identifier, Optional<GunRefs>> CACHE = new HashMap<>();

	public static Optional<GunRefs> get(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!id.getNamespace().equals(Ballistic.MOD_ID)) {
			return Optional.empty();
		}
		return CACHE.computeIfAbsent(id, GunRefs::load);
	}

	/** 리소스 다시 불러오기(F3+T) 때 호출. */
	public static void invalidate() {
		PartRefs.invalidate();
		CACHE.clear();
	}

	private static Optional<GunRefs> load(Identifier itemId) {
		Identifier file = Identifier.fromNamespaceAndPath(itemId.getNamespace(), "gun/" + itemId.getPath() + ".json");
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
		if (resource.isEmpty()) {
			return Optional.empty();
		}
		try (Reader reader = resource.get().openAsReader()) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			JsonObject display = root.getAsJsonObject("display");
			JsonObject hands = root.getAsJsonObject("hands");
			return Optional.of(new GunRefs(
					display(display.getAsJsonObject("firstperson_righthand")),
					display(display.getAsJsonObject("firstperson_lefthand")),
					vec(root.getAsJsonArray("firstperson_offset"), 0),
					aim(root.getAsJsonObject("aim")),
					mounts(root.getAsJsonObject("mounts")),
					mounts(root.getAsJsonObject("mount_rotations")),
					hand(hands.getAsJsonObject("right")),
					hand(hands.getAsJsonObject("left")),
					anim(root.getAsJsonObject("anim")),
					// 재장전 방식: "rack" 이면 노리쇠 멈치가 없는 총이다 (AK 계열). 탄창을 앞으로 걸어 돌려 끼우고,
					// 빈 총이었으면 장전손잡이를 당겼다 놓는다. 적지 않으면 노리쇠 멈치를 치는 방식 (AR 계열)
					root.has("reload") && root.get("reload").getAsString().startsWith("rack"),
					selector(root.getAsJsonObject("selector")),
					// "press": 노리쇠 멈치가 있되 손바닥으로 치지 않고, 탄창을 꽂은 손이 그대로 올라가 엄지로 누른다 (SCAR)
					root.has("reload") && root.get("reload").getAsString().endsWith("press"),
					// 재장전 모션의 수치는 HK416 의 탄창 자리 기준이다. 탄창이 다른 곳에 있는 총(불펍)은 그 차이를 적는다
					// (모델 단위). reload_push 는 재장전하는 동안 총을 앞으로 내미는 양: 뒤에 있는 탄창이 화면에 들어오게 한다
					root.has("reload_offset") ? vec(root.getAsJsonArray("reload_offset"), 0) : new Vector3f(),
					root.has("reload_push") ? root.get("reload_push").getAsFloat() : 0.0F,
					// reload_turn 은 재장전하는 동안 총을 더 돌리는 양 {피치, 요, 롤} (도). 뒤에 있는 탄창을 몸 앞으로 돌려 온다
					root.has("reload_turn") ? vec(root.getAsJsonArray("reload_turn"), 0) : new Vector3f(),
					// own_magazine: 탄창 규격이 달라서, 탄창 파츠를 달아도 파츠의 모델을 붙이지 않고 총의 아이템 모델이
					// 제 전용 모델로 바꿔 그린다 (items/<총>.json 이 탄창 파츠가 있는지 보고 고른다)
					root.has("own_magazine") && root.get("own_magazine").getAsBoolean(),
					// reload_shift 는 재장전하는 동안 총을 옮겨 드는 양 {오른쪽, 위, 뒤} (블록)
					root.has("reload_shift") ? vec(root.getAsJsonArray("reload_shift"), 0) : new Vector3f(),
					// reload_carry: 탄창이 손잡이 뒤(눈 옆)에 있어 삽입구가 보이지 않는 총. 손이 탄창을 들고 총 앞쪽을 지나
					// 오가는 것을 보여 준다 (ReloadAnim 의 CARRY_MAG)
					root.has("reload_carry") && root.get("reload_carry").getAsBoolean(),
					// reload_catch_offset: 빈 총 재장전의 끝에 왼손이 치는 자리가 HK416 의 노리쇠 멈치에서 벗어난 양 (모델 단위).
					// 적지 않으면 탄창과 같은 만큼 옮겨 간다
					root.has("reload_catch_offset") ? vec(root.getAsJsonArray("reload_catch_offset"), 0)
							: root.has("reload_offset") ? vec(root.getAsJsonArray("reload_offset"), 0) : new Vector3f(),
					// handle_hold: 노리쇠가 뒤에 걸려 있는 동안 장전손잡이도 이만큼(모델 단위) 뒤에 걸려 있다
					root.has("handle_hold") ? root.get("handle_hold").getAsFloat() : 0.0F,
					slap(root.getAsJsonObject("slap")),
					// reload_tilt: 탄창이 뒤로 기운 채 꽂히는 총의 그 각도 (도). 탄창을 뽑고 꽂는 방향이 그만큼 기운다
					root.has("reload_tilt") ? root.get("reload_tilt").getAsFloat() : 0.0F,
					// muzzle_flip: 쏠 때 총구가 들리는 모션의 배율 (적지 않으면 1). 어깨에 대지 않고 손으로만 쥐는 총(권총)은 크게 들린다.
					// aim_flip: 정조준 중에도 그 들림이 남는 비율 (적지 않으면 0: 견착한 총은 곧게 뒤로만 밀린다)
					root.has("muzzle_flip") ? root.get("muzzle_flip").getAsFloat() : 1.0F,
					root.has("aim_flip") ? root.get("aim_flip").getAsFloat() : 0.0F,
					// sight_on_slide: 조준기 파츠가 슬라이드(노리쇠 레이어)에 붙어 있어 쏠 때 같이 움직인다 (권총)
					root.has("sight_on_slide") && root.get("sight_on_slide").getAsBoolean(),
					aliases(root.getAsJsonObject("part_alias")),
					// flip_pivot: 총구가 들릴 때 총이 도는 중심 {x, y, z} (블록, 총 가운데 기준). 적지 않으면 어깨 견착 부근 (FireControl).
					// 권총은 손목에서 꺾이므로 손잡이 가까이에 둔다: 멀리 두면 같은 각도라도 총이 통째로 떠오르기만 하고 총구가 들려 보이지 않는다
					root.has("flip_pivot") ? vec(root.getAsJsonArray("flip_pivot"), 0) : null,
					// flip_hold: 한 발마다 손목으로 받는 총구 들림 (도/초의 충격; FireControl 의 FLIP_SPRING 에 실린다. 적지 않으면 0).
					// muzzle_flip 의 들림은 0.1초 만에 끝나서 그것만으로는 스쳐 지나가듯 보인다. 이것은 조금 더 길게, 그래도 빠르게 회복한다
					root.has("flip_hold") ? root.get("flip_hold").getAsFloat() : 0.0F,
					// slide_extras: 이름 붙은 레이어 뒤에 붙은 총의 조건부 레이어 가운데, 앞의 이만큼은 슬라이드(노리쇠 레이어)와
					// 같이 움직인다 (슬라이드 위의 기계식 조준기). 조준기 파츠를 달면 그 레이어는 없다
					root.has("slide_extras") ? root.get("slide_extras").getAsInt() : 0,
					sprint(root.getAsJsonObject("sprint")),
					// flip_slow: 무거운 총의 총구 들림 (도/초의 충격; FireControl 의 FLIP_SLOW_SPRING 에 실린다. 적지 않으면 0).
					// flip_hold 와 달리 천천히 올라가 천천히 내려온다 (약 0.07초에 꼭대기, 0.3초 남짓에 걸쳐 회복)
					root.has("flip_slow") ? root.get("flip_slow").getAsFloat() : 0.0F,
					cylinder(root.getAsJsonObject("cylinder")),
					pump(root.getAsJsonObject("pump")),
					// kick: 한 발의 충격 전체의 배율 (적지 않으면 1). 총이 뒤로 밀리는 양, 화면이 차이는 양, 시야가 넓어지는 양이 모두 커진다.
					// 한 발이 묵직한 총(산탄총)에 쓴다
					root.has("kick") ? root.get("kick").getAsFloat() : 1.0F,
					breakAction(root.getAsJsonObject("break"))));
		} catch (Exception e) {
			Ballistic.LOGGER.error("Failed to load gun refs {}", file, e);
			return Optional.empty();
		}
	}

	private static Map<Identifier, Identifier> aliases(JsonObject json) {
		Map<Identifier, Identifier> out = new java.util.HashMap<>();
		if (json != null) {
			for (var entry : json.entrySet()) {
				out.put(Identifier.parse(entry.getKey()), Identifier.parse(entry.getValue().getAsString()));
			}
		}
		return out;
	}

	private static Break breakAction(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Break(vec(json.getAsJsonArray("hinge"), 0), json.get("open").getAsFloat(), vec(json.getAsJsonArray("breech"), 0),
				vec(json.getAsJsonArray("hand"), 0), vec(json.getAsJsonArray("turn"), 0));
	}

	private static Pump pump(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Pump(json.get("travel").getAsFloat(), json.get("delay_ms").getAsFloat(), json.get("back_ms").getAsFloat(),
				json.get("hold_ms").getAsFloat(), json.get("return_ms").getAsFloat(), vec(json.getAsJsonArray("port"), 0),
				vec(json.getAsJsonArray("shell"), 0), vec(json.getAsJsonArray("eject"), 0), vec(json.getAsJsonArray("eject_shell"), 0),
				json.has("bolt") && json.get("bolt").getAsBoolean() ? new Bolt(json.get("turn").getAsFloat(), json.get("lift").getAsFloat(),
						vec(json.getAsJsonArray("axis"), 0), vec(json.getAsJsonArray("handle"), 0), vec(json.getAsJsonArray("hand"), 0), vec(json.getAsJsonArray("hand_turn"), 0),
						json.get("lift_ms").getAsFloat(), json.get("lower_ms").getAsFloat()) : null);
	}

	private static Cylinder cylinder(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Cylinder(vec(json.getAsJsonArray("axis"), 0), vec(json.getAsJsonArray("crane"), 0), json.get("swing").getAsFloat(),
				vec(json.getAsJsonArray("hand"), 0));
	}

	private static Sprint sprint(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Sprint(json.get("yaw").getAsFloat(), json.get("pitch").getAsFloat(), json.get("roll").getAsFloat(),
				vec(json.getAsJsonArray("shift"), 0), json.get("sway").getAsFloat(), json.get("bounce").getAsFloat(),
				json.get("nod").getAsFloat(), json.get("lean").getAsFloat());
	}

	private static Slap slap(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Slap(json.get("travel").getAsFloat(), json.getAsJsonArray("axis").get(0).getAsFloat(),
				json.getAsJsonArray("axis").get(1).getAsFloat(), json.get("lift").getAsFloat(), vec(json.getAsJsonArray("hand"), 0));
	}

	private static Display display(JsonObject json) {
		return new Display(
				vec(json.getAsJsonArray("translation"), 0),
				vec(json.getAsJsonArray("rotation"), 0),
				vec(json.getAsJsonArray("scale"), 1));
	}

	private static Aim aim(JsonObject json) {
		return new Aim(
				vec(json.getAsJsonArray("sight_point"), 0),
				json.get("eye_distance").getAsFloat(),
				json.get("fov_scale").getAsFloat(), null, 0.0F, null, null);
	}

	/** 파츠 장착 지점: 자리 이름 → 위치 (모델 단위). */
	private static Map<String, Vector3f> mounts(JsonObject json) {
		Map<String, Vector3f> mounts = new HashMap<>();
		if (json != null) {
			json.entrySet().forEach(entry -> mounts.put(entry.getKey(), vec(entry.getValue().getAsJsonArray(), 0)));
		}
		return Map.copyOf(mounts);
	}

	private static Selector selector(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Selector(vec(json.getAsJsonArray("pivot"), 0), json.get("auto").getAsFloat(), json.get("semi").getAsFloat(),
				json.has("style") && json.get("style").getAsString().equals("sweep"));
	}

	private static Anim anim(JsonObject json) {
		if (json == null) {
			return null;
		}
		List<String> layers = new ArrayList<>();
		json.getAsJsonArray("layers").forEach(e -> layers.add(e.getAsString()));
		return new Anim(
				List.copyOf(layers),
				json.get("bolt_travel").getAsFloat(),
				vec(json.getAsJsonArray("muzzle"), 0),
				vec(json.getAsJsonArray("casing_center"), 0),
				vec(json.getAsJsonArray("eject_position"), 0),
				json.has("bolt_back_ms") ? json.get("bolt_back_ms").getAsFloat() : 22.0F,
				json.has("bolt_return_ms") ? json.get("bolt_return_ms").getAsFloat() : 40.0F,
				json.has("casing_delay_ms") ? json.get("casing_delay_ms").getAsFloat() : 15.0F);
	}

	private static Hand hand(JsonObject json) {
		return new Hand(
				vec(json.getAsJsonArray("hand_center"), 0),
				vec(json.getAsJsonArray("rotation"), 0),
				json.get("arm_pixel_scale").getAsFloat());
	}

	private static Vector3f vec(JsonArray array, float fallback) {
		if (array == null) {
			return new Vector3f(fallback);
		}
		return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
	}
}
