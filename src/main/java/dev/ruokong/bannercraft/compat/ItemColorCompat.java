package dev.ruokong.bannercraft.compat;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * 跨版本获取「颜色 → 空白旗帜 / 染料物品」：
 * 26.1.x 用 {@code Items.WHITE_BANNER} 这类常量，26.2+ 改成 {@code Items.BANNER.pick(DyeColor)}。
 * 两套 API 在编译期不共存，这里用反射在运行时选择。
 */
public final class ItemColorCompat {
    private ItemColorCompat() {
    }

    public static Item banner(DyeColor color) {
        return find(color, "_BANNER", "BANNER");
    }

    public static Item dye(DyeColor color) {
        return find(color, "_DYE", "DYE");
    }

    private static Item find(DyeColor color, String suffix, String collectionField) {
        if (color == null) {
            return Items.AIR;
        }
        String prefix = color.name().toUpperCase(Locale.ROOT);
        // 26.1.x：Items.WHITE_BANNER / Items.WHITE_DYE
        try {
            Field field = Items.class.getField(prefix + suffix);
            Object value = field.get(null);
            if (value instanceof Item item) {
                return item;
            }
        } catch (Throwable ignored) {
            // 试下一种 API
        }
        // 26.2+：Items.BANNER.pick(DyeColor) / Items.DYE.pick(DyeColor)
        try {
            Field field = Items.class.getField(collectionField);
            Object collection = field.get(null);
            Method pick = collection.getClass().getMethod("pick", DyeColor.class);
            Object value = pick.invoke(collection, color);
            if (value instanceof Item item) {
                return item;
            }
        } catch (Throwable ignored) {
            // 保持兜底
        }
        return Items.AIR;
    }
}
