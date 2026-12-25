package com.ballistic.client.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.BiConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** 화면(GUI)에 텍스처 없이 도형을 직접 그린다. */
final class GuiGeometry {
	private GuiGeometry() {
	}

	static void dot(GuiGraphicsExtractor gui, float x, float y, float radius, int color) {
		if (radius <= 0 || color >>> 24 == 0) return;
		submit(gui, x - radius, y - radius, radius * 2, radius * 2, (out, pose) -> {
			for (int segment = 0; segment < 16; segment++) {
				double start = segment * Math.PI / 8;
				double end = (segment + 1) * Math.PI / 8;
				out.addVertexWith2DPose(pose, x, y).setColor(color);
				out.addVertexWith2DPose(pose, x + (float) Math.cos(end) * radius,
						y + (float) Math.sin(end) * radius).setColor(color);
				out.addVertexWith2DPose(pose, x + (float) Math.cos(start) * radius,
						y + (float) Math.sin(start) * radius).setColor(color);
				out.addVertexWith2DPose(pose, x, y).setColor(color);
			}
		});
	}

	static void submit(GuiGraphicsExtractor gui, float x, float y, float width, float height,
			BiConsumer<VertexConsumer, Matrix3x2fc> geometry) {
		var pose = new Matrix3x2f(gui.pose());
		var scissor = gui.scissorStack.peek();
		int left = Mth.floor(x);
		int top = Mth.floor(y);
		var bounds = new ScreenRectangle(left, top, Mth.ceil(x + width) - left, Mth.ceil(y + height) - top)
				.transformMaxBounds(pose);
		if (scissor != null) bounds = bounds.intersection(scissor);
		if (bounds != null) {
			gui.guiRenderState.addGuiElement(new Shape(pose, geometry, GuiPipeline.DEFAULT, TextureSetup.noTexture(), scissor, bounds));
		}
	}

	private record Shape(Matrix3x2fc pose, BiConsumer<VertexConsumer, Matrix3x2fc> geometry,
			GuiPipeline pipeline, TextureSetup textureSetup, ScreenRectangle scissorArea,
			ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer vertices) {
			geometry.accept(vertices, pose);
		}
	}
}
