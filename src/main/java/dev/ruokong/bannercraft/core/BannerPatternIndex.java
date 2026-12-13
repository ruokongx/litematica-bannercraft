package dev.ruokong.bannercraft.core;

import dev.ruokong.bannercraft.compat.BannerPatternItemsCompat;
import net.minecraft.world.item.Item;

/**
 * 图案 → 织布机图案物品 的映射（图案物品不消耗，材料清单按每种 1 个计）。
 * 具体 Items 字段由 {@link BannerPatternItemsCompat} 按版本反射解析。
 */
public final class BannerPatternIndex {
    private BannerPatternIndex() {
    }

    /** 该图案需要图案物品；返回 null 表示没有对应物品（如 1.21.1 的 bricks/curly_border）。 */
    public static Item itemFor(String patternId) {
        return BannerPatternItemsCompat.itemFor(BannerLayer.normalizePatternId(patternId));
    }

    /** 图案物品 → 图案 id；不是本模组已知的图案物品返回 null。 */
    public static String patternForItem(Item item) {
        return BannerPatternItemsCompat.patternForItem(item);
    }

    public static boolean requiresPatternItem(String patternId) {
        return BannerPatternItemsCompat.requiresPatternItem(BannerLayer.normalizePatternId(patternId));
    }
}