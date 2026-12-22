package com.example.yuanxian.client.story;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.story.net.StorySnapshotPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** 任务和建筑各自显示目标，右侧读数按实际高度排列。 */
final class StoryTracker {
    private StoryTracker() { }
    static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "story_tracker"), StoryTracker::render);
    }
    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (!StoryMarker.gameplayHudVisible()) return;
        var mc = Minecraft.getInstance();
        var snapshot = ClientStory.snapshot();
        var mode = ClientStory.mode();
        var building = ClientTownMap.targetInWorld();
        boolean arrival = com.example.yuanxian.client.arrival.ArrivalClient.occupiesRightSide();
        var box = StoryLayout.tracker(g.guiWidth(), g.guiHeight());
        boolean crafting = !arrival && ClientFirstCrafts.progress().tracked() != null;
        boolean story = !arrival && !crafting && snapshot != null && snapshot.available()
                && mode != StoryLayout.TrackerMode.HIDDEN;
        if (!story && !crafting && building == null) return;

        var hint = crafting ? ClientFirstCrafts.hint() : null;
        var strip = crafting ? CraftCues.world(g, hint) : null;
        int top = strip == null ? box.y() : strip.y();
        int left = strip == null ? box.x() : Math.min(strip.x(), box.x());
        int bottom = strip == null ? 0 : strip.bottom();
        if (story) bottom = renderStory(g, delta, snapshot, mode, box);
        if (building != null && !arrival) {
            int y = Math.max(box.y(), bottom + 6);
            if (y + 24 <= box.bottom()) {
                var font = PanelFonts.get();
                String distance = (long) Math.ceil(mc.player.position().distanceTo(building.position())) + " 格";
                g.drawString(font, CultivationInkTheme.book(building.place() == null ? "舆图追踪" : "建筑追踪"), box.x(), y, StoryMarker.BUILDING, true);
                var label = CultivationInkTheme.fit(font, building.name() + " · " + distance, box.width(), false);
                g.drawString(font, label, box.x(), y + 12, StoryMarker.BUILDING_LIGHT, true);
                bottom = y + 24;
            }
        }
        StoryMarker.render(g, story ? snapshot : null, hint, building,
                new StoryLayout.Rect(left, top, g.guiWidth() - left, Math.max(0, bottom - top)));
    }

    private static int renderStory(GuiGraphics g, DeltaTracker delta, StorySnapshotPayload snapshot,
                                   StoryLayout.TrackerMode mode, StoryLayout.Rect box) {
        var mc = Minecraft.getInstance();
        var font = PanelFonts.get();
        int y = box.y();
        Component title = CultivationInkTheme.fit(font, snapshot.title(), box.width(), true);
        g.drawString(font, title, box.x(), y, 0xFFF4E4B4, true);
        y += 17;
        int maxObjective = mode == StoryLayout.TrackerMode.EXPANDED ? 4 : 2;
        y = lines(g, snapshot.objective(), box, y, maxObjective, 0xFFF5F1DE);
        if (!snapshot.dimension().isEmpty()) {
            String distance = snapshot.dimension().equals(mc.level.dimension().location().toString())
                    ? "距目标 " + (long)Math.ceil(mc.player.position().distanceTo(
                        StoryMarker.target(snapshot, delta.getGameTimeDeltaPartialTick(false), false))) + " 格"
                    : "目标位于其他维度";
            g.drawString(font, CultivationInkTheme.fit(font, distance, box.width(), false), box.x(), y, 0xFFE0D2A6, true);
            y += 13;
        }
        if (mode == StoryLayout.TrackerMode.EXPANDED) {
            y += 3;
            y = lines(g, snapshot.hint(), box, y, 3, 0xFFE4E2CF);
            if (y + 10 <= box.bottom()) {
                g.drawString(font, CultivationInkTheme.fit(font, StoryClient.TRACKER.getTranslatedKeyMessage().getString()
                        + " 折叠/展开/隐藏 · " + StoryClient.JOURNAL.getTranslatedKeyMessage().getString() + " 行迹", box.width(), false),
                        box.x(), y, 0xFFC5CDBB, true);
                y += 12;
            }
        }
        return y;
    }
    private static int lines(GuiGraphics g, String text, StoryLayout.Rect box, int y, int maximum, int color) {
        var font = PanelFonts.get();
        var lines = font.split(CultivationInkTheme.book(text), box.width());
        for (int i = 0; i < Math.min(lines.size(), maximum) && y + 10 <= box.bottom(); i++) {
            if (i == maximum - 1 && lines.size() > maximum) {
                // Continuation is explicit; the journal keeps the full server-authored text.
                StringBuilder row = new StringBuilder();
                lines.get(i).accept((index, style, codePoint) -> { row.appendCodePoint(codePoint); return true; });
                g.drawString(font, CultivationInkTheme.fit(font, row + "…", box.width(), false), box.x(), y, color, true);
            } else g.drawString(font, lines.get(i), box.x(), y, color, true);
            y += 12;
        }
        return y;
    }
}
