package com.ballistic.client.render;

import java.util.function.Consumer;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;

/**
 * 총구 화염을 텍스처 색 그대로 그린다.
 * 아이템 모델로 그리면 밝기는 최대여도 면의 방향에 따른 음영이 곱해져서, 보는 방향에 따라 텍스처보다 어둡게 나온다.
 * 그래서 화염이 보이는 동안에는 음영도 조명도 받지 않는 방식으로 같은 자리에 직접 그린다.
 */
public final class MuzzleFlashRenderer implements SpecialModelRenderer<Void> {
	public static final MuzzleFlashRenderer INSTANCE = new MuzzleFlashRenderer();

	private static final Identifier TEXTURE = Ballistic.id("textures/item/muzzle_flash.png");
	/** 화염 판의 자리. models/item/hk416_muzzle_flash.json 의 요소와 같아야 한다 (모델 단위 / 16). */
	private static final float X0 = 0.0F / 16.0F, X1 = 16.0F / 16.0F;
	private static final float Y0 = 2.0F / 16.0F, Y1 = 18.0F / 16.0F;
	private static final float Z = -14.15F / 16.0F;
	private static final int FULL_BRIGHT = 0xF000F0;

	private MuzzleFlashRenderer() {
	}

	@Override
	public void submit(Void argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
			int overlayCoords, boolean hasFoil, int outlineColor) {
		RenderType type = RenderTypes.eyes(TEXTURE);
		submitNodeCollector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
			// 뒤에서 본 면 (쏘는 사람 쪽)
			vertex(pose, buffer, X0, Y0, 1.0F, 1.0F, 1.0F);
			vertex(pose, buffer, X1, Y0, 0.0F, 1.0F, 1.0F);
			vertex(pose, buffer, X1, Y1, 0.0F, 0.0F, 1.0F);
			vertex(pose, buffer, X0, Y1, 1.0F, 0.0F, 1.0F);
			// 앞에서 본 면
			vertex(pose, buffer, X0, Y1, 1.0F, 0.0F, -1.0F);
			vertex(pose, buffer, X1, Y1, 0.0F, 0.0F, -1.0F);
			vertex(pose, buffer, X1, Y0, 0.0F, 1.0F, -1.0F);
			vertex(pose, buffer, X0, Y0, 1.0F, 1.0F, -1.0F);
		});
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float u, float v, float normalZ) {
		buffer.addVertex(pose, x, y, Z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, normalZ);
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
	}

	@Override
	public Void extractArgument(ItemStack stack) {
		return null;
	}
}
