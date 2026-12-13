package dev.ruokong.bannercraft.compat;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;

/**
 * MaLiLib 按钮回调兼容层（26.1 - 26.3）：{@code IButtonActionListener} 无返回值。
 * 26.4 的 API 改为 {@code IButtonActionHandler#handleAction(...)} 返回 boolean，
 * 对应实现在 {@code src/targets/26.4/java} 中。
 */
public final class MalilibButtonCompat {
    private MalilibButtonCompat() {
    }

    public static <G extends GuiBase> void addAction(G gui, ButtonGeneric button, Runnable action) {
        gui.addButton(button, (btn, mouseButton) -> action.run());
    }
}
