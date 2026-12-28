package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import com.ballistic.item.BatItem;
import java.util.IdentityHashMap;

/** 근접무기 모델의 단면을 공유 정점으로 이어 단차를 없앤다. */
public final class BatMesh {
	private static final IdentityHashMap<BatItem, BatMesh> CACHE = new IdentityHashMap<>();
	private ItemQuads source;
	private ItemQuads shaped;

	private final BatItem.Timing timing;

	private BatMesh(BatItem item) {
		timing = item.timing;
	}

	public static void apply(ItemStackRenderState state, BatItem bat) {
		CACHE.computeIfAbsent(bat, BatMesh::new).apply(state);
	}

	private void apply(ItemStackRenderState state) {
		var layers = (ItemStackRenderStateAccessor) state;
		if (layers.ballistic$activeLayerCount() == 0) return;
		var layer = layers.ballistic$layers()[layers.ballistic$activeLayerCount() - 1];
		ItemQuads original = ((LayerRenderStateAccessor) layer).ballistic$quads();
		if (original.isEmpty()) return;
		// 리소스를 다시 읽으면 원본 면 목록이 교체된다.
		if (source != original) {
			shaped = ItemQuads.split(original.all().stream().map(this::shape).toList());
			source = original;
		}
		layer.setQuads(shaped);
	}

	private BakedQuad shape(BakedQuad face) {
		float mid = (face.position0().y() + face.position2().y()) * 8;
		boolean shape = switch (timing) {
			case STEEL_PIPE -> true;
			case FIELD_SHOVEL -> shovelVertex(face.position0()) && shovelVertex(face.position2());
			case FIRE_AXE -> axeVertex(face.position0()) && axeVertex(face.position2());
			case SLEDGEHAMMER -> hammerVertex(face.position0()) && hammerVertex(face.position2());
			case KATANA -> mid > 5.57F;
			case KNIFE -> mid >= 3.6F;
			default -> mid > 6.22F && mid < 12.1F;
		};
		if (!shape) return face;
		return new BakedQuad(vertex(face.position0()), vertex(face.position1()), vertex(face.position2()), vertex(face.position3()),
				face.packedUV0(), face.packedUV1(), face.packedUV2(), face.packedUV3(), face.direction(), face.materialInfo());
	}

	private Vector3fc vertex(Vector3fc p) {
		return switch (timing) {
			case STEEL_PIPE -> pipe(p);
			case FIELD_SHOVEL -> shovel(p);
			case FIRE_AXE -> axe(p);
			case SLEDGEHAMMER -> hammer(p);
			case KATANA -> katana(p);
			case KNIFE -> knife(p);
			default -> taper(p);
		};
	}

	// 관의 안쪽 모서리까지 동일한 반경에 맞춰 절단면과 속벽이 정확히 만난다.
	static Vector3fc pipe(Vector3fc p) {
		float x = p.x() * 16 - 8, z = p.z() * 16 - 8;
		float radius = (float) Math.hypot(x, z);
		if (radius > 0 && radius < .8F) {
			float scale = .705F / ((float) Math.cos(Math.PI / 16) * radius);
			x *= scale;
			z *= scale;
		}
		return new Vector3f(.5F + x / 16, p.y(), .5F + z / 16);
	}

	private static boolean shovelVertex(Vector3fc p) {
		return Math.abs(Math.abs(p.z() * 16 - 8) - 1.25F) < .001F && p.y() * 16 >= 8;
	}

	// gen_field_tools.py의 삽날. 중앙의 능선과 양쪽으로 말려 올라가는 얇은 날.
	static Vector3fc shovel(Vector3fc p) {
		float x = p.x() * 16 - 8;
		float y = p.y() * 16;
		float u = Math.abs(x) / 3;
		float tip = Math.clamp((y - 13) / 3, 0, 1);
		float width = 1 - .96F * tip - .11F * Math.clamp((9.2F - y) / 1.2F, 0, 1);
		float rim = Math.clamp((3 - Math.abs(x)) / .26F, 0, 1);
		float thickness = .025F + .115F * rim * (1 - tip);
		float ridge = Math.max(0, 1 - Math.abs(x) / .65F);
		float rib = Math.max(0, 1 - Math.abs(Math.abs(x) - 1.24F) / .2F);
		float z = (.36F * (u * u - 1) + .43F * ridge + .13F * rib) * (1 - tip);
		return new Vector3f(.5F + x * width / 16, p.y(), .5F + (z + Math.copySign(thickness, p.z() - .5F)) / 16);
	}

	private static boolean axeVertex(Vector3fc p) {
		return Math.abs(Math.abs(p.z() * 16 - 8) - 1.25F) < .001F && p.y() * 16 >= 14.5F;
	}

	static Vector3fc axe(Vector3fc p) {
		float x = p.x() * 16 - 8;
		float h = (p.y() * 16 - 16) / 1.5F;
		float y = 16 + h * 1.5F;
		float depth = 1.25F;
		if (x < -1.23F) {
			float u = (-x - 1.23F) / 4.17F;
			// 날 아래쪽은 목에서 오목하게 파이고 끝으로 갈수록 넓어진다.
			y += h * 1.5F * u * u + .36F * (1 - h) * (float) Math.sin(Math.PI * u);
			x += .47F * h * h * u * u;
			depth = .035F + 1.215F * (1 - u) * (1 - .42F * u);
		} else if (x > 1.18F) {
			float u = (x - 1.18F) / 3.4F;
			y = 16 + 1.45F * u * (2 - u) + h * (1.5F * (1 - u) + .04F * u);
			depth = .04F + 1.21F * (1 - u) * (1 - .56F * u);
		}
		return new Vector3f(.5F + x / 16, y / 16, .5F + Math.copySign(depth, p.z() - .5F) / 16);
	}

	// gen_sledgehammer.py의 몸체만 Z = 8 ± 2에 단면 정점을 둔다.
	private static boolean hammerVertex(Vector3fc p) {
		return Math.abs(Math.abs(p.z() * 16 - 8) - 2) < .001F && p.y() * 16 >= 14;
	}

	static Vector3fc hammer(Vector3fc p) {
		float x = Math.abs(p.x() * 16 - 8);
		float y = p.y() * 16 - 16;
		float scale = x < 1.5F ? 1 : x < 2 ? .96F : x < 3.6F ? .82F
				: x < 4 ? .84F : x < 4.8F ? .96F : .86F;
		float z = (Math.abs(y) > 1.6F ? 1.12F : 1.88F) * scale;
		return new Vector3f(p.x(), 1 + y * scale * 1.04F / 16, .5F + Math.copySign(z, p.z() - .5F) / 16);
	}

	// 손잡이 축에서 등 쪽으로 휘는 곡선과, 끝에서 등으로 모이는 외날.
	static float katanaX(float x, float y) {
		float u = Math.clamp((y - 5.57F) / (26.5F - 5.57F), 0, 1);
		float point = Math.clamp((y - 24.3F) / 2.2F, 0, 1);
		float width = .64F - .13F * u;
		return 1.10F * u * u + width * (x + (1 - x) * point * point);
	}

	static Vector3fc katana(Vector3fc p) {
		float x = p.x() * 16 - 8;
		float y = p.y() * 16;
		float taper = 1 - Math.clamp((y - 24.3F) / 2.2F, 0, 1);
		float depth = (.018F + .143F * Math.min(1, (x + 1) / 1.28F)) * taper;
		return new Vector3f(.5F + katanaX(x, y) / 16, p.y(), .5F + Math.copySign(depth, p.z() - .5F) / 16);
	}

	// gen_combat_knife.py의 날 단면. 두 연마면이 같은 능선을 공유하고 끝에서 한 점으로 모인다.
	static Vector3fc knife(Vector3fc p) {
		float y = p.y() * 16;
		float x = p.x() * 16 - 8;
		float u = Math.clamp((y - 6.4F) / 4, 0, 1);
		float width = (1 - u * u) * (.82F + .14F * Math.clamp((y - 3.6F) / .45F, 0, 1));
		float depth = (.022F + .19F * (1 - Math.abs(x))) * (1 - u * u * u);
		return new Vector3f(.5F + x * width / 16, p.y(), .5F + Math.copySign(depth, p.z() - .5F) / 16);
	}

	// 모델 기준 높이 6.22~12.1, 반지름 0.53~1.14 (gen_wooden_bat.py).
	static Vector3fc taper(Vector3fc p) {
		float t = Math.clamp((p.y() * 16 - 6.22F) / 5.88F, 0, 1);
		float scale = (.53F + .61F * t * t * (3 - 2 * t)) / 1.14F;
		return new Vector3f(.5F + (p.x() - .5F) * scale, p.y(), .5F + (p.z() - .5F) * scale);
	}
}
