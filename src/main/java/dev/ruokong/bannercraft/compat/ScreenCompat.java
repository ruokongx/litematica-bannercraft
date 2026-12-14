package dev.ruokong.bannercraft.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** 1.21.11：Minecraft 直接有 screen 字段与 setScreen()。 */
public final class ScreenCompat {
    private ScreenCompat() {
    }

    public static Screen currentScreen(Minecraft mc) {
        return mc == null ? null : mc.screen;
    }

    public static void closeScreen(Minecraft mc) {
        if (mc != null) {
            mc.setScreen(null);
        }
    }
}