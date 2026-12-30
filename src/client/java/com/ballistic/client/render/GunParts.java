package com.ballistic.client.render;

import com.ballistic.ModComponents;
import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Set;

import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 총에 장착된 파츠를 그린다. 파츠 모델은 파츠마다 하나뿐이고(총·파츠 조합별 모델을 만들지 않는다),
 * 총의 레이어 뒤에 파츠 아이템의 레이어를 덧붙인 다음 총과 같은 display 변환을 주고 장착 지점으로 옮긴다.
 * 1인칭에서는 조준점을 그릴 빈 레이어를 하나 더 붙인다 (GunAnim 이 채운다).
 * 손에 들었을 때, 3인칭, 인벤토리, 바닥에 떨어졌을 때 모두 같은 경로를 거친다.
 */
public final class GunParts {
	private static final float PX = 1.0F / 16.0F;

	private GunParts() {
	}

	/**
	 * 파츠 레이어가 어떻게 붙어 있는지. 순서는 총 -> 손잡이·탄창·총구 등 -> 조준기 -> 조준점이다.
	 *
	 * @param otherLayers    조준기가 아닌 파츠가 총의 레이어 뒤에 붙인 레이어의 수
	 * @param magazineFirst  그중 탄창 파츠의 첫 레이어 (없으면 -1)
	 * @param magazineCount  탄창 파츠의 레이어 수
	 * @param magazineMatrix 탄창 파츠를 총의 탄창 자리에 놓는 변환
	 * @param hideFlash      총구 화염을 그리지 않는다 (소음기)
	 * @param sightFirst     조준기 파츠의 첫 레이어 (없으면 -1)
	 * @param sightCount     조준기 파츠의 레이어 수
	 * @param offsets        곧게 달리는 다른 파츠(총구·손잡이·개머리판)의 레이어 번호 -> 그 모델을 총 좌표로 옮기는 이동량
	 */
	public record Layout(int otherLayers, int magazineFirst, int magazineCount, Matrix4f magazineMatrix, boolean hideFlash,
			int sightFirst, int sightCount, Map<Integer, Vector3f> offsets) {
	}

	/**
	 * 파츠 아이템 -> 그 파츠의 레이어들이 쓰는 면 목록. 레이어를 붙일 때 적어 둔다.
	 * 면 목록은 모델마다 하나씩 있는 객체라서, 나중에 어느 레이어가 어느 파츠의 것인지 이것으로 알아본다.
	 */
	private static final Map<Identifier, Set<ItemQuads>> PART_QUADS = new HashMap<>();

	/**
	 * 지금 그리려는 레이어들에서 파츠 레이어를 찾아낸다 (from 번째부터 본다: 그 앞은 총의 레이어다).
	 * 레이어를 붙일 때의 번호를 따로 기억해 두지 않고 그리는 순간에 레이어 자체를 보고 찾는다. 기억해 둔 번호는
	 * 렌더 상태가 다른 경로로 다뤄지면(셰이더 모드 등) 맞지 않을 수 있고, 그러면 탄창 파츠가 재장전 때 움직이지 않는다.
	 */
	public static Layout layout(ItemStackRenderState.LayerRenderState[] layers, int layerCount, int from, ItemStack gun, GunRefs refs) {
		Identifier magazineId = gun.get(ModComponents.MAGAZINE);
		Set<ItemQuads> magazine = quadsOf(magazineId);
		Set<ItemQuads> grip = quadsOf(gun.get(ModComponents.GRIP));
		Set<ItemQuads> muzzle = quadsOf(gun.get(ModComponents.MUZZLE));
		Set<ItemQuads> stock = quadsOf(gun.get(ModComponents.STOCK));
		Set<ItemQuads> sight = quadsOf(refs.alias(gun.get(ModComponents.SIGHT)));
		Vector3f gripOffset = offsetOf(gun.get(ModComponents.GRIP), refs);
		Vector3f muzzleOffset = offsetOf(gun.get(ModComponents.MUZZLE), refs);
		Vector3f stockOffset = offsetOf(gun.get(ModComponents.STOCK), refs);
		Map<Integer, Vector3f> offsets = new HashMap<>();
		int sightFirst = -1;
		int sightCount = 0;
		int other = 0;
		int magazineFirst = -1;
		int magazineCount = 0;
		for (int i = from; i < layerCount; i++) {
			ItemQuads quads = ScopeView.original(((LayerRenderStateAccessor) layers[i]).ballistic$quads());
			if (quads == null) {
				continue;
			}
			if (magazine.contains(quads)) {
				if (magazineFirst < 0) {
					magazineFirst = i;
				}
				magazineCount++;
				other++;
			} else if (grip.contains(quads) || muzzle.contains(quads) || stock.contains(quads)) {
				other++;
				Vector3f offset = grip.contains(quads) ? gripOffset : muzzle.contains(quads) ? muzzleOffset : stockOffset;
				if (offset != null) {
					offsets.put(i, offset);
				}
			} else if (sight.contains(quads)) {
				if (sightFirst < 0) {
					sightFirst = i;
				}
				sightCount++;
			}
		}
		PartRefs part = magazineFirst < 0 ? null : PartRefs.get(magazineId).orElse(null);
		Matrix4f matrix = part == null ? null : refs.partMatrix(part);
		if (matrix == null) {
			magazineFirst = -1;
			magazineCount = 0;
		}
		return new Layout(other, magazineFirst, magazineCount, matrix, com.ballistic.item.GunItem.suppressed(gun), sightFirst,
				sightCount, offsets);
	}

	private static Vector3f offsetOf(Identifier partId, GunRefs refs) {
		PartRefs part = partId == null ? null : PartRefs.get(partId).orElse(null);
		return part == null ? null : refs.partOffset(part);
	}

	private static final Map<ItemQuads,Float> fronts = new WeakHashMap<>();

	static float frontZ(Identifier part) {
		float z = Float.POSITIVE_INFINITY;
		for (var layer : quadsOf(part)) z = Math.min(z, fronts.computeIfAbsent(layer, GunParts::front));
		return z;
	}

	private static float front(ItemQuads layer) {
		float z = Float.POSITIVE_INFINITY;
		for (var quad : layer.all()) for (int i=0;i<4;i++) z = Math.min(z,quad.position(i).z());
		return z;
	}

	static Set<ItemQuads> quadsOf(Identifier partId) {
		Set<ItemQuads> quads = partId == null ? null : PART_QUADS.get(partId);
		return quads == null ? Set.of() : quads;
	}

	public static void append(ItemModelResolver resolver, ItemStackRenderState output, ItemStack gun, ItemDisplayContext context,
			Level level, ItemOwner owner, int seed) {
		// 파츠 화면에 크게 보여 주는 총: 칸 크기(16픽셀)에 갇히지 않고 모델의 제 크기로 그리게 한다
		if (gun.has(ModComponents.SHOWCASE)) {
			output.setOversizedInGui(true);
		}
		Identifier sightId = gun.get(ModComponents.SIGHT);
		Identifier gripId = gun.get(ModComponents.GRIP);
		Identifier magazineId = gun.get(ModComponents.MAGAZINE);
		Identifier muzzleId = gun.get(ModComponents.MUZZLE);
		Identifier stockId = gun.get(ModComponents.STOCK);
		if (sightId == null && gripId == null && magazineId == null && muzzleId == null && stockId == null) {
			return;
		}
		GunRefs refs = GunRefs.get(gun).orElse(null);
		ItemStackRenderStateAccessor accessor = (ItemStackRenderStateAccessor) output;
		int first = accessor.ballistic$activeLayerCount();
		if (refs == null || first == 0) {
			return;
		}
		// 총 본체와 같은 display 변환을 써야 파츠가 총에 붙어 있다
		ItemTransform transform = ((LayerRenderStateAccessor) accessor.ballistic$layers()[0]).ballistic$itemTransform();
		// 순서: 손잡이·탄창·총구 -> 조준기 -> 조준점. 조준점용 빈 레이어가 맨 마지막이어야 한다 (GunAnim 이 거기에 그린다)
		attach(resolver, output, refs, gripId, transform, context, level, owner, seed);
		if (!refs.ownMagazine()) {
			// (탄창 규격이 다른 총은 제 아이템 모델이 전용 탄창을 그린다. 파츠의 모델은 붙이지 않는다)
			attach(resolver, output, refs, magazineId, transform, context, level, owner, seed);
		}
		attach(resolver, output, refs, muzzleId, transform, context, level, owner, seed);
		attach(resolver, output, refs, stockId, transform, context, level, owner, seed);
		PartRefs sight = attach(resolver, output, refs, sightId, transform, context, level, owner, seed);
		if (context.firstPerson() && sight != null && sight.reticle() != null) {
			output.newLayer().setItemTransform(transform);
		}
	}

	/** 파츠 하나의 레이어를 덧붙이고 장착 지점에 놓는다. 붙였으면 그 파츠의 기준점, 아니면 null. */
	private static PartRefs attach(ItemModelResolver resolver, ItemStackRenderState output, GunRefs refs, Identifier partId,
			ItemTransform transform, ItemDisplayContext context, Level level, ItemOwner owner, int seed) {
		// 이 총이 그 파츠를 제 규격의 작은 모델로 보여 주면(part_alias), 기준점은 그 작은 것에서 읽고
		// 아이템에는 표시를 붙여 아이템 모델이 작은 모델을 고르게 한다
		Identifier effective = refs.alias(partId);
		PartRefs part = effective == null ? null : PartRefs.get(effective).orElse(null);
		Matrix4f local = part == null ? null : refs.partMatrix(part);
		Item item = local == null ? null : BuiltInRegistries.ITEM.getOptional(partId).orElse(null);
		if (item == null) {
			return null;
		}
		ItemStackRenderStateAccessor accessor = (ItemStackRenderStateAccessor) output;
		int first = accessor.ballistic$activeLayerCount();
		boolean oversized = output.isOversizedInGui();
		ItemStack shown = new ItemStack(item);
		if (!effective.equals(partId)) {
			shown.set(ModComponents.COMPACT, net.minecraft.util.Unit.INSTANCE);
		}
		resolver.appendItemLayers(output, shown, context, level, owner, seed);
		output.setOversizedInGui(oversized);
		ItemStackRenderState.LayerRenderState[] layers = accessor.ballistic$layers();
		Set<ItemQuads> quads = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		for (int i = first; i < accessor.ballistic$activeLayerCount(); i++) {
			layers[i].setItemTransform(transform);
			layers[i].setLocalTransform(local);
			ItemQuads own = ((LayerRenderStateAccessor) layers[i]).ballistic$quads();
			if (own != null) {
				quads.add(own);
			}
		}
		PART_QUADS.put(effective, quads);
		return part;
	}
}
