package dev.ruokong.bannercraft.compat;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 1.21.1 的图案物品映射：该版本只有 8 种图案物品，没有 bricks / curly_border 的图案物品。
 * 直接编译期引用 Items 常量（Loom 会重映射）；不要用反射访问 Items。
 */
public final class BannerPatternItemsCompat {
    private BannerPatternItemsCompat() {
    }

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static final Set<String> REQUIRES_ITEM = Set.of(
            "flower", "creeper", "skull", "mojang", "globe", "piglin",
            "flow", "guster", "bricks", "curly_border");

    static {
        ITEMS.put("flower", Items.FLOWER_BANNER_PATTERN);
        ITEMS.put("creeper", Items.CREEPER_BANNER_PATTERN);
        ITEMS.put("skull", Items.SKULL_BANNER_PATTERN);
        ITEMS.put("mojang", Items.MOJANG_BANNER_PATTERN);
        ITEMS.put("globe", Items.GLOBE_BANNER_PATTERN);
        ITEMS.put("piglin", Items.PIGLIN_BANNER_PATTERN);
        ITEMS.put("flow", Items.FLOW_BANNER_PATTERN);
        ITEMS.put("guster", Items.GUSTER_BANNER_PATTERN);
    }

    public static Item itemFor(String patternId) {
        return ITEMS.get(patternId);
    }

    public static String patternForItem(Item item) {
        if (item == null) {
            return null;
        }
        for (Map.Entry<String, Item> entry : ITEMS.entrySet()) {
            if (entry.getValue() == item) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static boolean requiresPatternItem(String patternId) {
        return ITEMS.containsKey(patternId);
    }

    /** 该版本理论上需要图案物品、但当前版本没有这个物品（如 1.21.1 的 bricks/curly_border）。 */
    public static boolean isUncraftable(String patternId) {
        return REQUIRES_ITEM.contains(patternId) && !ITEMS.containsKey(patternId);
    }
}
