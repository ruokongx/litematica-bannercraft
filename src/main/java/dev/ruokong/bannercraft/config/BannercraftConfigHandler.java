package dev.ruokong.bannercraft.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.ruokong.bannercraft.LitematicaBannerCraft;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigHandler;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 配置文件读写（config/litematica_bannercraft.json）。格式遵循 MaLiLib 的多模组配置惯例：
 * 每个分类一个 JsonObject，选项按 name 存放。
 */
public final class BannercraftConfigHandler implements IConfigHandler {
    private static final String CONFIG_CATEGORY = "Generic";
    private static final String HOTKEY_CATEGORY = "Hotkeys";
    private static final String VERSION_KEY = "configVersion";
    private static final String LAST_FORK_KEY = "printerLastFork";
    private static final int CONFIG_VERSION = 2;
    /** 旧版本遗留、已经删掉的配置项，读取时顺手清理掉。 */
    private static final String[] OBSOLETE_OPTION_KEYS = {
            "hudShowPlaced", "hudShowDesignCount", "hudUseIconList", "hudBackground"
    };

    private final Path configFile = FabricLoader.getInstance().getConfigDir()
            .resolve(LitematicaBannerCraft.MOD_ID + ".json");
    private int loadedVersion = CONFIG_VERSION;

    @Override
    public void load() {
        if (!Files.exists(configFile)) {
            loadedVersion = CONFIG_VERSION;
            return;
        }
        try {
            String json = Files.readString(configFile, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has(VERSION_KEY) && root.get(VERSION_KEY).isJsonPrimitive()) {
                loadedVersion = root.get(VERSION_KEY).getAsInt();
            } else {
                loadedVersion = 1;
            }
            if (root.has(LAST_FORK_KEY) && root.get(LAST_FORK_KEY).isJsonPrimitive()) {
                dev.ruokong.bannercraft.runtime.PrinterCompat.loadLastFork(root.get(LAST_FORK_KEY).getAsString());
            }
            ConfigUtils.readConfigBase(root, CONFIG_CATEGORY, BannercraftConfig.OPTIONS);
            ConfigUtils.readHotkeys(root, HOTKEY_CATEGORY, BannercraftConfig.HOTKEYS);
            migrateLegacyDefaults();
            pruneObsoleteOptions(root);
        } catch (Exception e) {
            LitematicaBannerCraft.LOGGER.warn("[织补] 读取配置失败: {}", configFile, e);
        }
    }

    /** 清理旧版本遗留的配置项（这些选项已经不存在了）。 */
    private void pruneObsoleteOptions(JsonObject root) {
        try {
            JsonObject generic = root.getAsJsonObject(CONFIG_CATEGORY);
            if (generic == null) {
                return;
            }
            boolean changed = false;
            for (String key : OBSOLETE_OPTION_KEYS) {
                if (generic.has(key)) {
                    generic.remove(key);
                    changed = true;
                }
            }
            if (changed) {
                LitematicaBannerCraft.LOGGER.info("[织补] 已清理旧版配置项: {}", String.join(", ", OBSOLETE_OPTION_KEYS));
                save();
            }
        } catch (Throwable ignored) {
            // 清理失败不影响读取
        }
    }

    /** 旧版本升级：把以前的 R/H 默认热键清空，避免与常见模组冲突（只迁移一次）。 */
    private void migrateLegacyDefaults() {
        if (loadedVersion >= CONFIG_VERSION) {
            return;
        }
        boolean changed = false;
        try {
            if ("R".equals(dev.ruokong.bannercraft.compat.ConfigHotkeyCompat.value(BannercraftConfig.RESCAN))) {
                dev.ruokong.bannercraft.compat.ConfigHotkeyCompat.setValue(BannercraftConfig.RESCAN, "");
                changed = true;
            }
            if ("H".equals(dev.ruokong.bannercraft.compat.ConfigHotkeyCompat.value(BannercraftConfig.TOGGLE_HUD))) {
                dev.ruokong.bannercraft.compat.ConfigHotkeyCompat.setValue(BannercraftConfig.TOGGLE_HUD, "");
                changed = true;
            }
        } catch (Throwable ignored) {
            return;
        }
        loadedVersion = CONFIG_VERSION;
        if (changed) {
            save();
        }
    }

    @Override
    public void save() {
        try {
            JsonObject root = new JsonObject();
            root.addProperty(VERSION_KEY, CONFIG_VERSION);
            root.addProperty(LAST_FORK_KEY, dev.ruokong.bannercraft.runtime.PrinterCompat.lastForkId());
            ConfigUtils.writeConfigBase(root, CONFIG_CATEGORY, BannercraftConfig.OPTIONS);
            ConfigUtils.writeHotkeys(root, HOTKEY_CATEGORY, BannercraftConfig.HOTKEYS);

            Files.createDirectories(configFile.getParent());
            Files.writeString(configFile,
                    new GsonBuilder().setPrettyPrinting().create().toJson(root),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            LitematicaBannerCraft.LOGGER.warn("[织补] 保存配置失败: {}", configFile, e);
        }
    }

    /** 立即保存配置（例如检测到更换打印机、自动重置策略后调用）。 */
    public static void saveNow() {
        try {
            new BannercraftConfigHandler().save();
        } catch (Throwable ignored) {
            // 保存失败不影响本次运行
        }
    }
}
