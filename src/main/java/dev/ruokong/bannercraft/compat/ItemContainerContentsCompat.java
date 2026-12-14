package dev.ruokong.bannercraft.compat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.stream.Stream;

/** 1.21.11：ItemContainerContents 直接提供 nonEmptyStream()。 */
public final class ItemContainerContentsCompat {
    private ItemContainerContentsCompat() {
    }

    public static Stream<ItemStack> nonEmptyItems(ItemContainerContents contents) {
        return contents == null ? Stream.empty() : contents.nonEmptyStream();
    }
}