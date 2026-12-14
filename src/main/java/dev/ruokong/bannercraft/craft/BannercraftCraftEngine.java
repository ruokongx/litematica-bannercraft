package dev.ruokong.bannercraft.craft;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.DesignCount;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.Result;
import dev.ruokong.bannercraft.core.BannerLayer;
import dev.ruokong.bannercraft.core.BannerPatternIndex;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import dev.ruokong.bannercraft.compat.ContainerClickCompat;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M3 自建无头合成引擎（v4）。
 *
 * <p>核心行为：</p>
 * <ul>
 *   <li>默认隐藏织布机界面（无头）；配置开启 {@code showCraftingScreen} 后可围观合成过程</li>
 *   <li>每层结果先放回背包，下一层按「精确设计匹配」取回；取结果前校验预览设计</li>
 *   <li>启动前材料预检（散装背包、库存成品抵扣）；织到一半发现材料不足立刻停止，不空转</li>
 *   <li>背包满保底：需要放回的物品直接丢到地上（会提示），不再因为没空位卡死</li>
 *   <li>被中断（开界面/走远/手动停止）时保存断点；配置 {@code resumeInterrupted} 开启时，
 *       再按开始键会继续上次没织完的那面旗（按背包里半成品旗的层数自动续上）</li>
 *   <li>任何错误都会彻底关闭容器、释放织布机界面</li>
 * </ul>
 */
public final class BannercraftCraftEngine {
    private static final BannercraftCraftEngine INSTANCE = new BannercraftCraftEngine();
    private static final int LOOM_SEARCH_RADIUS = 4;
    private static final int MIN_SYNC_RETRIES = 40;
    private static final int SYNC_RECOVER_RETRIES = 20;
    private static final int MAX_LOOM_DISTANCE_SQ = 25;

    public static BannercraftCraftEngine get() {
        return INSTANCE;
    }

    private enum Phase {
        IDLE, OPENING, WAITING_MENU, CRAFTING
    }

    private enum Step {
        PREP_BANNER, PREP_DYE, PREP_PATTERN, SELECT_PATTERN, TAKE_RESULT, STORE_RESULT, NEXT_LAYER
    }

    private static final class Job {
        final BannerDesign design;
        int remaining;

        Job(BannerDesign design, int remaining) {
            this.design = design;
            this.remaining = remaining;
        }
    }

    /** 中断断点：下次按开始键可以继续。 */
    private static final class ResumeState {
        final List<Job> jobs;
        final BannerDesign currentDesign;
        final int totalBanners;
        final int finishedBanners;

        ResumeState(List<Job> jobs, BannerDesign currentDesign, int totalBanners, int finishedBanners) {
            this.jobs = jobs;
            this.currentDesign = currentDesign;
            this.totalBanners = totalBanners;
            this.finishedBanners = finishedBanners;
        }
    }

    private final Deque<Job> jobs = new ArrayDeque<>();
    private Phase phase = Phase.IDLE;
    private Step step = Step.PREP_BANNER;
    private Job currentJob;
    private int layerIndex;
    private int actionCooldown;
    private int progressTick;
    private int missingRetries;
    private int openAttempts;
    private int menuWaitTicks;
    private int totalBanners;
    private int finishedBanners;
    private String status = "";
    private BlockPos loomPos;
    private volatile boolean stopRequested;
    private ResumeState resume;

    private BannercraftCraftEngine() {
    }

    // ------------------------------------------------------------------
    // public API
    // ------------------------------------------------------------------

    public boolean isActive() {
        return phase != Phase.IDLE;
    }

    /** 是否拦截织布机界面（配置开启「显示合成界面」时不拦）。 */
    public boolean shouldHideScreens() {
        if (BannercraftConfig.SHOW_CRAFT_SCREEN.getBooleanValue()) {
            return false;
        }
        return phase == Phase.OPENING || phase == Phase.WAITING_MENU || phase == Phase.CRAFTING;
    }

    public boolean isRunning() {
        return isActive();
    }

    public String status() {
        return status;
    }

    public int finishedBanners() {
        return finishedBanners;
    }

    public int totalBanners() {
        return totalBanners;
    }

    public void requestStop() {
        stopRequested = true;
    }

    /** 单键开关：运行中按 = 停止（保存断点）；空闲按 = 继续断点或按缺旗清单开始。 */
    public void toggle(Result diff) {
        if (isActive()) {
            stopInternal(true);
            message(savedResumeHint(StringUtils.translate("litematica_bannercraft.craft.stopped")));
            return;
        }
        if (BannercraftConfig.RESUME_INTERRUPTED.getBooleanValue() && tryResume()) {
            return;
        }
        startFrom(diff);
    }

    public void startFrom(Result diff) {
        stopInternal(false);
        resume = null;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            message(StringUtils.translate("litematica_bannercraft.craft.no_player"));
            return;
        }
        if (diff == null || diff.missingDesigns().isEmpty()) {
            message(StringUtils.translate("litematica_bannercraft.craft.no_queue"));
            return;
        }

        Map<BannerDesign, Integer> owned = countMatchingBanners(player);
        int limit = Math.max(1, BannercraftConfig.CRAFT_BATCH_LIMIT.getIntegerValue());
        Map<BannerDesign, Integer> need = new LinkedHashMap<>();
        int wanted = 0;
        int coveredByInventory = 0;
        int skippedUnsupported = 0;
        BannerDesign firstSkipped = null;
        java.util.LinkedHashSet<String> skippedPatternNames = new java.util.LinkedHashSet<>();
        for (DesignCount designCount : diff.missingDesigns()) {
            BannerDesign design = designCount.design();
            if (design.layers().isEmpty() || !design.isLoomCraftable()) {
                continue;
            }
            String unsupportedPattern = BannerPatternIndex.firstUncraftablePattern(design);
            if (unsupportedPattern != null) {
                skippedUnsupported += designCount.count();
                if (firstSkipped == null) {
                    firstSkipped = design;
                }
                skippedPatternNames.add(dev.ruokong.bannercraft.core.BannerNames.pattern(unsupportedPattern));
                continue;
            }
            int already = Math.min(owned.getOrDefault(design, 0), designCount.count());
            coveredByInventory += already;
            int count = designCount.count() - already;
            if (count <= 0) {
                continue;
            }
            int room = limit - wanted;
            if (room <= 0) {
                break;
            }
            count = Math.min(count, room);
            need.merge(design, count, Integer::sum);
            wanted += count;
        }
        if (need.isEmpty()) {
            if (firstSkipped != null) {
                String unsupported = BannerPatternIndex.firstUncraftablePattern(firstSkipped);
                message(StringUtils.translate("litematica_bannercraft.craft.unsupported_pattern",
                        dev.ruokong.bannercraft.core.BannerNames.pattern(unsupported)));
            } else {
                message(StringUtils.translate("litematica_bannercraft.craft.already_have"));
            }
            return;
        }

        // 只要能凑齐「一面完整旗帜」的材料就可以先开工；缺的那几面织到时再停下等补料
        int craftable = 0;
        BannerDesign firstBlocked = null;
        BannerDesign firstUnsupported = null;
        for (Map.Entry<BannerDesign, Integer> entry : need.entrySet()) {
            BannerDesign design = entry.getKey();
            if (canCompleteOneBanner(player, design, detectProgress(player, design))) {
                craftable++;
            } else {
                if (firstBlocked == null) {
                    firstBlocked = design;
                }
                if (firstUnsupported == null && BannerPatternIndex.firstUncraftablePattern(design) != null) {
                    firstUnsupported = design;
                }
            }
        }
        if (craftable == 0 && firstUnsupported != null) {
            String unsupported = BannerPatternIndex.firstUncraftablePattern(firstUnsupported);
            message(StringUtils.translate("litematica_bannercraft.craft.unsupported_pattern",
                    dev.ruokong.bannercraft.core.BannerNames.pattern(unsupported)));
            return;
        }
        if (craftable == 0) {
            List<String> shortfalls = firstBlocked == null
                    ? List.of()
                    : shortfallsForOneBanner(player, firstBlocked, 0);
            String text = StringUtils.translate("litematica_bannercraft.craft.materials_missing",
                    String.join("、", shortfalls));
            LitematicaBannerCraft.LOGGER.info("[织补][craft] 材料预检失败(一面也合不了): {}", shortfalls);
            message(text);
            return;
        }

        for (Map.Entry<BannerDesign, Integer> entry : need.entrySet()) {
            jobs.addLast(new Job(entry.getKey(), entry.getValue()));
        }
        totalBanners = wanted;
        finishedBanners = 0;
        phase = Phase.OPENING;
        step = Step.PREP_BANNER;
        layerIndex = 0;
        currentJob = null;
        actionCooldown = 0;
        openAttempts = 0;
        menuWaitTicks = 0;
        missingRetries = 0;
        loomPos = null;
        stopRequested = false;
        if (skippedUnsupported > 0) {
            LitematicaBannerCraft.LOGGER.info("[织补][craft] 跳过 {} 面缺少图案物品、无法合成的旗：{}",
                    skippedUnsupported, String.join("、", skippedPatternNames));
        }
        if (skippedUnsupported > 0) {
            message(StringUtils.translate("litematica_bannercraft.craft.started_skipped",
                    wanted, coveredByInventory, skippedUnsupported,
                    String.join("、", skippedPatternNames)));
        } else if (craftable < wanted) {
            message(StringUtils.translate("litematica_bannercraft.craft.started_partial",
                    wanted, coveredByInventory, craftable));
        } else {
            message(StringUtils.translate("litematica_bannercraft.craft.started", wanted, coveredByInventory));
        }
    }

    public void stop() {
        stopInternal(false);
    }

    // ------------------------------------------------------------------
    // resume
    // ------------------------------------------------------------------

    private boolean tryResume() {
        ResumeState state = resume;
        if (state == null || state.jobs.isEmpty()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            message(StringUtils.translate("litematica_bannercraft.craft.no_player"));
            return true;
        }
        resume = null;
        jobs.clear();
        String firstResumeUnsupported = null;
        for (Job job : state.jobs) {
            String unsupported = BannerPatternIndex.firstUncraftablePattern(job.design);
            if (unsupported != null) {
                if (firstResumeUnsupported == null) {
                    firstResumeUnsupported = unsupported;
                }
                continue;
            }
            jobs.addLast(new Job(job.design, job.remaining));
        }
        if (jobs.isEmpty()) {
            message(StringUtils.translate("litematica_bannercraft.craft.unsupported_pattern",
                    dev.ruokong.bannercraft.core.BannerNames.pattern(firstResumeUnsupported)));
            resume = null;
            return true;
        }
        currentJob = null;
        layerIndex = 0;
        totalBanners = state.totalBanners;
        finishedBanners = state.finishedBanners;
        phase = Phase.OPENING;
        step = Step.PREP_BANNER;
        actionCooldown = 0;
        openAttempts = 0;
        menuWaitTicks = 0;
        missingRetries = 0;
        loomPos = null;
        stopRequested = false;
        BannerDesign design = state.currentDesign;
        if (design == null && !jobs.isEmpty()) {
            design = jobs.peek().design;
        }
        message(StringUtils.translate("litematica_bannercraft.craft.resumed",
                design == null ? "?" : design.describe()));
        return true;
    }

    private void saveResumeState() {
        if (jobs.isEmpty()) {
            resume = null;
            return;
        }
        List<Job> snapshot = new ArrayList<>();
        for (Job job : jobs) {
            snapshot.add(new Job(job.design, job.remaining));
        }
        resume = new ResumeState(snapshot,
                currentJob != null ? currentJob.design : null,
                totalBanners, finishedBanners);
    }

    private String savedResumeHint(String base) {
        if (resume != null && BannercraftConfig.RESUME_INTERRUPTED.getBooleanValue()) {
            return base + StringUtils.translate("litematica_bannercraft.craft.resume_hint");
        }
        return base;
    }

    // ------------------------------------------------------------------
    // tick
    // ------------------------------------------------------------------

    public void tick(Minecraft mc) {
        if (phase == Phase.IDLE) {
            stopRequested = false;
            return;
        }
        try {
            if (stopRequested) {
                stopRequested = false;
                stopInternal(true);
                message(savedResumeHint(StringUtils.translate("litematica_bannercraft.craft.interrupted")));
                return;
            }
            tickInternal(mc);
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.error("[织补][craft] 合成异常，已停止", t);
            stopInternal(true);
            message(StringUtils.translate("litematica_bannercraft.craft.error"));
        }
    }

    private void tickInternal(Minecraft mc) {
        progressTick++;
        if (progressTick >= 20) {
            progressTick = 0;
            if (!status.isEmpty()) {
                InfoUtils.printActionbarMessage(status);
            }
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            stopInternal(true);
            return;
        }
        if (loomPos != null && phase != Phase.OPENING
                && player.blockPosition().distSqr(loomPos) > MAX_LOOM_DISTANCE_SQ) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.too_far"), true);
            return;
        }
        if (actionCooldown > 0) {
            actionCooldown--;
            return;
        }
        switch (phase) {
            case OPENING -> tryOpenLoom(mc, player);
            case WAITING_MENU -> awaitMenu(mc, player);
            case CRAFTING -> craftTick(mc, player);
            default -> {
            }
        }
    }

    private void tryOpenLoom(Minecraft mc, LocalPlayer player) {
        if (loomPos == null || !mc.level.getBlockState(loomPos).is(Blocks.LOOM)) {
            loomPos = findLoom(mc.level, player.blockPosition());
        }
        if (loomPos == null) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.no_loom"), true);
            return;
        }
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(loomPos), Direction.UP, loomPos, false);
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        phase = Phase.WAITING_MENU;
        menuWaitTicks = 0;
        actionCooldown = 5;
    }

    private void awaitMenu(Minecraft mc, LocalPlayer player) {
        if (player.containerMenu instanceof LoomMenu) {
            phase = Phase.CRAFTING;
            currentJob = null;
            layerIndex = 0;
            step = Step.PREP_BANNER;
            missingRetries = 0;
            actionCooldown = Math.max(10, clickInterval());
            return;
        }
        menuWaitTicks++;
        if (menuWaitTicks > 40) {
            if (++openAttempts > 3) {
                abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.open_failed"), true);
            } else {
                phase = Phase.OPENING;
            }
            return;
        }
        actionCooldown = 2;
    }

    private void beginNextBanner() {
        currentJob = jobs.peek();
        layerIndex = 0;
        step = Step.PREP_BANNER;
        missingRetries = 0;
        updateStatus();
    }

    /** 从队列里挑一面现在就能完整合成的旗（转圈找，找不到就停下等补料）。 */
    private boolean selectNextCraftable(LocalPlayer player) {
        int size = jobs.size();
        for (int i = 0; i < size; i++) {
            Job head = jobs.peekFirst();
            if (head == null) {
                return false;
            }
            int progress = detectProgress(player, head.design);
            if (canCompleteOneBanner(player, head.design, progress)) {
                currentJob = head;
                layerIndex = progress;
                return true;
            }
            jobs.addLast(jobs.pollFirst());
        }
        Job head = jobs.peekFirst();
        if (head == null) {
            finishAll();
            return false;
        }
        int progress = detectProgress(player, head.design);
        List<String> shortfalls = shortfallsForOneBanner(player, head.design, progress);
        String text = StringUtils.translate("litematica_bannercraft.craft.materials_missing",
                String.join("、", shortfalls));
        LitematicaBannerCraft.LOGGER.info("[织补][craft] 当前材料不足，先停下等待补料: {}", shortfalls);
        abortWithMessage(text, true);
        return false;
    }

    /** 这面旗（从 progress 层开始）能否用现有材料完整织完。 */
    private boolean canCompleteOneBanner(LocalPlayer player, BannerDesign design, int progress) {
        if (BannerPatternIndex.firstUncraftablePattern(design) != null) {
            return false;
        }
        if (progress >= design.layers().size()) {
            return true;
        }
        for (Map.Entry<Item, Integer> entry : oneBannerMaterials(design, progress).entrySet()) {
            Item item = entry.getKey();
            if (countAvailable(player, item, item instanceof BannerItem) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 织完一面旗还需要哪些材料：从 progress 层开始算。
     * 图案物品不消耗（同一种只需 1 个），染料每层消耗 1 个，空白旗只在从 0 层开始时需要。
     */
    private Map<Item, Integer> oneBannerMaterials(BannerDesign design, int progress) {
        Map<Item, Integer> requirement = new LinkedHashMap<>();
        int start = Math.max(0, progress);
        if (start == 0) {
            requirement.merge(dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor()), 1, Integer::sum);
        }
        for (int i = start; i < design.layers().size(); i++) {
            BannerLayer layer = design.layers().get(i);
            requirement.merge(dev.ruokong.bannercraft.compat.ItemColorCompat.dye(layer.color()), 1, Integer::sum);
            Item patternItem = BannerPatternIndex.itemFor(layer.patternId());
            if (patternItem != null) {
                requirement.merge(patternItem, 1, (a, b) -> Math.max(a, b));
            }
        }
        return requirement;
    }

    /** 单面旗的材料缺口文案（用于「先停下等补料」的提示）。 */
    private List<String> shortfallsForOneBanner(LocalPlayer player, BannerDesign design, int progress) {
        List<String> shortfalls = new ArrayList<>();
        for (Map.Entry<Item, Integer> entry : oneBannerMaterials(design, progress).entrySet()) {
            Item item = entry.getKey();
            int available = countAvailable(player, item, item instanceof BannerItem);
            int missing = entry.getValue() - available;
            if (missing > 0) {
                shortfalls.add(materialName(item) + "×" + missing);
                if (shortfalls.size() >= 4) {
                    break;
                }
            }
        }
        return shortfalls;
    }

    private String materialName(Item item) {
        // 用物品的官方本地化名称（白色染料 / Mojang 旗帜图案 / 绿色旗帜），避免自定义缩写
        return new ItemStack(item).getHoverName().getString();
    }

    private void craftTick(Minecraft mc, LocalPlayer player) {
        if (!(player.containerMenu instanceof LoomMenu menu)) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.menu_closed"), true);
            return;
        }
        if (loomPos != null && !mc.level.getBlockState(loomPos).is(Blocks.LOOM)) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.no_loom"), true);
            return;
        }
        if (currentJob == null) {
            // 选一面「现在就能完整合成」的旗；全都缺料就停下等补料（保留断点）
            if (!selectNextCraftable(player)) {
                return;
            }
            step = Step.PREP_BANNER;
            missingRetries = 0;
            updateStatus();
        }
        BannerDesign design = currentJob.design;
        if (layerIndex >= design.layers().size()) {
            // 背包里已经有这面旗的成品（或刚好完成），直接记为完成
            completeBannerWithoutCrafting();
            return;
        }
        BannerLayer layer = design.layers().get(layerIndex);
        switch (step) {
            case PREP_BANNER -> prepBanner(player, menu, design);
            case PREP_DYE -> prepDye(player, menu, layer);
            case PREP_PATTERN -> prepPattern(player, menu, layer);
            case SELECT_PATTERN -> selectPattern(mc, menu, design, layer);
            case TAKE_RESULT -> takeResult(menu, design);
            case STORE_RESULT -> storeResult(menu, design);
            case NEXT_LAYER -> nextLayer(menu, design);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------
    // steps
    // ------------------------------------------------------------------

    private void prepBanner(LocalPlayer player, LoomMenu menu, BannerDesign design) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        BannerDesign expectedInput = expectedDesign(design, layerIndex);
        Slot bannerSlot = menu.getBannerSlot();
        if (bannerSlot.hasItem()) {
            if (slotHasDesign(bannerSlot, expectedInput)) {
                missingRetries = 0;
                step = Step.PREP_DYE;
                actionCooldown = 1;
                return;
            }
            clearSlot(menu, bannerSlot);
            return;
        }
        int invSlot = layerIndex == 0
                ? findBlankBannerSlot(menu, design.baseColor())
                : findBannerSlotByDesign(menu, expectedInput);
        if (invSlot < 0) {
            retryOrAbortDesign(player, expectedInput);
            return;
        }
        missingRetries = 0;
        click(menu, invSlot, ContainerClickCompat.Kind.QUICK_MOVE);
        actionCooldown = clickInterval();
    }

    private void prepDye(LocalPlayer player, LoomMenu menu, BannerLayer layer) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        Item dyeItem = dev.ruokong.bannercraft.compat.ItemColorCompat.dye(layer.color());
        Slot dyeSlot = menu.getDyeSlot();
        if (dyeSlot.hasItem()) {
            if (dyeSlot.getItem().getItem() == dyeItem) {
                missingRetries = 0;
                step = Step.PREP_PATTERN;
                actionCooldown = 1;
                return;
            }
            clearSlot(menu, dyeSlot);
            return;
        }
        int invSlot = findItemSlot(menu, dyeItem);
        if (invSlot < 0) {
            retryOrAbort(player, dyeItem,
                    StringUtils.translate("litematica_bannercraft.craft.missing_dye",
                            new ItemStack(dyeItem).getHoverName().getString()));
            return;
        }
        missingRetries = 0;
        click(menu, invSlot, ContainerClickCompat.Kind.QUICK_MOVE);
        actionCooldown = clickInterval();
    }

    private void prepPattern(LocalPlayer player, LoomMenu menu, BannerLayer layer) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        Item patternItem = BannerPatternIndex.itemFor(layer.patternId());
        if (patternItem == null) {
            if (BannerPatternIndex.isUncraftablePattern(layer.patternId())) {
                abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.unsupported_pattern",
                        dev.ruokong.bannercraft.core.BannerNames.pattern(layer.patternId())), true);
                return;
            }
            // 这一层是内置图案（只需染料），必须先把上一层留在图案槽里的
            // 图案物品取回背包；否则织布机的可选图案列表只剩那个物品对应的图案，
            // 内置图案永远找不到，最后就会误报容器同步超时。
            if (!menu.getPatternSlot().getItem().isEmpty()) {
                clearSlot(menu, menu.getPatternSlot());
                return;
            }
            step = Step.SELECT_PATTERN;
            actionCooldown = 1;
            return;
        }
        ItemStack inPatternSlot = menu.getPatternSlot().getItem();
        if (!inPatternSlot.isEmpty() && inPatternSlot.getItem() == patternItem) {
            step = Step.SELECT_PATTERN;
            actionCooldown = 1;
            return;
        }
        if (!inPatternSlot.isEmpty()) {
            clearSlot(menu, menu.getPatternSlot());
            return;
        }
        int invSlot = findItemSlot(menu, patternItem);
        if (invSlot < 0) {
            retryOrAbort(player, patternItem,
                    StringUtils.translate("litematica_bannercraft.craft.missing_pattern",
                            new ItemStack(patternItem).getHoverName().getString()));
            return;
        }
        missingRetries = 0;
        click(menu, invSlot, ContainerClickCompat.Kind.QUICK_MOVE);
        actionCooldown = clickInterval();
    }

    private void selectPattern(Minecraft mc, LoomMenu menu, BannerDesign design, BannerLayer layer) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        if (!slotHasDesign(menu.getBannerSlot(), expectedDesign(design, layerIndex))) {
            step = Step.PREP_BANNER;
            actionCooldown = 1;
            return;
        }
        if (menu.getDyeSlot().getItem().getItem() != dev.ruokong.bannercraft.compat.ItemColorCompat.dye(layer.color())) {
            step = Step.PREP_DYE;
            actionCooldown = 1;
            return;
        }
        int targetIndex = patternIndex(menu, layer.patternId());
        if (targetIndex < 0) {
            if (++missingRetries > maxSyncRetries()) {
                syncTimeout("selectPattern");
            } else if (!recoverSyncWait("selectPattern")) {
                actionCooldown = 2;
            }
            return;
        }
        missingRetries = 0;
        if (menu.getSelectedBannerPatternIndex() == targetIndex) {
            step = Step.TAKE_RESULT;
            actionCooldown = 2;
            return;
        }
        mc.gameMode.handleInventoryButtonClick(menu.containerId, targetIndex);
        actionCooldown = clickInterval();
    }

    private void takeResult(LoomMenu menu, BannerDesign design) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        Slot resultSlot = menu.getResultSlot();
        if (resultSlot.getItem().isEmpty()) {
            if (++missingRetries > maxSyncRetries()) {
                syncTimeout("takeResult");
            } else if (!recoverSyncWait("takeResult")) {
                actionCooldown = 2;
            }
            return;
        }
        BannerDesign expectedAfter = expectedDesign(design, layerIndex + 1);
        if (!slotHasDesign(resultSlot, expectedAfter)) {
            missingRetries++;
            if (missingRetries > maxSyncRetries()) {
                abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.unexpected_result"), true);
            } else {
                step = Step.SELECT_PATTERN;
                actionCooldown = 2;
            }
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        missingRetries = 0;
        click(menu, menuSlotIndex(menu, resultSlot), ContainerClickCompat.Kind.PICKUP);
        step = Step.STORE_RESULT;
        actionCooldown = 2;
    }

    private void storeResult(LoomMenu menu, BannerDesign design) {
        if (menu.getCarried().isEmpty()) {
            if (++missingRetries > maxSyncRetries()) {
                syncTimeout("storeResult");
            } else if (!recoverSyncWait("storeResult")) {
                actionCooldown = 2;
            }
            return;
        }
        BannerDesign expectedAfter = expectedDesign(design, layerIndex + 1);
        if (!BannerDesign.ofItem(menu.getCarried()).equals(expectedAfter)) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.unexpected_result"), true);
            return;
        }
        int free = findEmptyPlayerSlot(menu);
        if (free < 0) {
            // 背包满保底：成品丢到地上完成这一面；中间层则没法继续（半成品会丢）
            if (layerIndex + 1 >= design.layers().size()) {
                dropCarried(menu);
                layerIndex++;
                step = Step.NEXT_LAYER;
                actionCooldown = 2;
                return;
            }
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.no_space"), true);
            return;
        }
        missingRetries = 0;
        click(menu, free, ContainerClickCompat.Kind.PICKUP);
        layerIndex++;
        step = Step.NEXT_LAYER;
        actionCooldown = 2;
    }

    private void nextLayer(LoomMenu menu, BannerDesign design) {
        if (!menu.getCarried().isEmpty()) {
            storeCarried(menu);
            return;
        }
        missingRetries = 0;
        if (layerIndex < design.layers().size()) {
            step = Step.PREP_BANNER;
            actionCooldown = 1;
            updateStatus();
            return;
        }
        completeBannerWithoutCrafting();
    }

    /** 一面旗完成（正常完成或背包里已有成品）：更新计数并进入下一面。 */
    private void completeBannerWithoutCrafting() {
        finishedBanners++;
        if (currentJob != null) {
            currentJob.remaining--;
            if (currentJob.remaining <= 0) {
                jobs.poll();
            }
        }
        currentJob = null;
        layerIndex = 0;
        step = Step.PREP_BANNER;
        missingRetries = 0;
        actionCooldown = clickInterval();
        if (jobs.isEmpty()) {
            finishAll();
        } else {
            updateStatus();
        }
    }

    // ------------------------------------------------------------------
    // stop / abort
    // ------------------------------------------------------------------

    private void finishAll() {
        int done = finishedBanners;
        stopInternal(false);
        if (done > 0) {
            message(StringUtils.translate("litematica_bannercraft.craft.done", done));
        }
    }

    /** 由配置项换算成重试次数：约 3 tick 一次重试，默认 20 秒。 */
    private int maxSyncRetries() {
        int seconds = BannercraftConfig.CRAFT_SYNC_TIMEOUT.getIntegerValue();
        return Math.max(MIN_SYNC_RETRIES, seconds * 7);
    }

    /**
     * 同步等待卡住时先重置当前步骤，而不是让玩家看到“停住”一直等到总超时。
     * 重置后重新准备/选择/取结果，通常能跨过容器数据晚一拍的情况。
     */
    private boolean recoverSyncWait(String where) {
        if (missingRetries < SYNC_RECOVER_RETRIES) {
            if (missingRetries == 10) {
                message(StringUtils.translate("litematica_bannercraft.craft.sync_waiting", where));
            }
            return false;
        }
        // 不能把 missingRetries 清零，否则总超时永远不会到，真卡死时会无限循环。
        if (missingRetries % SYNC_RECOVER_RETRIES != 0) {
            return false;
        }
        LitematicaBannerCraft.LOGGER.info("[织补][craft] 同步卡住，重置步骤: {} (step={})", where, step);
        switch (step) {
            case SELECT_PATTERN -> step = Step.PREP_PATTERN;
            case TAKE_RESULT -> step = Step.SELECT_PATTERN;
            case STORE_RESULT -> step = Step.TAKE_RESULT;
            default -> {
                if (currentJob != null) {
                    step = Step.PREP_BANNER;
                }
            }
        }
        actionCooldown = clickInterval();
        return true;
    }

    /** 同步等待超时：日志带上具体步骤，避免只看到“容器同步超时”却不知道卡在哪。 */
    private void syncTimeout(String where) {
        LitematicaBannerCraft.LOGGER.warn("[织补][craft] 容器同步超时: {}", where);
        abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.sync_timeout"), true);
    }

    private void abortWithMessage(String text, boolean keepResume) {
        stopInternal(keepResume);
        message(savedResumeHint(text));
    }

    /** 彻底停止：先解除屏幕拦截/关闭容器，再清空运行状态；可选保存断点。 */
    private void stopInternal(boolean saveResume) {
        if (saveResume) {
            saveResumeState();
        } else {
            resume = null;
        }
        phase = Phase.IDLE;
        jobs.clear();
        currentJob = null;
        layerIndex = 0;
        actionCooldown = 0;
        progressTick = 0;
        missingRetries = 0;
        openAttempts = 0;
        menuWaitTicks = 0;
        totalBanners = 0;
        finishedBanners = 0;
        loomPos = null;
        status = "";

        Minecraft mc = Minecraft.getInstance();
        releaseScreen(mc);
        closeContainer(mc);
    }

    private void releaseScreen(Minecraft mc) {
        try {
            Screen current = dev.ruokong.bannercraft.compat.ScreenCompat.currentScreen(mc);
            if (current instanceof LoomScreen) {
                dev.ruokong.bannercraft.compat.ScreenCompat.closeScreen(mc);
            }
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.warn("[织补][craft] 释放界面失败", t);
        }
    }

    /**
     * 屏幕守卫（替代原先对 {@code Gui.setScreen} / {@code Minecraft.setScreen} 的 Mixin）：
     * 无头合成时自动关掉织布机界面；玩家打开其它界面则请求停止合成。
     * 用每 tick 检查，避免不同 MC 版本屏幕切换入口不同导致的注入崩溃。
     */
    public void tickScreenGuard(Minecraft mc) {
        if (!shouldHideScreens()) {
            return;
        }
        try {
            Screen current = dev.ruokong.bannercraft.compat.ScreenCompat.currentScreen(mc);
            if (current instanceof LoomScreen) {
                dev.ruokong.bannercraft.compat.ScreenCompat.closeScreen(mc);
            } else if (current != null) {
                requestStop();
            }
        } catch (Throwable t) {
            // 屏幕检查失败不影响合成流程
        }
    }

    private void closeContainer(Minecraft mc) {
        try {
            if (mc.player instanceof LocalPlayer player && player.containerMenu instanceof LoomMenu) {
                player.closeContainer();
                if (player.containerMenu instanceof LoomMenu) {
                    player.clientSideCloseContainer();
                }
            }
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.warn("[织补][craft] 关闭容器失败", t);
        }
    }

    // ------------------------------------------------------------------
    // material / inventory helpers
    // ------------------------------------------------------------------

    private void retryOrAbort(LocalPlayer player, Item item, String abortMessage) {
        if (countAvailable(player, item, item instanceof BannerItem) <= 0) {
            abortWithMessage(abortMessage + StringUtils.translate("litematica_bannercraft.craft.stash_hint"), true);
            return;
        }
        if (++missingRetries > maxSyncRetries()) {
            syncTimeout("retryOrAbort");
            return;
        }
        if (!recoverSyncWait("retryOrAbort")) {
            actionCooldown = 2;
        }
    }

    private void retryOrAbortDesign(LocalPlayer player, BannerDesign design) {
        if (!inventoryHasDesign(player, design)) {
            abortWithMessage(StringUtils.translate("litematica_bannercraft.craft.state_lost"), false);
            return;
        }
        if (++missingRetries > maxSyncRetries()) {
            syncTimeout("retryOrAbortDesign");
            return;
        }
        if (!recoverSyncWait("retryOrAbortDesign")) {
            actionCooldown = 2;
        }
    }

    /** 在背包里找这面旗目前已经织到第几层（用于断点续合/半成品续织）。 */
    private int detectProgress(LocalPlayer player, BannerDesign target) {
        int best = 0;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || !(stack.getItem() instanceof BannerItem)) {
                continue;
            }
            BannerDesign design = BannerDesign.ofItem(stack);
            int layers = design.layerCount();
            if (layers > best && layers < target.layerCount()
                    && design.baseColor() == target.baseColor()
                    && design.layers().equals(target.layers().subList(0, layers))) {
                best = layers;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // generic helpers
    // ------------------------------------------------------------------

    private BannerDesign expectedDesign(BannerDesign target, int layers) {
        int count = Math.max(0, Math.min(layers, target.layers().size()));
        return new BannerDesign(target.baseColor(), target.layers().subList(0, count));
    }

    private boolean slotHasDesign(Slot slot, BannerDesign design) {
        return !slot.getItem().isEmpty() && BannerDesign.ofItem(slot.getItem()).equals(design);
    }

    private int clickInterval() {
        return Math.max(1, BannercraftConfig.CRAFT_CLICK_INTERVAL.getIntegerValue());
    }

    private void message(String text) {
        InfoUtils.printActionbarMessage(text);
        LitematicaBannerCraft.LOGGER.info("[织补][craft] {}", text);
    }

    private void updateStatus() {
        if (currentJob == null) {
            return;
        }
        BannerDesign design = currentJob.design;
        int layer = Math.min(layerIndex, design.layers().size());
        status = StringUtils.translate("litematica_bannercraft.craft.progress",
                finishedBanners, totalBanners, design.describe(), layer + 1, design.layers().size());
    }

    private void click(LoomMenu menu, int slotIndex, ContainerClickCompat.Kind input) {
        if (slotIndex < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null) {
            return;
        }
        ContainerClickCompat.click(mc, menu, slotIndex, 0, input);
    }

    /** 背包满时的保底：把鼠标上的物品丢到地上（容器外点击）。 */
    private void dropCarried(LoomMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        if (menu.getCarried().isEmpty() || mc.gameMode == null || mc.player == null) {
            return;
        }
        ContainerClickCompat.click(mc, menu,
                AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, 0, ContainerClickCompat.Kind.PICKUP);
        actionCooldown = clickInterval();
        message(StringUtils.translate("litematica_bannercraft.craft.dropped"));
    }

    private void clearSlot(LoomMenu menu, Slot slot) {
        int index = menuSlotIndex(menu, slot);
        if (index < 0) {
            return;
        }
        if (menu.getCarried().isEmpty()) {
            click(menu, index, ContainerClickCompat.Kind.PICKUP);
            actionCooldown = clickInterval();
            return;
        }
        storeCarried(menu);
    }

    private void storeCarried(LoomMenu menu) {
        int free = findEmptyPlayerSlot(menu);
        if (free < 0) {
            dropCarried(menu);
            return;
        }
        click(menu, free, ContainerClickCompat.Kind.PICKUP);
        actionCooldown = clickInterval();
    }

    private int menuSlotIndex(LoomMenu menu, Slot slot) {
        for (int i = 0; i < menu.slots.size(); i++) {
            if (menu.slots.get(i) == slot) {
                return i;
            }
        }
        return -1;
    }

    private boolean isPlayerSlot(Slot slot) {
        return slot.container instanceof Inventory;
    }

    private boolean isBlankBanner(ItemStack stack) {
        var patterns = stack.get(DataComponents.BANNER_PATTERNS);
        return patterns == null || patterns.layers().isEmpty();
    }

    private int findBlankBannerSlot(LoomMenu menu, DyeColor baseColor) {
        Item blankBanner = dev.ruokong.bannercraft.compat.ItemColorCompat.banner(baseColor);
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (!isPlayerSlot(slot)) {
                continue;
            }
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && stack.getItem() == blankBanner && isBlankBanner(stack)) {
                return i;
            }
        }
        return -1;
    }

    private int findBannerSlotByDesign(LoomMenu menu, BannerDesign design) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (isPlayerSlot(slot) && slotHasDesign(slot, design)) {
                return i;
            }
        }
        return -1;
    }

    private int findItemSlot(LoomMenu menu, Item item) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (isPlayerSlot(slot) && slot.getItem().getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    private int findEmptyPlayerSlot(LoomMenu menu) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (isPlayerSlot(slot) && slot.getItem().isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private int patternIndex(LoomMenu menu, String patternId) {
        String normalized = BannerLayer.normalizePatternId(patternId);
        List<Holder<BannerPattern>> patterns = menu.getSelectablePatterns();
        for (int i = 0; i < patterns.size(); i++) {
            var key = patterns.get(i).unwrapKey();
            if (key.isPresent() && key.get().location().getPath().equals(normalized)) {
                return i;
            }
        }
        // 无头合成时客户端的 selectablePatterns 可能晚一拍/为空。
        // 单个图案物品的标签只会提供它本身对应的那一种图案，因此按钮索引是 0。
        Item requiredItem = BannerPatternIndex.itemFor(normalized);
        if (requiredItem != null && menu.getPatternSlot().getItem().getItem() == requiredItem) {
            return 0;
        }
        return -1;
    }

    /** 可用数量 = 背包散装 + 当前织布机输入槽里还没用掉的材料（下一面旗可继续用）。 */
    private int countAvailable(LocalPlayer player, Item item, boolean blankBannerOnly) {
        int total = countLoose(player, item);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.containerMenu instanceof LoomMenu menu) {
            Slot resultSlot = menu.getResultSlot();
            for (Slot slot : menu.slots) {
                if (slot == resultSlot || isPlayerSlot(slot)) {
                    continue;
                }
                ItemStack stack = slot.getItem();
                if (stack.isEmpty() || stack.getItem() != item) {
                    continue;
                }
                if (blankBannerOnly && !isBlankBanner(stack)) {
                    continue;
                }
                total += stack.getCount();
            }
        }
        return total;
    }

    private int countLoose(LocalPlayer player, Item item) {
        int total = 0;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || stack.getItem() != item) {
                continue;
            }
            if (item instanceof BannerItem && !isBlankBanner(stack)) {
                continue;
            }
            total += stack.getCount();
        }
        return total;
    }

    private boolean inventoryHasDesign(LocalPlayer player, BannerDesign design) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem
                    && BannerDesign.ofItem(stack).equals(design)) {
                return true;
            }
        }
        return false;
    }

    private Map<BannerDesign, Integer> countMatchingBanners(LocalPlayer player) {
        Map<BannerDesign, Integer> result = new HashMap<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem) {
                result.merge(BannerDesign.ofItem(stack), stack.getCount(), Integer::sum);
            }
        }
        return result;
    }

    private BlockPos findLoom(ClientLevel level, BlockPos center) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-LOOM_SEARCH_RADIUS, -LOOM_SEARCH_RADIUS, -LOOM_SEARCH_RADIUS),
                center.offset(LOOM_SEARCH_RADIUS, LOOM_SEARCH_RADIUS, LOOM_SEARCH_RADIUS))) {
            if (level.getBlockState(pos).is(Blocks.LOOM)) {
                double distance = pos.distSqr(center);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }
}
