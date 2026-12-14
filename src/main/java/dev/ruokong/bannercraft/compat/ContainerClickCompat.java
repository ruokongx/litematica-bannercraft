package dev.ruokong.bannercraft.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;

/** 1.21.11：ClickType + MultiPlayerGameMode.handleInventoryMouseClick。 */
public final class ContainerClickCompat {
    private ContainerClickCompat() {
    }

    public enum Kind {
        PICKUP,
        QUICK_MOVE,
        SWAP
    }

    public static void click(Minecraft mc, AbstractContainerMenu menu, int slot, int button, Kind kind) {
        if (mc == null || mc.gameMode == null || mc.player == null || menu == null || slot < 0) {
            return;
        }
        ClickType type = switch (kind) {
            case PICKUP -> ClickType.PICKUP;
            case QUICK_MOVE -> ClickType.QUICK_MOVE;
            case SWAP -> ClickType.SWAP;
        };
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
    }
}