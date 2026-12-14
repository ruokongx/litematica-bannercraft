package dev.ruokong.bannercraft.runtime;

import com.google.common.collect.ImmutableList;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.MaterialLine;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 把织补旗所需的材料（染料 / 图案物品）并入投影自己的材料列表。
 *
 * <p>关键设计：<b>跟投影自身的刷新逻辑配合</b>，不再在每次读取时重建列表。</p>
 * <ul>
 *   <li>条目真正插入投影的 {@code materialListAll}（真实列表结构），随后投影自己的 HUD 逻辑
 *       每 2 秒会做一次 {@code updateAvailableCounts}（更新「已有」数量）并重建「缺失」子列表排序；</li>
 *   <li>只有当本模组的材料需求真正变化（扫描出的缺口签名变了）、或投影重建了列表
 *       （打开材料列表 / 点刷新）时，才改动一次列表结构；</li>
 *   <li>关闭「材料列表显示织补材料」时，会把之前插入的行移除。</li>
 * </ul>
 */
public final class BannercraftMaterialList {
    private static String lastSignature = "";
    private static Set<Item> lastInsertedItems = Set.of();

    private BannercraftMaterialList() {
    }

    /**
     * 总开关切换后立即让当前投影材料列表重算一次（移除/恢复织补追加行）。
     * 用反射访问 Litematica 的 DataManager，避免给不同 Litematica 版本增加编译依赖。
     */
    public static void refreshIfPresent() {
        try {
            Class<?> dataManager = Class.forName("fi.dy.masa.litematica.data.DataManager");
            Object list = dataManager.getMethod("getMaterialList").invoke(null);
            if (list == null) {
                return;
            }
            list.getClass().getMethod("getMaterialsAll").invoke(list);
            list.getClass().getMethod("refreshPreFilteredList").invoke(list);
            list.getClass().getMethod("updateCounts").invoke(list);
        } catch (Throwable ignored) {
            // 材料列表未打开/版本 API 不同：下次打开时也会自动按开关状态重算
        }
    }

    /** 需要追加的材料行（没有需求时返回空列表；总关闭时同样为空并会移除旧行）。 */
    public static List<MaterialListEntry> extraEntries() {
        if (!BannercraftConfig.enabled() || !BannercraftConfig.ADD_MATERIALS_TO_LIST.getBooleanValue()) {
            return List.of();
        }
        var diff = BannercraftState.get().diff();
        if (diff == null || diff.materials().isEmpty()) {
            return List.of();
        }
        List<MaterialListEntry> out = new ArrayList<>();
        for (MaterialLine line : diff.materials()) {
            ItemStack stack = line.stack();
            if (stack == null || stack.isEmpty() || stack.getItem() instanceof BannerItem) {
                continue; // 空白旗在投影材料列表里已作为方块存在
            }
            int total = Math.max(1, line.total());
            int missing = Math.max(0, line.missing());
            int available = Math.max(0, total - missing);
            out.add(new MaterialListEntry(stack.copy(), total, missing, 0, available));
        }
        return out;
    }

    /**
     * 按需把织补材料并入投影的「全部材料」列表。
     * 返回同一个实例表示不需要改动（这是常态，HUD 每帧都会调用）。
     */
    public static synchronized ImmutableList<MaterialListEntry> mergeIntoAll(ImmutableList<MaterialListEntry> current) {
        if (current == null) {
            return ImmutableList.of();
        }
        boolean enabled = BannercraftConfig.enabled()
                && BannercraftConfig.ADD_MATERIALS_TO_LIST.getBooleanValue();
        List<MaterialListEntry> extras = enabled ? extraEntries() : List.of();
        String signature = signatureOf(extras);
        Set<Item> items = itemsOf(extras);
        boolean samePlan = signature.equals(lastSignature) && items.equals(lastInsertedItems);
        boolean present;
        if (extras.isEmpty()) {
            present = lastInsertedItems.isEmpty() || !containsAny(current, lastInsertedItems);
        } else {
            present = containsAll(current, items);
        }
        if (samePlan && present) {
            return current; // 已经是目标状态，不动列表结构
        }

        // 先摘掉上一次由本模组插入的行，再追加新的（不会动投影自己的行）
        List<MaterialListEntry> merged = new ArrayList<>(current.size() + extras.size());
        for (MaterialListEntry entry : current) {
            if (!lastInsertedItems.contains(entry.getStack().getItem())) {
                merged.add(entry);
            }
        }
        merged.addAll(extras);
        lastSignature = signature;
        lastInsertedItems = items;
        return ImmutableList.copyOf(merged);
    }

    private static String signatureOf(List<MaterialListEntry> entries) {
        StringBuilder builder = new StringBuilder();
        for (MaterialListEntry entry : entries) {
            builder.append(entry.getStack().getItem())
                    .append(':').append(entry.getCountTotal())
                    .append('/').append(entry.getCountMissing())
                    .append(';');
        }
        return builder.toString();
    }

    private static Set<Item> itemsOf(List<MaterialListEntry> entries) {
        Set<Item> items = new LinkedHashSet<>();
        for (MaterialListEntry entry : entries) {
            items.add(entry.getStack().getItem());
        }
        return items;
    }

    private static boolean containsAll(ImmutableList<MaterialListEntry> current, Set<Item> items) {
        for (Item item : items) {
            if (!containsItem(current, item)) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsAny(ImmutableList<MaterialListEntry> current, Set<Item> items) {
        for (Item item : items) {
            if (containsItem(current, item)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsItem(ImmutableList<MaterialListEntry> current, Item item) {
        for (MaterialListEntry entry : current) {
            if (entry.getStack().getItem() == item) {
                return true;
            }
        }
        return false;
    }
}
