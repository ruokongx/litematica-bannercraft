package dev.ruokong.bannercraft.runtime;

import fi.dy.masa.litematica.interfaces.ISchematicPlacementEventListener;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/**
 * 监听 Litematica 投影放置变动 → 触发重扫。投影装/卸/移动/旋转/开关都要反映到缺旗清单。
 */
public final class BannercraftPlacementListener implements ISchematicPlacementEventListener {
    private void markDirty() {
        BannercraftState.get().requestScan();
    }

    @Override
    public void onPlacementAdded(SchematicPlacement placement) {
        markDirty();
    }

    @Override
    public void onPlacementRemoved(SchematicPlacement placement) {
        markDirty();
    }

    @Override
    public void onPlacementUpdated(SchematicPlacement placement) {
        markDirty();
    }

    @Override
    public void onSetEnabled(SchematicPlacement placement, boolean enabled) {
        markDirty();
    }

    @Override
    public void onSetOrigin(SchematicPlacement placement, BlockPos origin) {
        markDirty();
    }

    @Override
    public void onSetRotation(SchematicPlacement placement, Rotation rotation) {
        markDirty();
    }

    @Override
    public void onSetMirror(SchematicPlacement placement, Mirror mirror) {
        markDirty();
    }

    @Override
    public void onPlacementReset(SchematicPlacement placement) {
        markDirty();
    }

    @Override
    public void onSetSubRegionEnabled(SubRegionPlacement placement, boolean enabled) {
        markDirty();
    }

    @Override
    public void onSetSubRegionOrigin(SubRegionPlacement placement, BlockPos origin) {
        markDirty();
    }

    @Override
    public void onSetSubRegionRotation(SubRegionPlacement placement, Rotation rotation) {
        markDirty();
    }

    @Override
    public void onSetSubRegionMirror(SubRegionPlacement placement, Mirror mirror) {
        markDirty();
    }
}
