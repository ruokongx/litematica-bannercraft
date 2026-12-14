package dev.ruokong.bannercraft.runtime;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.compat.ContainerClickCompat;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.core.SchematicBannerScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 打印机不抢快捷栏的替代方案：把背包里“设计完全正确”的旗帜提前放到
 * 玩家指定的、打印机通常不用的快捷栏槽里。
 *
 * <p>它不做放置、不抢当前手持槽、默认不替换玩家物品；每 {@code preloadInterval}
 * tick 最多搬一面旗，避免和打印机/玩家抢槽。</p>
 */
public final class BannercraftHotbarPreloader {
    private static int tickCounter;
    private static int lastLoggedTarget = -1;

    private BannercraftHotbarPreloader() {
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) {
            return;
        }
        if (!BannercraftConfig.enabled()
                || !BannercraftConfig.PRELOAD_HOTBAR_BANNERS.getBooleanValue()) {
            return;
        }
        // 打开 GUI/容器、或者打印机正在操作容器时不抢槽
        if (mc.screen != null || mc.player.containerMenu != mc.player.inventoryMenu) {
            return;
        }
        int interval = Math.max(1, BannercraftConfig.PRELOAD_INTERVAL.getIntegerValue());
        if (++tickCounter < interval) {
            return;
        }
        tickCounter = 0;

        Inventory inventory = mc.player.getInventory();
        // 二改(zhaixianyu) 的 switchToItems 取“最后一个同物品槽”，
        // 固定往快捷栏预置反而会被它绕过/互相覆盖；交给拦截时的按目标预置处理。
        if (dev.ruokong.bannercraft.runtime.PrinterCompat.prefersLastMatchingItem()) {
            return;
        }
        List<Integer> targets = parseSlots(BannercraftConfig.PRELOAD_HOTBAR_SLOTS.getStringValue());
        if (targets.isEmpty()) {
            return;
        }
        int selected = dev.ruokong.bannercraft.compat.InventorySelectionCompat.getSelected(inventory);
        if (!moveOneBanner(mc, inventory, targets, selected)) {
            lastLoggedTarget = -1;
        }
    }

    /** 二改打印机取最后一个同物品槽：把正确设计交换到该槽，确保它下一次选中正确图案。 */
    private static boolean moveLastMatchBanner(Minecraft mc, Inventory inventory) {
        List<BannerDesign> required = requiredDesigns();
        if (required.isEmpty()) {
            return false;
        }
        int size = inventory.getContainerSize();
        for (BannerDesign design : required) {
            net.minecraft.world.item.Item baseItem =
                    dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor());
            int target = -1;
            for (int i = 0; i < size; i++) {
                ItemStack stack = inventory.getItem(i);
                if (!stack.isEmpty() && stack.getItem() == baseItem) {
                    target = i;
                }
            }
            if (target < 0 || design.equals(BannerDesign.ofItem(inventory.getItem(target)))) {
                continue;
            }
            int source = findExactDesignSlot(inventory, design);
            if (source < 0 || source == target) {
                continue;
            }
            InventoryMenu menu = mc.player.inventoryMenu;
            int sourceMenu = findMenuSlot(menu, inventory, source);
            int targetMenu = findMenuSlot(menu, inventory, target);
            if (sourceMenu < 0 || targetMenu < 0 || !menu.getCarried().isEmpty()) {
                continue;
            }
            dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, sourceMenu,
                    0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
            dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, targetMenu,
                    0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
            dev.ruokong.bannercraft.compat.ContainerClickCompat.click(mc, menu, sourceMenu,
                    0, dev.ruokong.bannercraft.compat.ContainerClickCompat.Kind.PICKUP);
            if (BannercraftConfig.debug()) {
                LitematicaBannerCraft.LOGGER.info(
                        "[织补][preload] 二改最后匹配槽预置 slot={} <- slot={} 设计={}",
                        target + 1, source + 1, design.describe());
            }
            return true;
        }
        return false;
    }

    private static boolean moveOneBanner(Minecraft mc, Inventory inventory,
                                         List<Integer> targets, int selected) {
        List<BannerDesign> required = requiredDesigns();
        if (required.isEmpty()) {
            return false;
        }

        // 快捷栏里已经存在的正确设计，不重复搬
        Set<BannerDesign> inHotbar = new LinkedHashSet<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem) {
                inHotbar.add(BannerDesign.ofItem(stack));
            }
        }

        // 主背包里有的正确设计，按“缺旗设计顺序”优先
        Map<BannerDesign, Integer> sourceSlots = new LinkedHashMap<>();
        for (int i = 9; i < Math.min(36, inventory.getContainerSize()); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BannerItem) {
                BannerDesign design = BannerDesign.ofItem(stack);
                if (required.contains(design)) {
                    sourceSlots.putIfAbsent(design, i);
                }
            }
        }
        if (sourceSlots.isEmpty()) {
            return false;
        }

        boolean onlyEmpty = BannercraftConfig.PRELOAD_ONLY_EMPTY.getBooleanValue();
        for (int target : targets) {
            if (target == selected) {
                continue;
            }
            ItemStack targetStack = inventory.getItem(target);
            if (!targetStack.isEmpty()) {
                if (onlyEmpty) {
                    continue;
                }
                // 允许替换快捷栏里的“旗帜”，但绝不替换工具/装备/其他物品
                if (!(targetStack.getItem() instanceof BannerItem)
                        || targetStack.isDamageableItem()) {
                    continue;
                }
            }

            BannerDesign chosen = null;
            int source = -1;
            for (Map.Entry<BannerDesign, Integer> entry : sourceSlots.entrySet()) {
                // 这个设计已经在快捷栏正确存在，或者目标槽已经是它，跳过
                if (inHotbar.contains(entry.getKey())) {
                    continue;
                }
                chosen = entry.getKey();
                source = entry.getValue();
                break;
            }
            if (chosen == null) {
                return false;
            }

            InventoryMenu menu = mc.player.inventoryMenu;
            int sourceMenu = findMenuSlot(menu, inventory, source);
            if (sourceMenu < 0) {
                continue;
            }
            ContainerClickCompat.click(mc, menu, sourceMenu, target, ContainerClickCompat.Kind.SWAP);
            if (BannercraftConfig.debug()) {
                LitematicaBannerCraft.LOGGER.info(
                        "[织补][preload] 预置旗帜到快捷栏 slot={} <- 主背包 slot={} 设计={}",
                        target + 1, source + 1, chosen.describe());
            }
            return true;
        }
        return false;
    }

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

    private static List<BannerDesign> requiredDesigns() {
        Map<BannerDesign, Integer> counts = new LinkedHashMap<>();
        for (SchematicBannerScanner.Requirement requirement :
                BannercraftState.get().requirements()) {
            BannerDesign design = requirement.design();
            if (design == null || design.layers().isEmpty() || !design.isLoomCraftable()) {
                continue;
            }
            counts.merge(design, 1, Integer::sum);
        }
        return new ArrayList<>(counts.keySet());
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

    /** 配置是 1-9 的快捷栏槽位，内部转 0-8。 */
    private static List<Integer> parseSlots(String raw) {
        List<Integer> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String part : raw.split(",")) {
            try {
                int slot = Integer.parseInt(part.trim()) - 1;
                if (slot >= 0 && slot < 9 && !out.contains(slot)) {
                    out.add(slot);
                }
            } catch (NumberFormatException ignored) {
                // 忽略非法项
            }
        }
        return out;
    }
}
