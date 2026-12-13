package dev.ruokong.bannercraft.core;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.util.PositionUtils;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.util.data.tag.CompoundData;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * M1 投影读取器（只读）：遍历 Litematica 已加载的投影，提取所有旗帜格的
 * 世界坐标 + 目标旗面设计。
 *
 * <p>直接读 litematic 容器数据（不依赖已加载的 schematic chunk），因此整面墙都能扫到。
 * 旗帜的图案只在方块实体 NBT 里，底色在方块状态里，两者都要读。</p>
 *
 * <p>世界坐标使用 Litematica 官方「放置到世界」的两段式变换（见
 * SchematicPlacingUtils.placeBlocksWithinChunk）：
 * <pre>
 *   totalRegionPosTransformed = transform(subRegion.getPos()) + placement.getOrigin()
 *   worldPos = transform(localPos) + totalRegionPosTransformed
 * </pre>
 */
public final class SchematicBannerScanner {
    /** 一个旗格需求：世界坐标 + 目标设计。 */
    public record Requirement(int x, int y, int z, BannerDesign design) {
    }

    private static final AtomicInteger VALIDATION_LOGS = new AtomicInteger();
    private static final AtomicInteger PLACEMENT_LOGS = new AtomicInteger();

    private SchematicBannerScanner() {
    }

    public static List<Requirement> scan(Logger logger) {
        List<Requirement> out = new ArrayList<>();
        SchematicPlacementManager manager;
        try {
            manager = DataManager.getSchematicPlacementManager();
        } catch (Throwable t) {
            return out;
        }
        if (manager == null) {
            return out;
        }

        List<SchematicPlacement> placements;
        try {
            placements = manager.getAllSchematicsPlacements();
        } catch (Throwable t) {
            return out;
        }
        if (placements == null || placements.isEmpty()) {
            return out;
        }

        for (SchematicPlacement placement : placements) {
            if (placement == null || !placement.isEnabled()) {
                continue;
            }
            LitematicaSchematic schematic;
            try {
                schematic = placement.getSchematic();
            } catch (Throwable t) {
                continue;
            }
            if (schematic == null) {
                continue;
            }
            Map<String, BlockPos> areas;
            try {
                areas = schematic.getAreaPositions();
            } catch (Throwable t) {
                continue;
            }
            if (areas == null || areas.isEmpty()) {
                continue;
            }
            for (String region : areas.keySet()) {
                try {
                    scanRegion(placement, schematic, region, out, logger);
                } catch (Throwable t) {
                    if (logger != null) {
                        logger.warn("[织补] 读取投影区域失败: placement={}, region={}", placement.getName(), region, t);
                    }
                }
            }
        }
        return out;
    }

    private static void scanRegion(SchematicPlacement placement, LitematicaSchematic schematic,
                                   String region, List<Requirement> out, Logger logger) {
        LitematicaBlockStateContainer container = schematic.getSubRegionContainer(region);
        Map<BlockPos, CompoundData> blockEntities = schematic.getBlockEntityMapForRegion(region);
        if (container == null || blockEntities == null || blockEntities.isEmpty()) {
            return;
        }
        Vec3i size = container.getSize();
        SubRegionPlacement subRegion = placement.getRelativeSubRegionPlacement(region);
        if (subRegion == null) {
            return;
        }
        // 旧版 Litematica 保存的 schematic 可能把区域 Size 存成负数（Position 在最大角），
        // 坐标变换必须用「带符号的区域尺寸」，否则会整体偏移 regionSize-1 格。
        Vec3i areaSize;
        try {
            areaSize = schematic.getAreaSizeAsVec3i(region);
        } catch (Throwable t) {
            areaSize = null;
        }
        if (areaSize == null) {
            areaSize = size;
        }

        for (Map.Entry<BlockPos, CompoundData> entry : blockEntities.entrySet()) {
            BlockPos relPos = entry.getKey();
            if (relPos == null || !isInside(relPos, size)) {
                continue;
            }
            BlockState state = container.get(relPos.getX(), relPos.getY(), relPos.getZ());
            if (!(state.getBlock() instanceof AbstractBannerBlock)) {
                continue;
            }
            BannerDesign design = BannerDesign.of(state, entry.getValue());
            BlockPos worldPos = toWorldPosition(relPos, areaSize, placement, subRegion);
            out.add(new Requirement(worldPos.getX(), worldPos.getY(), worldPos.getZ(), design));
            validateAgainstSchematicWorld(relPos, worldPos, placement, subRegion, logger);
        }
    }

    /**
     * 调试用：把「我们算出来的世界坐标」与 Litematica 的示意世界（打印机/EasyPlace 用的那份）对照。
     * 26.1 实测出现打印机目标格与扫描坐标相差 (-2,-2) 的情况，用这条日志定位坐标变换差异。
     */
    private static void validateAgainstSchematicWorld(BlockPos relPos, BlockPos worldPos,
                                                      SchematicPlacement placement, SubRegionPlacement subRegion,
                                                      Logger logger) {
        if (logger == null || !BannercraftConfig.debug() || VALIDATION_LOGS.get() >= 16) {
            return;
        }
        try {
            WorldSchematic schematicWorld = SchematicWorldHandler.getSchematicWorld();
            if (schematicWorld == null) {
                return;
            }
            if (PLACEMENT_LOGS.getAndIncrement() == 0) {
                logger.info("[织补][debug] 投影信息: name={} origin={} rotation={} mirror={} subPos={} subRotation={} subMirror={}",
                        placement.getName(), placement.getOrigin(), placement.getRotation(), placement.getMirror(),
                        subRegion.getPos(), subRegion.getRotation(), subRegion.getMirror());
            }
            BlockState state = schematicWorld.getBlockState(worldPos);
            if (state.getBlock() instanceof AbstractBannerBlock) {
                if (VALIDATION_LOGS.getAndIncrement() < 4) {
                    logger.info("[织补][debug] 坐标校验一致: 局部={} 计算世界={} 示意图为旗帜",
                            relPos.toShortString(), worldPos.toShortString());
                }
                return;
            }
            BlockPos found = null;
            for (int dx = -6; dx <= 6 && found == null; dx++) {
                for (int dy = -6; dy <= 6 && found == null; dy++) {
                    for (int dz = -6; dz <= 6; dz++) {
                        BlockPos candidate = worldPos.offset(dx, dy, dz);
                        if (schematicWorld.getBlockState(candidate).getBlock() instanceof AbstractBannerBlock) {
                            found = candidate;
                            break;
                        }
                    }
                }
            }
            if (VALIDATION_LOGS.getAndIncrement() < 12) {
                logger.info("[织补][debug] 坐标校验不符: 局部={} 计算世界={} 示意图状态={} 附近旗帜={}",
                        relPos.toShortString(), worldPos.toShortString(),
                        state.getBlock(), found == null ? "无" : found.toShortString());
            }
        } catch (Throwable ignored) {
            // 调试日志失败不影响扫描
        }
    }

    /**
     * 区域局部坐标 → 世界坐标。复刻 Litematica 官方正向放置算法：
     * 先把容器坐标换成「相对区域最小角」的坐标（区域原点可能在任意角），
     * 再做投影/子区域的旋转镜像，最后加上子区域变换位置 + 投影原点。
     *
     * <p><b>注意：</b>这里的 {@code areaSize} 必须是 {@code getAreaSizeAsVec3i(region)} 返回的
     * <b>带符号尺寸</b>（旧版 litematic 会把 Size 存成负数），不能用容器的绝对尺寸，
     * 否则位置会整体偏移 {@code |size|-1} 格。</p>
     */
    private static BlockPos toWorldPosition0(BlockPos relPos, Vec3i areaSize,
                                             SchematicPlacement placement, SubRegionPlacement subRegion) {
        BlockPos regionPos = subRegion.getPos();

        // 官方：posEndRel = getRelativeEndPositionFromAreaSize(带符号 size) + regionPos；
        //       posMinRel = min(regionPos, posEndRel)（区域原点可能在任意角）
        BlockPos sizeMinusOne = PositionUtils.getRelativeEndPositionFromAreaSize(areaSize);
        BlockPos posEndRel = new BlockPos(sizeMinusOne.getX(), sizeMinusOne.getY(), sizeMinusOne.getZ()).offset(regionPos);
        BlockPos posMinRel = PositionUtils.getMinCorner(regionPos, posEndRel);

        BlockPos regionPosTransformed = PositionUtils.getTransformedBlockPos(
                regionPos, placement.getMirror(), placement.getRotation());
        BlockPos totalRegionPosTransformed = regionPosTransformed.offset(placement.getOrigin());

        BlockPos posWithinSub = relPos.offset(
                posMinRel.getX() - regionPos.getX(),
                posMinRel.getY() - regionPos.getY(),
                posMinRel.getZ() - regionPos.getZ());

        BlockPos transformed = PositionUtils.getTransformedPlacementPosition(posWithinSub, placement, subRegion);
        return transformed.offset(totalRegionPosTransformed);
    }

    /** 公开给开发期自检工具复用同一套坐标变换。areaSize 必须是带符号的区域尺寸。 */
    public static BlockPos toWorldPosition(BlockPos relPos, Vec3i areaSize,
                                           SchematicPlacement placement, SubRegionPlacement subRegion) {
        return toWorldPosition0(relPos, areaSize, placement, subRegion);
    }

    private static boolean isInside(BlockPos pos, Vec3i size) {
        return pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0
                && pos.getX() < size.getX() && pos.getY() < size.getY() && pos.getZ() < size.getZ();
    }
}
