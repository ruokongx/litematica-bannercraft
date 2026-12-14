package dev.ruokong.bannercraft.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** 1.21.1：通过 HolderLookup + ResourceKey 查找图案 Holder。 */
public final class BannerPatternCompat {
    private BannerPatternCompat() {
    }

    public static Object findHolder(Level level, String rawPatternId) {
        if (level == null) {
            return null;
        }
        try {
            var lookup = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            var key = ResourceKey.create(Registries.BANNER_PATTERN,
                    ResourceLocation.withDefaultNamespace(rawPatternId));
            return lookup.get(key).orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }
}