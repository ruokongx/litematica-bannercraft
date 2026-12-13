package dev.ruokong.bannercraft.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * 跨版本按图案 id 查找 {@code Holder<BannerPattern>}：
 * 26.x 用 {@code Identifier} 作为资源键，1.21.x 用 {@code ResourceLocation}。
 */
public final class BannerPatternCompat {
    private BannerPatternCompat() {
    }

    @SuppressWarnings("unchecked")
    public static <T> Object findHolder(Level level, String rawPatternId) {
        if (level == null) {
            return null;
        }
        try {
            Object registry = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            Object location = resourceLocation(rawPatternId);
            for (Method method : registry.getClass().getMethods()) {
                if (!"get".equals(method.getName()) || method.getParameterCount() != 1) {
                    continue;
                }
                Class<?> param = method.getParameterTypes()[0];
                if (!param.isInstance(location)) {
                    continue;
                }
                Object result = method.invoke(registry, location);
                if (result instanceof Optional<?> optional) {
                    return optional.orElse(null);
                }
                if (result != null) {
                    return result;
                }
            }
        } catch (Throwable ignored) {
            // 找不到就退回原版逻辑
        }
        return null;
    }

    private static Object resourceLocation(String path) throws Exception {
        Class<?> type = null;
        for (String name : new String[]{"net.minecraft.resources.Identifier",
                "net.minecraft.resources.ResourceLocation"}) {
            try {
                type = Class.forName(name);
                break;
            } catch (ClassNotFoundException ignored) {
                // 试下一个类名
            }
        }
        if (type == null) {
            throw new ClassNotFoundException("resource location");
        }
        Method method = type.getMethod("withDefaultNamespace", String.class);
        return method.invoke(null, path);
    }
}
