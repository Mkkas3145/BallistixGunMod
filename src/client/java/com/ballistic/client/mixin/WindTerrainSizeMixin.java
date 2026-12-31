package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import net.minecraft.client.renderer.DynamicGpuData;

@Mixin(DynamicGpuData.class)
abstract class WindTerrainSizeMixin {
	// TerrainTransform is the first layout ending in an ivec2 (atlas size).
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lcom/mojang/blaze3d/buffers/Std140SizeCalculator;putIVec2()Lcom/mojang/blaze3d/buffers/Std140SizeCalculator;"))
	private static Std140SizeCalculator ballistic$windSize(Std140SizeCalculator size) {
		for (int i = 0; i < WindShader.VECTORS; i++) size.putVec4();
		return size;
	}
}
