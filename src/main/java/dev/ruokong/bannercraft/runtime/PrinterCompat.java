package dev.ruokong.bannercraft.runtime;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.config.BannercraftConfigHandler;
import net.fabricmc.loader.api.FabricLoader;

import java.util.Locale;

/**
 * 打印机模组探测。
 *
 * <p>目前常见的 5 个 Litematica Printer 分支**共用同一个 mod id**（{@code litematica-printer}），
 * 同一实例里只能装一个；这里按版本号识别分支。</p>
 *
 * <p>识别后会把这个版本的**推荐策略**写进可见的配置项
 * {@link BannercraftConfig#PRINTER_STRATEGY}，用户仍可以手动改成别的值；
 * 如果检测到换了一个打印机（版本分支变化），会自动把选项重置成新版本的推荐值。</p>
 */
public final class PrinterCompat {
    public enum Fork {
        NONE("未安装"),
        ORIGINAL("原版（aleksilassila）"),
        ZHAIXIANYU("二改（zhaixianyu）"),
        BILIXWHITE("三改（BiliXWhite）"),
        WATER2004("四改（water2004）"),
        HANA("Hana 版（Yur1Ca）"),
        UNKNOWN("未知分支");

        private final String displayName;

        Fork(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    public static final String MOD_ID = "litematica-printer";

    private static Fork fork = Fork.NONE;
    private static String version = "";
    /** 上次检测到的分支（持久化在配置文件里，用来判断是否换了打印机）。 */
    private static String lastForkId = "";

    private PrinterCompat() {
    }

    /** 从配置里恢复上次检测到的分支（配置读取时调用）。 */
    public static void loadLastFork(String forkId) {
        lastForkId = forkId == null ? "" : forkId;
    }

    /** 当前分支的持久化 id（配置保存时写入）。 */
    public static String lastForkId() {
        return lastForkId;
    }

    /** 启动时调用一次：识别打印机分支，并在「换了打印机」时把策略重置为推荐值。 */
    public static void detect() {
        try {
            var container = FabricLoader.getInstance().getModContainer(MOD_ID);
            if (container.isEmpty()) {
                // 26.4+ 的原版 Printer 改用下划线 mod id
                container = FabricLoader.getInstance().getModContainer("litematica_printer");
            }
            if (container.isEmpty()) {
                // HANA multi-version wrapper
                container = FabricLoader.getInstance().getModContainer("litematica-printer-wrapper");
            }
            if (container.isEmpty()) {
                fork = Fork.NONE;
                LitematicaBannerCraft.LOGGER.info("[织补] 未检测到打印机模组");
                return;
            }
            version = container.get().getMetadata().getVersion().getFriendlyString();
            fork = classify(version);
            // HANA 的 multi-version wrapper 版本号可能是 devXXX，需要按 wrapper mod id 识别
            if (fork == Fork.UNKNOWN && FabricLoader.getInstance().isModLoaded("litematica-printer-wrapper")) {
                fork = Fork.HANA;
            }
            String detectedId = fork.name();
            boolean changed = !lastForkId.isEmpty() && !lastForkId.equals(detectedId);
            boolean firstRun = lastForkId.isEmpty();
            lastForkId = detectedId;

            PrinterMode recommended = recommendedMode(fork);
            if (changed || firstRun) {
                BannercraftConfig.PRINTER_STRATEGY.setOptionListValue(recommended);
                if (changed) {
                    LitematicaBannerCraft.LOGGER.info(
                            "[织补] 检测到更换打印机：{}，适配策略已重置为推荐值「{}」",
                            fork.displayName(), recommended.getDisplayName());
                }
                BannercraftConfigHandler.saveNow();
            }
            LitematicaBannerCraft.LOGGER.info("[织补] 检测到打印机：{}（{}），适配策略={}",
                    version, fork.displayName(), effectiveMode().getStringValue());
        } catch (Throwable t) {
            fork = Fork.UNKNOWN;
            LitematicaBannerCraft.LOGGER.warn("[织补] 打印机探测失败: {}", t.toString());
        }
    }

    private static Fork classify(String rawVersion) {
        String v = rawVersion.toLowerCase(Locale.ROOT);
        if (v.contains("hana")) {
            return Fork.HANA;
        }
        if (v.startsWith("3.2")) {
            return Fork.ORIGINAL;
        }
        if (v.startsWith("2.4")) {
            return Fork.ZHAIXIANYU;
        }
        if (v.startsWith("1.3")) {
            return Fork.BILIXWHITE;
        }
        if (v.startsWith("1.1")) {
            return Fork.WATER2004;
        }
        return Fork.UNKNOWN;
    }

    /** 每个分支的推荐策略（当前都推荐「拦截 + 换手」；以后发现差异再单独调）。 */
    /** 二改(zhaixianyu) 的 switchToItems 扫描背包时取“最后一个同物品槽”，需要把正确图案预置到最后槽。 */
    public static boolean prefersLastMatchingItem() {
        return fork == Fork.ZHAIXIANYU;
    }

    public static PrinterMode recommendedMode(Fork detected) {
        return switch (detected) {
            case ORIGINAL -> PrinterMode.ASSIST;
            case ZHAIXIANYU -> PrinterMode.ASSIST;
            case BILIXWHITE -> PrinterMode.ASSIST;
            case WATER2004 -> PrinterMode.ASSIST;
            case HANA -> PrinterMode.ASSIST;
            default -> PrinterMode.ASSIST;
        };
    }

    /** 当前生效的适配策略（用户可在设置里改）。 */
    public static PrinterMode effectiveMode() {
        try {
            return BannercraftConfig.PRINTER_STRATEGY.getOptionListValue() instanceof PrinterMode mode
                    ? mode
                    : PrinterMode.ASSIST;
        } catch (Throwable t) {
            return PrinterMode.ASSIST;
        }
    }

    public static Fork fork() {
        return fork;
    }

    public static String version() {
        return version;
    }

    public static boolean loaded() {
        return fork != Fork.NONE;
    }

    /** 启动时输出环境自检：MC / Litematica / MaLiLib / 打印机版本，方便用户反馈时定位。 */
    public static void logEnvironment() {
        try {
            LitematicaBannerCraft.LOGGER.info("[织补] 环境: MC {} / Litematica {} / MaLiLib {} / {}",
                    modVersion("minecraft"), modVersion("litematica"), modVersion("malilib"),
                    fork == Fork.NONE ? "未安装打印机" : ("打印机 " + version + "（" + fork.displayName() + "）"));
        } catch (Throwable ignored) {
            // 自检日志失败不影响运行
        }
    }

    private static String modVersion(String modId) {
        try {
            return FabricLoader.getInstance().getModContainer(modId)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("?");
        } catch (Throwable t) {
            return "?";
        }
    }
}
