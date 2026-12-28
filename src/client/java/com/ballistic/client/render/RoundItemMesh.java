package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** 붕대와 약병의 수평 단면에서 직사각형을 같은 모서리를 공유하는 16개의 부채꼴로 바꾼다. */
public final class RoundItemMesh {
	private static final double STEP = Math.PI / 8;
	public static final RoundItemMesh BANDAGE = new RoundItemMesh(false);
	public static final RoundItemMesh SYRINGE = new RoundItemMesh(true);
	public static final RoundItemMesh BOTTLE = new RoundItemMesh(true);
	private final boolean bottle;
	private ItemQuads source, shaped;
	/**
	 * 경사면 {아래 높이, 위 높이, 아래 반지름, 위 반지름 (모델 px), 곡선 (0 = 곧은 경사, 1 = 둥근 어깨)}.
	 * 모델에서는 이 구간이 아래 반지름의 곧은 원통이다 (상자로는 경사를 만들 수 없다). 여기서 윗변을 안으로 당겨
	 * 층층이 쌓인 원판 대신 매끈한 경사로 만든다. 값은 gen_drinks.py 와 같다.
	 */
	public static final float[][] PET = {{.8F, 1.1F, 1.8F, 2.1F, 0},
			{1.6F,1.75F,2.1F,1.99F,0}, {1.75F,1.9F,1.99F,2.1F,0},
			{2.36F,2.51F,2.1F,1.99F,0}, {2.51F,2.66F,1.99F,2.1F,0},
			{10.6F, 12.6F, 2.1F, 1.0F, 1}};
	public static final float[][] CAN = {{1.5F, 2.4F, 2.0F, 2.6F, 0}, {11.6F, 12.1F, 2.6F, 2.2F, 0}};
	private float[][] slopes;

	private static float radius(float[] slope, float y) {
		float u = Math.clamp((y - slope[0]) / (slope[1] - slope[0]), 0, 1);
		if (slope[4] != 0) u = 1 - (float) Math.cos(u * Math.PI / 2);
		return slope[2] + (slope[3] - slope[2]) * u;
	}

	private BakedQuad slope(BakedQuad face) {
		Vector3fc[] p = {face.position0(), face.position1(), face.position2(), face.position3()};
		float low = 16, high = 0;
		for (Vector3fc v : p) {
			low = Math.min(low, v.y() * 16);
			high = Math.max(high, v.y() * 16);
		}
		for (float[] s : slopes) {
			if (low < s[0] - .01F || high > s[1] + .01F) continue;
			float base = radius(s, low);
			Vector3fc[] q = new Vector3fc[4];
			for (int i = 0; i < 4; i++) {
				float f = radius(s, p[i].y() * 16) / base;
				q[i] = new Vector3f(.5F + (p[i].x() - .5F) * f, p[i].y(), .5F + (p[i].z() - .5F) * f);
			}
			return new BakedQuad(q[0], q[1], q[2], q[3], face.packedUV0(), face.packedUV1(), face.packedUV2(),
					face.packedUV3(), face.direction(), face.materialInfo());
		}
		return face;
	}

	private RoundItemMesh(boolean bottle) {
		this.bottle = bottle;
	}

	private static final java.util.Map<String, RoundItemMesh> DRINKS = new java.util.HashMap<>();

	/** 음료 용기의 둥근 레이어(앞에서부터 count 개)를 다듬는다. 음료·레이어마다 결과를 따로 기억한다. */
	public static void drink(ItemStackRenderState state, String id, int count, float[][] slopes) {
		for (int i = 0; i < count; i++) {
			RoundItemMesh mesh = DRINKS.computeIfAbsent(id + "#" + i, key -> new RoundItemMesh(true));
			mesh.slopes = i == 0 ? slopes : null;
			mesh.apply(state, i);
		}
	}

	public void apply(ItemStackRenderState state) {
		apply(state, ((ItemStackRenderStateAccessor) state).ballistic$activeLayerCount() - 1);
	}

	private void apply(ItemStackRenderState state, int index) {
		var layers = (ItemStackRenderStateAccessor) state;
		if (index < 0 || index >= layers.ballistic$activeLayerCount()) return;
		var layer = layers.ballistic$layers()[index];
		ItemQuads quads = ((LayerRenderStateAccessor) layer).ballistic$quads();
		if (quads.isEmpty() || quads == shaped) return;
		if (quads != source) {
			shaped = ItemQuads.split(quads.all().stream().map(this::cap).toList());
			source = quads;
		}
		layer.setQuads(shaped);
	}

	private BakedQuad cap(BakedQuad face) {
		Vector3fc a = face.position0(), b = face.position2();
		float y = Math.abs(a.y() * 16 - 8);
		if (Math.abs(a.y() - b.y()) > .0001F) return slopes == null ? face : slope(face);
		if (!bottle && Math.min(Math.abs(y - 4), Math.abs(y - 3.9F)) > .001F) return face;
		double angle = Math.round(Math.atan2(a.z() + b.z() - 1, a.x() + b.x() - 1) / STEP) * STEP;
		return new BakedQuad(edge(a, angle), edge(face.position1(), angle), edge(b, angle), edge(face.position3(), angle),
				face.packedUV0(), face.packedUV1(), face.packedUV2(), face.packedUV3(), face.direction(), face.materialInfo());
	}

	private static Vector3fc edge(Vector3fc p, double angle) {
		double x = p.x() - .5, z = p.z() - .5;
		double radius = (x * Math.cos(angle) + z * Math.sin(angle)) / Math.cos(STEP / 2);
		double corner = angle + Math.copySign(STEP / 2, z * Math.cos(angle) - x * Math.sin(angle));
		return new Vector3f(.5F + (float) (radius * Math.cos(corner)), p.y(), .5F + (float) (radius * Math.sin(corner)));
	}
}
