package com.ballistic.gun;

import java.util.List;

import com.ballistic.Ballistic;
import com.ballistic.ModComponents;
import com.ballistic.item.GunItem;
import com.ballistic.item.PartItem;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 총의 파츠 화면. 인벤토리에서 빈 손으로 총을 우클릭하면 열린다.
 * 파츠 자리마다 칸이 하나 있고, 거기에 파츠를 넣고 빼면 곧바로 총에 적힌다 (총의 컴포넌트가 원본이고 칸은 그것을 비춘다).
 * 총 자체는 인벤토리의 제자리에 그대로 있고, 이 화면이 열려 있는 동안에는 옮길 수 없다.
 */
public class GunPartsMenu extends AbstractContainerMenu {
	public static final MenuType<GunPartsMenu> TYPE = Registry.register(BuiltInRegistries.MENU, Ballistic.id("gun_parts"),
			new MenuType<>(GunPartsMenu::new, FeatureFlags.VANILLA_SET));

	/** 파츠 자리와, 화면에서 그 칸이 놓이는 곳 (총 그림을 기준으로: 조준기는 위, 손잡이는 아래). */
	public static final List<DataComponentType<Identifier>> PLACES = List.of(ModComponents.SIGHT, ModComponents.MUZZLE,
			ModComponents.GRIP, ModComponents.MAGAZINE, ModComponents.STOCK);
	/** 칸은 한 줄로 놓이고, 이름은 칸 아래에 쓴다. */
	public static final int[][] PLACE_XY = {{9, 107}, {44, 107}, {79, 107}, {114, 107}, {149, 107}};
	public static final int INVENTORY_Y = 152;

	private final Inventory inventory;
	private final SimpleContainer parts = new SimpleContainer(PLACES.size());
	/** 총이 들어 있는 인벤토리 칸. 서버가 정하고 클라이언트로 전해진다 (그 전에는 -1). */
	private final DataSlot gunSlot = DataSlot.standalone();
	private boolean loading;

	/** 클라이언트 쪽. */
	public GunPartsMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, -1);
	}

	public GunPartsMenu(int containerId, Inventory inventory, int gunSlot) {
		super(TYPE, containerId);
		this.inventory = inventory;
		this.gunSlot.set(gunSlot);
		this.addDataSlot(this.gunSlot);
		for (int i = 0; i < PLACES.size(); i++) {
			DataComponentType<Identifier> place = PLACES.get(i);
			this.addSlot(new Slot(this.parts, i, PLACE_XY[i][0], PLACE_XY[i][1], Slot.Section.CONTAINER) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return this.isActive() && stack.getItem() instanceof PartItem part && part.slot() == place
							&& part.fits(GunPartsMenu.this.gun());
				}

				/** 이 총에 없는 자리의 칸은 쓰지 않는다 (화면에도 보이지 않는다). */
				@Override
				public boolean isActive() {
					return GunItem.accepts(GunPartsMenu.this.gun(), place);
				}

				@Override
				public int getMaxStackSize() {
					return 1;
				}

				@Override
				public void setChanged() {
					super.setChanged();
					GunPartsMenu.this.writeBack();
				}
			});
		}
		this.addStandardInventorySlots(inventory, 8, INVENTORY_Y);
		// 총에 지금 달린 파츠를 칸에 채운다
		ItemStack gun = this.gun();
		this.loading = true;
		for (int i = 0; i < PLACES.size(); i++) {
			this.parts.setItem(i, gun.isEmpty() ? ItemStack.EMPTY : GunItem.part(gun, PLACES.get(i)));
		}
		this.loading = false;
	}

	/** 인벤토리에서 이 칸에 있는 총의 파츠 화면을 연다 (서버). */
	public static void open(ServerPlayer player, int slot) {
		Inventory inventory = player.getInventory();
		if (slot < 0 || slot >= inventory.getContainerSize() || !(inventory.getItem(slot).getItem() instanceof GunItem)
				|| !player.containerMenu.getCarried().isEmpty()) {
			return;
		}
		player.openMenu(new SimpleMenuProvider((id, inv, p) -> new GunPartsMenu(id, inv, slot),
				Component.translatable("container.ballistic.parts", inventory.getItem(slot).getHoverName())));
	}

	public int gunSlot() {
		return this.gunSlot.get();
	}

	/** 이 화면이 다루는 총. 아직 모르거나 사라졌으면 빈 ItemStack. */
	public ItemStack gun() {
		int slot = this.gunSlot.get();
		if (slot < 0 || slot >= this.inventory.getContainerSize()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = this.inventory.getItem(slot);
		return stack.getItem() instanceof GunItem ? stack : ItemStack.EMPTY;
	}

	/** 칸의 내용을 총에 적는다. 서버에서만 한다 (클라이언트의 총은 서버가 보내 주는 것으로 바뀐다). */
	private void writeBack() {
		if (this.loading || this.inventory.player.level().isClientSide()) {
			return;
		}
		ItemStack gun = this.gun();
		if (gun.isEmpty()) {
			return;
		}
		for (int i = 0; i < PLACES.size(); i++) {
			ItemStack part = this.parts.getItem(i);
			if (part.isEmpty()) {
				gun.remove(PLACES.get(i));
			} else {
				gun.set(PLACES.get(i), BuiltInRegistries.ITEM.getKey(part.getItem()));
			}
		}
		GunItem.afterPartsChanged(gun, this.inventory.player);
	}

	private boolean isGunSlot(Slot slot) {
		return slot.container == this.inventory && slot.getContainerSlot() == this.gunSlot.get();
	}

	/** 총이 든 칸은 건드릴 수 없다: 집기, 놓기, 숫자 키로 바꾸기, 버리기 모두. */
	@Override
	public void clicked(int slotIndex, int buttonNum, ContainerInput containerInput, Player player) {
		if (slotIndex >= 0 && slotIndex < this.slots.size() && this.isGunSlot(this.slots.get(slotIndex))) {
			return;
		}
		if (containerInput == ContainerInput.SWAP && buttonNum == this.gunSlot.get()) {
			return;
		}
		super.clicked(slotIndex, buttonNum, containerInput, player);
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
		return !this.isGunSlot(target) && target.container != this.parts;
	}

	/** Shift+클릭: 인벤토리의 파츠는 맞는 자리로, 자리의 파츠는 인벤토리로. */
	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = this.slots.get(slotIndex);
		if (slot == null || !slot.hasItem() || this.isGunSlot(slot)) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		int places = PLACES.size();
		if (slotIndex < places) {
			if (!this.moveItemStackTo(stack, places, this.slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else if (!this.moveItemStackTo(stack, 0, places, false)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == before.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		return before;
	}

	/** 총이 제자리에 있는 동안만 열려 있다. */
	@Override
	public boolean stillValid(Player player) {
		return !this.gun().isEmpty();
	}

	public static void init() {
	}
}
