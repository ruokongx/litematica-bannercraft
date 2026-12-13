package dev.ruokong.bannercraft.compat;

import java.lang.reflect.Method;

/**
 * 跨版本资源键路径：26.x 用 {@code ResourceKey#identifier()}，1.21.x 用 {@code ResourceKey#location()}。
 */
public final class ResourceKeyCompat {
    private ResourceKeyCompat() {
    }

    public static String path(Object key) {
        if (key == null) {
            return "";
        }
        Object location = invoke(key, "identifier");
        if (location == null) {
            location = invoke(key, "location");
        }
        if (location == null) {
            return "";
        }
        Object path = invoke(location, "getPath");
        if (path instanceof String s) {
            return s;
        }
        return location.toString();
    }

    private static Object invoke(Object target, String name) {
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
