package dev.ruokong.bannercraft.gui;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/**
 * 织补设置界面：仿投影（Litematica）的设置界面，顶部按分类分页签。
 * 所有渲染交给 MaLiLib 的 GuiConfigsBase，本模组不写渲染代码。
 *
 * <p>分页：通用 / HUD 与材料 / 合成 / 放置拦截 / 热键。</p>
 */
public class BannercraftConfigScreen extends GuiConfigsBase {
    private static Tab currentTab = Tab.GENERAL;

    public BannercraftConfigScreen(Screen parent) {
        super(10, 50, LitematicaBannerCraft.MOD_ID, parent,
                "litematica_bannercraft.gui.title.configs", "");
    }

    @Override
    public void initGui() {
        try {
            super.initGui();
        } catch (Throwable t) {
            // 打印机的 Mixin 可能与 MaLiLib 冲突，加载 WidgetConfigOption 时抛异常。
            // 兜底退出界面，避免整个游戏崩溃。
            LitematicaBannerCraft.LOGGER.error("[织补] 打开设置界面失败（打印机/MaLiLib Mixin 冲突？）", t);
            dev.ruokong.bannercraft.compat.ScreenCompat.closeScreen(net.minecraft.client.Minecraft.getInstance());
            fi.dy.masa.malilib.util.InfoUtils.printActionbarMessage(
                    StringUtils.translate("litematica_bannercraft.message.config_open_failed"));
            return;
        }
        this.clearOptions();

        int x = 10;
        int y = 26;
        for (Tab tab : Tab.values()) {
            x += this.createButton(x, y, tab);
        }
    }

    private int createButton(int x, int y, Tab target) {
        ButtonGeneric button = new ButtonGeneric(x, y, -1, 20,
                StringUtils.translate(target.translationKey));
        button.setEnabled(currentTab != target);
        dev.ruokong.bannercraft.compat.MalilibButtonCompat.addAction(this, button, () -> {
            currentTab = target;
            this.reCreateListWidget();
            if (this.getListWidget() != null) {
                this.getListWidget().resetScrollbarPosition();
            }
            this.initGui();
        });
        return button.getWidth() + 2;
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs() {
        return ConfigOptionWrapper.createFor(currentTab.options);
    }

    @Override
    protected boolean useKeybindSearch() {
        return currentTab == Tab.HOTKEYS;
    }

    @Override
    protected int getConfigWidth() {
        return switch (currentTab) {
            case HOTKEYS -> 160;
            case INTERCEPT -> 150;
            default -> 180;
        };
    }

    private enum Tab {
        GENERAL("litematica_bannercraft.gui.tab.general", BannercraftConfig.GENERAL_OPTIONS),
        HUD("litematica_bannercraft.gui.tab.hud", BannercraftConfig.HUD_OPTIONS),
        CRAFT("litematica_bannercraft.gui.tab.craft", BannercraftConfig.CRAFT_OPTIONS),
        INTERCEPT("litematica_bannercraft.gui.tab.intercept", BannercraftConfig.INTERCEPT_OPTIONS),
        HOTKEYS("litematica_bannercraft.gui.tab.hotkeys", BannercraftConfig.HOTKEYS);

        private final String translationKey;
        private final List<? extends IConfigBase> options;

        Tab(String translationKey, List<? extends IConfigBase> options) {
            this.translationKey = translationKey;
            this.options = options;
        }
    }
}
