package dev.ruokong.bannercraft.runtime;

import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

import java.lang.reflect.Method;

/**
 * 跨版本读取 {@link ServerboundUseItemOnPacket} 的字段：
 * 26.2 是普通类（getHand / getHitResult），26.3 是 record（hand / hitResult）。
 */
public final class PacketAccess {
    private PacketAccess() {
    }

    public static InteractionHand hand(ServerboundUseItemOnPacket packet) {
        Object value = invoke(packet, "hand", "getHand");
        return value instanceof InteractionHand hand ? hand : InteractionHand.MAIN_HAND;
    }

    public static BlockHitResult hitResult(ServerboundUseItemOnPacket packet) {
        Object value = invoke(packet, "hitResult", "getHitResult");
        return value instanceof BlockHitResult hit ? hit : null;
    }

    public static int sequence(ServerboundUseItemOnPacket packet) {
        Object value = invoke(packet, "sequence", "getSequence");
        return value instanceof Integer sequence ? sequence : 0;
    }

    private static Object invoke(Object target, String... names) {
        if (target == null) {
            return null;
        }
        for (String name : names) {
            try {
                Method method = target.getClass().getMethod(name);
                return method.invoke(target);
            } catch (Throwable ignored) {
                // 尝试下一个名字
            }
        }
        return null;
    }
}
