package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.story.StoryLayout.Rect;
import com.example.yuanxian.client.story.StoryMarkerProjection.Point;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.story.net.StorySnapshotPayload;
import com.example.yuanxian.story.craft.CraftHint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;

/** 分别投影当前任务目标和城镇入口，渲染前核对世界与追踪对象。 */
final class StoryMarker {
    private static final int GOLD = 0xFFF3D894, LIGHT = 0xFFFFF3C9, OUTLINE = 0xE51A261F;
    private static final int[] LABEL_OFFSETS = {-23, 15, -36, 28};
    static final int BUILDING = 0xFF51E5F2, BUILDING_LIGHT = 0xFFAAFAFF;
    private record Frame(ClientLevel level, Object source, float x, float y, float w, double distance) { }
    private static Frame taskFrame, buildingFrame;
    private StoryMarker() { }
    static void clear() { taskFrame = buildingFrame = null; }

    static boolean gameplayHudVisible() {
        var mc = Minecraft.getInstance();
        return mc.level != null && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && !mc.options.hideGui;
    }

    private static boolean eligible(StorySnapshotPayload snapshot) {
        var mc = Minecraft.getInstance();
        return ClientStory.mode() != StoryLayout.TrackerMode.HIDDEN && snapshot != null && snapshot.available() && !snapshot.completed() && !snapshot.dimension().isEmpty()
                && snapshot.dimension().equals(mc.level.dimension().location().toString());
    }

    /** Live loaded body wins over the server's fallback. No role names or authored old-rescue coordinates. */
    static Vec3 target(StorySnapshotPayload snapshot, float partialTick, boolean above) {
        var mc = Minecraft.getInstance();
        if (snapshot.targetPersonId() >= 0 && mc.level != null) {
            for (var entity : mc.level.entitiesForRendering()) {
                if (entity instanceof NpcEntity npc && npc.isLedgerAvatar() && npc.isAlive() && !npc.isRemoved()
                        && npc.ledgerPersonId() == snapshot.targetPersonId()) {
                    return npc.getPosition(partialTick).add(0, above ? npc.getBbHeight() + .4 : 0, 0);
                }
            }
        }
        // Actor fallback is a server-updated foot position; fixed points denote the clicked block centre.
        return Vec3.atCenterOf(snapshot.target()).add(0,
                above && snapshot.targetPersonId() >= 0 ? 1.7 : 0, 0);
    }

    static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        clear();
        if (!gameplayHudVisible()) return;
        var building = ClientTownMap.targetInWorld();
        if (building != null) {
            var feet = building.position();
            buildingFrame = capture(event, building, feet, feet.add(0, 1.7, 0));
        }
        if (ClientFirstCrafts.progress().tracked() != null) {
            var hint = ClientFirstCrafts.hint();
            if (hint.target() != null) {
                var center = hint.target().getCenter();
                taskFrame = capture(event, hint, center, center);
            }
        } else {
            var snapshot = ClientStory.snapshot();
            if (eligible(snapshot)) {
                float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                taskFrame = capture(event, snapshot, target(snapshot, partial, false), target(snapshot, partial, true));
            }
        }
    }

    private static Frame capture(RenderLevelStageEvent event, Object source, Vec3 feet, Vec3 marker) {
        var mc = Minecraft.getInstance();
        var position = marker.subtract(event.getCamera().getPosition());
        var clip = new Vector4f((float)position.x, (float)position.y, (float)position.z, 1);
        event.getModelViewMatrix().transform(clip);
        event.getProjectionMatrix().transform(clip);
        return new Frame(mc.level, source, clip.x, clip.y, clip.w, mc.player.position().distanceTo(feet));
    }

    private static Point project(GuiGraphics g, Frame frame, Object source) {
        if (frame == null || frame.source() != source || frame.level() != Minecraft.getInstance().level) return null;
        return StoryMarkerProjection.project(frame.x(), frame.y(), frame.w(), g.guiWidth(), g.guiHeight());
    }

    static void render(GuiGraphics g, StorySnapshotPayload snapshot, CraftHint hint,
                       ClientTownMap.Target building, Rect tracker) {
        var task = project(g, taskFrame, hint != null ? hint : snapshot);
        var entrance = project(g, buildingFrame, building);
        boolean workstation = hint != null && task != null && !task.edge();
        int radius = 12;
        if (workstation) {
            // 工位四角要贴合实际方块，只有建筑标记需要避让。
            radius = Math.clamp((int) (g.guiHeight() * .31 / taskFrame.w()), 10, 42);
            CraftCues.corners(g, (int) Math.round(task.x()) - radius, (int) Math.round(task.y()) - radius,
                    radius * 2, radius * 2);
        } else {
            task = StoryMarkerProjection.layout(task, g.guiWidth(), tracker, null, 0);
        }
        entrance = StoryMarkerProjection.layout(entrance, g.guiWidth(), tracker, task, radius);
        Rect taskLabel = null;
        if (task != null && !workstation) {
            String name = snapshot != null && !task.edge() && taskFrame.distance() <= 24 ? snapshot.targetLabel() : "";
            taskLabel = draw(g, task, taskFrame.distance(), name, GOLD, LIGHT, tracker, entrance, null);
        }
        if (entrance != null) {
            draw(g, entrance, buildingFrame.distance(), building.place().name(), BUILDING, BUILDING_LIGHT,
                    tracker, task, taskLabel);
        }
    }

    private static Rect draw(GuiGraphics g, Point point, double distance, String name, int color, int light,
                             Rect tracker, Point other, Rect otherLabel) {
        int x = (int) Math.round(point.x()), y = (int) Math.round(point.y());
        diamond(g, x, y, 6, OUTLINE);
        diamond(g, x, y, 4, color);
        g.fill(x - 1, y - 1, x + 2, y + 2, light);
        if (point.edge()) {
            double dx = point.directionX(), dy = point.directionY();
            int tipX = x + (int) Math.round(dx * 11), tipY = y + (int) Math.round(dy * 11);
            line(g, tipX, tipY, tipX - (int) Math.round(dx * 4 - dy * 3), tipY - (int) Math.round(dy * 4 + dx * 3), color);
            line(g, tipX, tipY, tipX - (int) Math.round(dx * 4 + dy * 3), tipY - (int) Math.round(dy * 4 - dx * 3), color);
        } else g.fill(x, y + 7, x + 1, y + 10, color);

        String label = (name.isBlank() ? "" : name + " · ") + (long) Math.ceil(distance) + " 格";
        var font = PanelFonts.get();
        var text = CultivationInkTheme.fit(font, label, Math.min(126, g.guiWidth() - 40), false);
        int width = font.width(text);
        int tx = Math.clamp(x - width / 2, 8, g.guiWidth() - width - 8);
        for (int offset : LABEL_OFFSETS) {
            int ty = y + offset;
            if (ty < 4 || ty + 11 > g.guiHeight() - 32) continue;
            if (tracker.height() > 0 && tx + width >= tracker.x() - 4 && ty + 11 >= tracker.y() && ty <= tracker.bottom()) continue;
            if (other != null && tx < other.x() + 12 && tx + width > other.x() - 12
                    && ty < other.y() + 12 && ty + 11 > other.y() - 12) continue;
            if (otherLabel != null && tx < otherLabel.right() + 3 && tx + width > otherLabel.x() - 3
                    && ty < otherLabel.bottom() && ty + 11 > otherLabel.y()) continue;
            g.drawString(font, text, tx, ty, light, true);
            return new Rect(tx, ty, width, 11);
        }
        return null;
    }

    private static void diamond(GuiGraphics g, int x, int y, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int dx = radius - Math.abs(dy);
            g.fill(x - dx, y + dy, x - dx + 1, y + dy + 1, color);
            g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, color);
        }
    }
    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            int x = steps == 0 ? x0 : x0 + (int)Math.round((x1 - x0) * i / (double)steps);
            int y = steps == 0 ? y0 : y0 + (int)Math.round((y1 - y0) * i / (double)steps);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
