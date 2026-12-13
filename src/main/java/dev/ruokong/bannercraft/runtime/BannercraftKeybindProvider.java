package dev.ruokong.bannercraft.runtime;

import dev.ruokong.bannercraft.config.BannercraftConfig;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;

/**
 * 把本模组的热键注册进 MaLiLib 的热键框架（会出现在投影生态的热键配置里）。
 */
public final class BannercraftKeybindProvider implements IKeybindProvider {
    private static final String MOD_DISPLAY_NAME = "Litematica BannerCraft";
    private static final String CATEGORY_KEY = "litematica_bannercraft.hotkeys.category";

    @Override
    public void addKeysToMap(IKeybindManager manager) {
        for (ConfigHotkey hotkey : BannercraftConfig.HOTKEYS) {
            manager.addKeybindToMap(hotkey.getKeybind());
        }
    }

    @Override
    public void addHotkeys(IKeybindManager manager) {
        manager.addHotkeysForCategory(MOD_DISPLAY_NAME, CATEGORY_KEY, BannercraftConfig.HOTKEYS);
    }
}
