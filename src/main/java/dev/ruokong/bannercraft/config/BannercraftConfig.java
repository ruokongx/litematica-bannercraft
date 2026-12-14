package dev.ruokong.bannercraft.config;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import dev.ruokong.bannercraft.runtime.PrinterMode;

import java.util.List;

/**
 * 配置面（全部可调）。选项声明式注册进 MaLiLib，由投影生态渲染界面，本模组不写界面代码。
 *
 * <p>所有选项通过 {@code apply("litematica_bannercraft.config")} 挂上语言文件：
 * 显示名/注释键为 {@code litematica_bannercraft.config.{name|prettyName|comment}.<cleanName>}。</p>
 */
public final class BannercraftConfig {
    private BannercraftConfig() {
    }

    private static final String I18N_PREFIX = "litematica_bannercraft.config";

    // ---- 通用 ----
    /** 总开关：与投影模组一致，布尔值 + 行内快捷键按钮。 */
    public static final ConfigBooleanHotkeyed ENABLED = new ConfigBooleanHotkeyed("enabled", true, "",
            "总开关：关闭后不扫描、不合成、不拦截、不追加材料；右侧按钮可绑定开关快捷键。").apply(I18N_PREFIX);
    public static final ConfigInteger SCAN_INTERVAL = new ConfigInteger("scanInterval", 5, 1, 60,
            "重新扫描投影的间隔（秒）。放置/移动投影会自动触发重扫。").apply(I18N_PREFIX);
    public static final ConfigBoolean DEBUG = new ConfigBoolean("debugLog", false,
            "在日志里输出每次扫描/核验的调试信息（排查投影读取问题用）。").apply(I18N_PREFIX);

    // ---- HUD ----
    public static final ConfigBooleanHotkeyed HUD_ENABLED = new ConfigBooleanHotkeyed("hudEnabled", true, "",
            "在 Litematica 的 info HUD 上显示缺旗与材料信息；右侧按钮可绑定 HUD 开关快捷键。").apply(I18N_PREFIX);
    public static final ConfigInteger HUD_MAX_DESIGNS = new ConfigInteger("hudMaxDesigns", 5, 0, 20,
            "HUD 最多列出多少种缺旗设计（0 = 只显示汇总）。").apply(I18N_PREFIX);
    public static final ConfigBoolean HUD_SHOW_DESIGNS = new ConfigBoolean("hudShowDesigns", true,
            "HUD 里是否列出缺旗设计（关掉后只显示汇总，不再列出每面旗缺多少）。").apply(I18N_PREFIX);
    public static final ConfigInteger HUD_WIDTH = new ConfigInteger("hudWidth", 160, 80, 400,
            "HUD 文本最大宽度（像素）；超出会自动换行，避免顶到物品栏。").apply(I18N_PREFIX);
    public static final ConfigBoolean HUD_SHOW_UNVERIFIED = new ConfigBoolean("hudShowUnverified", true,
            "HUD 汇总里显示未加载区块中无法核验的旗格数量。").apply(I18N_PREFIX);
    public static final ConfigBoolean HUD_SHOW_MATERIALS = new ConfigBoolean("hudShowMaterials", true,
            "HUD 里显示材料缺口（空白旗 / 染料 / 图案物品）。").apply(I18N_PREFIX);
    public static final ConfigBoolean HUD_HIDE_WHEN_DONE = new ConfigBoolean("hudHideWhenDone", true,
            "缺旗都处理完（已放好/已合成）后自动隐藏 HUD。").apply(I18N_PREFIX);
    public static final ConfigBoolean HUD_KEEP_FOR_UNVERIFIED = new ConfigBoolean("hudKeepForUnverified", true,
            "有未加载区块（无法核验）时仍显示 HUD，即使当前缺口为 0。").apply(I18N_PREFIX);
    public static final ConfigInteger HUD_LINE_RESERVE = new ConfigInteger("hudLineReserve", 2, 0, 5,
            "在投影 info HUD 的行数上限里预留几行给其它模组/安全余量，避免最后几行被截断。").apply(I18N_PREFIX);

    // ---- 合成（M3 无头织布机引擎） ----
    public static final ConfigInteger CRAFT_CLICK_INTERVAL = new ConfigInteger("craftClickInterval", 6, 1, 40,
            "合成时相邻两次槽位点击的间隔（tick）。默认保守，避免发包过快。").apply(I18N_PREFIX);
    public static final ConfigInteger CRAFT_SYNC_TIMEOUT = new ConfigInteger("craftSyncTimeout", 20, 5, 120,
            "等待织布机容器数据同步的最长时间（秒）。服务器延迟高或容器刷新慢时可调大。").apply(I18N_PREFIX);
    public static final ConfigInteger CRAFT_BATCH_LIMIT = new ConfigInteger("craftBatchLimit", 16, 1, 256,
            "一次启动最多合成多少面旗。").apply(I18N_PREFIX);
    public static final ConfigBoolean SHOW_CRAFT_SCREEN = new ConfigBoolean("showCraftingScreen", false,
            "合成时显示织布机界面（默认隐藏/无头；开启后可以看着它织）。").apply(I18N_PREFIX);
    public static final ConfigBoolean RESUME_INTERRUPTED = new ConfigBoolean("resumeInterrupted", true,
            "合成被打断后，再按开始键会继续上次没织完的那面旗。").apply(I18N_PREFIX);

    // ---- 放置拦截（M4） ----
    public static final ConfigBoolean INTERCEPT_ENABLED = new ConfigBoolean("interceptWrongBanner", true,
            "拦截：投影要求旗帜的格子，如果手持旗的设计不符就取消放置。").apply(I18N_PREFIX);
    public static final ConfigInteger INTERCEPT_COOLDOWN = new ConfigInteger("interceptCooldownSeconds", 10, 10, 60,
            "拦截提示间隔（秒）：同一格在此时长内只提示/记录一次，避免打印机重试刷屏。").apply(I18N_PREFIX);
    public static final ConfigBoolean INTERCEPT_NOTIFY = new ConfigBoolean("interceptNotify", true,
            "拦截时在 action bar 提示这一格需要哪面旗。").apply(I18N_PREFIX);
    public static final ConfigBoolean INTERCEPT_MANUAL = new ConfigBoolean("interceptManualPlacement", true,
            "手动右键放置错旗是否也拦截；关闭后只拦 Easy Place/打印机等自动放置。").apply(I18N_PREFIX);
    public static final ConfigBoolean ASSIST_BANNER_SWITCH = new ConfigBoolean("assistBannerSwitch", true,
            "拦截时如果背包里有设计正确的旗帜，自动换到手上再放行（帮助打印机用对旗）。").apply(I18N_PREFIX);
    public static final ConfigBoolean ASSIST_HOTBAR_ONLY = new ConfigBoolean("assistHotbarOnly", false,
            "自动换正确旗帜时只在快捷栏内切换，不从背包搬物品（部分打印机对背包改动敏感时打开）。").apply(I18N_PREFIX);

    /** 快捷栏预置：把背包里的正确图案旗提前放到打印机不用的快捷栏槽。 */
    public static final ConfigBoolean PRELOAD_HOTBAR_BANNERS = new ConfigBoolean("preloadHotbarBanners", true,
            "自动把背包里设计正确的图案旗预置到快捷栏，减少打印机反复切空白旗；不会动打印机/玩家常用槽位。").apply(I18N_PREFIX);
    public static final ConfigString PRELOAD_HOTBAR_SLOTS = new ConfigString("preloadHotbarSlots", "7,8,9",
            "预置使用的快捷栏槽位（1-9，逗号分隔；默认最后 3 格，避开打印机常用槽和当前手持槽）。").apply(I18N_PREFIX);
    public static final ConfigBoolean PRELOAD_ONLY_EMPTY = new ConfigBoolean("preloadOnlyEmpty", true,
            "只使用空的快捷栏槽；开启时不会挤掉玩家已有的工具/物品。").apply(I18N_PREFIX);
    public static final ConfigInteger PRELOAD_INTERVAL = new ConfigInteger("preloadInterval", 10, 1, 100,
            "快捷栏预置检查间隔（tick）。").apply(I18N_PREFIX);

    // ---- 打印机适配（自动按版本识别分支；选项自动设为该版本推荐值，可手动改，换打印机后自动重置） ----
    public static final ConfigOptionList PRINTER_STRATEGY = new ConfigOptionList("printerStrategy",
            PrinterMode.ASSIST, "打印机适配策略：识别到打印机后自动设为该版本的推荐值（当前各分支推荐「拦截 + 换手」），也可以手动改成别的；换上其它版本打印机会自动重置为新版本推荐值。").apply(I18N_PREFIX);
    public static final ConfigBoolean COUNT_SHULKER_BANNERS = new ConfigBoolean("countShulkerBanners", false,
            "把背包潜影盒里的旗帜也算作「已合成」（默认关；合成引擎只取背包散装物品）。").apply(I18N_PREFIX);

    // ---- 材料列表（投影 M 菜单里的材料清单） ----
    public static final ConfigBoolean ADD_MATERIALS_TO_LIST = new ConfigBoolean("addBannerMaterialsToMaterialList", true,
            "把织补旗所需材料（染料/图案物品）追加到投影的材料列表里，材料列表 HUD 也会显示。").apply(I18N_PREFIX);

    // ---- 热键 ----
    public static final ConfigHotkey OPEN_CONFIG = new ConfigHotkey("openConfigGui", "B",
            "打开 Litematica BannerCraft 配置界面。").apply(I18N_PREFIX);
    // 重扫 / HUD 开关默认不绑定，避免与常见模组热键冲突（需要的人可在设置里自己绑）
    public static final ConfigHotkey RESCAN = new ConfigHotkey("rescanSchematic", "",
            "立即重扫投影并刷新缺旗清单（测试默认 R）。").apply(I18N_PREFIX);
    public static final ConfigHotkey TOGGLE_HUD = new ConfigHotkey("toggleHud", "H",
            "开关缺旗 HUD（测试默认 H）。").apply(I18N_PREFIX);
    public static final ConfigHotkey START_CRAFT = new ConfigHotkey("startCrafting", "G",
            "按当前缺旗清单开始后台合成（需要附近有织布机）。运行中再按一次 = 停止合成。").apply(I18N_PREFIX);

    /** 设置界面分页：通用。 */
    public static final List<IConfigBase> GENERAL_OPTIONS = List.of(
            ENABLED,
            SCAN_INTERVAL,
            DEBUG
    );

    /** 设置界面分页：HUD 与材料列表。 */
    public static final List<IConfigBase> HUD_OPTIONS = List.of(
            HUD_ENABLED,
            HUD_SHOW_DESIGNS,
            HUD_MAX_DESIGNS,
            HUD_WIDTH,
            HUD_LINE_RESERVE,
            HUD_SHOW_UNVERIFIED,
            HUD_SHOW_MATERIALS,
            HUD_HIDE_WHEN_DONE,
            HUD_KEEP_FOR_UNVERIFIED,
            COUNT_SHULKER_BANNERS,
            ADD_MATERIALS_TO_LIST
    );

    /** 设置界面分页：合成。 */
    public static final List<IConfigBase> CRAFT_OPTIONS = List.of(
            SHOW_CRAFT_SCREEN,
            CRAFT_CLICK_INTERVAL,
            CRAFT_SYNC_TIMEOUT,
            CRAFT_BATCH_LIMIT,
            RESUME_INTERRUPTED
    );

    /** 设置界面分页：放置拦截。 */
    public static final List<IConfigBase> INTERCEPT_OPTIONS = List.of(
            INTERCEPT_ENABLED,
            INTERCEPT_COOLDOWN,
            INTERCEPT_NOTIFY,
            INTERCEPT_MANUAL,
            PRINTER_STRATEGY,
            ASSIST_BANNER_SWITCH,
            ASSIST_HOTBAR_ONLY,
            PRELOAD_HOTBAR_BANNERS,
            PRELOAD_HOTBAR_SLOTS,
            PRELOAD_ONLY_EMPTY,
            PRELOAD_INTERVAL
    );

    /** 表单里显示的普通选项（顺序即配置文件里的顺序）。 */
    public static final List<IConfigBase> OPTIONS = List.of(
            ENABLED,
            SCAN_INTERVAL,
            DEBUG,
            HUD_ENABLED,
            HUD_SHOW_DESIGNS,
            HUD_MAX_DESIGNS,
            HUD_WIDTH,
            HUD_LINE_RESERVE,
            HUD_SHOW_UNVERIFIED,
            HUD_SHOW_MATERIALS,
            HUD_HIDE_WHEN_DONE,
            HUD_KEEP_FOR_UNVERIFIED,
            COUNT_SHULKER_BANNERS,
            ADD_MATERIALS_TO_LIST,
            SHOW_CRAFT_SCREEN,
            CRAFT_CLICK_INTERVAL,
            CRAFT_SYNC_TIMEOUT,
            CRAFT_BATCH_LIMIT,
            RESUME_INTERRUPTED,
            INTERCEPT_ENABLED,
            INTERCEPT_COOLDOWN,
            INTERCEPT_NOTIFY,
            INTERCEPT_MANUAL,
            PRINTER_STRATEGY,
            ASSIST_BANNER_SWITCH,
            ASSIST_HOTBAR_ONLY,
            PRELOAD_HOTBAR_BANNERS,
            PRELOAD_HOTBAR_SLOTS,
            PRELOAD_ONLY_EMPTY,
            PRELOAD_INTERVAL
    );

    /** 热键注册列表；总开关/HUD 是布尔热键，和投影模组一样显示在对应选项行内。 */
    public static final List<IHotkey> HOTKEYS = List.of(
            ENABLED,
            HUD_ENABLED,
            OPEN_CONFIG,
            START_CRAFT,
            RESCAN
    );

    public static boolean enabled() {
        return ENABLED.getBooleanValue();
    }

    public static boolean hudEnabled() {
        return HUD_ENABLED.getBooleanValue();
    }

    public static boolean debug() {
        return DEBUG.getBooleanValue();
    }
}
