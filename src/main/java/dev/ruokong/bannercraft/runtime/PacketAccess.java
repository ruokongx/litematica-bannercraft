package dev.ruokong.bannercraft.runtime;

import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

/** 1.21.11：ServerboundUseItemOnPacket 直接提供 getHand/getHitResult/getSequence。 */
public final class PacketAccess {
    private PacketAccess() {
    }

    public static InteractionHand hand(ServerboundUseItemOnPacket packet) {
        return packet == null ? InteractionHand.MAIN_HAND : packet.getHand();
    }

    public static BlockHitResult hitResult(ServerboundUseItemOnPacket packet) {
        return packet == null ? null : packet.getHitResult();
    }

    public static int sequence(ServerboundUseItemOnPacket packet) {
        return packet == null ? 0 : packet.getSequence();
    }
}