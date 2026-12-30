package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** One progress readout for the current phase; the profile and session are synchronized by the server. */
public final class MeditationProgressLayer {
    private MeditationProgressLayer() {}

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "meditation_progress"),
                (graphics, delta) -> render(graphics));
    }

    private static void render(GuiGraphics graphics) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || mc.player == null || mc.level == null
                || !mc.player.isAlive() || mc.getCameraEntity() != mc.player || mc.getDebugOverlay().showDebugScreen()) return;
        var nascent = ClientCultivationEvents.nascent();
        String action = nascent.phase() == NascentTrial.Phase.READY
                ? "自行碎丹（剩余 " + (nascent.remaining() + 19) / 20 + " 秒）"
                : switch (ClientCultivationEvents.spiritAction()) {
                    case BLOCK -> "挡雷";
                    case SCATTER -> "散婴";
                    case UNITE -> "静坐合神";
                    case NONE -> "";
                };
        if (!action.isEmpty()) {
            var hint = Component.literal("双手空着，对空按 ").append(Component.keybind("key.use")).append(" " + action);
            graphics.drawCenteredString(mc.font, hint, graphics.guiWidth() / 2, graphics.guiHeight() / 2 - 26, 0xFFF2ECD5);
            return;
        }
        var status = ClientCultivationState.meditation().orElse(null);
        if (status == null || !status.state().active() || status.studying() || status.practice().isPresent()) return;
        if (status.state().advancing()) {
            draw(graphics, "突破", status.advancementDurationTicks() - status.advancementTicksRemaining(),
                    status.advancementDurationTicks(), true, 0xFFBA9F62);
            return;
        }
        var profile = ClientCultivationState.latest().orElse(null);
        if (profile == null) return;
        mc.level.registryAccess().registry(ModCultivationRegistries.REALMS)
                .flatMap(registry -> registry.getOptional(profile.realmId()))
                .flatMap(realm -> realm.stages().stream().filter(stage -> stage.id().equals(profile.stageId())).findFirst())
                .ifPresent(stage -> {
                    long cap = stage.cultivationCap().orElse(0L);
                    if (profile.cultivationProgress() < cap) {
                        draw(graphics, "修为", profile.cultivationProgress(), cap, false, 0xFF82AE96);
                    } else {
                        stage.stabilityCap().ifPresent(max -> draw(graphics, "稳定度", profile.stability(), max, false, 0xFFBA9F62));
                    }
                });
    }

    private static void draw(GuiGraphics graphics, String phase, long value, long max, boolean percent, int fill) {
        if (max <= 0) return;
        var font = Minecraft.getInstance().font;
        double ratio = Math.clamp((double) value / max, 0, 1);
        String balance = percent ? (int)(ratio * 100) + "%" : value + " / " + max;
        int width = Math.max(88, font.width(phase) + 12 + font.width(balance));
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() / 2 - 26;
        graphics.drawString(font, Component.literal(phase), x, y, 0xFFF2ECD5, true);
        graphics.drawString(font, balance, x + width - font.width(balance), y, 0xFFF2ECD5, true);
        graphics.fill(x - 1, y + 10, x + width + 1, y + 15, 0xB9151C19);
        if (value > 0) graphics.fill(x, y + 11, x + Math.max(1, (int)Math.round(width * ratio)), y + 14, fill);
    }
}
