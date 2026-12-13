package dev.ruokong.bannercraft.compat;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * 跨版本 NBT/数据容器的只读访问：
 * 26.x 的 Litematica 使用 MaLiLib 的 {@code CompoundData/ListData}，
 * 1.21.x 的旧版 Litematica 使用原版 {@code CompoundTag/ListTag}。
 * 两者方法名不同，这里全部用反射调用。
 */
public final class NbtCompat {
    private NbtCompat() {
    }

    public static boolean contains(Object tag, String key) {
        if (tag == null || key == null) {
            return false;
        }
        for (String name : new String[]{"containsLenient", "contains"}) {
            Object value = invoke(tag, name, String.class, key);
            if (value instanceof Boolean b && b) {
                return true;
            }
        }
        return false;
    }

    public static Object getCompound(Object tag, String key) {
        if (tag == null) {
            return null;
        }
        return invoke(tag, "getCompound", String.class, key);
    }

    public static Object getList(Object tag, String key) {
        if (tag == null) {
            return null;
        }
        Object list = invoke(tag, "getList", String.class, key);
        if (list != null) {
            return list;
        }
        // 1.21.x 的 CompoundTag 只有 getList(String, int)；10 = CompoundTag 元素类型
        return invoke(tag, "getList", String.class, key, int.class, 10);
    }

    public static int size(Object list) {
        if (list == null) {
            return 0;
        }
        Object value = invoke(list, "size");
        return value instanceof Integer i ? i : 0;
    }

    public static Object element(Object list, int index) {
        if (list == null) {
            return null;
        }
        return invoke(list, "get", int.class, index);
    }

    public static String getString(Object tag, String key) {
        if (tag == null || key == null) {
            return "";
        }
        Object value = invoke(tag, "getStringOrDefault", String.class, key, String.class, "");
        if (value instanceof String s) {
            return s;
        }
        value = invoke(tag, "getString", String.class, key);
        return value instanceof String s ? s : "";
    }

    public static Optional<Object> getOptional(Object tag, String key) {
        Object value = invoke(tag, "get", String.class, key);
        return value instanceof Optional<?> optional ? optional.map(o -> (Object) o) : Optional.empty();
    }

    private static Object invoke(Object target, String name, Class<?>... parameterTypes) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name, parameterTypes);
            method.setAccessible(true);
            return method.invoke(target, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invoke(Object target, String name, Class<?> type, Object arg) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name, type);
            return method.invoke(target, arg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invoke(Object target, String name, Class<?> type1, Object arg1,
                                 Class<?> type2, Object arg2) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name, type1, type2);
            return method.invoke(target, arg1, arg2);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
