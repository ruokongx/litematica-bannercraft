package dev.ruokong.bannercraft.runtime;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.core.BannerDiffCalculator;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.DesignCount;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.MaterialLine;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.Result;
import dev.ruokong.bannercraft.core.SchematicBannerScanner;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 运行期状态机：按配置的间隔扫描投影、增量刷新世界差量、给 HUD 提供文本。
 * 全部在客户端主线程执行（litematic 数据读取是纯内存遍历，量级可控）。
 */
public final class BannercraftState implements IClientTickHandler {
    private static final BannercraftState INSTANCE = new BannercraftState();

    public static BannercraftState get() {
        return INSTANCE;
    }

    private volatile List<SchematicBannerScanner.Requirement> requirements = List.of();
    private volatile Map<Long, BannerDesign> requirementIndex = Map.of();
    private volatile Result diff = Result.EMPTY;
    private volatile boolean dirty = true;
    private volatile long lastScanMillis = 0L;
    private int ticks = 0;
    private ClientLevel lastLevel;

    private BannercraftState() {
    }

    @Override
    public void onClientTick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            if (lastLevel != null) {
                lastLevel = null;
                requirements = List.of();
                requirementIndex = Map.of();
                diff = Result.EMPTY;
                dirty = true;
            }
            return;
        }
        if (level != lastLevel) {
            // 切换世界/服务器：旧世界的坐标作废，必须重扫；HUD 可能已被 Litematica reset
            lastLevel = level;
            dirty = true;
            BannercraftHudRenderer.ensureRegistered();
        }
        // 合成引擎独立于扫描开关运行（玩家主动启停）
        dev.ruokong.bannercraft.craft.BannercraftCraftEngine.get().tick(mc);
        dev.ruokong.bannercraft.craft.BannercraftCraftEngine.get().tickScreenGuard(mc);
        if (!BannercraftConfig.enabled()) {
            return;
        }

        long intervalMillis = Math.max(1, BannercraftConfig.SCAN_INTERVAL.getIntegerValue()) * 1000L;
        long now = System.currentTimeMillis();
        if (dirty || now - lastScanMillis >= intervalMillis) {
            fullScan(mc);
        } else if (ticks % 10 == 0) {
            // 玩家放置/破坏不需要重扫投影，只要重算世界差量
            recomputeDiff(mc);
        }
        dev.ruokong.bannercraft.dev.BannercraftSelfTest.tick(mc);
    }

    /** 请求下一次 tick 重扫投影（放置变动、热键、配置变更时调用）。 */
    public void requestScan() {
        dirty = true;
    }

    public Result diff() {
        return diff;
    }

    /** HUD 是否还有要提示的内容：全部放好/合成完之后自动隐藏。 */
    public boolean hasHudContent() {
        Result current = diff;
        if (current == null || current.isEmpty()) {
            return false;
        }
        if (!BannercraftConfig.HUD_HIDE_WHEN_DONE.getBooleanValue()) {
            return true;
        }
        if (current.missing() > 0 || current.invalid() > 0) {
            return true;
        }
        return BannercraftConfig.HUD_KEEP_FOR_UNVERIFIED.getBooleanValue() && current.unverified() > 0;
    }

    public List<SchematicBannerScanner.Requirement> requirements() {
        return requirements;
    }

    private void fullScan(Minecraft mc) {
        long startNanos = System.nanoTime();
        try {
            requirements = SchematicBannerScanner.scan(LitematicaBannerCraft.LOGGER);
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.error("[织补] 扫描投影失败", t);
            requirements = List.of();
        }
        rebuildRequirementIndex();
        recomputeDiff(mc);
        lastScanMillis = System.currentTimeMillis();
        dirty = false;

        if (BannercraftConfig.debug()) {
            Result d = diff;
            LitematicaBannerCraft.LOGGER.info("[织补][debug] 扫描完成: 旗格={}, 已放={}, 已合成={}, 缺={}, 未核={}, 无法合成={}, 耗时={}ms",
                    d.requiredTotal(), d.placed(), d.crafted(), d.missing(), d.unverified(), d.invalid(),
                    (System.nanoTime() - startNanos) / 1_000_000L);
        }
    }

    /** 世界坐标 → 投影需求旗设计，供 M4 放置校验 O(1) 查询。 */
    private void rebuildRequirementIndex() {
        Map<Long, BannerDesign> index = new HashMap<>();
        for (SchematicBannerScanner.Requirement requirement : requirements) {
            BlockPos pos = new BlockPos(requirement.x(), requirement.y(), requirement.z());
            index.putIfAbsent(pos.asLong(), requirement.design());
        }
        requirementIndex = index;
    }

    public BannerDesign requiredDesignAt(BlockPos pos) {
        if (pos == null) {
            return null;
        }
        return requirementIndex.get(pos.asLong());
    }

    private void recomputeDiff(Minecraft mc) {
        try {
            diff = BannerDiffCalculator.compute(requirements, mc.level, mc.player,
                    LitematicaBannerCraft.LOGGER, BannercraftConfig.debug());
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.error("[织补] 差量计算失败", t);
            diff = Result.EMPTY;
        }
    }

    /** 生成 Litematica info HUD 的文本行（纯文本；固定列宽自动换行；总行数不超过投影 HUD 上限）。 */
    public List<String> buildHudLines() {
        Result current = diff;
        if (current.isEmpty() || !hasHudContent()) {
            return List.of();
        }
        int width = Math.max(40, BannercraftConfig.HUD_WIDTH.getIntegerValue());
        int maxLines = infoHudMaxLines();
        int maxDesigns = BannercraftConfig.HUD_SHOW_DESIGNS.getBooleanValue()
                ? Math.max(0, BannercraftConfig.HUD_MAX_DESIGNS.getIntegerValue())
                : 0;

        // 先减少设计行，保证「材料 / 合成进度」不会被投影 HUD 的行数上限截掉
        List<String> wrapped = List.of();
        for (int designLimit = maxDesigns; designLimit >= 0; designLimit--) {
            wrapped = wrapHudLines(composeHudLines(current, designLimit, 6), width);
            if (wrapped.size() <= maxLines) {
                return wrapped;
            }
        }
        // 设计全折叠后仍然超限，再减少材料条目
        for (int materialLimit = 5; materialLimit >= 1; materialLimit--) {
            wrapped = wrapHudLines(composeHudLines(current, 0, materialLimit), width);
            if (wrapped.size() <= maxLines) {
                return wrapped;
            }
        }
        return wrapped;
    }

    /** 组装原始 HUD 行（未换行）。 */
    private static List<String> composeHudLines(Result current, int designLimit, int materialLimit) {
        List<String> raw = new ArrayList<>();
        StringBuilder head = new StringBuilder(StringUtils.translate("litematica_bannercraft.hud.title"));
        head.append(StringUtils.translate("litematica_bannercraft.hud.required", current.requiredTotal()));
        head.append(StringUtils.translate("litematica_bannercraft.hud.placed", current.placed()));
        if (current.crafted() > 0) {
            head.append(StringUtils.translate("litematica_bannercraft.hud.crafted", current.crafted()));
        }
        head.append(StringUtils.translate("litematica_bannercraft.hud.missing", current.missing()));
        if (BannercraftConfig.HUD_SHOW_UNVERIFIED.getBooleanValue() && current.unverified() > 0) {
            head.append(StringUtils.translate("litematica_bannercraft.hud.unverified", current.unverified()));
        }
        raw.add(head.toString());

        List<DesignCount> designs = current.missingDesigns();
        int shown = Math.min(designLimit, designs.size());
        for (int i = 0; i < shown; i++) {
            DesignCount designCount = designs.get(i);
            raw.add(StringUtils.translate("litematica_bannercraft.hud.design_line",
                    designCount.design().describe(), designCount.count()));
        }
        if (BannercraftConfig.HUD_SHOW_DESIGNS.getBooleanValue() && shown < designs.size()) {
            int hiddenDesigns = 0;
            int hiddenBanners = 0;
            for (int i = shown; i < designs.size(); i++) {
                hiddenDesigns++;
                hiddenBanners += designs.get(i).count();
            }
            raw.add(StringUtils.translate("litematica_bannercraft.hud.hidden_designs",
                    hiddenDesigns, hiddenBanners));
        }
        if (current.invalid() > 0) {
            raw.add(StringUtils.translate("litematica_bannercraft.hud.invalid", current.invalid()));
        }
        if (BannercraftConfig.HUD_SHOW_MATERIALS.getBooleanValue() && !current.materials().isEmpty()) {
            StringBuilder materials = new StringBuilder(
                    StringUtils.translate("litematica_bannercraft.hud.materials_prefix"));
            int shownMaterials = 0;
            for (MaterialLine line : current.materials()) {
                int missing = line.missing();
                if (missing <= 0) {
                    continue;
                }
                boolean patternItem = dev.ruokong.bannercraft.core.BannerPatternIndex
                        .patternForItem(line.stack().getItem()) != null;
                // 织布机里已经放着的材料也算「已有」（玩家把染料/图案提前放进织布机时不要误报缺料）
                int inLoom = loomSlotCount(line.stack().getItem());
                if (patternItem) {
                    if (inLoom > 0) {
                        continue;
                    }
                } else {
                    missing -= inLoom;
                    if (missing <= 0) {
                        continue;
                    }
                }
                if (shownMaterials > 0) {
                    materials.append(StringUtils.translate("litematica_bannercraft.hud.separator"));
                }
                String materialName = line.stack().getHoverName().getString();
                materials.append(patternItem
                        ? StringUtils.translate("litematica_bannercraft.hud.material_pattern", materialName)
                        : StringUtils.translate("litematica_bannercraft.hud.material_entry",
                                materialName, missing));
                shownMaterials++;
                if (shownMaterials >= materialLimit) {
                    materials.append(StringUtils.translate("litematica_bannercraft.hud.ellipsis"));
                    break;
                }
            }
            if (shownMaterials > 0) {
                raw.add(materials.toString());
            }
        }

        // 合成进度不放进 info HUD，继续用 action bar 的中间提示（引擎每 20 tick 打一次）
        return raw;
    }

    /**
     * 当前打开的织布机里已经放着的该材料数量（HUD 显示时抵扣用）。
     * 图案槽里的图案物品也算「已有」；织布机里的半成品旗不算空白旗。
     */
    private static int loomSlotCount(net.minecraft.world.item.Item item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null
                || !(mc.player.containerMenu instanceof net.minecraft.world.inventory.LoomMenu menu)) {
            return 0;
        }
        int total = 0;
        for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            if (slot.container instanceof net.minecraft.world.entity.player.Inventory) {
                continue;
            }
            if (slot == menu.getResultSlot()) {
                continue;
            }
            net.minecraft.world.item.ItemStack stack = slot.getItem();
            if (stack.isEmpty() || stack.getItem() != item) {
                continue;
            }
            if (slot == menu.getBannerSlot()
                    && stack.get(net.minecraft.core.component.DataComponents.BANNER_PATTERNS) != null) {
                continue; // 半成品旗不算空白旗
            }
            total += stack.getCount();
        }
        return total;
    }

    /** 投影 info HUD 的最大行数（超过会被截断，最后几行看不到；给其它模组留余量）。 */
    private static int infoHudMaxLines() {
        try {
            int max = fi.dy.masa.litematica.config.Configs.InfoOverlays.INFO_HUD_MAX_LINES.getIntegerValue();
            int reserve = BannercraftConfig.HUD_LINE_RESERVE.getIntegerValue();
            return Math.max(4, max - reserve);
        } catch (Throwable t) {
            return 8;
        }
    }

    /**
     * 按像素宽度逐字符换行（中文没有空格也能换行），并保持 § 格式码不被拆开；
     * 换行后会用当前生效的颜色码开头，避免颜色丢失。
     */
    private static List<String> wrapHudLines(List<String> lines, int maxWidth) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.font == null || maxWidth <= 0) {
            return lines;
        }
        List<String> out = new ArrayList<>(lines.size() + 4);
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            if (safeFontWidth(mc, line) <= maxWidth) {
                out.add(line);
                continue;
            }
            StringBuilder current = new StringBuilder();
            StringBuilder activeFormat = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '\u00a7' && i + 1 < line.length()) {
                    String code = line.substring(i, i + 2);
                    current.append(code);
                    if (code.equalsIgnoreCase("\u00a7r")) {
                        activeFormat.setLength(0);
                    } else {
                        activeFormat.append(code);
                    }
                    i++;
                    continue;
                }
                String candidate = current.toString() + c;
                if (current.length() > 0 && safeFontWidth(mc, candidate) > maxWidth) {
                    out.add(current.toString());
                    current = new StringBuilder(activeFormat.toString());
                }
                current.append(c);
            }
            if (current.length() > 0) {
                out.add(current.toString());
            }
        }
        return out;
    }

    private static int safeFontWidth(Minecraft mc, String line) {
        try {
            return mc.font.width(line);
        } catch (Throwable t) {
            return line.length() * 6;
        }
    }
}