package com.ballistic.client.render;

import com.ballistic.client.mixin.SpriteContentsAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Cache narrow, dark joints once per model bake. Never keep the atlas image on a chunk worker. */
final class PavingJoints {
	static final int TILE = 32;
	private final TextureAtlasSprite paving;
	private final int size;
	private final byte[] contrast;

	PavingJoints(TextureAtlasSprite paving) {
		this.paving = paving;
		var sheet = paving.contents();
		size = sheet.width();
		if (size % TILE != 0 || sheet.height() != size || !(sheet instanceof SpriteContentsAccessor pixels)
				|| pixels.ballistic$originalImage().format() != NativeImage.Format.RGBA) {
			contrast = null;
			return;
		}
		var image = pixels.ballistic$originalImage();
		contrast = new byte[size * size];
		for (int z=0; z<size; z++) for (int x=0; x<size; x++) {
			int horizontal = Math.min(image.getPixel((x+size-3)%size,z) >>> 8 & 255, image.getPixel((x+3)%size,z) >>> 8 & 255);
			int vertical = Math.min(image.getPixel(x,(z+size-3)%size) >>> 8 & 255, image.getPixel(x,(z+3)%size) >>> 8 & 255);
			int depth = Math.max(horizontal,vertical) - (image.getPixel(x,z) >>> 8 & 255);
			contrast[z*size+x] = (byte)Math.clamp(depth,0,48);
		}
	}

	// Match the top face projection, including negative coordinates. Keep roots in their
	// owning tile so a nearby joint can't pull them under a seat or across a drop.
	int nearest(BlockPos pos, float localX, float localZ) {
		int x = Math.min(TILE-1, (int)(localX*TILE)), z = Math.min(TILE-1, (int)(localZ*TILE));
		int best = z*TILE+x;
		if (contrast == null) return best;
		int u = Math.round(BuildingModel.uv(paving,pos,Direction.EAST,0)*size);
		int v = Math.round(BuildingModel.uv(paving,pos,Direction.SOUTH,0)*size);
		int score = 12;
		for (int j=Math.max(0,z-5); j<=Math.min(TILE-1,z+5); j++) {
			for (int i=Math.max(0,x-5); i<=Math.min(TILE-1,x+5); i++) {
				int value = contrast[(v+j)*size+u+i] - (i-x)*(i-x) - (j-z)*(j-z);
				if (value > score) {
					score = value;
					best = j*TILE+i;
				}
			}
		}
		return best;
	}
}
