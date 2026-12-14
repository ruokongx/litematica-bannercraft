package dev.ruokong.bannercraft.core;

import dev.ruokong.bannercraft.config.BannercraftConfig;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M2 差量计算器：投影需求 vs 世界已放置 vs 背包已合成 vs 库存 → 缺旗清单 + 合成材料清单。
 *
 * <p>口径：</p>
 * <ul>
 *   <li>已放：世界里该格旗帜与投影目标逐层全同</li>
 *   <li>已合成：背包里已有同款成品旗（尚未放置），会从「缺」和「材料需求」里抵扣</li>
 *   <li>缺：既没放、背包里也没有的，才计入缺旗与材料合成需求</li>
 *   <li>未核验：所在区块未加载，无法判断</li>
 * </ul>
 */
public final class BannerDiffCalculator {

    public record DesignCount(BannerDesign design, int count) {
    }

    /** 一条合成材料：名称、物品原型、需求总数、库存可用、还缺多少。 */
    public record MaterialLine(String name, ItemStack stack, int total, int available, int missing) {
    }

    public record Result(int requiredTotal, int placed, int missing, int crafted, int unverified, int invalid,
                         List<DesignCount> missingDesigns, List<DesignCount> invalidDesigns,
                         List<MaterialLine> materials, long timestamp) {
        public static final Result EMPTY = new Result(0, 0, 0, 0, 0, 0,
                List.of(), List.of(), List.of(), 0L);

        public boolean isEmpty() {
            return requiredTotal == 0;
        }
    }

    private BannerDiffCalculator() {
    }

    public static Result compute(List<SchematicBannerScanner.Requirement> requirements,
                                 ClientLevel world, Player player) {
        return compute(requirements, world, player, null, false);
    }

    public static Result compute(List<SchematicBannerScanner.Requirement> requirements,
                                 ClientLevel world, Player player,
                                 org.slf4j.Logger logger, boolean debug) {
        if (requirements == null || requirements.isEmpty()) {
            return Result.EMPTY;
        }

        Map<BannerDesign, Integer> missing = new LinkedHashMap<>();
        Map<BannerDesign, Integer> invalid = new LinkedHashMap<>();
        int placed = 0;
        int unverified = 0;
        int invalidCount = 0;
        int logged = 0;

        for (SchematicBannerScanner.Requirement requirement : requirements) {
            BannerDesign design = requirement.design();
            if (world == null) {
                unverified++;
                continue;
            }
            BlockPos pos = new BlockPos(requirement.x(), requirement.y(), requirement.z());
            if (!world.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                unverified++;
                continue;
            }

            BlockState state = world.getBlockState(pos);
            BannerDesign actual = null;
            boolean satisfied = false;
            if (state.getBlock() instanceof AbstractBannerBlock
                    && world.getBlockEntity(pos) instanceof BannerBlockEntity bannerBlockEntity) {
                actual = BannerDesign.ofBlockEntity(state, bannerBlockEntity);
                satisfied = design.equals(actual);
            }

            if (debug && logger != null && logged < 20) {
                logged++;
                logger.info("[织补][debug] {} 目标={} 实际={} 命中={}",
                        pos.toShortString(), design, actual, satisfied);
            }

            if (satisfied) {
                placed++;
                continue;
            }
            if (!design.isLoomCraftable()) {
                invalidCount++;
                invalid.merge(design, 1, Integer::sum);
                continue;
            }
            missing.merge(design, 1, Integer::sum);
        }

        // 背包里已经合成好的同款旗：抵扣「缺」与材料需求
        Map<BannerDesign, Integer> inInventory = countInventoryDesigns(player);
        int crafted = 0;
        Map<BannerDesign, Integer> stillMissing = new LinkedHashMap<>();
        for (Map.Entry<BannerDesign, Integer> entry : missing.entrySet()) {
            BannerDesign design = entry.getKey();
            int count = entry.getValue();
            int covered = Math.min(inInventory.getOrDefault(design, 0), count);
            crafted += covered;
            int left = count - covered;
            if (left > 0) {
                stillMissing.merge(design, left, Integer::sum);
            }
        }
        int missingCount = 0;
        for (int value : stillMissing.values()) {
            missingCount += value;
        }

        return new Result(requirements.size(), placed, missingCount, crafted, unverified, invalidCount,
                toDesignCounts(stillMissing), toDesignCounts(invalid), buildMaterials(stillMissing, player),
                System.currentTimeMillis());
    }

    private static Map<BannerDesign, Integer> countInventoryDesigns(Player player) {
        Map<BannerDesign, Integer> result = new LinkedHashMap<>();
        if (player == null) {
            return result;
        }
        var inventory = player.getInventory();
        boolean countShulkers = BannercraftConfig.COUNT_SHULKER_BANNERS.getBooleanValue();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.getItem() instanceof BannerItem) {
                result.merge(BannerDesign.ofItem(stack), stack.getCount(), Integer::sum);
            } else if (countShulkers) {
                // 潜影盒里的旗帜（可选）：按容器组件展开一层
                ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
                if (contents != null) {
                    dev.ruokong.bannercraft.compat.ItemContainerContentsCompat.nonEmptyItems(contents).forEach(inner -> {
                        if (!inner.isEmpty() && inner.getItem() instanceof BannerItem) {
                            result.merge(BannerDesign.ofItem(inner), inner.getCount(), Integer::sum);
                        }
                    });
                }
            }
        }
        return result;
    }

    private static List<DesignCount> toDesignCounts(Map<BannerDesign, Integer> map) {
        List<DesignCount> out = new ArrayList<>(map.size());
        for (Map.Entry<BannerDesign, Integer> entry : map.entrySet()) {
            out.add(new DesignCount(entry.getKey(), entry.getValue()));
        }
        return out;
    }

    private static List<MaterialLine> buildMaterials(Map<BannerDesign, Integer> missing, Player player) {
        if (missing.isEmpty()) {
            return List.of();
        }

        Map<Item, Integer> totals = new LinkedHashMap<>();
        Map<Item, String> names = new LinkedHashMap<>();

        for (Map.Entry<BannerDesign, Integer> entry : missing.entrySet()) {
            BannerDesign design = entry.getKey();
            int count = entry.getValue();

            Item blankBanner = dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor());
            add(totals, names, blankBanner,
                    fi.dy.masa.malilib.util.StringUtils.translate("litematica_bannercraft.material.blank_banner",
                            BannerNames.color(design.baseColor())), count);

            for (BannerLayer layer : design.layers()) {
                Item dye = dev.ruokong.bannercraft.compat.ItemColorCompat.dye(layer.color());
                add(totals, names, dye,
                        fi.dy.masa.malilib.util.StringUtils.translate("litematica_bannercraft.material.dye",
                                BannerNames.color(layer.color())), count);

                Item patternItem = BannerPatternIndex.itemFor(layer.patternId());
                if (patternItem != null) {
                    addReusable(totals, names, patternItem,
                            fi.dy.masa.malilib.util.StringUtils.translate(
                                    "litematica_bannercraft.material.pattern_item",
                                    BannerNames.pattern(layer.patternId())), 1);
                }
            }
        }

        List<Item> order = new ArrayList<>(totals.keySet());
        List<MaterialListEntry> entries = new ArrayList<>(order.size());
        for (Item item : order) {
            int total = totals.get(item);
            entries.add(new MaterialListEntry(new ItemStack(item), total, 0, 0, 0));
        }

        if (player != null) {
            try {
                MaterialListUtils.updateAvailableCounts(entries, player);
            } catch (Throwable ignored) {
                // 库存统计失败不阻断缺旗计算
            }
        }

        List<MaterialLine> out = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            MaterialListEntry entry = entries.get(i);
            int total = entry.getCountTotal();
            int available = entry.getCountAvailable();
            Item item = order.get(i);
            String name = names.getOrDefault(item, "?");
            ItemStack displayStack = entry.getStack();
            // 1.21.1 的图案物品显示名统一是「Banner Pattern」，
            // 只给展示用 stack 加具体图案名，避免影响可用数量统计的组件比较。
            if (BannerPatternIndex.patternForItem(item) != null && !"?".equals(name)) {
                displayStack = displayStack.copy();
                displayStack.set(DataComponents.CUSTOM_NAME,
                        net.minecraft.network.chat.Component.literal(name));
            }
            out.add(new MaterialLine(name, displayStack, total, available, Math.max(0, total - available)));
        }
        return out;
    }

    private static void add(Map<Item, Integer> totals, Map<Item, String> names,
                            Item item, String name, int count) {
        totals.merge(item, count, Integer::sum);
        names.putIfAbsent(item, name);
    }
    /** 可重复使用、不会被消耗的材料（如旗帜图案物品）：同一种物品只算 1 个。 */
    private static void addReusable(Map<Item, Integer> totals, Map<Item, String> names,
                                    Item item, String name, int count) {
        totals.merge(item, count, Integer::max);
        names.putIfAbsent(item, name);
    }

}
