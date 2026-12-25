package com.ballistic.client.render;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.ballistic.Ballistic;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector3f;

/**
 * 총기 파츠의 기준점 데이터 (assets/&lt;namespace&gt;/part/&lt;item&gt;.json). 좌표는 파츠 모델 기준의 모델 단위(1/16 블록).
 * 파츠 모델은 하나뿐이고, 어느 총에 달리든 mount 점을 그 총의 장착 지점(GunRefs.mounts)에 맞춰 옮겨 그린다.
 *
 * @param slot         끼우는 자리 (총의 mounts 에서 찾는 이름)
 * @param mount        총의 장착 지점에 맞닿는 점
 * @param sightPoint   정조준 기준점 (조준기 파츠). 조준점 그림도 여기에 뜬다
 * @param eyeDistance  눈에서 기준점까지의 거리 (블록)
 * @param fovScale     정조준 시야각 배율
 * @param reticle      조준선의 모양. 조준선을 띄우지 않는 파츠는 null
 * @param windowRadius 조준점이 보이는 창의 반지름 (모델 단위)
 * @param lens         배율 스코프의 렌즈. 배율이 없는 조준기는 null
 * @param window       배율이 없는 조준기의 창 모양. 없으면 null
 * @param leftHand     이 파츠를 달면 받치는 손이 쥐는 자리 (손잡이 파츠). 손의 자리를 바꾸지 않는 파츠는 null
 */
public record PartRefs(String slot, Vector3f mount, Vector3f sightPoint, float eyeDistance, float fovScale, Reticle reticle,
		float windowRadius, Lens lens, GunRefs.Hand leftHand, Window window) {
	/**
	 * 배율이 없는 조준기의 창 (조준선 기준, 모델 단위): 모서리가 둥근 네모. 이 안에 유리의 느낌을 그린다.
	 *
	 * @param halfWidth 반폭
	 * @param yMin      아랫변의 높이 (조준선보다 아래면 음수)
	 * @param yMax      윗변의 높이
	 * @param corner    위 모서리의 둥글기 (반지름)
	 * @param cornerBottom 아래 모서리의 둥글기. 창틀의 아래가 각진 조준기는 0 에 가깝다 (적지 않으면 위와 같다)
	 */
	public record Window(float halfWidth, float yMin, float yMax, float corner, float cornerBottom) {
	}

	/**
	 * 배율 스코프의 렌즈: 조준면 앞(총구 쪽)에 놓인 원판. 그 안에만 확대된 장면이 보인다.
	 *
	 * @param radius        렌즈의 반지름 (모델 단위)
	 * @param magnification 배율
	 * @param depth         조준면에서 총구 쪽으로 들어간 거리 (모델 단위). 렌즈가 접안부의 구멍 안쪽에 있어야
	 *                      비스듬히 볼 때 렌즈와 테 사이가 벌어져 보이지 않는다
	 * @param apertureRadius 렌즈를 들여다보는 구멍 입구의 반지름 (모델 단위). 0 이면 따로 없다
	 * @param apertureDepth  그 입구가 조준면에서 총구 쪽으로 들어간 거리 (모델 단위). 렌즈보다는 눈 쪽이다
	 * @param distortion     렌즈 왜곡의 세기. 0 이면 없고, 음수면 가장자리로 갈수록 상이 늘어난다 (가장자리에서 이 비율만큼)
	 * @param minMagnification 가변 배율 스코프의 최소 배율. 0 이면 배율이 고정이다 (magnification 이 최대 배율)
	 */
	public record Lens(float radius, float magnification, float depth, float apertureRadius, float apertureDepth,
			float distortion, float minMagnification) {
		/** 조준 중에 배율을 바꿀 수 있는가. */
		public boolean variable() {
			return this.minMagnification >= 1.0F && this.minMagnification < this.magnification;
		}
	}

	private static Lens lens(JsonObject json) {
		return new Lens(number(json, "radius"), number(json, "magnification"), number(json, "depth"),
				number(json, "aperture_radius"), number(json, "aperture_depth"), number(json, "distortion"),
				number(json, "min_magnification"));
	}

	/**
	 * 조준선의 모양 (모델 단위, 정조준 거리에서 보았을 때의 크기). 그림 없이 도형으로 직접 그리므로 해상도와 상관없이 선명하다.
	 * 쓰지 않는 요소는 0 이다.
	 *
	 * @param dot       가운데 점의 반지름
	 * @param ring      원의 반지름 (선의 가운데)
	 * @param ringWidth 원의 선 굵기
	 * @param tickIn    원 바깥 네 방향 눈금이 시작하는 거리
	 * @param tickOut   눈금이 끝나는 거리
	 * @param tickWidth 눈금의 굵기
	 * @param ringGap   원의 아래쪽이 트인 각도 (도, 전체). 0 이면 닫힌 원. 배율 스코프의 조준선에서만 쓴다
	 * @param dropSpacing 가운데 점 아래로 내려가는 거리 보정 눈금의 간격. 배율 스코프의 조준선에서만 쓴다
	 * @param dropWidth 맨 위 눈금의 폭 (아래로 갈수록 줄어든다)
	 * @param dropCount 눈금의 개수
	 * @param dropThickness 눈금의 굵기
	 * @param dropStart 가운데에서 첫 눈금까지의 거리
	 * @param dropGrowth 눈금마다 간격이 늘어나는 양 (먼 거리일수록 탄이 더 떨어지는 것을 흉내 낸다)
	 * @param stemWidth 첫 눈금부터 마지막 눈금까지 잇는 세로선의 굵기. 0 이면 없다
	 * @param chevronHeight 셰브론(∧)의 높이. 꼭짓점이 조준점이다. 0 이면 없다. 배율 스코프의 조준선에서만 쓴다
	 * @param chevronWidth 셰브론의 아래쪽이 벌어진 반폭
	 * @param chevronThickness 셰브론의 선 굵기
	 * @param tickUp    위쪽 눈금(세로선)이 끝나는 거리. 0 이면 다른 방향과 같다. 배율 스코프의 조준선에서만 쓴다
	 * @param stemStart 세로선이 시작하는 곳 (가운데에서의 거리). 적지 않으면 첫 눈금부터
	 * @param sideCount 가로선 위 좌우 눈금의 개수 (한쪽). 배율 스코프의 조준선에서만 쓴다
	 * @param sideSpacing 그 눈금의 간격
	 * @param sideHeight 그 눈금의 높이
	 * @param postStart 바깥쪽 굵은 기둥(좌·우·아래)이 시작하는 거리. 0 이면 기둥이 없다
	 * @param postWidth 기둥의 굵기
	 * @param dropTaper 아래 눈금이 하나 내려갈 때마다 폭이 줄어드는 비율 (0 이면 모두 같은 폭)
	 * @param milDot    밀닷의 점 반지름. 0 보다 크면 좌우 눈금 대신 둥근 점을 네 방향에 sideCount 개씩 찍고, 기둥도 네 방향에 둔다
	 * @param color     조준선의 색 (0~1). 적지 않으면 빨강. 빛을 내지 않고 유리에 새긴 조준선은 검정이다
	 * @param litColor  가운데의 빛나는 부분의 색. 새긴 조준선 한가운데만 불이 들어오는 스코프에 쓴다
	 * @param litRadius 그 빛나는 부분의 반지름. 0 이면 없다
	 */
	public record Reticle(float dot, float ring, float ringWidth, float tickIn, float tickOut, float tickWidth, float ringGap,
			float dropSpacing, float dropWidth, float dropCount, float dropThickness, float dropStart, float dropGrowth,
			float stemWidth, float chevronHeight, float chevronWidth, float chevronThickness, float tickUp, float stemStart, float sideCount,
			float sideSpacing, float sideHeight, float postStart, float postWidth, float dropTaper, float milDot,
			Vector3f color, Vector3f litColor, float litRadius) {
		/** 조준선 전체가 들어가는 원의 반지름. */
		public float radius() {
			float drops = this.dropCount <= 0.0F ? 0.0F : this.dropStart + this.dropSpacing * (this.dropCount - 1.0F)
					+ this.dropGrowth * (this.dropCount - 1.0F) * (this.dropCount - 2.0F) * 0.5F;
			return Math.max(Math.max(this.dot, Math.max(drops, this.chevronHeight)),
					Math.max(this.ring + this.ringWidth * 0.5F, this.tickOut));
		}
	}

	private static Reticle reticle(JsonObject json) {
		if (json == null) {
			return null;
		}
		return new Reticle(number(json, "dot"), number(json, "ring"), number(json, "ring_width"), number(json, "tick_in"),
				number(json, "tick_out"), number(json, "tick_width"), number(json, "ring_gap"), number(json, "drop_spacing"),
				number(json, "drop_width"), number(json, "drop_count"), number(json, "drop_thickness"),
				// 첫 눈금의 자리를 따로 적지 않으면 간격만큼 떨어진 곳
				json.has("drop_start") ? number(json, "drop_start") : number(json, "drop_spacing"),
				number(json, "drop_growth"), number(json, "stem_width"), number(json, "chevron_height"),
				number(json, "chevron_width"), number(json, "chevron_thickness"), number(json, "tick_up"),
				json.has("stem_start") ? number(json, "stem_start")
						: json.has("drop_start") ? number(json, "drop_start") : number(json, "drop_spacing"),
				number(json, "side_count"), number(json, "side_spacing"), number(json, "side_height"),
				number(json, "post_start"), number(json, "post_width"),
				json.has("drop_taper") ? number(json, "drop_taper") : 0.22F, number(json, "mil_dot"),
				color(json, "color"), color(json, "lit_color"), number(json, "lit_radius"));
	}

	/** 색 (0~1 의 빨강·초록·파랑). 적지 않으면 조준기의 빨간 빛. */
	private static Vector3f color(JsonObject json, String key) {
		if (!json.has(key)) {
			return new Vector3f(1.0F, 0.17F, 0.14F);
		}
		JsonArray array = json.getAsJsonArray(key);
		return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
	}

	private static float number(JsonObject json, String key) {
		return json.has(key) ? json.get(key).getAsFloat() : 0.0F;
	}

	private static final Map<Identifier, Optional<PartRefs>> CACHE = new HashMap<>();

	public static Optional<PartRefs> get(Identifier itemId) {
		return CACHE.computeIfAbsent(itemId, PartRefs::load);
	}

	/** 리소스 다시 불러오기(F3+T) 때 호출. */
	public static void invalidate() {
		CACHE.clear();
	}

	private static Optional<PartRefs> load(Identifier itemId) {
		Identifier file = Identifier.fromNamespaceAndPath(itemId.getNamespace(), "part/" + itemId.getPath() + ".json");
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
		if (resource.isEmpty()) {
			return Optional.empty();
		}
		try (Reader reader = resource.get().openAsReader()) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			return Optional.of(new PartRefs(
					root.get("slot").getAsString(),
					vec(root.getAsJsonArray("mount")),
					// 조준기가 아닌 파츠에는 조준 기준이 없다
					root.has("sight_point") ? vec(root.getAsJsonArray("sight_point")) : new Vector3f(),
					number(root, "eye_distance"),
					number(root, "fov_scale"),
					reticle(root.getAsJsonObject("reticle")),
					number(root, "window_radius"),
					root.has("lens") ? lens(root.getAsJsonObject("lens")) : null,
					root.has("left_hand") ? hand(root.getAsJsonObject("left_hand")) : null,
					root.has("window") ? window(root.getAsJsonObject("window")) : null));
		} catch (Exception e) {
			Ballistic.LOGGER.error("Failed to load part refs {}", file, e);
			return Optional.empty();
		}
	}

	private static Window window(JsonObject json) {
		return new Window(number(json, "half_width"), number(json, "y_min"), number(json, "y_max"), number(json, "corner"),
				json.has("corner_bottom") ? number(json, "corner_bottom") : number(json, "corner"));
	}

	/** 손의 자리: 손 중심과 팔 방향 (GunRefs.Hand 와 같다). 팔의 크기는 총의 것을 쓰므로 여기서는 0 이다. */
	private static GunRefs.Hand hand(JsonObject json) {
		return new GunRefs.Hand(vec(json.getAsJsonArray("hand_center")), vec(json.getAsJsonArray("rotation")), 0.0F);
	}

	private static Vector3f vec(JsonArray array) {
		return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
	}
}
