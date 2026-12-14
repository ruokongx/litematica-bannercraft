package dev.ruokong.bannercraft;

import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.config.BannercraftConfigHandler;
import dev.ruokong.bannercraft.gui.BannercraftConfigScreen;
import dev.ruokong.bannercraft.runtime.BannercraftHudRenderer;
import dev.ruokong.bannercraft.runtime.BannercraftKeybindProvider;
import dev.ruokong.bannercraft.runtime.BannercraftPlacementListener;
import dev.ruokong.bannercraft.runtime.BannercraftState;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementEventFlag;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementEventHandler;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InitializationHandler;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.interfaces.IInitializationHandler;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.util.data.ModInfo;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Litematica BannerCraft（织补）客户端入口。
 *
 * <p>一句话职责：读投影 → 算缺旗 → 后台织出来 → 守住放置关。
 * 当前为 P1（只读三件套 M1+M2+M5）：不写任何 Screen 渲染代码。
 * 配置/热键声明式注册进 MaLiLib，显示挂 Litematica info HUD。</p>
 */
public class LitematicaBannerCraft implements ClientModInitializer {
    public static final String MOD_ID = "litematica_bannercraft";
    public static final String MOD_NAME = "Litematica BannerCraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        // 跟随投影生态的初始化时机（MaLiLib 初始化完成后再注册处理器）
        InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
    }

    private static final class InitHandler implements IInitializationHandler {
        @Override
        public void registerModHandlers() {
            registerConfig();
            dev.ruokong.bannercraft.runtime.PrinterCompat.detect();
            dev.ruokong.bannercraft.runtime.PrinterCompat.logEnvironment();
            registerHotkeys();
            registerTickAndEvents();
            registerHud();
            registerHotkeyActions();
            LOGGER.info("[织补] {} 已加载（P1 只读阶段）", MOD_NAME);
        }
    }

    /** 配置：注册进 MaLiLib 多模组配置框架，并把配置屏挂到 M+C 菜单。 */
    private static void registerConfig() {
        try {
            BannercraftConfigHandler configHandler = new BannercraftConfigHandler();
            ConfigManager.getInstance().registerConfigHandler(MOD_ID, configHandler);
            configHandler.load();

            Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                    new ModInfo(MOD_ID, MOD_NAME, () -> new BannercraftConfigScreen(null)));
        } catch (Throwable t) {
            LOGGER.error("[织补] 配置注册失败", t);
        }
    }

    /** 热键：走 MaLiLib 框架。 */
    private static void registerHotkeys() {
        try {
            InputEventHandler.getKeybindManager().registerKeybindProvider(new BannercraftKeybindProvider());
        } catch (Throwable t) {
            LOGGER.error("[织补] 热键注册失败", t);
        }
    }

    /** 客户端 tick（扫描调度）+ 投影变动监听（自动重扫）。 */
    private static void registerTickAndEvents() {
        try {
            TickHandler.getInstance().registerClientTickHandler(BannercraftState.get());
        } catch (Throwable t) {
            LOGGER.error("[织补] tick 注册失败", t);
        }
        try {
            SchematicPlacementEventHandler.getInstance().registerSchematicPlacementEventListener(
                    new BannercraftPlacementListener(),
                    List.of(SchematicPlacementEventFlag.ALL_EVENTS));
        } catch (Throwable t) {
            LOGGER.error("[织补] 投影事件监听注册失败", t);
        }
    }

    /** 显示：挂到 Litematica info HUD。 */
    private static void registerHud() {
        BannercraftHudRenderer.ensureRegistered();
    }

    private static void registerHotkeyActions() {
        try {
            BannercraftConfig.OPEN_CONFIG.getKeybind().setCallback((action, keybind) -> {
                GuiBase.openGui(new BannercraftConfigScreen(null));
                return true;
            });
        } catch (Throwable t) {
            LOGGER.error("[织补] 打开配置界面的热键注册失败", t);
        }

        try {
            BannercraftConfig.RESCAN.getKeybind().setCallback((action, keybind) -> {
                if (!BannercraftConfig.enabled()) {
                    InfoUtils.printActionbarMessage(
                            StringUtils.translate("litematica_bannercraft.message.disabled_hint"));
                    return true;
                }
                BannercraftState.get().requestScan();
                InfoUtils.printActionbarMessage(StringUtils.translate("litematica_bannercraft.message.rescan_requested"));
                return true;
            });
        } catch (Throwable t) {
            LOGGER.error("[织补] 重扫热键注册失败", t);
        }

        try {
            BannercraftConfig.TOGGLE_HUD.getKeybind().setCallback((action, keybind) -> {
                if (!BannercraftConfig.enabled()) {
                    InfoUtils.printActionbarMessage(
                            StringUtils.translate("litematica_bannercraft.message.disabled_hint"));
                    return true;
                }
                boolean enabled = !BannercraftConfig.HUD_ENABLED.getBooleanValue();
                BannercraftConfig.HUD_ENABLED.setBooleanValue(enabled);
                InfoUtils.printActionbarMessage(StringUtils.translate(
                        enabled ? "litematica_bannercraft.message.hud_on" : "litematica_bannercraft.message.hud_off"));
                return true;
            });
        } catch (Throwable t) {
            LOGGER.error("[织补] HUD 开关热键注册失败", t);
        }

        try {
            BannercraftConfig.TOGGLE_MOD.getKeybind().setCallback((action, keybind) -> {
                boolean nowEnabled = !BannercraftConfig.ENABLED.getBooleanValue();
                BannercraftConfig.ENABLED.setBooleanValue(nowEnabled);
                if (!nowEnabled) {
                    dev.ruokong.bannercraft.craft.BannercraftCraftEngine.get().stop();
                } else {
                    BannercraftState.get().requestScan();
                }
                dev.ruokong.bannercraft.config.BannercraftConfigHandler.saveNow();
                InfoUtils.printActionbarMessage(StringUtils.translate(
                        nowEnabled ? "litematica_bannercraft.message.mod_on"
                                   : "litematica_bannercraft.message.mod_off"));
                return true;
            });
        } catch (Throwable t) {
            LOGGER.error("[织补] 总开关热键注册失败", t);
        }

        try {
            BannercraftConfig.START_CRAFT.getKeybind().setCallback((action, keybind) -> {
                if (!BannercraftConfig.enabled()) {
                    InfoUtils.printActionbarMessage(
                            StringUtils.translate("litematica_bannercraft.message.disabled_hint"));
                    return true;
                }
                dev.ruokong.bannercraft.craft.BannercraftCraftEngine.get()
                        .toggle(BannercraftState.get().diff());
                return true;
            });
        } catch (Throwable t) {
            LOGGER.error("[织补] 合成开关键注册失败", t);
        }
    }
}
