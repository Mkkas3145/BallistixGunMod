package com.ballistic.client.mixin;

import com.ballistic.client.hud.GunCrosshair;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {
	@Inject(method="extractRenderState",at=@At("TAIL"))
	private void ballistic$afterimage(GuiGraphicsExtractor gui,CallbackInfo ci) {
		com.ballistic.client.render.FlashExposure.draw(gui);
	}

	/** 총을 들면 바닐라 조준선 대신 총기 조준선을 그린다 (정조준·달리기 중에는 사라진다). */
	@Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
	private void ballistic$gunCrosshair(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (GunCrosshair.extract(graphics)) {
			ci.cancel();
		}
	}
}
