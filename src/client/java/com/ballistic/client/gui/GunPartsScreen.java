package com.ballistic.client.gui;

import com.ballistic.ModComponents;
import com.ballistic.gun.GunPartsMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 총의 파츠 화면. 위쪽에 총의 옆모습이 크게 보이고(달린 파츠 포함), 그 아래에 파츠 자리마다 칸이 있다.
 * 바탕은 그림 파일 없이 사각형으로 직접 그린다 (바닐라 창과 같은 색).
 */
public class GunPartsScreen extends AbstractContainerScreen<GunPartsMenu> {
	private static final int PANEL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, SHADE = 0xFF555555, EDGE = 0xFF000000;
	private static final int SLOT = 0xFF8B8B8B, SLOT_DARK = 0xFF373737;
	private static final int STAGE = 0xFF2A2C31, STAGE_DARK = 0xFF17181B, STAGE_LIGHT = 0xFF4A4D55;
	private static final int LABEL = 0xFF404040;
	/** 총을 보여 주는 무대 (창 안의 좌표). */
	private static final int STAGE_X = 8, STAGE_Y = 18, STAGE_W = 160, STAGE_H = 84;
	private static final String[] PLACE_NAMES = {"container.ballistic.parts.sight", "container.ballistic.parts.muzzle",
			"container.ballistic.parts.grip", "container.ballistic.parts.magazine", "container.ballistic.parts.stock"};

	public GunPartsScreen(GunPartsMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, GunPartsMenu.INVENTORY_Y + 82);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		int x = this.leftPos;
		int y = this.topPos;
		// 창
		graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, EDGE);
		graphics.fill(x + 1, y + 1, x + this.imageWidth - 1, y + this.imageHeight - 1, SHADE);
		graphics.fill(x + 1, y + 1, x + this.imageWidth - 2, y + this.imageHeight - 2, LIGHT);
		graphics.fill(x + 3, y + 3, x + this.imageWidth - 3, y + this.imageHeight - 3, PANEL);
		// 무대
		inset(graphics, x + STAGE_X, y + STAGE_Y, STAGE_W, STAGE_H, STAGE, STAGE_DARK, STAGE_LIGHT);
		// 칸
		for (Slot slot : this.menu.slots) {
			if (slot.isActive()) {       // 이 총에 없는 파츠 자리는 그리지 않는다
				inset(graphics, x + slot.x - 1, y + slot.y - 1, 18, 18, SLOT, SLOT_DARK, LIGHT);
			}
		}
		// 총의 옆모습. 표시를 붙인 복사본을 그리면 아이템 모델이 옆모습용 배치를 고르고, 칸 크기에 갇히지 않고 제 크기로 그려진다
		ItemStack gun = this.menu.gun();
		if (!gun.isEmpty()) {
			ItemStack shown = gun.copy();
			shown.set(ModComponents.SHOWCASE, Unit.INSTANCE);
			graphics.item(shown, x + STAGE_X + STAGE_W / 2 - 8, y + STAGE_Y + STAGE_H / 2 - 8 + 4);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		super.extractLabels(graphics);
		for (int i = 0; i < PLACE_NAMES.length; i++) {
			if (!this.menu.slots.get(i).isActive()) {
				continue;
			}
			// 이름은 칸 아래 가운데에
			Component name = Component.translatable(PLACE_NAMES[i]);
			graphics.text(this.font, name, GunPartsMenu.PLACE_XY[i][0] + 8 - this.font.width(name) / 2,
					GunPartsMenu.PLACE_XY[i][1] + 20, LABEL, false);
		}
	}

	/** 안으로 들어간 사각형: 위·왼쪽 가장자리가 어둡고 아래·오른쪽이 밝다. */
	private static void inset(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int fill, int dark, int light) {
		graphics.fill(x, y, x + w, y + h, light);
		graphics.fill(x, y, x + w - 1, y + h - 1, dark);
		graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
	}
}
