package dev.ruokong.bannercraft.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 跨版本获取当前屏幕：26.2+ 用 {@code mc.gui.screen()}，26.1.x 用 {@code mc.screen} 字段。
 */
public final class ScreenCompat {
    private ScreenCompat() {
    }

    public static Screen currentScreen(Minecraft mc) {
        if (mc == null) {
            return null;
        }
        // 26.2/26.3：Gui#screen()
        try {
            Object gui = mc.gui;
            if (gui != null) {
                Method method = gui.getClass().getMethod("screen");
                Object value = method.invoke(gui);
                if (value instanceof Screen screen) {
                    return screen;
                }
            }
        } catch (Throwable ignored) {
            // 试下一种 API
        }
        // 26.1.x：Minecraft#screen 字段
        try {
            Field field = Minecraft.class.getField("screen");
            Object value = field.get(mc);
            if (value instanceof Screen screen) {
                return screen;
            }
        } catch (Throwable ignored) {
            // 保持兜底
        }
        return null;
    }
}
