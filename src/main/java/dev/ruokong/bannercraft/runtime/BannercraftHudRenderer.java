package dev.ruokong.bannercraft.runtime;

import dev.ruokong.bannercraft.LitematicaBannerCraft;
import dev.ruokong.bannercraft.config.BannercraftConfig;
import fi.dy.masa.litematica.render.infohud.IInfoHudRenderer;
import fi.dy.masa.litematica.render.infohud.InfoHud;
import fi.dy.masa.litematica.render.infohud.RenderPhase;

import java.util.List;

/**
 * M5 显示层：把缺旗/材料信息挂到 Litematica 的 info HUD 上。
 * 不写任何 Screen/渲染代码，位置与缩放跟随投影生态的 HUD 设置。
 *
 * <p>注意：Litematica 在世界卸载时会 {@code InfoHud.reset()} 清空 renderer，
 * 所以每次进入世界都要重新挂一次（{@link #ensureRegistered()}）。</p>
 */
public final class BannercraftHudRenderer implements IInfoHudRenderer {
    private static final BannercraftHudRenderer INSTANCE = new BannercraftHudRenderer();

    private BannercraftHudRenderer() {
    }

    public static void ensureRegistered() {
        try {
            InfoHud hud = InfoHud.getInstance();
            hud.removeInfoHudRenderer(INSTANCE, false);
            hud.addInfoHudRenderer(INSTANCE, true);
        } catch (Throwable t) {
            LitematicaBannerCraft.LOGGER.error("[织补] HUD 挂载失败", t);
        }
    }

    @Override
    public boolean getShouldRenderText(RenderPhase phase) {
        return phase == RenderPhase.POST
                && BannercraftConfig.enabled()
                && BannercraftConfig.hudEnabled()
                && BannercraftState.get().hasHudContent();
    }

    @Override
    public List<String> getText(RenderPhase phase) {
        return phase == RenderPhase.POST ? BannercraftState.get().buildHudLines() : List.of();
    }
}
