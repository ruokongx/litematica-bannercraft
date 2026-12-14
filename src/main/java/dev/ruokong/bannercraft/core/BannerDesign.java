package dev.ruokong.bannercraft.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 一面旗帜的完整设计：底色 + 自底向上的图案层序。
 *
 * <p>「匹配」= 底色相同且层序逐层全同（顺序敏感）。这是全项目唯一的旗面比较口径。</p>
 */
public record BannerDesign(DyeColor baseColor, List<BannerLayer> layers) {
    /** 生存织布机最多 6 层。 */
    public static final int MAX_LOOM_LAYERS = 6;

    public BannerDesign {
        if (baseColor == null) {
            baseColor = DyeColor.WHITE;
        }
        layers = List.copyOf(layers);
    }

    public static DyeColor baseColorOf(BlockState state) {
        if (state != null && state.getBlock() instanceof AbstractBannerBlock bannerBlock) {
            return bannerBlock.getColor();
        }
        return DyeColor.WHITE;
    }

    /**
     * 从投影（litematic 数据）解析：方块状态给底色，方块实体 NBT 给层序。
     *
     * <p>1.21.1 的旧版 Litematica 返回原版 {@code CompoundTag}：
     * 方块实体里图案在 {@code patterns}，少数旧数据在顶层 {@code Patterns}。</p>
     */
    public static BannerDesign of(BlockState state, CompoundTag blockEntityData) {
        DyeColor base = baseColorOf(state);
        List<BannerLayer> layers = new ArrayList<>();
        if (blockEntityData != null) {
            CompoundTag data = blockEntityData;
            CompoundTag components = blockEntityData.getCompound("components");
            if (components != null && components.size() > 0) {
                data = components;
            }
            String patternsKey = data.contains("patterns") ? "patterns"
                    : (data.contains("Patterns") ? "Patterns" : null);
            if (patternsKey != null) {
                ListTag list = data.getList(patternsKey, 10);
                int size = list.size();
                for (int i = 0; i < size; i++) {
                    if (!(list.get(i) instanceof CompoundTag entry)) {
                        continue;
                    }
                    if (entry.contains("Pattern")) {
                        // 旧版（≤1.20.4）格式：Pattern 短码 + Color 数字 id，无法无损还原
                        layers.add(new BannerLayer(BannerLayer.LEGACY_UNKNOWN, DyeColor.WHITE));
                    } else {
                        String pattern = entry.getString("pattern");
                        String colorName = entry.getString("color");
                        layers.add(new BannerLayer(pattern, DyeColor.byName(colorName, DyeColor.WHITE)));
                    }
                }
            } else if (data.contains("Pattern") || data.contains("Base")) {
                layers.add(new BannerLayer(BannerLayer.LEGACY_UNKNOWN, DyeColor.WHITE));
            }
        }
        return new BannerDesign(base, layers);
    }

    /** 从背包/物品形态解析（物品组件 banner_patterns），也用于 M2/M3 的成品匹配。 */
    public static BannerDesign ofItem(ItemStack stack) {
        DyeColor base = DyeColor.WHITE;
        if (stack != null && stack.getItem() instanceof BannerItem bannerItem) {
            base = bannerItem.getColor();
        }
        List<BannerLayer> layers = new ArrayList<>();
        if (stack != null) {
            BannerPatternLayers patterns = stack.get(DataComponents.BANNER_PATTERNS);
            if (patterns != null) {
                for (BannerPatternLayers.Layer layer : patterns.layers()) {
                    String id = layer.pattern().unwrapKey()
                            .map(key -> key.location().getPath())
                            .orElse("");
                    layers.add(new BannerLayer(id, layer.color()));
                }
            }
        }
        return new BannerDesign(base, layers);
    }

    /** 从已放置的旗帜方块实体解析。 */
    public static BannerDesign ofBlockEntity(BlockState state, BannerBlockEntity blockEntity) {
        DyeColor base = blockEntity.getBaseColor();
        if (base == null) {
            base = baseColorOf(state);
        }
        List<BannerLayer> layers = new ArrayList<>();
        BannerPatternLayers patterns = blockEntity.getPatterns();
        if (patterns != null) {
            for (BannerPatternLayers.Layer layer : patterns.layers()) {
                String id = layer.pattern().unwrapKey()
                        .map(key -> key.location().getPath())
                        .orElse("");
                layers.add(new BannerLayer(id, layer.color()));
            }
        }
        return new BannerDesign(base, layers);
    }

    public int layerCount() {
        return layers.size();
    }

    /** 能否在生存织布机里织出来：≤6 层，且不含旧格式/未知图案。 */
    public boolean isLoomCraftable() {
        if (layers.size() > MAX_LOOM_LAYERS) {
            return false;
        }
        for (BannerLayer layer : layers) {
            if (!layer.isKnown()) {
                return false;
            }
        }
        return true;
    }

    /** HUD 用短描述，例如：红底 · 白十字 · 绿边框。 */
    public String describe() {
        StringBuilder sb = new StringBuilder(BannerNames.base(baseColor));
        for (BannerLayer layer : layers) {
            sb.append(" · ").append(BannerNames.layer(layer));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "BannerDesign{" + baseColor.getName() + ", " + layers + '}';
    }
}
