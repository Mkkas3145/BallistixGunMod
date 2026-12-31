package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.blaze3d.buffers.Std140Builder;
import net.minecraft.client.renderer.DynamicGpuData;

@Mixin(DynamicGpuData.TerrainTransform.class)
abstract class WindTerrainDataMixin {
	@ModifyExpressionValue(method = "write", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putIVec2(II)Lcom/mojang/blaze3d/buffers/Std140Builder;"))
	private Std140Builder ballistic$windData(Std140Builder buffer) {
		WindShader.writeTerrain(buffer);
		return buffer;
	}
}
