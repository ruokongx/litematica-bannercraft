package dev.ruokong.bannercraft.mixin;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.placement.BannercraftPlacementGuard;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * M4 第二道闸门（出站包兜底）：Easy Place 协议模式 / 打印机等直接构包的路径。
 * 若第一道闸门已放行（已完成自动换手），本闸门跳过。
 */
@Mixin(value = ClientCommonPacketListenerImpl.class, remap = false)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "send", at = @At("HEAD"), cancellable = true, remap = false)
    private void bannercraft$guardBannerPacket(Packet<?> packet, CallbackInfo ci) {
        if (!BannercraftConfig.enabled()) {
            return;
        }
        if (!(packet instanceof ServerboundUseItemOnPacket placePacket)) {
            return;
        }
        if (BannercraftConfig.debug()) {
            BannercraftPlacementGuard.logPacketEntryOnce();
        }
        // 第一道闸门放行的包（手动放行/已自动换手）不再拦
        if (BannercraftPlacementGuard.consumeSkipUsePacketGuard()) {
            return;
        }
        if (!BannercraftConfig.INTERCEPT_ENABLED.getBooleanValue()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ItemStack held = mc.player.getItemInHand(
                dev.ruokong.bannercraft.runtime.PacketAccess.hand(placePacket));
        var hitResult = dev.ruokong.bannercraft.runtime.PacketAccess.hitResult(placePacket);
        if (hitResult == null) {
            return;
        }
        BlockPos target = BannercraftPlacementGuard.resolvePlacementPos(mc.level, hitResult);
        BannerDesign required = BannercraftPlacementGuard.requiredDesignAt(target);
        boolean automated = BannercraftPlacementGuard.isAutomatedPlacement();
        boolean heldBanner = !held.isEmpty() && held.getItem() instanceof BannerItem;
        if (!heldBanner) {
            if (!automated || required == null) {
                return;
            }
            // 打印机在生存模式下无法把背包物品 pick 到快捷栏，手为空/非旗帜时也主动补旗
            BannercraftPlacementGuard.Decision assistDecision =
                    BannercraftPlacementGuard.decidePlacement(required, true);
            if (assistDecision == BannercraftPlacementGuard.Decision.ALLOW) {
                return;
            }
            if (assistDecision == BannercraftPlacementGuard.Decision.CANCEL_PENDING) {
                ci.cancel();
                return;
            }
            BannercraftPlacementGuard.markBlocked(target);
            ci.cancel();
            return;
        }
        if (!BannercraftPlacementGuard.shouldCancel(target, held)) {
            return;
        }

        if (BannercraftConfig.debug() && BannercraftPlacementGuard.markDebugAttempt(target)) {
            LitematicaBannerCraft.LOGGER.info("[织补][debug] 旗放置包 target={} 需要={} 手持={} 自动={}",
                    target.toShortString(),
                    required == null ? "null" : required.describe(),
                    BannerDesign.ofItem(held).describe(), automated);
        }

        // 通用策略：换手成功（或放行）则放行这个包；刚发出换手则静默拦下这一次
        BannercraftPlacementGuard.Decision decision = BannercraftPlacementGuard.decidePlacement(required,
                automated);
        if (decision == BannercraftPlacementGuard.Decision.ALLOW) {
            return;
        }
        if (decision == BannercraftPlacementGuard.Decision.CANCEL_PENDING) {
            ci.cancel();
            return;
        }

        boolean firstBlock = BannercraftPlacementGuard.markBlocked(target);
        String needed = required == null ? "?" : required.describe();
        if (firstBlock && BannercraftConfig.debug()) {
            LitematicaBannerCraft.LOGGER.info("[织补][intercept] 拦下错旗包 target={} 需要={}",
                    target.toShortString(), needed);
        }
        if (firstBlock && BannercraftConfig.INTERCEPT_NOTIFY.getBooleanValue()) {
            InfoUtils.printActionbarMessage(StringUtils.translate(
                    "litematica_bannercraft.intercept.blocked", needed));
        }
        ci.cancel();
    }
}
