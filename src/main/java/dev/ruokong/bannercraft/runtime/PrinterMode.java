package dev.ruokong.bannercraft.runtime;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * 打印机适配策略（一个可见选项）：检测到打印机版本后会自动设为该版本的推荐值，
 * 用户也可以手动改成其它值；换上别的打印机后会自动重置为新版本推荐值。
 */
public enum PrinterMode implements IConfigOptionListEntry {
    /** 拦截错旗，并从背包换正确旗帜到手上再放行（推荐）。 */
    ASSIST("assist"),
    /** 拦截错旗，但只在快捷栏内换正确旗帜（不动背包）。 */
    HOTBAR_ONLY("hotbar"),
    /** 只拦截错旗，不换手。 */
    BLOCK_ONLY("block"),
    /** 完全不干预打印机（放行所有放置）。 */
    OFF("off");

    private final String id;

    PrinterMode(String id) {
        this.id = id;
    }

    @Override
    public String getStringValue() {
        return id;
    }

    @Override
    public String getDisplayName() {
        return StringUtils.translate("litematica_bannercraft.printer_mode." + id);
    }

    @Override
    public IConfigOptionListEntry cycle(boolean forward) {
        PrinterMode[] values = values();
        int i = ordinal() + (forward ? 1 : -1);
        return values[(i + values.length) % values.length];
    }

    @Override
    public IConfigOptionListEntry fromString(String value) {
        if (value != null) {
            for (PrinterMode mode : values()) {
                if (mode.id.equalsIgnoreCase(value)) {
                    return mode;
                }
            }
        }
        return ASSIST;
    }
}
