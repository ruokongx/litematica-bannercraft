package dev.ruokong.bannercraft.compat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.lang.reflect.Method;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * 跨版本读取 {@link ItemContainerContents} 的非空物品：
 * 26.x 方法名为 {@code nonEmptyItemCopyStream()}，1.21.x 为 {@code nonEmptyStream()}。
 */
public final class ItemContainerContentsCompat {
    private ItemContainerContentsCompat() {
    }

    public static Stream<ItemStack> nonEmptyItems(ItemContainerContents contents) {
        if (contents == null) {
            return Stream.empty();
        }
        // 26.x
        Object value = invoke(contents, "nonEmptyItemCopyStream");
        if (value instanceof Stream<?> stream) {
            return castStream(stream);
        }
        // 1.21.x
        value = invoke(contents, "nonEmptyStream");
        if (value instanceof Stream<?> stream) {
            return castStream(stream);
        }
        // 更老的兜底
        value = invoke(contents, "nonEmptyItemsCopy");
        if (value instanceof Iterable<?> iterable) {
            return castStream(StreamSupport.stream(iterable.spliterator(), false));
        }
        value = invoke(contents, "nonEmptyItems");
        if (value instanceof Iterable<?> iterable) {
            return castStream(StreamSupport.stream(iterable.spliterator(), false));
        }
        return Stream.empty();
    }

    private static Object invoke(Object target, String name) {
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Stream<ItemStack> castStream(Stream<?> stream) {
        return (Stream<ItemStack>) stream;
    }
}
