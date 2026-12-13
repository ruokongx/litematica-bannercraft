package dev.ruokong.bannercraft.mixin;

import dev.ruokong.bannercraft.gui.BannercraftConfigScreen;
import fi.dy.masa.litematica.gui.GuiMainMenu;
import fi.dy.masa.litematica.selection.SelectionMode;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 Litematica 主菜单（按 M 打开）「打印机设置」右侧那一列的第一行加「织补设置」。
 *
 * <p>主菜单按钮是两列布局：左列 x=12、右列 x=12+列宽+20；本按钮在第三列同一行顶部（y=30），
 * 即「打印机设置」右侧空列的第一行。列宽沿用 Litematica 自己的算法，保证与主菜单按钮一致。</p>
 */
@Mixin(value = GuiMainMenu.class, remap = false)
public abstract class GuiMainMenuMixin extends GuiBase {
    @Inject(method = "initGui", at = @At("TAIL"), remap = false)
    private void bannercraft$appendSettingsButton(CallbackInfo ci) {
        int columnWidth = computeColumnWidth();
        int x = 12 + (columnWidth + 20) * 2; // 第三列：配置菜单/打印机设置（第二列）右边
        int y = 30;                          // 第一行

        ButtonGeneric button = new ButtonGeneric(x, y, columnWidth, 20,
                StringUtils.translate("litematica_bannercraft.gui.button.open_config"));
        dev.ruokong.bannercraft.compat.MalilibButtonCompat.addAction(this, button,
                () -> GuiBase.openGui(new BannercraftConfigScreen(this)));
    }

    /** 复刻 Litematica 主菜单的列宽计算，保证与主菜单按钮同宽同列。 */
    private int computeColumnWidth() {
        int width = 0;
        for (GuiMainMenu.ButtonListenerChangeMenu.ButtonType type
                : GuiMainMenu.ButtonListenerChangeMenu.ButtonType.values()) {
            width = Math.max(width, this.getStringWidth(type.getDisplayName()) + 30);
        }
        for (SelectionMode mode : SelectionMode.values()) {
            String label = StringUtils.translate("litematica.gui.button.area_selection_mode", mode.getDisplayName());
            width = Math.max(width, this.getStringWidth(label) + 10);
        }
        return width;
    }
}
