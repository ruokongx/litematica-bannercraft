package dev.ruokong.bannercraft.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 跨版本获取/关闭当前屏幕：
 * 26.2+ 用 {@code mc.gui.screen()}；26.1.x 及更早用 {@code mc.screen} 字段。
 * 全部通过反射访问，避免不同版本字段/方法在编译期不存在。
 */
public final class ScreenCompat {
    private ScreenCompat() {
    }

    public static Screen currentScreen(Minecraft mc) {
        if (mc == null) {
            return null;
        }
        // 26.2+：Gui#screen()
        try {
            Field guiField = Minecraft.class.getField("gui");
            Object gui = guiField.get(mc);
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
        // 26.1.x / 1.21.x：Minecraft#screen 字段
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

    /** 关闭当前屏幕：26.x 用 setScreenAndShow，1.21.x 用 setScreen。 */
    public static void closeScreen(Minecraft mc) {
        if (mc == null) {
            return;
        }
        try {
            Method method = Minecraft.class.getMethod("setScreenAndShow", Screen.class);
            method.invoke(mc, new Object[]{null});
            return;
        } catch (Throwable ignored) {
            // 试下一种 API
        }
        try {
            Method method = Minecraft.class.getMethod("setScreen", Screen.class);
            method.invoke(mc, new Object[]{null});
        } catch (Throwable ignored) {
            // 保持兜底
        }
    }
}
