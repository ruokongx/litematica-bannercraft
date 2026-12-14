package dev.ruokong.bannercraft.mixin;

import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.core.BannerLayer;
import dev.ruokong.bannercraft.runtime.BannercraftState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Easy Place / 快速放置修复：Litematica 计算「所需建造物品」时只按方块状态取默认物品，
 * 会把旗帜图案（方块实体数据）丢掉，导致它选择同色的任意旗帜（例如空白旗）。
 * 这里对旗帜方块补上图案组件：
 * <ol>
 *   <li>优先从所在 Level（Easy Place 传的是投影世界，带方块实体）读取图案；</li>
 *   <li>方块实体不可用时，退回本模组扫描到的「该格需要什么旗」设计，按图案注册表重建。</li>
 * </ol>
 * 这样 Easy Place 的找物品逻辑能按「完全相同的旗帜」选中正确的那一面。
 */
@Mixin(value = fi.dy.masa.litematica.materials.MaterialCache.class, remap = false)
public abstract class MaterialCacheMixin {
    private static net.minecraft.core.BlockPos lastLoggedOneArgPos;
    @Inject(method = "getRequiredBuildItemForState(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void bannercraft$requiredItemWithBannerPatterns(BlockState state, Level level, BlockPos pos,
                                                            CallbackInfoReturnable<ItemStack> cir) {
        if (!dev.ruokong.bannercraft.config.BannercraftConfig.enabled()) {
            return;
        }
        if (level == null || pos == null || !(state.getBlock() instanceof AbstractBannerBlock)) {
            return;
        }
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return;
        }
        try {
            if (level.getBlockEntity(pos) instanceof BannerBlockEntity banner) {
                ItemStack stack = new ItemStack(item);
                BannerPatternLayers patterns = banner.getPatterns();
                if (patterns != null && !patterns.layers().isEmpty()) {
                    stack.set(DataComponents.BANNER_PATTERNS, patterns);
                    cir.setReturnValue(stack);
                }
                // 单底色旗帜没有图案组件：不要返回“空组件栈”覆盖原版逻辑，
                // 交给 Litematica 自己处理，Easy Place 才能找到普通旗帜。
                return;
            }
            // 投影世界方块实体不可用：用本模组的需求索引重建
            BannerDesign design = BannercraftState.get().requiredDesignAt(pos);
            if (design != null && !design.layers().isEmpty()
                    && state.getBlock().asItem()
                    == dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor())) {
                ItemStack stack = buildStackFromDesign(design, level);
                if (stack != null) {
                    cir.setReturnValue(stack);
                }
            }
        } catch (Throwable ignored) {
            // 读取失败则退回原版逻辑
        }
    }

    @Inject(method = "getRequiredBuildItemForState(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void bannercraft$requiredItemOneArg(BlockState state, CallbackInfoReturnable<ItemStack> cir) {
        if (!dev.ruokong.bannercraft.config.BannercraftConfig.enabled()) {
            return;
        }
        if (levelUnavailable(state)) {
            return;
        }
        net.minecraft.core.BlockPos pos = dev.ruokong.bannercraft.runtime.EasyPlaceTargetTracker.get();
        if (pos == null) {
            return;
        }
        BannerDesign design = BannercraftState.get().requiredDesignAt(pos);
        if (design == null || design.layers().isEmpty()) {
            return;
        }
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // 目标位置可能来自射线缓存偏差；方块底色必须与设计底色一致，避免白底被注入成绿底。
        if (state.getBlock().asItem()
                != dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor())) {
            return;
        }
        ItemStack stack = buildStackFromDesign(design, mc.level);
        if (stack != null) {
            if (dev.ruokong.bannercraft.config.BannercraftConfig.debug()
                    && !pos.equals(lastLoggedOneArgPos)) {
                lastLoggedOneArgPos = pos;
                dev.ruokong.bannercraft.LitematicaBannerCraft.LOGGER.info(
                        "[织补][easyplace] 1-arg MaterialCache 命中 pos={} 设计={}",
                        pos.toShortString(), design.describe());
            }
            cir.setReturnValue(stack);
        }
    }

    private static boolean levelUnavailable(BlockState state) {
        return !(state.getBlock() instanceof AbstractBannerBlock);
    }
    private static ItemStack buildStackFromDesign(BannerDesign design, Level level) {
        try {
            ItemStack stack = new ItemStack(dev.ruokong.bannercraft.compat.ItemColorCompat.banner(design.baseColor()));
            var registry = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            List<BannerPatternLayers.Layer> layers = new ArrayList<>(design.layers().size());
            for (BannerLayer layer : design.layers()) {
                String raw = BannerLayer.normalizePatternId(layer.patternId());
                Object holder = dev.ruokong.bannercraft.compat.BannerPatternCompat.findHolder(level, raw);
                if (holder != null) {
                    @SuppressWarnings("unchecked")
                    Holder<Object> patternHolder = (Holder<Object>) holder;
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    BannerPatternLayers.Layer patternLayer =
                            new BannerPatternLayers.Layer((net.minecraft.core.Holder) patternHolder, layer.color());
                    layers.add(patternLayer);
                }
            }
            if (!layers.isEmpty()) {
                stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(layers));
            }
            return stack;
        } catch (Throwable t) {
            return null;
        }
    }
}
