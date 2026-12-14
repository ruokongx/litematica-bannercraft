package dev.ruokong.bannercraft.compat;

import fi.dy.masa.malilib.config.options.ConfigHotkey;

/** 1.21.1（MaLiLib 0.21.10）：旧版热键字符串 API。 */
public final class ConfigHotkeyCompat {
    private ConfigHotkeyCompat() {
    }

    public static String value(ConfigHotkey hotkey) {
        return hotkey == null ? "" : hotkey.getStringValue();
    }

    public static void setValue(ConfigHotkey hotkey, String value) {
        if (hotkey != null) {
            hotkey.setValueFromString(value);
        }
    }
}