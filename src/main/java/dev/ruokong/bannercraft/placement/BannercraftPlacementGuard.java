package dev.ruokong.bannercraft.placement;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.runtime.BannercraftState;
import dev.ruokong.bannercraft.runtime.PrinterCompat;
import dev.ruokong.bannercraft.runtime.PrinterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * M4 放置校验：投影旗格 + 手持旗逐层全同校验 + 拉黑 + 可选「自动换手」协助。
 *
 * <p>对外 API：其他模组（例如打印机）可直接调用
 * {@link #requiredDesignAt(BlockPos)} / {@link #isValidFor(BlockPos, ItemStack)}。</p>
 *
 * <p>协助策略（帮助打印机等只按 Item 选旗的模组）：</p>
 * <ul>
 *   <li>拦截前先尝试把背包里**设计完全正确**的旗帜换到主手（快捷栏直接切换选中槽；
 *       主背包则用背包菜单 SWAP 换进当前快捷栏槽）；</li>
 *   <li>换手成功后放行这次放置，服务端处理时手上已经是正确旗帜。</li>
 * </ul>
 */
public final class BannercraftPlacementGuard {
    private static final Map<Long, Long> BLACKLIST = new ConcurrentHashMap<>();
    private static final Map<Long, Long> DEBUG_ATTEMPTS = new ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicBoolean USE_ENTRY_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean PACKET_ENTRY_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /** 调试用：确认 useItemOn 拦截入口在当前 MC 版本确实生效（每个会话只记一次）。 */
    public static void logUseItemOnEntryOnce(ItemStack held) {
        if (!USE_ENTRY_LOGGED.compareAndSet(false, true)) {
            return;
        }
        LitematicaBannerCraft.LOGGER.info("[织补][debug] useItemOn 拦截入口已生效：手持={}",
                held == null || held.isEmpty() ? "空" : held.getItem().getDescriptionId());
    }

    /** 调试用：确认出站包拦截入口在当前 MC 版本确实生效（每个会话只记一次）。 */
    public static void logPacketEntryOnce() {
        if (!PACKET_ENTRY_LOGGED.compareAndSet(false, true)) {
            return;
        }
        LitematicaBannerCraft.LOGGER.info("[织补][debug] ServerboundUseItemOnPacket 拦截入口已生效");
    }
    private static final ThreadLocal<Boolean> SKIP_USE_PACKET_GUARD = ThreadLocal.withInitial(() -> false);

    private BannercraftPlacementGuard() {
    }

    public static boolean enabled() {
        return BannercraftConfig.INTERCEPT_ENABLED.getBooleanValue();
    }

    /** 该世界坐标对应的投影需求旗设计；不是投影旗格返回 null。 */
    public static BannerDesign requiredDesignAt(BlockPos pos) {
        if (pos == null) {
            return null;
        }
        return BannercraftState.get().requiredDesignAt(pos);
    }

    /** 对外 API：手持物品是否满足该格需求；非投影旗格返回 true。 */
    public static boolean isValidFor(BlockPos pos, ItemStack held) {
        BannerDesign required = requiredDesignAt(pos);
        if (required == null) {
            return true;
        }
        if (held == null || held.isEmpty() || !(held.getItem() instanceof BannerItem)) {
            return false;
        }
        return required.equals(BannerDesign.ofItem(held));
    }

    /** 由点击结果推断实际会被放置的方块坐标。 */
    public static BlockPos resolvePlacementPos(Level level, BlockHitResult hit) {
        BlockPos hitPos = hit.getBlockPos();
        BlockState state = level.getBlockState(hitPos);
        if (state.canBeReplaced()) {
            return hitPos;
        }
        return hitPos.relative(hit.getDirection());
    }

    /** 是否应取消：目标是投影旗格、手持是旗、设计不符。 */
    public static boolean shouldCancel(BlockPos target, ItemStack held) {
        if (!enabled() || target == null) {
            return false;
        }
        BannerDesign required = requiredDesignAt(target);
        if (required == null) {
            return false;
        }
        if (held == null || held.isEmpty() || !(held.getItem() instanceof BannerItem)) {
            return false; // 只拦旗帜
        }
        return !required.equals(BannerDesign.ofItem(held));
    }

    /** 这次错旗放置的处理结果。 */
    public enum Decision {
        /** 放行（换手成功 / 不干预）。 */
        ALLOW,
        /** 拦下，返回 FAIL（会提示/记录）。 */
        CANCEL_FAIL,
        /** 刚发出背包换手，等下一次尝试再放行（不提示/不记录，避免物品来回切换）。 */
        CANCEL_PENDING
    }

    /** 换手协助的结果。 */
    public enum AssistResult {
        /** 手里已经是正确的旗，可以放行。 */
        READY,
        /** 已经发出背包换手请求，这次先拦下，等下一次再放行。 */
        SWAP_PENDING,
        /** 背包里没有正确的旗，只能拦下。 */
        NOT_FOUND
    }

    /** 背包换手最小间隔，避免打印机每 tick 重试导致物品栏反复调换。 */
    private static final long INVENTORY_SWAP_COOLDOWN_MS = 400L;
    private static final java.util.concurrent.atomic.AtomicLong LAST_INVENTORY_SWAP =
            new java.util.concurrent.atomic.AtomicLong(0L);

    /**
     * 按打印机适配策略（{@link PrinterMode}）决定这次放置怎么处理。
     * 策略是可见配置项：检测到打印机版本会自动设为该版本推荐值，用户可手动改。
     * Easy Place 仍按原逻辑（只切快捷栏）。
     */
    public static Decision decidePlacement(BannerDesign required, boolean automated) {
        if (!BannercraftConfig.enabled()) {
            return Decision.ALLOW;
        }
        if (required == null) {
            return Decision.ALLOW;
        }
        if (isEasyPlaceHandling()) {
            if (!BannercraftConfig.ASSIST_BANNER_SWITCH.getBooleanValue()) {
                return Decision.CANCEL_FAIL;
            }
            // Easy Place 的手持选择本身只按物品/不总是可靠；这里允许从主背包换一次正确图案。
            return toDecision(assistEasyPlace(required));
        }
        if (!automated) {
            if (!BannercraftConfig.ASSIST_BANNER_SWITCH.getBooleanValue()) {
                return Decision.CANCEL_FAIL;
            }
            return toDecision(assist(required, BannercraftConfig.ASSIST_HOTBAR_ONLY.getBooleanValue()));
        }
        PrinterMode mode = PrinterCompat.effectiveMode();
        if (mode == PrinterMode.OFF) {
            return Decision.ALLOW;
        }
        AssistResult result = switch (mode) {
            case HOTBAR_ONLY -> assist(required, true);
            case BLOCK_ONLY -> AssistResult.NOT_FOUND;
            default -> assist(required, false);
        };
        return toDecision(result);
    }

    private static Decision toDecision(AssistResult result) {
        return switch (result) {
            case READY -> Decision.ALLOW;
            case SWAP_PENDING -> Decision.CANCEL_PENDING;
            case NOT_FOUND -> Decision.CANCEL_FAIL;
        };
    }

    /**
     * 换手协助：优先选快捷栏里已有的正确旗（立即生效）；
     * 只有背包里才有时，发出 SWAP 后本次先拦下（SWAP 是异步的，立即放行会用到旧物品）。
     */
    public static AssistResult assist(BannerDesign required, boolean hotbarOnly) {
        if (required == null) {
            return AssistResult.NOT_FOUND;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getConnection() == null) {
            return AssistResult.NOT_FOUND;
        }
        if (required.equals(BannerDesign.ofItem(player.getMainHandItem()))) {
            return AssistResult.READY;
        }
        Inventory inventory = player.getInventory();
        // 打印机按“物品类型”选旗（同色任意图案），会优先选到快捷栏里的空白/错误图案旗。
        // 这里把正确设计挪到“打印机下一次会选中的那个快捷栏槽”，
        // 避免我们换好手之后它又立刻切回错误图案。
        if (!hotbarOnly) {
            int printerPick = findPrinterBannerSlot(inventory, required);
            if (printerPick >= 0
                    && !required.equals(BannerDesign.ofItem(inventory.getItem(printerPick)))) {
                int source = findExactDesignSlot(inventory, required);
                if (source >= 0 && source != printerPick) {
                    long nowSwap = System.currentTimeMillis();
                    if (nowSwap - LAST_INVENTORY_SWAP.get() < INVENTORY_SWAP_COOLDOWN_MS) {
                        return AssistResult.SWAP_PENDING;
                    }
                    InventoryMenu menu = player.inventoryMenu;
                    int sourceMenu = findMenuSlot(menu, inventory, source);
                    int targetMenu = findMenuSlot(menu, inventory, printerPick);
                    if (sourceMenu >= 0 && targetMenu >= 0 && !menu.getCarried().isEmpty()) {
                        return AssistResult.NOT_FOUND;
                    }
                    if (sourceMenu >= 0 && targetMenu >= 0) {
                        // 用三次 PICKUP 交换源槽和目标槽：目标槽是打印机按物品类型会优先选的槽。
                        // 目标在快捷栏时顺手选中它，目标在主背包时交给打印机自己 pick。
                        dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, sourceMenu,
                                0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
                        dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, targetMenu,
                                0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
                        dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, sourceMenu,
                                0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
                        if (printerPick < 9) {
                            selectHotbar(mc, inventory, printerPick);
                        }
                        LAST_INVENTORY_SWAP.set(nowSwap);
                        logAssist(printerPick < 9 ? "hotbar-target" : "inventory-target", source, required);
                        return AssistResult.SWAP_PENDING;
                    }
                }
            }
        }
        // 快捷栏里已有正确旗：切换选中槽是立即生效的（客户端 + carried-item 包同步）
        if (trySelectHotbarBanner(required)) {
            return AssistResult.READY;
        }
        if (hotbarOnly || mc.gameMode == null) {
            return AssistResult.NOT_FOUND;
        }
        long now = System.currentTimeMillis();
        if (now - LAST_INVENTORY_SWAP.get() < INVENTORY_SWAP_COOLDOWN_MS) {
            // 上一次换手还在路上/刚换过，先静默拦下一次，避免物品栏反复切换
            return AssistResult.SWAP_PENDING;
        }
        int source = -1;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem
                    && required.equals(BannerDesign.ofItem(stack))) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            return AssistResult.NOT_FOUND;
        }
        int selected = dev.ruokong.bannercraft.compat.InventorySelectionCompat.getSelected(inventory);
        if (source < 9) {
            dev.ruokong.bannercraft.compat.InventorySelectionCompat.setSelected(inventory, source);
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(source));
            logAssist("hotbar", source, required);
            return AssistResult.READY;
        }
        InventoryMenu menu = player.inventoryMenu;
        int menuSlot = -1;
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (slot.container == inventory && slot.index == source) {
                menuSlot = i;
                break;
            }
        }
        if (menuSlot < 0) {
            return AssistResult.NOT_FOUND;
        }
        dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, menuSlot, selected, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.SWAP);
        LAST_INVENTORY_SWAP.set(now);
        logAssist("inventory", source, required);
        return AssistResult.SWAP_PENDING;
    }

    /** Easy Place 专用换手：优先快捷栏，其次从主背包 SWAP；不参与打印机“最后匹配槽”逻辑。 */
    public static AssistResult assistEasyPlace(BannerDesign required) {
        if (required == null) {
            return AssistResult.NOT_FOUND;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getConnection() == null) {
            return AssistResult.NOT_FOUND;
        }
        if (required.equals(BannerDesign.ofItem(player.getMainHandItem()))) {
            return AssistResult.READY;
        }
        if (trySelectHotbarBanner(required)) {
            return AssistResult.READY;
        }
        if (mc.gameMode == null) {
            return AssistResult.NOT_FOUND;
        }
        Inventory inventory = player.getInventory();
        int source = findExactDesignSlot(inventory, required);
        if (source < 0) {
            return AssistResult.NOT_FOUND;
        }
        long now = System.currentTimeMillis();
        if (now - LAST_INVENTORY_SWAP.get() < INVENTORY_SWAP_COOLDOWN_MS) {
            return AssistResult.SWAP_PENDING;
        }
        if (source < 9) {
            dev.ruokong.bannercraft.compat.InventorySelectionCompat.setSelected(inventory, source);
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(source));
            logAssist("easyplace-hotbar", source, required);
            return AssistResult.READY;
        }
        int selected = dev.ruokong.bannercraft.compat.InventorySelectionCompat.getSelected(inventory);
        InventoryMenu menu = player.inventoryMenu;
        int menuSlot = findMenuSlot(menu, inventory, source);
        if (menuSlot < 0) {
            return AssistResult.NOT_FOUND;
        }
        dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, menuSlot, selected,
                dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.SWAP);
        LAST_INVENTORY_SWAP.set(now);
        logAssist("easyplace-inventory", source, required);
        return AssistResult.SWAP_PENDING;
    }

    /** 投影 Easy Place 当前是否正在处理放置（稳定的自动放置信号）。 */
    public static boolean isEasyPlaceHandling() {
        try {
            return fi.dy.masa.litematica.util.EasyPlaceUtils.isHandling();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 判断这次放置是否来自「自动/快速放置」（Easy Place、打印机等），
     * 用于「手动放置也拦截」开关：关闭时手动放置放行，只拦自动放置。
     */
    public static boolean isAutomatedPlacement() {
        if (isEasyPlaceHandling()) {
            return true;
        }
        try {
            return StackWalker.getInstance().walk(frames -> frames.limit(30).anyMatch(frame -> {
                String name = frame.getClassName().toLowerCase(Locale.ROOT);
                return name.contains("easyplace")
                        || name.contains("litematica.printer")
                        || name.contains("aleksilassila")
                        || name.contains("materialhud");
            }));
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 只在快捷栏里找设计正确的旗帜并切过去（不动背包），
     * 用于 Easy Place：避免和它的取物/还原逻辑抢槽位导致物品被搅乱。
     */
    /**
     * 打印机按物品类型（同色任意图案）寻找旗帜时的槽位，0-8 为快捷栏。
     * 原版/HANA 通常取第一个匹配槽；二改(zhaixianyu)的 switchToItems 取最后一个匹配槽。
     */
    private static int findPrinterBannerSlot(Inventory inventory, BannerDesign required) {
        net.minecraft.world.item.Item baseItem =
                dev.ruokong.bannercraft.compat.ItemColorCompat.banner(required.baseColor());
        boolean last = dev.ruokong.bannercraft.runtime.PrinterCompat.prefersLastMatchingItem();
        int size = inventory.getContainerSize();
        int found = -1;
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() == baseItem) {
                found = i;
                if (!last) {
                    return i;
                }
            }
        }
        return found;
    }

    /** 背包/快捷栏里设计完全正确的旗帜槽位。 */
    private static int findExactDesignSlot(Inventory inventory, BannerDesign required) {
        int size = inventory.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem
                    && required.equals(BannerDesign.ofItem(stack))) {
                return i;
            }
        }
        return -1;
    }

    private static int findMenuSlot(InventoryMenu menu, Inventory inventory, int inventoryIndex) {
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (slot.container == inventory && slot.index == inventoryIndex) {
                return i;
            }
        }
        return -1;
    }

    private static void selectHotbar(Minecraft mc, Inventory inventory, int slot) {
        if (slot < 0 || slot > 8) {
            return;
        }
        dev.ruokong.bannercraft.compat.InventorySelectionCompat.setSelected(inventory, slot);
        if (mc.getConnection() != null) {
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
        }
    }

    public static boolean trySelectHotbarBanner(BannerDesign required) {
        if (required == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getConnection() == null) {
            return false;
        }
        if (required.equals(BannerDesign.ofItem(player.getMainHandItem()))) {
            return true;
        }
        Inventory inventory = player.getInventory();
        int selected = dev.ruokong.bannercraft.compat.InventorySelectionCompat.getSelected(inventory);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem
                    && required.equals(BannerDesign.ofItem(stack))) {
                if (i != selected) {
                    dev.ruokong.bannercraft.compat.InventorySelectionCompat.setSelected(inventory, i);
                    mc.getConnection().send(new ServerboundSetCarriedItemPacket(i));
                    logAssist("hotbar-select", i, required);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * 把背包里设计完全正确的旗帜换到主手。
     * 只在「已经换好/快捷栏切换成功」时返回 true；从主背包 SWAP 是异步的，
     * 返回 false（这次先拦下），下一次尝试时手里才会是正确旗。
     */
    public static boolean trySwapCorrectBannerToHand(BannerDesign required) {
        return trySwapCorrectBannerToHand(required, BannercraftConfig.ASSIST_HOTBAR_ONLY.getBooleanValue());
    }

    /**
     * 把背包里设计完全正确的旗帜换到主手。
     *
     * @param hotbarOnly true 时只在快捷栏内切换，不搬动背包物品
     */
    public static boolean trySwapCorrectBannerToHand(BannerDesign required, boolean hotbarOnly) {
        return assist(required, hotbarOnly) == AssistResult.READY;
    }

    private static void logAssist(String where, int slot, BannerDesign required) {
        String msg = "[织补][intercept] 自动换手(" + where + ") slot=" + slot + " -> " + required;
        if (BannercraftConfig.debug()) {
            LitematicaBannerCraft.LOGGER.info(msg);
        } else {
            LitematicaBannerCraft.LOGGER.debug(msg);
        }
    }

    /** useItemOn 已对本包放行（手动放行或已换手成功），出站包闸门不要再拦。 */
    public static void skipNextUsePacketGuard() {
        SKIP_USE_PACKET_GUARD.set(true);
    }

    public static boolean consumeSkipUsePacketGuard() {
        boolean value = SKIP_USE_PACKET_GUARD.get();
        SKIP_USE_PACKET_GUARD.set(false);
        return value;
    }

    public static void markBlockedInternal(BlockPos pos) {
        markBlocked(pos);
    }

    /** 调试用：同一格最多每 10 秒打印一次「旗放置尝试」日志（含需要/手持/是否自动）。 */
    public static boolean markDebugAttempt(BlockPos pos) {
        int seconds = Math.max(10, BannercraftConfig.INTERCEPT_COOLDOWN.getIntegerValue());
        long now = System.currentTimeMillis();
        Long previous = DEBUG_ATTEMPTS.put(pos.asLong(), now + seconds * 1000L);
        return previous == null || previous < now;
    }

    public static boolean markBlocked(BlockPos pos) {
        // 拦截本身每次都会执行；这个时间窗只用于控制 action bar 提示/调试日志的频率，
        // 打印机重试时不会每 tick 刷屏（最短 10 秒一次）。
        int seconds = Math.max(10, BannercraftConfig.INTERCEPT_COOLDOWN.getIntegerValue());
        long now = System.currentTimeMillis();
        long expiry = now + seconds * 1000L;
        Long previous = BLACKLIST.put(pos.asLong(), expiry);
        return previous == null || previous < now;
    }

    public static boolean isBlacklisted(BlockPos pos) {
        if (pos == null) {
            return false;
        }
        Long expiry = BLACKLIST.get(pos.asLong());
        if (expiry == null) {
            return false;
        }
        if (expiry < System.currentTimeMillis()) {
            BLACKLIST.remove(pos.asLong());
            return false;
        }
        return true;
    }

    public static void clearBlacklist() {
        BLACKLIST.clear();
    }

    /** 仅用于 mixin：把手持旗换到指定手（本模组不改手，保留占位）。 */
    public static InteractionHand preferredHand() {
        return InteractionHand.MAIN_HAND;
    }
}
