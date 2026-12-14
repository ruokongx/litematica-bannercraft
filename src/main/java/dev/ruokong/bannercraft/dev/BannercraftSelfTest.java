package dev.ruokong.bannercraft.dev;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import dev.ruokong.bannercraft.core.BannerDesign;
import dev.ruokong.bannercraft.core.BannerDiffCalculator.Result;
import dev.ruokong.bannercraft.core.BannerLayer;
import dev.ruokong.bannercraft.core.SchematicBannerScanner;
import dev.ruokong.bannercraft.runtime.BannercraftState;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 开发期自检工具（仅当 JVM 设置了 {@code -Dbannercraft.selftest=<schematic 路径>} 时运行一次）。
 *
 * <ol>
 *   <li>校验配置菜单 mixin 是否成功注入 Litematica 的 GuiConfigs</li>
 *   <li>加载指定 .litematic，用<b>服务端命令</b>（setblock，权威写入）在玩家附近铺出来</li>
 *   <li>加入 Litematica 的 placement 列表 → 等 40 tick → 打印扫描/差量/HUD 结果</li>
 *   <li>默认移除测试 placement（{@code -Dbannercraft.selftest.keep=true} 可保留以便截图看 HUD）</li>
 * </ol>
 *
 * 用于自动化回归验证 M1（坐标变换/图案解析）与 M2（世界已放置识别）。
 * 生产运行不受影响（未设置属性时不会走到这里）。
 */
public final class BannercraftSelfTest {
    private static final String PROP = "bannercraft.selftest";
    private static final String PROP_KEEP = "bannercraft.selftest.keep";
    private static int state = 0; // 0=未开始 1=已布置等待 2=已完成
    private static int waitTicks = 0;
    private static SchematicPlacement placement;
    private static String schematicPath;

    private BannercraftSelfTest() {
    }

    public static void tick(Minecraft mc) {
        if (state == 2 || !isEnabled()) {
            return;
        }
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (state == 0) {
            state = 1;
            try {
                setup(mc);
            } catch (Throwable t) {
                LitematicaBannerCraft.LOGGER.error("[织补][selftest] 布置失败", t);
                state = 2;
            }
            return;
        }
        if (++waitTicks < 40) {
            return;
        }
        finish(mc);
        state = 2;
    }

    private static boolean isEnabled() {
        String prop = System.getProperty(PROP);
        return prop != null && !prop.isBlank();
    }

    private static void setup(Minecraft mc) {
        schematicPath = System.getProperty(PROP);
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 开始，投影文件: {}", schematicPath);

        // 1) mixin 注入检查（Mixin 会把注入方法重命名为 handler$xxx$<config>$<name>，故用 contains 判断）
        try {
            Class<?> guiConfigs = Class.forName("fi.dy.masa.litematica.gui.GuiConfigs");
            boolean found = false;
            for (var method : guiConfigs.getDeclaredMethods()) {
                if (method.getName().contains("bannercraft$appendConfigButton")) {
                    found = true;
                    break;
                }
            }
            LitematicaBannerCraft.LOGGER.info("[织补][selftest] mixin 注入检查: {}",
                    found ? "OK（按钮注入方法已合并）" : "失败（未找到注入方法）");
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.error("[织补][selftest] mixin 检查失败", t);
        }

        // 2) 加载投影 + 服务端权威方式铺到玩家附近
        Path file = Path.of(schematicPath);
        Path dir = file.toAbsolutePath().getParent();
        String fileName = file.getFileName().toString();
        LitematicaSchematic schematic = dev.ruokong.bannercraft.compat.LitematicaSchematicCompat.createFromFile(dir, fileName);
        if (schematic == null) {
            LitematicaBannerCraft.LOGGER.error("[织补][selftest] 读取投影失败: {}", file.toAbsolutePath());
            return;
        }
        BlockPos origin = mc.player.blockPosition().offset(3, 0, 3);
        placement = SchematicPlacement.createFor(schematic, origin, "bannercraft_selftest", false, false);

        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            LitematicaBannerCraft.LOGGER.error("[织补][selftest] 不是单人世界，无法用服务端命令铺设");
            return;
        }

        int commands = 0;
        for (String region : schematic.getAreaPositions().keySet()) {
            LitematicaBlockStateContainer container = schematic.getSubRegionContainer(region);
            Map<BlockPos, CompoundTag> blockEntities = schematic.getBlockEntityMapForRegion(region);
            SubRegionPlacement subRegion = placement.getRelativeSubRegionPlacement(region);
            if (container == null || subRegion == null) {
                continue;
            }
            Vec3i size = container.getSize();
            Vec3i areaSize;
            try {
                areaSize = schematic.getAreaSizeAsVec3i(region);
            } catch (Throwable t) {
                areaSize = size;
            }
            if (areaSize == null) {
                areaSize = size;
            }
            // 先铺非旗帜方块（支撑），再放旗帜；y 从小到大天然满足
            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    for (int x = 0; x < size.getX(); x++) {
                        BlockState blockState = container.get(x, y, z);
                        if (blockState.isAir()) {
                            continue;
                        }
                        BlockPos relPos = new BlockPos(x, y, z);
                        BlockPos worldPos = SchematicBannerScanner.toWorldPosition(relPos, areaSize, placement, subRegion);
                        String command = "setblock " + worldPos.getX() + " " + worldPos.getY() + " " + worldPos.getZ()
                                + " " + blockStateLiteral(blockState) + bannerNbt(blockState, blockEntities, relPos) + " replace";
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
                        commands++;
                    }
                }
            }
        }

        // 3) 注册 placement（让扫描器能看到）
        SchematicPlacementManager manager = DataManager.getSchematicPlacementManager();
        if (manager != null) {
            manager.addSchematicPlacement(placement, true);
        }
        BannercraftState.get().requestScan();
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 已铺设: origin={}, setblock 命令={} 条", origin.toShortString(), commands);
    }

    private static String blockStateLiteral(BlockState blockState) {
        StringBuilder sb = new StringBuilder(BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString());
        if (!blockState.getProperties().isEmpty()) {
            sb.append('[');
            boolean first = true;
            for (Property<?> property : blockState.getProperties()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(propertyName(blockState, property));
            }
            sb.append(']');
        }
        return sb.toString();
    }

    private static <T extends Comparable<T>> String propertyName(BlockState blockState, Property<T> property) {
        return property.getName() + "=" + property.getName(blockState.getValue(property));
    }

    private static String bannerNbt(BlockState blockState, Map<BlockPos, CompoundTag> blockEntities, BlockPos relPos) {
        CompoundTag blockEntityData = blockEntities != null ? blockEntities.get(relPos) : null;
        if (blockEntityData == null) {
            return "";
        }
        BannerDesign design = BannerDesign.of(blockState, blockEntityData);
        List<BannerLayer> layers = design.layers();
        if (layers.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("{patterns:[");
        for (int i = 0; i < layers.size(); i++) {
            BannerLayer layer = layers.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{pattern:\"minecraft:").append(layer.patternId())
                    .append("\",color:\"").append(layer.color().getName()).append("\"}");
        }
        sb.append("]}");
        return sb.toString();
    }

    private static void finish(Minecraft mc) {
        BannercraftState state = BannercraftState.get();
        Result result = state.diff();
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 结果: 需求={} 已放={} 缺={} 未核={} 无法合成={}",
                result.requiredTotal(), result.placed(), result.missing(),
                result.unverified(), result.invalid());
        result.missingDesigns().forEach(dc ->
                LitematicaBannerCraft.LOGGER.info("[织补][selftest]   缺: {} ×{}", dc.design(), dc.count()));
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] HUD 行:");
        for (String line : state.buildHudLines()) {
            LitematicaBannerCraft.LOGGER.info("[织补][selftest]   {}", line);
        }
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 配置显示名: enabled={}, scanInterval={}, hudEnabled={}",
                BannercraftConfig.ENABLED.getConfigGuiDisplayName(),
                BannercraftConfig.SCAN_INTERVAL.getConfigGuiDisplayName(),
                BannercraftConfig.HUD_ENABLED.getConfigGuiDisplayName());
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 扫描到旗格 {} 个", state.requirements().size());

        boolean keep = Boolean.getBoolean(PROP_KEEP);
        if (keep) {
            LitematicaBannerCraft.LOGGER.info("[织补][selftest] keep=true，保留测试 placement 便于截图观察 HUD");
            placement = null;
        }
        if (placement != null) {
            SchematicPlacementManager manager = DataManager.getSchematicPlacementManager();
            boolean removed = manager != null && manager.removeSchematicPlacement(placement);
            LitematicaBannerCraft.LOGGER.info("[织补][selftest] 移除测试 placement: {}", removed);
            placement = null;
        }
        LitematicaBannerCraft.LOGGER.info("[织补][selftest] 完成");
    }
}
