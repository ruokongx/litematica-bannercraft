package dev.ruokong.bannercraft.mixin;

import com.google.common.collect.ImmutableList;
import dev.ruokong.bannercraft.runtime.BannercraftMaterialList;
import fi.dy.masa.litematica.materials.MaterialListBase;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 材料列表扩展：把织补材料并入投影自己的列表结构，跟投影自身的刷新节奏配合。
 *
 * <p>投影的刷新逻辑（实测）：</p>
 * <ul>
 *   <li>材料列表 HUD 每 2 秒：{@code updateAvailableCounts(getMaterialsAll())} → 重建缺失列表并排序；</li>
 *   <li>列表结构只在打开材料列表 GUI / 点刷新 / 放置变化（重建）时更新。</li>
 * </ul>
 * 所以这里只在列表还没有织补行、或织补需求变化时改一次 {@code materialListAll}；
 * 「已有数量」更新与排序完全交给投影自己的逻辑。</p>
 */
@Mixin(value = MaterialListBase.class, remap = false)
public abstract class MaterialListBaseMixin {
    @Shadow
    protected ImmutableList<MaterialListEntry> materialListAll;

    @Unique
    private void bannercraft$ensureMaterialEntries() {
        try {
            ImmutableList<MaterialListEntry> current = this.materialListAll;
            if (current == null) {
                return;
            }
            ImmutableList<MaterialListEntry> merged = BannercraftMaterialList.mergeIntoAll(current);
            if (merged == current) {
                return;
            }
            this.materialListAll = merged;
            MaterialListBase self = (MaterialListBase) (Object) this;
            self.refreshPreFilteredList();
            self.updateCounts();
        } catch (Throwable ignored) {
            // 材料列表异常不影响游戏
        }
    }

    @Inject(method = "getMaterialsAll", at = @At("HEAD"), remap = false)
    private void bannercraft$ensureAll(CallbackInfoReturnable<ImmutableList<MaterialListEntry>> cir) {
        this.bannercraft$ensureMaterialEntries();
    }

    @Inject(method = "getMaterialsFiltered", at = @At("HEAD"), remap = false)
    private void bannercraft$ensureFiltered(boolean forceRefresh,
                                           CallbackInfoReturnable<List<MaterialListEntry>> cir) {
        this.bannercraft$ensureMaterialEntries();
    }

    @Inject(method = "getMaterialsMissingOnly", at = @At("HEAD"), remap = false)
    private void bannercraft$ensureMissing(boolean forceRefresh,
                                           CallbackInfoReturnable<List<MaterialListEntry>> cir) {
        this.bannercraft$ensureMaterialEntries();
    }
}
