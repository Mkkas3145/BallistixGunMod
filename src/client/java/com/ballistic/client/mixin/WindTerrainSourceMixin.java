package com.ballistic.client.mixin;

import com.ballistic.client.render.WindShader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;

@Mixin(ShaderManager.class)
abstract class WindTerrainSourceMixin {
	@ModifyExpressionValue(method = {"loadInclude", "loadShader"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
	private static String ballistic$wind(String source, Identifier file) {
		if (file.getNamespace().equals("sodium")) {
			return switch (file.getPath()) {
				case "shaders/include/globals.glsl" -> WindShader.extendSodiumUniform(source);
				case "shaders/blocks/block_layer_opaque.vsh" -> WindShader.sodiumVertex(source);
				default -> source;
			};
		}
		if (!file.getNamespace().equals("minecraft")) return source;
		return switch (file.getPath()) {
			case "shaders/include/terrainglobals.glsl" -> WindShader.extendTerrainUniform(source);
			case "shaders/core/terrain.vsh" -> WindShader.terrainVertex(source);
			default -> source;
		};
	}
}
