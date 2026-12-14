package dev.ruokong.bannercraft.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

/** 记录 Litematica Easy Place 当前瞄准的投影方块位置，供 1-arg MaterialCache 注入使用。 */
public final class EasyPlaceTargetTracker {
    private static volatile BlockPos target;

    private EasyPlaceTargetTracker() {
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) {
            target = null;
            return;
        }
        try {
            BlockHitResult hit = fi.dy.masa.litematica.util.RayTraceUtils
                    .traceToSchematicWorld(mc.player, 10.0, true, true);
            target = hit == null ? null : hit.getBlockPos().immutable();
        } catch (Throwable ignored) {
            target = null;
        }
    }

    public static BlockPos get() {
        return target;
    }
}