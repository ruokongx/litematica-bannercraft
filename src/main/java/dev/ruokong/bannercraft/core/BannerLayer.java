package dev.ruokong.bannercraft.core;

import net.minecraft.world.item.DyeColor;

/**
 * 旗帜上的一层图案：图案 id + 染料颜色。顺序敏感，index 0 = 最底层。
 */
public record BannerLayer(String patternId, DyeColor color) {
    /** 旧版（≤1.20.4）litematic 数据里无法直接还原的图案。 */
    public static final String LEGACY_UNKNOWN = "__legacy__";

    public BannerLayer {
        patternId = normalizePatternId(patternId);
        if (color == null) {
            color = DyeColor.WHITE;
        }
    }

    /** 归一化图案 id：去掉 minecraft: 命名空间前缀，便于跨来源比较。 */
    public static String normalizePatternId(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String id = raw.trim();
        if (id.startsWith("minecraft:")) {
            id = id.substring("minecraft:".length());
        }
        return id;
    }

    public boolean isKnown() {
        return !patternId.isEmpty() && !LEGACY_UNKNOWN.equals(patternId);
    }
}
