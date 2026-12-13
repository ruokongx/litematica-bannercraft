package dev.ruokong.bannercraft.core;

import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.world.item.DyeColor;

/**
 * 展示用名称（走语言文件，支持中/英）。
 */
public final class BannerNames {
    private BannerNames() {
    }

    public static String color(DyeColor color) {
        if (color == null) {
            return StringUtils.translate("litematica_bannercraft.color.unknown");
        }
        return StringUtils.getTranslatedOrFallback("litematica_bannercraft.color." + color.getName(), color.getName());
    }

    public static String pattern(String patternId) {
        String id = BannerLayer.normalizePatternId(patternId);
        if (id.isEmpty()) {
            return StringUtils.translate("litematica_bannercraft.pattern.empty");
        }
        if (BannerLayer.LEGACY_UNKNOWN.equals(id)) {
            return StringUtils.translate("litematica_bannercraft.pattern.legacy");
        }
        return StringUtils.getTranslatedOrFallback("litematica_bannercraft.pattern." + id, id);
    }

    /** 底色描述，例如「红底」/ "Red base"。 */
    public static String base(DyeColor color) {
        return StringUtils.translate("litematica_bannercraft.design.base", color(color));
    }

    /** 单层描述，例如「白十字」/ "White Cross"。 */
    public static String layer(BannerLayer layer) {
        return StringUtils.translate("litematica_bannercraft.design.layer", color(layer.color()), pattern(layer.patternId()));
    }
}
