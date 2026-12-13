package dev.ruokong.bannercraft.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * 跨版本按图案 id 查找 {@code Holder<BannerPattern>}：
 * <ul>
 *   <li>26.x：{@code Registry} 可直接按 {@code Identifier} 查找；</li>
 *   <li>1.21.x：{@code HolderLookup.RegistryLookup} 需要先用 {@code ResourceKey.create(...)}
 *       生成 {@code ResourceKey}，且 {@code ResourceLocation} 是资源键类型。</li>
 * </ul>
 * 全部反射调用，避免版本类型进入编译期。
 */
public final class BannerPatternCompat {
    private BannerPatternCompat() {
    }

    public static Object findHolder(Level level, String rawPatternId) {
        if (level == null) {
            return null;
        }
        try {
            Object registry = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            Object location = resourceLocation(rawPatternId);
            // 26.x：直接按资源位置查找
            Object holder = get(registry, location);
            if (holder != null) {
                return holder;
            }
            // 1.21.x：HolderLookup 只接受 ResourceKey
            Object key = resourceKey(Registries.BANNER_PATTERN, location);
            if (key != null) {
                return get(registry, key);
            }
        } catch (Throwable ignored) {
            // 找不到就退回原版逻辑
        }
        return null;
    }

    private static Object get(Object registry, Object lookupKey) {
        if (registry == null || lookupKey == null) {
            return null;
        }
        for (Method method : registry.getClass().getMethods()) {
            if (!"get".equals(method.getName()) || method.getParameterCount() != 1) {
                continue;
            }
            Class<?> param = method.getParameterTypes()[0];
            if (!param.isInstance(lookupKey)) {
                continue;
            }
            try {
                Object result = method.invoke(registry, lookupKey);
                if (result instanceof Optional<?> optional) {
                    Object value = optional.orElse(null);
                    if (value != null) {
                        return value;
                    }
                } else if (result != null) {
                    return result;
                }
            } catch (Throwable ignored) {
                // 试下一个重载
            }
        }
        return null;
    }

    private static Object resourceKey(Object registryKey, Object location) throws Exception {
        Class<?> keyClass = Class.forName("net.minecraft.resources.ResourceKey");
        for (Method method : keyClass.getMethods()) {
            if (!"create".equals(method.getName()) || method.getParameterCount() != 2) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (!params[0].isInstance(registryKey) || !params[1].isInstance(location)) {
                continue;
            }
            return method.invoke(null, registryKey, location);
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
