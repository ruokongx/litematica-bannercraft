package dev.ruokong.bannercraft.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Map;

/**
 * 图案 → 织布机图案物品 的映射（这 10 个图案必须把图案物品放进织布机图案槽）。
 *
 * <p>图案物品不消耗、只要求「有」，因此材料清单里按「每种图案 1 个」计。</p>
 */
public final class BannerPatternIndex {
    private BannerPatternIndex() {
    }

    private static final Map<String, Item> PATTERN_ITEMS = Map.ofEntries(
            Map.entry("flower", Items.FLOWER_BANNER_PATTERN),
            Map.entry("creeper", Items.CREEPER_BANNER_PATTERN),
            Map.entry("skull", Items.SKULL_BANNER_PATTERN),
            Map.entry("mojang", Items.MOJANG_BANNER_PATTERN),
            Map.entry("globe", Items.GLOBE_BANNER_PATTERN),
            Map.entry("piglin", Items.PIGLIN_BANNER_PATTERN),
            Map.entry("flow", Items.FLOW_BANNER_PATTERN),
            Map.entry("guster", Items.GUSTER_BANNER_PATTERN),
            Map.entry("bricks", Items.FIELD_MASONED_BANNER_PATTERN),
            Map.entry("curly_border", Items.BORDURE_INDENTED_BANNER_PATTERN)
    );

    /** 该图案需要图案物品；返回 null 表示内置图案（只需染料）。 */
    public static Item itemFor(String patternId) {
        return PATTERN_ITEMS.get(BannerLayer.normalizePatternId(patternId));
    }

    /** 图案物品 → 图案 id；不是本模组已知的图案物品返回 null。 */
    public static String patternForItem(Item item) {
        if (item == null) {
            return null;
        }
        for (Map.Entry<String, Item> entry : PATTERN_ITEMS.entrySet()) {
            if (entry.getValue() == item) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static boolean requiresPatternItem(String patternId) {
        return PATTERN_ITEMS.containsKey(BannerLayer.normalizePatternId(patternId));
    }
}
