package com.example.yuanxian.client.tide;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.cultivation.QiBarLayer;
import com.example.yuanxian.client.story.StoryMarkerProjection;
import com.example.yuanxian.tide.TideViewFrame;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

@Mod(value = YuanxianMod.MOD_ID, dist = Dist.CLIENT)
public final class TideClient {
    static final KeyMapping KEY = new KeyMapping("key.yuanxian.beast_tide", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F7, "key.categories.yuanxian");
    private static ClientLevel world;
    private static TideViewFrame live, lastResult;
    private static long liveUntil, resultUntil;
    private static boolean locating;
    private static Vector4f marker;

    public TideClient(IEventBus bus) {
        TideViewFrame.installReceiver(TideClient::receive);
        bus.addListener(TideClient::keys);
        bus.addListener(TideClient::layers);
        NeoForge.EVENT_BUS.addListener(TideClient::tick);
        NeoForge.EVENT_BUS.addListener(TideClient::capture);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> bind(null));
    }

    private static void keys(RegisterKeyMappingsEvent event) { event.register(KEY); }

    private static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("yuanxian", "beast_tide"), TideClient::paint);
    }

    private static void bind(ClientLevel level) {
        if (world == level) return;
        world = level;
        live = null;
        lastResult = null;
        locating = false;
        marker = null;
    }

    private static boolean overworld() {
        var mc = Minecraft.getInstance();
        bind(mc.level);
        return world != null && world.dimension().equals(Level.OVERWORLD) && mc.player != null;
    }

    private static void receive(TideViewFrame frame) {
        if (!overworld()) return;
        var mc = Minecraft.getInstance();
        if (frame.live()) {
            if (live == null || !live.event().equals(frame.event())) locating = false;
            live = frame;
            liveUntil = world.getGameTime() + 65;
        } else {
            if (live != null && live.event().equals(frame.event())) {
                live = null;
                locating = false;
            }
            lastResult = frame;
            resultUntil = world.getGameTime() + 20 * 18;
        }
        if (frame.open() && (mc.screen == null || mc.screen instanceof TideScreen)) mc.setScreen(new TideScreen(frame));
    }

    static TideViewFrame latest(TideViewFrame original) {
        if (!overworld()) return null;
        if (live != null && live.event().equals(original.event())) return live;
        if (lastResult != null && lastResult.event().equals(original.event())) return lastResult;
        return null;
    }

    static void locate(TideViewFrame frame) {
        if (live != null && live.event().equals(frame.event())) {
            locating = true;
            marker = null;
        }
    }

    private static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!overworld()) {
            while (KEY.consumeClick()) { }
            return;
        }
        if (live != null && world.getGameTime() > liveUntil) {
            live = null;
            locating = false;
        }
        if (mc.screen != null || !KEY.consumeClick()) return;
        while (KEY.consumeClick()) { }
        if (live != null) mc.setScreen(new TideScreen(live));
        else if (lastResult != null && world.getGameTime() <= resultUntil) mc.setScreen(new TideScreen(lastResult));
        else mc.player.connection.sendCommand("yuanxian beast_tide report");
    }

    private static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        marker = null;
        if (!overworld() || !locating || live == null) return;
        Vec3 target = Vec3.atCenterOf(live.muster()).add(0, 1, 0).subtract(event.getCamera().getPosition());
        marker = new Vector4f((float)target.x, (float)target.y, (float)target.z, 1);
        event.getModelViewMatrix().transform(marker);
        event.getProjectionMatrix().transform(marker);
    }

    private static void paint(GuiGraphics g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (!overworld() || mc.screen != null || mc.options.hideGui || !mc.player.isAlive() || mc.player.isSpectator()) return;
        TideViewFrame frame = live != null ? live : world.getGameTime() <= resultUntil ? lastResult : null;
        if (frame == null) return;
        if (frame.phase() == TideViewFrame.Phase.WARNING && !locating) {
            int top = QiBarLayer.isCornerVisible() ? 49 : 19;
            float scale = Math.min(.83F, (g.guiHeight() - top - 30) / 192F);
            if (scale > 0) TideScreen.pennant(g, PanelFonts.get(), frame, 9, top, scale, false);
        } else if (frame.phase() != TideViewFrame.Phase.WARNING) {
            int size = Math.min(86, g.guiWidth() / 4);
            TideScreen.badge(g, PanelFonts.get(), frame, g.guiWidth() - size - 7, 32, size);
        }
        if (locating && live != null && marker != null) drawMarker(g, live.muster(), mc);
    }

    private static void drawMarker(GuiGraphics g, BlockPos muster, Minecraft mc) {
        var point = StoryMarkerProjection.project(marker.x, marker.y, marker.w, g.guiWidth(), g.guiHeight());
        if (point == null) return;
        int x = (int)Math.round(point.x()), y = (int)Math.round(point.y());
        int gold = 0xFFFFCB96;
        for (int i = -4; i <= 4; i++) {
            int span = 4 - Math.abs(i);
            g.fill(x - span, y + i, x + span + 1, y + i + 1, gold);
        }
        if (point.edge()) {
            int dx = (int)Math.round(point.directionX() * 7), dy = (int)Math.round(point.directionY() * 7);
            g.fill(x + dx - 1, y + dy - 1, x + dx + 2, y + dy + 2, gold);
        }
        var label = Component.literal("城外防线 · " + (int)Math.ceil(mc.player.position().distanceTo(Vec3.atCenterOf(muster))) + " 格");
        int tx = Math.clamp(x - mc.font.width(label) / 2, 2, Math.max(2, g.guiWidth() - mc.font.width(label) - 2));
        g.drawString(mc.font, label, tx, y + 9, gold, true);
    }
}
