package dev.ruokong.bannercraft.compat;

import fi.dy.masa.litematica.schematic.LitematicaSchematic;

import java.lang.reflect.Method;
import java.nio.file.Path;

/**
 * 跨版本从文件加载 litematic：
 * 26.x 为 {@code createFromFile(Path, String)}，1.21.x 为 {@code createFromFile(File, String)}。
 */
public final class LitematicaSchematicCompat {
    private LitematicaSchematicCompat() {
    }

    public static LitematicaSchematic createFromFile(Path dir, String fileName) {
        Object[] candidates = new Object[]{dir, dir != null ? dir.toFile() : null};
        for (Object candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            try {
                Method method = LitematicaSchematic.class.getMethod("createFromFile",
                        candidate.getClass(), String.class);
                Object result = method.invoke(null, candidate, fileName);
                if (result instanceof LitematicaSchematic schematic) {
                    return schematic;
                }
            } catch (Throwable ignored) {
                // 试另一种参数类型
            }
        }
        return null;
    }
}
