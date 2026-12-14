package dev.ruokong.bannercraft.compat;

import net.minecraft.world.entity.player.Inventory;

/** 1.21.x：快捷栏选中槽位是公开字段 Inventory.selected。 */
public final class InventorySelectionCompat {
    private InventorySelectionCompat() {
    }

    public static int getSelected(Inventory inventory) {
        return inventory == null ? 0 : inventory.selected;
    }

    public static void setSelected(Inventory inventory, int slot) {
        if (inventory != null) {
            inventory.selected = slot;
        }
    }
}