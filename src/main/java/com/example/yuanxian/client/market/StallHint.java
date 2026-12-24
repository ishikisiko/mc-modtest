package com.example.yuanxian.client.market;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.market.MarketSigns;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** 准星对着能买卖的柜面时，在旁边写出铺名。布景货架不出提示。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class StallHint {
    private static final String CAPITAL = "capital_";
    private static BlockPos lastPos;
    private static BlockState lastState;
    private static String lastRegion = "";
    private static MarketSigns.Sign sign;

    private StallHint() {}

    @SubscribeEvent
    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "stall_hint"), StallHint::render);
    }

    private static MarketSigns.Sign target(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.player.isSpectator()
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        var state = mc.level.getBlockState(pos);
        var view = ClientTownMap.view();
        String city = view == null ? "" : view.location().city();
        String region = city.startsWith(CAPITAL) ? city.substring(CAPITAL.length()) : "";
        if (!pos.equals(lastPos) || state != lastState || !region.equals(lastRegion)) {
            lastPos = pos.immutable();
            lastState = state;
            lastRegion = region;
            sign = MarketSigns.at(state, pos, region, view == null ? BlockPos.ZERO : view.location().origin());
        }
        return sign;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || !mc.options.getCameraType().isFirstPerson()) return;
        var target = target(mc);
        if (target == null) return;
        var font = PanelFonts.get();
        var name = CultivationInkTheme.book(target.name().getString());
        var action = CultivationInkTheme.book(target.action());
        int width = Math.max(font.width(name), font.width(action)) + 13;
        int x = g.guiWidth() / 2 + 12, y = g.guiHeight() / 2 - 14;
        g.fill(x, y, x + width, y + 28, 0xf2f1e4c4);
        g.fill(x, y, x + 3, y + 28, 0xff2c4b4b);
        g.drawString(font, name, x + 8, y + 4, CultivationInkTheme.INK, false);
        g.drawString(font, action, x + 8, y + 15, CultivationInkTheme.JADE, false);
    }
}
