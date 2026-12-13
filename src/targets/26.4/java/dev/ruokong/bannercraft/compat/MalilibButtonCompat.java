package dev.ruokong.bannercraft.compat;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;

/**
 * MaLiLib 按钮回调兼容层（26.4+）：{@code IButtonActionHandler#handleAction(...)} 返回 boolean。
 */
public final class MalilibButtonCompat {
    private MalilibButtonCompat() {
    }

    public static <G extends GuiBase> void addAction(G gui, ButtonGeneric button, Runnable action) {
        gui.addButton(button, (btn, mouseButton) -> {
            action.run();
            return true;
        });
    }
}
