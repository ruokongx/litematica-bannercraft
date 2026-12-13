package dev.ruokong.bannercraft.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.lang.reflect.Method;

/**
 * 跨版本容器点击兼容：
 * <ul>
 *   <li>26.x：{@code ContainerInput} + {@code MultiPlayerGameMode.handleContainerInput(...)}</li>
 *   <li>1.21.x：{@code ClickType} + {@code MultiPlayerGameMode.handleInventoryMouseClick(...)}</li>
 * </ul>
 * 枚举与目标方法全部反射调用，避免版本差异进入编译期。
 */
public final class ContainerClickCompat {
    private ContainerClickCompat() {
    }

    public enum Kind {
        PICKUP,
        QUICK_MOVE,
        SWAP
    }

    private static volatile Class<?> inputEnumType;

    public static void click(Minecraft mc, AbstractContainerMenu menu, int slot, int button, Kind kind) {
        if (mc == null || mc.gameMode == null || mc.player == null || menu == null || slot < 0) {
            return;
        }
        try {
            Class<?> enumType = inputEnumType();
            Object constant = Enum.valueOf(enumType.asSubclass(Enum.class), kind.name());
            Player player = mc.player;
            for (String name : new String[]{"handleContainerInput", "handleInventoryMouseClick"}) {
                try {
                    Method method = mc.gameMode.getClass().getMethod(name,
                            int.class, int.class, int.class, enumType, Player.class);
                    method.invoke(mc.gameMode, menu.containerId, slot, button, constant, player);
                    return;
                } catch (NoSuchMethodException ignored) {
                    // 尝试下一个方法名
                }
            }
        } catch (Throwable ignored) {
            // 容器点击失败不应中断合成流程
        }
    }

    private static Class<?> inputEnumType() throws ClassNotFoundException {
        Class<?> type = inputEnumType;
        if (type == null) {
            try {
                type = Class.forName("net.minecraft.world.inventory.ContainerInput");
            } catch (ClassNotFoundException ignored) {
                type = Class.forName("net.minecraft.world.inventory.ClickType");
            }
            inputEnumType = type;
        }
        return type;
    }
}
