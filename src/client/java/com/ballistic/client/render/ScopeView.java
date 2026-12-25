package com.ballistic.client.render;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.ballistic.client.mixin.LayerRenderStateAccessor;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 스코프로 보이는 범위를 비운다: 조준하는 눈에서 렌즈를 통해 보이는 원뿔 안에 있는 면을 그리지 않는다.
 * 그 안에는 스코프 자신의 경통 안쪽·조절부와 총의 앞부분(핸드가드·총열)이 들어 있어서, 그대로 두면 렌즈 가득 총이 비친다.
 * <p>
 * 모델을 앞·뒤로 나눠 두는 방식이 아니다. 모델은 그대로 두고, 그릴 때 면 하나하나의 위치를 보고 걸러 낸다.
 * 어떤 총과 어떤 스코프의 조합이든 같은 규칙이 적용되고, 총이나 파츠 쪽에 따로 적어 둘 것이 없다.
 * <p>
 * 스코프를 실제로 들여다보는 동안에만 쓴다 (눈이 조준축 위에 있을 때). 총이 돌아가 있으면 빼 버린 면의 자리가 옆에서 드러난다.
 */
public final class ScopeView {
	/** 원뿔을 이만큼 좁게 잡는다. 접안부의 테(렌즈 바로 바깥)까지 지워지지 않게 하는 여유. */
	private static final float MARGIN = 0.95F;
	/**
	 * 총(과 조준기가 아닌 파츠)의 면에는 원뿔을 이만큼 넓게 잡는다. 렌즈 바로 바깥으로 비치는 자리는 어차피 스코프의 몸통이
	 * 가리고 있으므로 넉넉히 지워도 티가 나지 않는다. 딱 맞게 잡으면 반동이나 흔들림으로 눈이 조준축에서 조금 벗어났을 때
	 * 렌즈 가장자리로 총이 비쳐 들어온다.
	 */
	private static final float GUN_MARGIN = 1.3F;

	private record Filtered(int key, ItemQuads quads) {
	}

	private static final Map<ItemQuads, Filtered> CACHE = new IdentityHashMap<>();
	/** 걸러 낸 면 목록 -> 원래 목록. 레이어의 면 목록은 프레임마다 새로 만들어지지 않으므로, 조준을 풀면 되돌려 놓아야 한다. */
	private static final Map<ItemQuads, ItemQuads> ORIGINAL = new IdentityHashMap<>();

	private ScopeView() {
	}

	/**
	 * layers 중 총의 레이어(0 ~ gunLayers-1)와 그 뒤의 파츠 레이어에서 원뿔 안의 면을 뺀다.
	 * 조준기 파츠의 레이어는 sightFirst 부터 sightCount 개다.
	 * 마지막 레이어는 조준선 자리라 건드리지 않는다. partOffset 은 파츠 모델을 총 좌표로 옮기는 이동량 (모델 단위).
	 */
	public static void clear(ItemStackRenderState.LayerRenderState[] layers, int layerCount, int gunLayers, int sightFirst,
			int sightCount, java.util.Map<Integer, Vector3f> others, GunRefs.Aim sight,
			GunRefs refs, Vector3f partOffset, int magazineFirst, int magazineCount) {
		// 원뿔: 꼭짓점은 정조준한 눈의 자리 (조준축 위, 조준면에서 eyeDistance 뒤), 렌즈의 가장자리를 스친다.
		// eyeDistance 는 화면의 블록 단위이므로 총을 그리는 배율로 나눠 모델 단위로 바꾼다
		float scale = refs.firstPersonRight().scale().x();
		if (!(scale > 0.0F)) {
			return;
		}
		Vector3fc center = sight.sightPoint();
		float eyeBehind = sight.eyeDistance() / scale * 16.0F;
		// 렌즈는 조준면보다 depth 만큼 총구 쪽(접안부 구멍 안쪽)에 있다. 원뿔은 그 렌즈의 가장자리를 스친다
		float depth = Math.max(sight.lens().depth(), 0.0F);
		float slope = MARGIN * sight.lens().radius() / (eyeBehind + depth);
		for (int i = 0; i < layerCount - 1; i++) {
			// 레이어마다 그 모델을 총 좌표로 옮기는 이동량이 다르다: 총의 기본 레이어는 0, 조준기 파츠는 partOffset,
			// 곧게 달린 다른 파츠(총구·손잡이·개머리판)는 others 에 있다. 소음기처럼 총구 앞으로 길게 나온 파츠도
			// 총열과 마찬가지로 렌즈 너머에 보이면 안 된다.
			// 기울어 달리는 탄창 파츠의 레이어는 건너뛴다.
			// 그 밖의 레이어는 총이 조건부로 붙이는 제 모델이다 (조준기를 달 때 나타나는 레일, 완충관 어댑터 등). 총의 기본
			// 레이어와 같은 좌표라서 똑같이 걸러 낸다: 스코프 밑의 레일도 렌즈 너머로는 보이면 안 된다
			boolean sightLayer = i >= sightFirst && i < sightFirst + sightCount;
			Vector3f moved = sightLayer ? partOffset : others.get(i);
			boolean part = moved != null;
			if (!part && magazineFirst >= 0 && i >= magazineFirst && i < magazineFirst + magazineCount) {
				continue;
			}
			float ox = part ? moved.x() : 0.0F;
			float oy = part ? moved.y() : 0.0F;
			float oz = part ? moved.z() : 0.0F;
			ItemQuads quads = ((LayerRenderStateAccessor) layers[i]).ballistic$quads();
			if (quads == null || quads.isEmpty()) {
				continue;
			}
			// 이미 걸러 낸 목록이 들어 있으면 원래 목록에서 다시 시작한다
			quads = ORIGINAL.getOrDefault(quads, quads);
			float reach = sightLayer ? slope : slope / MARGIN * GUN_MARGIN;
			int key = java.util.Objects.hash(center.x() - ox, center.y() - oy, center.z() - oz, eyeBehind, reach, depth);
			Filtered cached = CACHE.get(quads);
			if (cached == null || cached.key() != key) {
				if (CACHE.size() > 64) {
					CACHE.clear();
					ORIGINAL.clear();
				}
				cached = new Filtered(key, filter(quads, center.x() - ox, center.y() - oy, center.z() - oz, eyeBehind, reach, depth));
				CACHE.put(quads, cached);
				if (cached.quads() != quads) {
					ORIGINAL.put(cached.quads(), quads);
				}
			}
			layers[i].setQuads(cached.quads());
		}
	}

	/** 걸러 낸 면 목록이면 그 원래 목록, 아니면 그대로. */
	public static ItemQuads original(ItemQuads quads) {
		return quads == null ? null : ORIGINAL.getOrDefault(quads, quads);
	}

	/** 걸러 낸 면 목록이 들어 있는 레이어를 원래대로 되돌린다. 걸러 내지 않는 프레임마다 호출. */
	public static void restore(ItemStackRenderState.LayerRenderState[] layers, int layerCount) {
		if (ORIGINAL.isEmpty()) {
			return;
		}
		for (int i = 0; i < layerCount; i++) {
			ItemQuads original = ORIGINAL.get(((LayerRenderStateAccessor) layers[i]).ballistic$quads());
			if (original != null) {
				layers[i].setQuads(original);
			}
		}
	}

	/**
	 * 조준면의 중심 (cx, cy, cz; 이 레이어의 모델 단위)을 기준으로, 렌즈 너머에 있으면서 원뿔 안에 걸친 면을 뺀다.
	 * <ul>
	 * <li>꼭짓점이 하나라도 렌즈보다 눈 쪽에 있는 면은 남긴다. 접안부 구멍의 안쪽 벽이 그렇다: 렌즈 앞에서부터 렌즈 뒤까지
	 * 이어져 있고, 눈에는 렌즈를 둘러싼 테로 보인다. 이것을 빼면 렌즈와 접안부 테 사이로 월드가 비쳐 틈이 벌어진다.</li>
	 * <li>전부 렌즈 너머에 있는 면은, 꼭짓점이 하나라도 원뿔 안에 있으면 뺀다.</li>
	 * </ul>
	 */
	private static ItemQuads filter(ItemQuads quads, float cx, float cy, float cz, float eyeBehind, float slope, float depth) {
		// 길이 방향으로 긴 면은 먼저 토막 낸다. 통째로 두면 판정이 면 전체에 걸린다: 렌즈 앞에서 시작해 총구까지 가는 긴 면
		// (몸통과 총열덮개가 한 덩어리인 총의 윗면·옆면)은 "렌즈보다 눈 쪽에 걸친 면" 이라 통째로 남아서 렌즈 너머에 비친다.
		// 토막 내면 렌즈 너머의 토막만 따로 판정되어, 원뿔 안에 든 것만 빠지고 원뿔 밖의 것(스코프 둘레로 보이는 총)은 남는다
		List<BakedQuad> pieces = new ArrayList<>(quads.all().size());
		boolean sliced = false;
		for (BakedQuad quad : quads.all()) {
			sliced |= slice(quad, cz - depth, pieces);
		}
		List<BakedQuad> kept = new ArrayList<>(pieces.size());
		for (BakedQuad quad : pieces) {
			boolean inside = false;
			boolean beyondLens = true;
			for (int vertex = 0; vertex < BakedQuad.VERTEX_COUNT; vertex++) {
				Vector3fc position = quad.position(vertex);
				// 면의 좌표는 블록 단위 (모델 단위 / 16)
				float ahead = cz - position.z() * 16.0F;
				if (ahead <= depth + 1.0e-3F) {
					beyondLens = false;
					break;
				}
				inside |= inside(position.x(), position.y(), position.z(), cx, cy, cz, eyeBehind, slope);
			}
			if (beyondLens && !inside) {
				// 꼭짓점이 모두 원뿔 밖이어도 면의 가운데가 원뿔을 지나갈 수 있다 (조준축 바로 밑을 가로지르는 넓은 윗면).
				// 변의 가운데와 면의 가운데도 본다
				float mx = 0.0F;
				float my = 0.0F;
				float mz = 0.0F;
				for (int vertex = 0; vertex < BakedQuad.VERTEX_COUNT; vertex++) {
					Vector3fc a = quad.position(vertex);
					Vector3fc b = quad.position((vertex + 1) % BakedQuad.VERTEX_COUNT);
					inside |= inside((a.x() + b.x()) / 2.0F, (a.y() + b.y()) / 2.0F, (a.z() + b.z()) / 2.0F, cx, cy, cz, eyeBehind, slope);
					mx += a.x() / BakedQuad.VERTEX_COUNT;
					my += a.y() / BakedQuad.VERTEX_COUNT;
					mz += a.z() / BakedQuad.VERTEX_COUNT;
				}
				inside |= inside(mx, my, mz, cx, cy, cz, eyeBehind, slope);
			}
			if (!(beyondLens && inside)) {
				kept.add(quad);
			}
		}
		return !sliced && kept.size() == quads.all().size() ? quads : ItemQuads.split(kept);
	}

	/** 그 점(블록 단위)이 원뿔 안에 있는가. */
	private static boolean inside(float x, float y, float z, float cx, float cy, float cz, float eyeBehind, float slope) {
		float reach = slope * (eyeBehind + cz - z * 16.0F);
		float dx = x * 16.0F - cx;
		float dy = y * 16.0F - cy;
		return dx * dx + dy * dy < reach * reach;
	}

	/** 토막 하나의 길이 (모델 단위). 짧을수록 원뿔의 경계를 잘 따라가지만 면이 늘어난다. */
	private static final float SLICE = 1.0F;

	/**
	 * 면 하나를 길이 방향(z)으로 토막 내어 out 에 넣는다. 첫 경계는 렌즈의 자리(lensZ; 모델 단위)이고 거기서 총구 쪽으로
	 * SLICE 마다 자른다. 렌즈보다 눈 쪽에 있는 부분은 자르지 않는다. 자른 것이 있으면 true.
	 */
	private static boolean slice(BakedQuad quad, float lensZ, List<BakedQuad> out) {
		float[][] polygon = new float[BakedQuad.VERTEX_COUNT][];
		float min = Float.MAX_VALUE;
		float max = -Float.MAX_VALUE;
		for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
			Vector3fc position = quad.position(i);
			long uv = quad.packedUV(i);
			polygon[i] = new float[] {position.x(), position.y(), position.z(),
					net.minecraft.client.model.geom.builders.UVPair.unpackU(uv), net.minecraft.client.model.geom.builders.UVPair.unpackV(uv)};
			min = Math.min(min, position.z() * 16.0F);
			max = Math.max(max, position.z() * 16.0F);
		}
		// 렌즈 너머(z < lensZ)에 걸친 길이가 토막 하나보다 짧으면, 그리고 렌즈를 가로지르지 않으면 그대로 둔다
		float top = Math.min(max, lensZ);
		if (min >= lensZ - 1.0e-3F || (max <= lensZ + 1.0e-3F && max - min <= SLICE + 1.0e-3F)) {
			out.add(quad);
			return false;
		}
		// 눈 쪽 부분 (z >= lensZ)
		if (max > lensZ + 1.0e-3F) {
			emit(quad, clip(polygon, lensZ / 16.0F, true), out);
		}
		for (float upper = top; upper > min + 1.0e-3F; upper -= SLICE) {
			float lower = Math.max(upper - SLICE, min);
			float[][] piece = clip(clip(polygon, upper / 16.0F, false), lower / 16.0F, true);
			emit(quad, piece, out);
		}
		return true;
	}

	/** 다각형에서 z 가 plane 이상인(greater) / 이하인 쪽만 남긴다. 꼭짓점은 {x, y, z, u, v}. */
	private static float[][] clip(float[][] polygon, float plane, boolean greater) {
		List<float[]> result = new ArrayList<>(polygon.length + 2);
		for (int i = 0; i < polygon.length; i++) {
			float[] a = polygon[i];
			float[] b = polygon[(i + 1) % polygon.length];
			boolean keepA = greater ? a[2] >= plane : a[2] <= plane;
			boolean keepB = greater ? b[2] >= plane : b[2] <= plane;
			if (keepA) {
				result.add(a);
			}
			if (keepA != keepB) {
				float t = (plane - a[2]) / (b[2] - a[2]);
				float[] cut = new float[5];
				for (int k = 0; k < 5; k++) {
					cut[k] = a[k] + (b[k] - a[k]) * t;
				}
				cut[2] = plane;
				result.add(cut);
			}
		}
		return result.toArray(new float[0][]);
	}

	/** 다각형(꼭짓점 3~6개)을 원래 면과 같은 재질의 면들로 out 에 넣는다. */
	private static void emit(BakedQuad source, float[][] polygon, List<BakedQuad> out) {
		if (polygon.length < 3) {
			return;
		}
		for (int i = 1; i + 1 < polygon.length; i += 2) {
			float[] c = polygon[i + 1];
			float[] d = i + 2 < polygon.length ? polygon[i + 2] : c;
			out.add(new BakedQuad(vertex(polygon[0]), vertex(polygon[i]), vertex(c), vertex(d),
					uv(polygon[0]), uv(polygon[i]), uv(c), uv(d), source.direction(), source.materialInfo()));
		}
	}

	private static Vector3f vertex(float[] v) {
		return new Vector3f(v[0], v[1], v[2]);
	}

	private static long uv(float[] v) {
		return net.minecraft.client.model.geom.builders.UVPair.pack(v[3], v[4]);
	}
}
