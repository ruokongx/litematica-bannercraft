package dev.ruokong.bannercraft.compat;

import fi.dy.masa.malilib.config.options.ConfigHotkey;

import java.lang.reflect.Method;

/**
 * 跨版本读写热键字符串：
 * 26.x 使用 {@code getHotkeyStringValue/setHotkeyStringValue}，
 * 1.21.x 的 MaLiLib 使用 {@code getStringValue/setValueFromString}。
 */
public final class ConfigHotkeyCompat {
    private ConfigHotkeyCompat() {
    }

    public static String value(ConfigHotkey hotkey) {
        Object value = invoke(hotkey, "getHotkeyStringValue");
        if (value instanceof String s) {
            return s;
        }
        value = invoke(hotkey, "getStringValue");
        return value instanceof String s ? s : "";
    }

    public static void setValue(ConfigHotkey hotkey, String value) {
        if (invokeSet(hotkey, "setHotkeyStringValue", value)) {
            return;
        }
        invokeSet(hotkey, "setValueFromString", value);
    }

    private static Object invoke(Object target, String name) {
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean invokeSet(Object target, String name, String value) {
        try {
            Method method = target.getClass().getMethod(name, String.class);
            method.invoke(target, value);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
