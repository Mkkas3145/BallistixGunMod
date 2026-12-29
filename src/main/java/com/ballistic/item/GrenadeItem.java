package com.ballistic.item;

import net.minecraft.world.item.Item;

public final class GrenadeItem extends Item {
	public enum Kind {
		FRAG(65), FLASH(30), SMOKE(32), MOLOTOV(Integer.MAX_VALUE);
		public final int fuse;
		Kind(int fuse) { this.fuse=fuse; }
		public Item item() {
			return switch(this) {
				case FRAG -> ModItems.FRAG_GRENADE;
				case FLASH -> ModItems.FLASHBANG;
				case SMOKE -> ModItems.SMOKE_GRENADE;
				case MOLOTOV -> ModItems.MOLOTOV;
			};
		}
	}
	public final Kind kind;
	public GrenadeItem(Properties properties,Kind kind) {
		super(properties.stacksTo(4));
		this.kind=kind;
	}
}
