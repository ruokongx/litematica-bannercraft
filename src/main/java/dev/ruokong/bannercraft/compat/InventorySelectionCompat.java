package dev.ruokong.bannercraft.compat;

import net.minecraft.world.entity.player.Inventory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 跨版本读写快捷栏选中槽位：
 * 26.x 使用 {@code getSelectedSlot()/setSelectedSlot(int)}；
 * 1.21.x 使用公开字段 {@code Inventory.selected}。
 */
public final class InventorySelectionCompat {
    private InventorySelectionCompat() {
    }

    public static int getSelected(Inventory inventory) {
        if (inventory == null) {
            return 0;
        }
        try {
            Method method = Inventory.class.getMethod("getSelectedSlot");
            Object value = method.invoke(inventory);
            if (value instanceof Integer i) {
                return i;
            }
        } catch (Throwable ignored) {
            // 试字段
        }
        try {
            Field field = Inventory.class.getField("selected");
            return field.getInt(inventory);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void setSelected(Inventory inventory, int slot) {
        if (inventory == null) {
            return;
        }
        try {
            Method method = Inventory.class.getMethod("setSelectedSlot", int.class);
            method.invoke(inventory, slot);
            return;
        } catch (Throwable ignored) {
            // 试字段
        }
        try {
            Field field = Inventory.class.getField("selected");
            field.setInt(inventory, slot);
        } catch (Throwable ignored) {
            // 保持兜底
        }
    }
}
