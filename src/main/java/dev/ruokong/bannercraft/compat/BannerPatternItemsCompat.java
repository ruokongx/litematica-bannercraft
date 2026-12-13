package dev.ruokong.bannercraft.compat;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Map;

/**
 * 织布机图案物品的跨版本映射：
 * 1.21.1 只有 8 种图案物品；1.21.2+/26.x 新增 bricks（FIELD_MASONED）与 curly_border（BORDURE_INDENTED）。
 * 用反射取 Items 字段，版本不存在时跳过该图案。
 */
public final class BannerPatternItemsCompat {
    private BannerPatternItemsCompat() {
    }

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static final Set<String> REQUIRES_ITEM = Set.of(
            "flower", "creeper", "skull", "mojang", "globe", "piglin",
            "flow", "guster", "bricks", "curly_border");

    static {
        put("flower", "FLOWER_BANNER_PATTERN");
        put("creeper", "CREEPER_BANNER_PATTERN");
        put("skull", "SKULL_BANNER_PATTERN");
        put("mojang", "MOJANG_BANNER_PATTERN");
        put("globe", "GLOBE_BANNER_PATTERN");
        put("piglin", "PIGLIN_BANNER_PATTERN");
        put("flow", "FLOW_BANNER_PATTERN");
        put("guster", "GUSTER_BANNER_PATTERN");
        put("bricks", "FIELD_MASONED_BANNER_PATTERN", "BRICKS_BANNER_PATTERN");
        put("curly_border", "BORDURE_INDENTED_BANNER_PATTERN", "CURLY_BORDER_BANNER_PATTERN");
    }

    private static void put(String id, String... fieldNames) {
        for (String fieldName : fieldNames) {
            try {
                Field field = Items.class.getField(fieldName);
                Object value = field.get(null);
                if (value instanceof Item item) {
                    ITEMS.put(id, item);
                    return;
                }
            } catch (Throwable ignored) {
                // 该版本没有这个字段，试下一个
            }
        }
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
    }}
