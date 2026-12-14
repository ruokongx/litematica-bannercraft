package dev.ruokong.bannercraft.mixin;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.placement.BannercraftPlacementGuard;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * M4 第一道闸门（useItemOn）：
 * <ul>
 *   <li>投影旗格放错旗 → 自动换手协助 / 拦下 / 手动放行</li>
 *   <li>Easy Place 走「只在快捷栏选正确旗」，避免和它的取物逻辑抢物品</li>
 * </ul>
 */
@Mixin(value = MultiPlayerGameMode.class, remap = false)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true, remap = false)
    private void bannercraft$guardBannerPlacement(LocalPlayer player, InteractionHand hand,
                                                  BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (!BannercraftConfig.enabled()
                || !BannercraftConfig.INTERCEPT_ENABLED.getBooleanValue()
                || player == null || hit == null) {
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        if (BannercraftConfig.debug()) {
            BannercraftPlacementGuard.logUseItemOnEntryOnce(held);
        }
        BlockPos target = BannercraftPlacementGuard.resolvePlacementPos(player.level(), hit);
        BannerDesign required = BannercraftPlacementGuard.requiredDesignAt(target);
        boolean automated = BannercraftPlacementGuard.isAutomatedPlacement();
        boolean heldBanner = !held.isEmpty() && held.getItem() instanceof BannerItem;
        if (!heldBanner) {
            if (!automated || required == null) {
                return;
            }
            // 打印机在生存模式下无法把背包物品“pick”到快捷栏，手可能是空的/非旗帜；
            // 这里主动补旗：能换到正确快捷栏槽就放行这次，否则先拦下等待换手完成。
            BannercraftPlacementGuard.Decision assistDecision =
                    BannercraftPlacementGuard.decidePlacement(required, true);
            if (assistDecision == BannercraftPlacementGuard.Decision.ALLOW) {
                BannercraftPlacementGuard.skipNextUsePacketGuard();
                return;
            }
            if (assistDecision == BannercraftPlacementGuard.Decision.CANCEL_PENDING) {
                cir.setReturnValue(InteractionResult.FAIL);
                return;
            }
            boolean firstBlock = BannercraftPlacementGuard.markBlocked(target);
            if (firstBlock && BannercraftConfig.debug()) {
                LitematicaBannerCraft.LOGGER.info("[织补][intercept] 手未持旗，拦下并尝试补旗 target={} 需要={}",
                        target.toShortString(), required.describe());
            }
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        if (BannercraftConfig.debug() && BannercraftPlacementGuard.markDebugAttempt(target)) {
            LitematicaBannerCraft.LOGGER.info("[织补][debug] 旗放置尝试 target={} 需要={} 手持={} 自动={}",
                    target.toShortString(),
                    required == null ? "null" : required.describe(),
                    BannerDesign.ofItem(held).describe(), automated);
        }
        if (!BannercraftPlacementGuard.shouldCancel(target, held)) {
            return;
        }

        // 手动放置放行（「手动放置也拦截」关闭时）
        if (!automated && !BannercraftConfig.INTERCEPT_MANUAL.getBooleanValue()) {
            BannercraftPlacementGuard.skipNextUsePacketGuard();
            return;
        }

        // 按打印机适配策略（可见选项）处理：换手/仅拦截/不干预
        BannercraftPlacementGuard.Decision decision = BannercraftPlacementGuard.decidePlacement(required, automated);
        if (decision == BannercraftPlacementGuard.Decision.ALLOW) {
            BannercraftPlacementGuard.skipNextUsePacketGuard();
            return;
        }
        if (decision == BannercraftPlacementGuard.Decision.CANCEL_PENDING) {
            // 刚发出背包换手，等下一次尝试；不提示、不记录，避免物品栏来回切
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }

        boolean firstBlock = BannercraftPlacementGuard.markBlocked(target);
        String needed = required == null ? "?" : required.describe();
        if (firstBlock && BannercraftConfig.debug()) {
            LitematicaBannerCraft.LOGGER.info("[织补][intercept] 拦下错旗 target={} 需要={} 自动={}",
                    target.toShortString(), needed, automated);
        }
        if (firstBlock && BannercraftConfig.INTERCEPT_NOTIFY.getBooleanValue()) {
            InfoUtils.printActionbarMessage(StringUtils.translate(
                    "litematica_bannercraft.intercept.blocked", needed));
        }
        cir.setReturnValue(InteractionResult.FAIL);
    }
}
