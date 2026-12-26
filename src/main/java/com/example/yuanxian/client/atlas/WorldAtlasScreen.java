package com.example.yuanxian.client.atlas;

import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.sim.ClientWorldSimState;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.sim.runtime.net.WorldSimQuery;
import com.example.yuanxian.worldplan.atlas.AtlasCityInteraction;
import com.example.yuanxian.worldplan.atlas.AtlasDetail;
import com.example.yuanxian.worldplan.atlas.AtlasIcon;
import com.example.yuanxian.worldplan.atlas.AtlasInkPainter;
import com.example.yuanxian.worldplan.atlas.AtlasNotes;
import com.example.yuanxian.worldplan.atlas.AtlasPinIntent;
import com.example.yuanxian.worldplan.atlas.AtlasViewport;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.example.yuanxian.worldplan.travel.AtlasCityTravelRules;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 可缩放的山海舆图。界面按 1280×720 的设计稿摆放，再整体缩放到窗口。所有数据都由服务器给出。 */
public final class WorldAtlasScreen extends Screen {
    private static final int INK = 0xff343e37, MUTE = 0xff7c8274, RED = 0xff9f4e38, LINE = 0xffc9c6b4, HALO = 0xffeeeadd;
    private static final int X = AtlasInkPainter.MAP_X, Y = AtlasInkPainter.MAP_Y, W = AtlasInkPainter.MAP_WIDTH, H = AtlasInkPainter.MAP_HEIGHT;
    private static final int RAIL_TOP = 187, RAIL_HEIGHT = 173, RAIL_X = 1069, CARD_WIDTH = 256;

    private enum Layer {
        CITY("州城", AtlasIcon.CITY, 0), WONDER("奇观", AtlasIcon.STAIR, 0), SECT("宗门", AtlasIcon.SECT, 0), ROAD("官道", AtlasIcon.ROAD, 0),
        VILLAGE("村落", AtlasIcon.VILLAGE, 2), CAVERN("大矿洞", AtlasIcon.CAVERN, 1.7), MINE("矿口", AtlasIcon.MINE, 3.4),
        SITE("古迹", AtlasIcon.SITE, 0), PIN("我的标记", AtlasIcon.FLAG, 0), ARENA("首领", AtlasIcon.STAR, 1.7);

        final String label;
        final AtlasIcon icon;
        /** 从这一倍率起显示。 */
        final double from;

        Layer(String label, AtlasIcon icon, double from) {
            this.label = label;
            this.icon = icon;
            this.from = from;
        }
    }

    private enum Stop {
        WORLD("天下", "州界与官道", 1), PROVINCE("一州", "宗门与村落", 3.4), NEAR("近处", "地势与占地", 9);

        final String label, note;
        final double zoom;

        Stop(String label, String note, double zoom) {
            this.label = label;
            this.note = note;
            this.zoom = zoom;
        }
    }

    /** weight 决定叠放次序，namedFrom 是开始显示名字的倍率。source 为宗门或州城时可以传送。 */
    private record Mark(String id, Layer layer, AtlasIcon icon, String name, String title, String kind, String note, int x, int y, int z,
                        int weight, double namedFrom, WorldAtlas.Marker source, AtlasNotes.State state, AtlasNotes.Pin pin) { }
    private record Drawn(Mark mark, double x, double y, double halfWidth, double halfHeight) { }
    private record Flight(double x, double z, double zoom, double toX, double toZ, double toZoom, long start, int millis) { }

    private static final Set<Layer> SHOWN = EnumSet.allOf(Layer.class);

    private final Screen parent;
    private final AtlasViewport view = new AtlasViewport();
    private final AtlasCityInteraction gesture = new AtlasCityInteraction(AtlasCityTravelRules.bundled().clickSlopPixels());
    private final List<Button> cardWidgets = new ArrayList<>();
    private final List<Drawn> drawn = new ArrayList<>();
    private final List<double[]> boxes = new ArrayList<>();
    private final Map<String, double[]> regionSpots = new HashMap<>();
    private WorldAtlas atlas;
    private byte[] cells;
    private float scale, left, top;
    private Flight flight;
    private Mark hovered, opened;
    private AtlasNotes.Pin editing;
    private String editingIcon;
    private EditBox editor;
    private Button untrack;
    private int cardX, cardY, cardHeight;
    private boolean sliding;
    private String toast = "";
    private long toastUntil, lastClick;
    private double lastX, lastY;

    public WorldAtlasScreen(Screen parent) {
        super(Component.translatable("screen.yuanxian.atlas.title"));
        this.parent = parent;
    }

    private static Component tr(String key) { return Component.translatable("screen.yuanxian.atlas." + key); }

    // 界面布局

    private interface Paint { void draw(GuiGraphics g, boolean active); }

    /** 按设计稿坐标摆放的按钮，外观由各处自己画。 */
    private final class Ink extends Button {
        private final Paint paint;

        Ink(double x, double y, double w, double h, String name, Runnable action, Paint paint) {
            super((int) Math.floor(left + x * scale), (int) Math.floor(top + y * scale), Math.max(6, (int) Math.ceil(w * scale)),
                    Math.max(6, (int) Math.ceil(h * scale)), Component.literal(name), b -> action.run(), supplier -> supplier.get());
            this.paint = paint;
        }

        @Override public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float tick) {
            design(g);
            paint.draw(g, isHoveredOrFocused());
            g.pose().popPose();
        }
    }

    private void design(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
    }

    @Override protected void init() {
        gesture.cancel();
        clearCard();
        scale = Math.min(width / (float) AtlasInkPainter.WIDTH, height / (float) AtlasInkPainter.HEIGHT);
        left = (width - AtlasInkPainter.WIDTH * scale) / 2;
        top = (height - AtlasInkPainter.HEIGHT * scale) / 2;
        if (atlas != null && ready()) view.resize(W, H, atlas.coreRadius());

        addRenderableWidget(new Ink(RAIL_X - 14, 154, 28, 28, "放大", () -> fly(view.x(), view.z(), view.zoom() * 1.5, 260),
                (g, on) -> text(g, "+", RAIL_X, 169, 22, on ? RED : INK, 0, false)));
        addRenderableWidget(new Ink(RAIL_X - 14, 366, 28, 28, "缩小", () -> fly(view.x(), view.z(), view.zoom() / 1.5, 260),
                (g, on) -> text(g, "-", RAIL_X, 379, 22, on ? RED : INK, 0, false)));
        for (var stop : Stop.values()) {
            double y = railY(stop.zoom);
            addRenderableWidget(new Ink(1096, y - 17, 82, 34, stop.label, () -> goTo(stop), (g, on) -> {
                boolean here = stop == (view.zoom() < 2 ? Stop.WORLD : view.zoom() < 5 ? Stop.PROVINCE : Stop.NEAR);
                text(g, stop.label, 1097, y - 7, 18.5f, on ? RED : here ? INK : MUTE, -1, false);
                text(g, stop.note, 1097, y + 10, 12.5f, MUTE, -1, false);
                if (here) fill(g, 1086, y - 1, 6, 2, RED);
            }));
        }
        for (var layer : Layer.values()) {
            double x = layer.ordinal() % 2 == 0 ? 1052 : 1154, y = 422 + layer.ordinal() / 2 * 29;
            addRenderableWidget(new Ink(x - 2, y - 13, 98, 27, layer.label, () -> {
                if (!SHOWN.remove(layer)) SHOWN.add(layer);
            }, (g, on) -> {
                boolean shown = SHOWN.contains(layer);
                float alpha = !shown ? .3f : view.zoom() < layer.from ? .5f : 1;
                icon(g, layer.icon, false, x + 11, y, 22f / 13, alpha);
                int color = on ? RED : !shown ? 0xffa9ab9b : view.zoom() < layer.from ? 0xff96998a : INK;
                text(g, layer.label, x + 29, y, 15.4f, color, -1, false);
                if (!shown) fill(g, x + 28, y, layer.label.length() * 15.4 + 2, 1, 0xffa9ab9b);
            }));
        }
        action(1052, 52, "locate", () -> {
            if (overworld()) fly(minecraft.player.getX(), minecraft.player.getZ(), Math.max(Stop.PROVINCE.zoom, view.zoom()), 620);
        });
        action(1134, 52, "overview", () -> fly(0, 0, 1, 620));
        action(1216, 36, "close", this::onClose);
        untrack = addRenderableWidget(new Ink(0, 0, 1, 1, "停止追踪", ClientTownMap::stop, (g, on) -> { }));
        untrack.visible = false;
        ClientWorldSimState.request(WorldSimQuery.atlas());
    }

    private void action(int x, int w, String key, Runnable run) {
        String label = tr(key).getString();
        addRenderableWidget(new Ink(x, 666, w, 28, label, run, (g, on) -> text(g, label, x + 1, 680, 17, on ? RED : INK, -1, false)));
    }

    private static double railY(double zoom) { return RAIL_TOP + RAIL_HEIGHT * (1 - Math.log(zoom) / Math.log(AtlasViewport.MAX_ZOOM)); }

    private void goTo(Stop stop) {
        if (stop == Stop.WORLD) fly(0, 0, 1, 620);
        else if (view.zoom() < 1.5 && overworld()) fly(minecraft.player.getX(), minecraft.player.getZ(), stop.zoom, 620);
        else fly(view.x(), view.z(), stop.zoom, 620);
    }

    private void fly(double x, double z, double zoom, int millis) {
        clearCard();
        flight = new Flight(view.x(), view.z(), view.zoom(), x, z, Math.clamp(zoom, 1, AtlasViewport.MAX_ZOOM), Util.getMillis(), millis);
    }

    private void advanceFlight() {
        if (flight == null) return;
        double t = Math.clamp((Util.getMillis() - flight.start) / (double) flight.millis, 0, 1);
        double e = t < .5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
        view.look(flight.x + (flight.toX - flight.x) * e, flight.z + (flight.toZ - flight.z) * e,
                flight.zoom * Math.pow(flight.toZoom / flight.zoom, e));
        if (t >= 1) flight = null;
    }

    // 数据

    private boolean ready() { return atlas != null && atlas.status() == WorldAtlas.Status.READY; }

    private boolean overworld() {
        return minecraft != null && minecraft.level != null && minecraft.player != null && minecraft.level.dimension().equals(Level.OVERWORLD);
    }

    @Override public void tick() {
        var latest = ClientWorldSimState.latest(WorldSimQuery.atlas());
        if (latest.isPresent() && latest.get().atlas() != null && latest.get().atlas() != atlas) {
            var next = latest.get().atlas();
            boolean same = atlas != null && atlas.fingerprint().equals(next.fingerprint());
            atlas = next;
            cells = ready() ? atlas.cells() : null;
            if (!same) {
                gesture.cancel();
                clearCard();
                regionSpots.clear();
                if (ready()) view.resize(W, H, atlas.coreRadius());
            }
        }
        if (atlas == null || atlas.status() == WorldAtlas.Status.LOADING) ClientWorldSimState.request(WorldSimQuery.atlas());
    }

    private String regionName(String id) {
        return atlas.regions().stream().filter(r -> r.id().equals(id)).map(WorldAtlas.Region::name).findFirst().orElse(id);
    }

    private String regionAt(double x, double z) {
        if (Math.abs(x) > atlas.radius() || Math.abs(z) > atlas.radius()) return "外域";
        int n = atlas.resolution();
        int cx = (int) Math.round((x + atlas.radius()) / (2.0 * atlas.radius()) * (n - 1));
        int cz = (int) Math.round((z + atlas.radius()) / (2.0 * atlas.radius()) * (n - 1));
        int at = cells[cz * n + cx] & 127;
        return at == 0 ? "外域" : atlas.regions().get(at - 1).name();
    }

    private List<Mark> marks() {
        var out = new ArrayList<Mark>();
        double zoom = view.zoom();
        if (SHOWN.contains(Layer.CITY)) for (var city : atlas.cities()) {
            String name = city.name().substring(city.name().indexOf('·') + 1);
            out.add(new Mark(city.id(), Layer.CITY, AtlasIcon.CITY, name, city.name(), regionName(city.regionId()) + " · 州城", "",
                    city.x(), city.y(), city.z(), 9, 0, city, null, null));
        }
        if (SHOWN.contains(Layer.SECT)) for (var sect : atlas.sects())
            out.add(new Mark(sect.id(), Layer.SECT, AtlasIcon.SECT, sect.name(), sect.name(), regionName(sect.regionId()) + " · 宗门", "",
                    sect.x(), sect.y(), sect.z(), 6, 2, sect, null, null));
        for (var place : atlas.detail().places()) {
            var layer = switch (place.kind()) { case VILLAGE -> Layer.VILLAGE; case CAVERN -> Layer.CAVERN; case MINE -> Layer.MINE; case WONDER -> Layer.WONDER; case ARENA -> Layer.ARENA; };
            if (!SHOWN.contains(layer) || zoom < layer.from) continue;
            String note = switch (place.kind()) {
                case VILLAGE -> "";
                case CAVERN -> "竖井经三层矿道，直通洞厅";
                case MINE -> "井楼下行 45 格，分三层矿道";
                case WONDER -> "自登阶镇起步，经五座战台上到峰顶";
                case ARENA -> Component.translatable("entity.yuanxian." + place.opponent()).getString();
            };
            boolean great = place.kind() == AtlasDetail.PlaceKind.CAVERN || place.kind() == AtlasDetail.PlaceKind.WONDER || layer == Layer.ARENA;
            out.add(new Mark(place.id(), layer, layer.icon, place.name(), place.name(), regionName(place.regionId()) + " · " + layer.label, note,
                    place.x(), place.y(), place.z(), great ? 8 : 4, great ? 0 : layer == Layer.VILLAGE ? 3 : 5.5, place, null, null));
        }
        var notes = ClientAtlasNotes.get();
        if (SHOWN.contains(Layer.SITE)) for (var ruin : notes.ruins()) {
            String note = switch (ruin.state()) {
                case LEAD -> "罗盘所记，尚未到过";
                case SEEN -> "已到过，赤匣尚未全部打开";
                case DONE -> "三只赤匣已全部打开";
            };
            out.add(new Mark(ruin.id(), Layer.SITE, AtlasIcon.of(ruin.kind()), ruin.layout().isEmpty() ? ruin.name() : ruin.layout(), ruin.title(),
                    regionName(ruin.regionId()) + " · " + (ruin.layout().isEmpty() ? "古迹" : ruin.layout()), note,
                    ruin.x(), ruin.y(), ruin.z(), 10, 0, ruin, ruin.state(), null));
        }
        if (SHOWN.contains(Layer.PIN)) for (var pin : notes.pins())
            out.add(new Mark(pin.id(), Layer.PIN, AtlasIcon.of(pin.icon()), pin.name(), pin.name(), "我的标记", "",
                    pin.x(), 0, pin.z(), 11, 0, null, null, pin));
        out.sort(Comparator.comparingInt(Mark::weight));
        return out;
    }

    // 绘制

    private static void fill(GuiGraphics g, double x, double y, double w, double h, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) (w / 8), (float) (h / 8), 1);
        g.fill(0, 0, 8, 8, color);
        g.pose().popPose();
    }

    private static void frame(GuiGraphics g, double x, double y, double w, double h, double line, int color) {
        fill(g, x, y, w, line, color);
        fill(g, x, y + h - line, w, line, color);
        fill(g, x, y + line, line, h - 2 * line, color);
        fill(g, x + w - line, y + line, line, h - 2 * line, color);
    }

    private static double textWidth(String value, float size) { return PanelFonts.get().width(value) * size / 10; }

    /** size 是字身高度；align 为 -1、0、1 时分别以 x 为左端、中点、右端；y 是文字中线。 */
    private static void text(GuiGraphics g, String value, double x, double y, float size, int color, int align, boolean halo) {
        write(g, Component.literal(value), size / 10, x, y, color, align, halo);
    }

    private static void brush(GuiGraphics g, String value, double x, double y, float size, int color, int align, boolean halo) {
        write(g, CultivationInkTheme.brush(value), size / 14, x, y, color, align, halo);
    }

    private static void write(GuiGraphics g, Component value, float ratio, double x, double y, int color, int align, boolean halo) {
        var font = PanelFonts.get();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(ratio, ratio, 1);
        g.pose().translate(-font.width(value) * (align + 1) / 2f, -4.5f, 0);
        if (halo) {
            int paper = color & 0xff000000 | HALO & 0xffffff;
            float d = 1.3f / ratio;
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                g.pose().pushPose();
                g.pose().translate(dx * d, dy * d, 0);
                g.drawString(font, value, 0, 0, paper, false);
                g.pose().popPose();
            }
        }
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    private void icon(GuiGraphics g, AtlasIcon icon, boolean lead, double x, double y, double pixel, float alpha) {
        var sheet = AtlasTextures.icons();
        if (sheet == null) return;
        // 图标立即绘制，先画完排在前面的线和字，叠放次序才对。
        g.flush();
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.pose().pushPose();
        g.pose().translate(x - icon.width() * pixel / 2, y - icon.height() * pixel / 2, 0);
        g.pose().scale((float) pixel, (float) pixel, 1);
        g.blit(sheet, 0, 0, icon.ordinal() * AtlasIcon.CELL, lead ? AtlasIcon.CELL : 0, icon.width(), icon.height(),
                AtlasIcon.CELL * AtlasIcon.values().length, AtlasIcon.CELL * 2);
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    /** 一个设计稿像素对应多少屏幕像素。 */
    private double density() { return scale * minecraft.getWindow().getGuiScale(); }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float tick) {
        g.fillGradient(0, 0, width, height, 0xf0232b26, 0xf0151b18);
        advanceFlight();
        untrack.visible = false;
        drawn.clear();
        if (!ready()) {
            String key = atlas == null ? "loading" : switch (atlas.status()) {
                case UNAVAILABLE -> "unavailable";
                case FAILED -> "failed";
                default -> "loading";
            };
            g.drawCenteredString(font, tr(key), width / 2, height / 2 - 5, HALO);
            g.drawCenteredString(font, tr("close_hint"), width / 2, height / 2 + 12, 0xff9aa090);
            return;
        }
        var marks = marks();
        AtlasTextures.update(atlas, wanted(marks), view.scale(), view.scale() / view.zoom(), density());
        if (AtlasTextures.base() == null || AtlasTextures.paper() == null) {
            g.drawCenteredString(font, tr(AtlasTextures.failed() ? "failed" : "painting"), width / 2, height / 2 - 5, HALO);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(AtlasInkPainter.WIDTH * scale, AtlasInkPainter.HEIGHT * scale, 1);
        g.blit(AtlasTextures.paper(), 0, 0, 0, 0, 1, 1, 1, 1);
        g.pose().popPose();
        double mx = (mouseX - left) / scale - X, my = (mouseY - top) / scale - Y;
        boolean overCard = overCard((mouseX - left) / scale, (mouseY - top) / scale);
        boolean overMap = mouseX >= 0 && !overCard && mx >= 0 && my >= 0 && mx < W && my < H;
        clip(g, true);
        design(g);
        g.pose().translate(X, Y, 0);
        fill(g, 0, 0, W, H, AtlasInkPainter.PAPER);
        sheet(g, AtlasTextures.base());
        if (AtlasTextures.detail() != null && view.zoom() >= 1.02) sheet(g, AtlasTextures.detail());
        RenderSystem.enableBlend();
        g.drawManaged(() -> chart(g, marks, overMap ? mx : -1000, overMap ? my : -1000));
        g.pose().popPose();
        clip(g, false);
        design(g);
        frame(g, X, Y, W, H, 1, 0xff96977e);
        hud(g, overMap, mx, my);
        g.pose().popPose();
        super.render(g, mouseX, mouseY, tick);
    }

    private AtlasInkPainter.View wanted(List<Mark> marks) {
        // 只避开任何倍率都显示的图标，缩放时底图不必重画。
        var avoid = marks.stream().filter(m -> m.layer.from == 0).map(m -> new AtlasInkPainter.Dot(m.x, m.z)).toList();
        var rings = !SHOWN.contains(Layer.SITE) ? List.<AtlasInkPainter.Dot>of() : ClientAtlasNotes.get().ruins().stream()
                .filter(r -> r.state() != AtlasNotes.State.LEAD).map(r -> new AtlasInkPainter.Dot(r.centerX(), r.centerZ())).toList();
        return new AtlasInkPainter.View(view.x(), view.z(), 1, 1, view.zoom(), 1, 1,
                SHOWN.contains(Layer.CITY), SHOWN.contains(Layer.SECT), SHOWN.contains(Layer.ROAD), avoid, rings);
    }

    /** 直接按屏幕像素裁剪，地图边缘才能和纸面上的框线对齐。 */
    private void clip(GuiGraphics g, boolean on) {
        g.flush();
        if (!on) {
            RenderSystem.disableScissor();
            return;
        }
        var window = minecraft.getWindow();
        double ratio = window.getGuiScale();
        int x0 = (int) Math.round((left + X * scale) * ratio), x1 = (int) Math.round((left + (X + W) * scale) * ratio);
        int y0 = (int) Math.round((top + Y * scale) * ratio), y1 = (int) Math.round((top + (Y + H) * scale) * ratio);
        RenderSystem.enableScissor(x0, window.getHeight() - y1, x1 - x0, y1 - y0);
    }

    private void sheet(GuiGraphics g, AtlasTextures.Sheet sheet) {
        var drawnView = sheet.view();
        double ratio = view.scale() / drawnView.scale(), w = drawnView.width() * ratio, h = drawnView.height() * ratio;
        g.pose().pushPose();
        g.pose().translate(view.screenX(drawnView.x()) - w / 2, view.screenY(drawnView.z()) - h / 2, 0);
        g.pose().scale((float) w, (float) h, 1);
        g.blit(sheet.id(), 0, 0, 0, 0, 1, 1, 1, 1);
        g.pose().popPose();
    }

    private void chart(GuiGraphics g, List<Mark> marks, double mx, double my) {
        boxes.clear();
        double zoom = view.zoom();
        var target = ClientTownMap.target();
        double shade = 1 - Math.clamp(zoom - 2, 0, 1);
        if (shade > .05) for (var region : atlas.regions()) {
            float size = (float) (38 + 4 * (zoom - 1));
            double[] at = regionSpots.computeIfAbsent(region.id(), id -> regionSpot(region));
            double x = view.screenX(at[0]), y = view.screenY(at[1]);
            brush(g, region.name(), x, y, size, (int) (shade * 255) << 24 | INK & 0xffffff, 0, true);
            if (shade > .4) boxes.add(new double[]{x - size, y - size * .55, x + size, y + size * .55});
        }
        boolean here = overworld();
        double px = here ? view.screenX(minecraft.player.getX()) : -1000, py = here ? view.screenY(minecraft.player.getZ()) : -1000;
        if (target != null && here) route(g, px, py, view.screenX(target.position().x), view.screenY(target.position().z));
        boxes.add(new double[]{px - 9, py - 15, px + 9, py + 15});
        boxes.add(new double[]{0, H - 58, 190, H});
        if (target != null) boxes.add(new double[]{0, 0, 360, 44});

        double physical = density();
        double big = Math.max(1, Math.round(W * physical / 500)), small = Math.max(1, big - 1);
        for (var mark : marks) {
            double x = view.screenX(mark.x), y = view.screenY(mark.z);
            if (x < -20 || x > W + 20 || y < -20 || y > H + 20) continue;
            boolean minor = mark.layer == Layer.SECT && zoom < 2 || mark.layer == Layer.VILLAGE || mark.layer == Layer.MINE;
            double pixel = (minor ? small : big) / physical;
            x = Math.round(x * physical) / physical;
            y = Math.round(y * physical) / physical;
            drawn.add(new Drawn(mark, x, y, mark.icon.width() * pixel / 2, mark.icon.height() * pixel / 2));
            boxes.add(new double[]{x - mark.icon.width() * pixel / 2, y - mark.icon.height() * pixel / 2,
                    x + mark.icon.width() * pixel / 2, y + mark.icon.height() * pixel / 2});
        }
        hovered = at(mx, my);
        for (var spot : drawn) {
            var mark = spot.mark;
            if (mark == hovered || opened != null && opened.id.equals(mark.id) || target != null && target.id().equals(mark.id))
                frame(g, spot.x - spot.halfWidth - 2, spot.y - spot.halfHeight - 2, spot.halfWidth * 2 + 4, spot.halfHeight * 2 + 4, 1.6, RED);
            icon(g, mark.icon, mark.state == AtlasNotes.State.LEAD, spot.x, spot.y, spot.halfWidth * 2 / mark.icon.width(), 1);
            if (mark.state == AtlasNotes.State.DONE) {
                double sx = spot.x + spot.halfWidth * .4, sy = spot.y - spot.halfHeight * 1.24;
                fill(g, sx, sy, 11, 11, HALO);
                fill(g, sx + 1, sy + 1, 9, 9, RED);
                fill(g, sx + 3, sy + 5, 2, 2, HALO);
                fill(g, sx + 4, sy + 6, 2, 2, HALO);
                fill(g, sx + 5, sy + 4, 2, 2, HALO);
                fill(g, sx + 6, sy + 3, 2, 2, HALO);
            }
        }
        for (var spot : drawn.reversed()) label(g, spot, zoom);
        if (here) {
            g.pose().pushPose();
            g.pose().translate(px, py, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-26));
            g.pose().scale(1.25f, 1.25f, 1);
            fill(g, -4.5, -11, 9, 20, 0xfff1ead6);
            fill(g, -1.5, -10, 3, 12, 0xff465e51);
            fill(g, -4, 1, 8, 3, INK);
            fill(g, -.9, 4, 1.8, 3, INK);
            fill(g, -.9, 6.6, 1.8, 2.4, RED);
            g.pose().popPose();
        }
    }

    private void label(GuiGraphics g, Drawn spot, double zoom) {
        var mark = spot.mark;
        if (zoom < mark.namedFrom && mark != hovered) return;
        float size = (float) ((mark.layer == Layer.CITY ? 15 : mark.weight >= 8 ? 14 : 12.5) * (1 + .06 * Math.log(zoom) / Math.log(2)));
        double w = textWidth(mark.name, size) / 2 + 2, h = size * .6;
        double[][] tries = {{spot.x, spot.y + spot.halfHeight + h}, {spot.x, spot.y - spot.halfHeight - h},
                {spot.x + spot.halfWidth + w + 2, spot.y}, {spot.x - spot.halfWidth - w - 2, spot.y}};
        double[] place = null;
        for (double[] t : tries) {
            if (t[0] - w < 0 || t[0] + w > W || t[1] - h < 0 || t[1] + h > H) continue;
            if (boxes.stream().noneMatch(b -> t[0] - w < b[2] && t[0] + w > b[0] && t[1] - h < b[3] && t[1] + h > b[1])) { place = t; break; }
        }
        if (place == null) {
            if (mark != hovered) return;
            place = tries[0];
        }
        boxes.add(new double[]{place[0] - w, place[1] - h, place[0] + w, place[1] + h});
        int color = switch (mark.layer) { case CITY -> 0xff7e3a28; case SECT -> 0xff33505f; default -> mark.state == AtlasNotes.State.LEAD ? RED : INK; };
        text(g, mark.name, place[0], place[1], size, color, 0, true);
    }

    /** 从自己到目标的虚线；目标在图外时在边缘画一个箭头。 */
    private static void route(GuiGraphics g, double x0, double y0, double x1, double y1) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        for (double at = 8; at < length; at += 7) {
            double x = x0 + (x1 - x0) * at / length, y = y0 + (y1 - y0) * at / length;
            if (x >= 0 && y >= 0 && x <= W && y <= H) fill(g, x - .9, y - .9, 1.8, 1.8, 0xd99f4e38);
        }
        if (x1 >= 14 && x1 <= W - 14 && y1 >= 14 && y1 <= H - 14) return;
        double angle = Math.atan2(y1 - H / 2.0, x1 - W / 2.0), cos = Math.cos(angle), sin = Math.sin(angle);
        double reach = Math.min((W / 2.0 - 22) / Math.max(1e-6, Math.abs(cos)), (H / 2.0 - 22) / Math.max(1e-6, Math.abs(sin)));
        g.pose().pushPose();
        g.pose().translate(W / 2.0 + cos * reach, H / 2.0 + sin * reach, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) angle));
        for (int i = 0; i < 18; i++) fill(g, i - 7, -8 + i * 8 / 18.0, 1.2, 16 - i * 16 / 18.0, RED);
        g.pose().popPose();
    }

    /** 州名避开州城和宗门，选定后随地图移动。 */
    private double[] regionSpot(WorldAtlas.Region region) {
        double q = 1 / (view.scale() / view.zoom()), w = 46 * q, h = 25 * q, step = atlas.coreRadius() / 60.0, best = Double.MAX_VALUE;
        double[] spot = {region.x(), region.z()};
        for (int i = -15; i <= 15; i++) for (int j = -13; j <= 13; j++) {
            double x = region.x() + j * step, z = region.z() + i * step, score = Math.hypot(i, j) / 9;
            if (Math.hypot(x, z) > atlas.coreRadius() * .88) score += 5;
            for (var c : atlas.cities()) if (Math.abs(c.x() - x) < w + 52 * q && z + h > c.z() - 15 * q && z - h < c.z() + 34 * q) score += 9;
            for (var c : atlas.sects()) if (Math.abs(c.x() - x) < w + 9 * q && Math.abs(c.z() - z) < h + 9 * q) score += 4;
            if (!regionAt(x, z).equals(region.name())) score += 3;
            if (score < best) {
                best = score;
                spot = new double[]{x, z};
            }
        }
        return spot;
    }

    private static String bearing(double dx, double dz) {
        String[] names = {"东", "东南", "南", "西南", "西", "西北", "北", "东北"};
        return names[Math.floorMod((int) Math.round(Math.atan2(dz, dx) * 4 / Math.PI), 8)];
    }

    private static long far(double dx, double dz) { return Math.round(Math.hypot(dx, dz) / 10) * 10; }

    private void hud(GuiGraphics g, boolean overMap, double mx, double my) {
        boolean here = overworld();
        text(g, "此身所在", 1053, 101, 13, MUTE, -1, false);
        brush(g, here ? regionAt(minecraft.player.getX(), minecraft.player.getZ()) : "异界", 1054, 126, 24, INK, -1, false);
        fill(g, RAIL_X - 1, RAIL_TOP, 2, RAIL_HEIGHT, MUTE);
        double knob = railY(view.zoom());
        frame(g, RAIL_X - 12, knob - 6, 24, 12, 1.2, RED);
        fill(g, RAIL_X - 10, knob - 4, 20, 8, RED);
        fill(g, 1052, 399, 200, 1, LINE);
        fill(g, 1052, 658, 200, 1, LINE);

        int[] steps = {50, 100, 200, 500, 1000, 2000, 5000};
        int step = steps[steps.length - 1];
        for (int s : steps) if (s * view.scale() > W * .07) { step = s; break; }
        double bar = step * view.scale();
        fill(g, 47, 662, bar, 1.5, 0xff5a6559);
        fill(g, 47, 656, 1.5, 7, 0xff5a6559);
        fill(g, 47 + bar - 1.5, 656, 1.5, 7, 0xff5a6559);
        double wx = overMap ? view.worldX(mx) : view.x(), wz = overMap ? view.worldZ(my) : view.z();
        text(g, step + " 格   " + regionAt(wx, wz) + " " + Math.round(wx) + "，" + Math.round(wz), 47, 675, 13.8f, 0xff5a6559, -1, true);

        var target = ClientTownMap.target();
        if (target != null) {
            String label = "追踪 " + target.name();
            if (here) label += "：" + bearing(target.position().x - minecraft.player.getX(), target.position().z - minecraft.player.getZ())
                    + "，约 " + far(target.position().x - minecraft.player.getX(), target.position().z - minecraft.player.getZ()) + " 格";
            double w = textWidth(label, 14.7f), stop = textWidth("停止追踪", 14.7f);
            fill(g, 46, 38, w + stop + 36, 31, 0xf0f6f2e6);
            frame(g, 46, 38, w + stop + 36, 31, 1.2, RED);
            text(g, label, 58, 54, 14.7f, INK, -1, false);
            untrack.visible = true;
            place(untrack, 46 + w + 22, 40, stop + 12, 27);
            text(g, "停止追踪", 58 + w + 12, 54, 14.7f, RED, -1, false);
            if (untrack.isHoveredOrFocused()) fill(g, 58 + w + 12, 63, stop, 1, RED);
        }
        String notice = Util.getMillis() < toastUntil ? toast : !here ? tr("other_dimension").getString()
                : Math.hypot(minecraft.player.getX(), minecraft.player.getZ()) > atlas.coreRadius() + 950 ? tr("outside").getString() : "";
        if (!notice.isEmpty()) {
            double w = textWidth(notice, 16) + 32;
            fill(g, 535 - w / 2, 642, w, 36, 0xee2b342e);
            text(g, notice, 535, 660, 16, 0xfff1ecdc, 0, false);
        }
        if (cardHeight > 0) card(g);
    }

    private void place(net.minecraft.client.gui.components.AbstractWidget widget, double x, double y, double w, double h) {
        widget.setX((int) Math.floor(left + x * scale));
        widget.setY((int) Math.floor(top + y * scale));
        widget.setWidth((int) Math.ceil(w * scale));
        widget.setHeight((int) Math.ceil(h * scale));
    }

    // 卡片

    private boolean overCard(double x, double y) {
        return cardHeight > 0 && x >= cardX && x < cardX + CARD_WIDTH && y >= cardY && y < cardY + cardHeight;
    }

    private void card(GuiGraphics g) {
        fill(g, cardX + 2, cardY + 4, CARD_WIDTH, cardHeight, 0x33282d23);
        fill(g, cardX, cardY, CARD_WIDTH, cardHeight, 0xfff6f2e6);
        frame(g, cardX, cardY, CARD_WIDTH, cardHeight, 1.2, 0xff8c8f7d);
        double x = cardX + 14, y = cardY + 25;
        if (editing != null) {
            brush(g, editing.number() == 0 ? "加标记" : "改标记", x, y, 22, INK, -1, false);
            text(g, regionAt(editing.x(), editing.z()) + " " + editing.x() + "，" + editing.z(), x, y + 25, 14.4f, 0xff5e6759, -1, false);
            fill(g, cardX + 13, cardY + 101, CARD_WIDTH - 26, 31, INK);
            return;
        }
        if (opened == null) return;
        brush(g, opened.title, x, y, 22, INK, -1, false);
        y += 27;
        for (String line : lines(opened)) {
            text(g, line, x, y, 14.4f, line.equals(opened.note) && opened.state != null ? RED : 0xff5e6759, -1, false);
            y += 22;
        }
    }

    private List<String> lines(Mark mark) {
        var out = new ArrayList<String>();
        out.add(mark.kind);
        if (overworld()) {
            double dx = mark.x - minecraft.player.getX(), dz = mark.z - minecraft.player.getZ();
            out.add("在你" + bearing(dx, dz) + "边，直线约 " + far(dx, dz) + " 格");
        }
        if (!mark.note.isEmpty()) out.add(mark.note);
        return out;
    }

    private void clearCard() {
        cardWidgets.forEach(this::removeWidget);
        cardWidgets.clear();
        if (editor != null) removeWidget(editor);
        editor = null;
        editing = null;
        opened = null;
        cardHeight = 0;
        setFocused(null);
    }

    private void placeCard(double x, double y, int tall) {
        cardHeight = tall;
        double at = X + x + 16;
        if (at + CARD_WIDTH > X + W - 6) at = X + x - CARD_WIDTH - 16;
        cardX = (int) Math.clamp(at, 4, AtlasInkPainter.WIDTH - CARD_WIDTH - 4);
        cardY = (int) Math.clamp(Y + y - tall / 2.0, 8, AtlasInkPainter.HEIGHT - tall - 8);
    }

    private double cardButton(double x, double y, String label, boolean main, Runnable action) {
        double w = textWidth(label, 14.7f) + 24;
        cardWidgets.add(addRenderableWidget(new Ink(x, y, w, 30, label, action, (g, on) -> {
            fill(g, x, y, w, 30, main ? on ? 0xff873f2c : RED : on ? 0xffdcd5bd : 0xffe6e1cf);
            frame(g, x, y, w, 30, 1.2, main ? RED : on ? INK : 0xffaeb09c);
            text(g, label, x + w / 2, y + 15, 14.7f, main ? 0xfffbf6e8 : INK, 0, false);
        })));
        return x + w + 7;
    }

    private void open(Drawn spot) {
        clearCard();
        opened = spot.mark;
        var mark = opened;
        int rows = lines(mark).size();
        placeCard(spot.x, spot.y, 48 + rows * 22 + 40);
        double x = cardX + 14, y = cardY + 44 + rows * 22;
        var target = ClientTownMap.target();
        boolean tracking = target != null && target.id().equals(mark.id);
        x = cardButton(x, y, tracking ? "停止追踪" : "追踪", true, () -> {
            if (tracking) ClientTownMap.stop();
            else ClientTownMap.follow(mark.id, mark.name, position(mark));
            clearCard();
        });
        if (mark.layer == Layer.CITY || mark.layer == Layer.SECT) cardButton(x, y, "传送", false, () -> {
            clearCard();
            minecraft.setScreen(new AtlasCityTravelScreen(this, mark.source, regionName(mark.source.regionId()), atlas.fingerprint()));
        });
        if (mark.pin != null) {
            x = cardButton(x, y, "改", false, () -> edit(mark.pin));
            cardButton(x, y, "删除", false, () -> {
                PacketDistributor.sendToServer(new AtlasPinIntent(mark.pin, true));
                clearCard();
            });
        }
    }

    private Vec3 position(Mark mark) {
        double y = mark.y;
        if (mark.pin != null) {
            var map = AtlasTextures.geometry();
            y = map == null ? minecraft.player.getY() : Math.max(atlas.detail().seaLevel(), map.heightAt(mark.x, mark.z)) + 1;
        }
        return new Vec3(mark.x + .5, y, mark.z + .5);
    }

    private static String pinName(String icon) {
        return switch (icon) { case "camp" -> "落脚"; case "herb" -> "药草"; case "ore" -> "矿脉"; case "risk" -> "险地"; case "star" -> "要紧"; default -> "去处"; };
    }

    private void edit(AtlasNotes.Pin pin) {
        clearCard();
        editing = pin;
        editingIcon = pin.icon();
        placeCard(view.screenX(pin.x()), view.screenY(pin.z()), 184);
        for (int i = 0; i < AtlasNotes.ICONS.size(); i++) {
            String icon = AtlasNotes.ICONS.get(i);
            double x = cardX + 13 + i * 38, y = cardY + 62;
            cardWidgets.add(addRenderableWidget(new Ink(x, y, 34, 34, pinName(icon), () -> {
                editingIcon = icon;
                editor.setHint(Component.literal(pinName(icon)));
                setFocused(editor);
            }, (g, on) -> {
                if (icon.equals(editingIcon)) fill(g, x, y, 34, 34, 0xffece5d2);
                if (on || icon.equals(editingIcon)) frame(g, x, y, 34, 34, 1.2, icon.equals(editingIcon) ? RED : 0xffaeb09c);
                icon(g, AtlasIcon.of(icon), false, x + 17, y + 17, 2, 1);
            })));
        }
        int boxHeight = 10;
        editor = new EditBox(PanelFonts.get(), (int) (left + (cardX + 20) * scale), (int) (top + (cardY + 116.5) * scale - boxHeight / 2.0 + 1),
                (int) ((CARD_WIDTH - 40) * scale), boxHeight, Component.literal("标记名称"));
        editor.setBordered(false);
        editor.setMaxLength(AtlasNotes.MAX_NAME);
        editor.setTextColor(0xfff1ecdc);
        editor.setHint(Component.literal(pinName(editingIcon)));
        editor.setValue(pin.name());
        addRenderableWidget(editor);
        setFocused(editor);
        double x = cardButton(cardX + 14, cardY + 142, "保存", true, this::save);
        cardButton(x, cardY + 142, "取消", false, this::clearCard);
    }

    private void save() {
        String name = editor.getValue().strip();
        PacketDistributor.sendToServer(new AtlasPinIntent(new AtlasNotes.Pin(editing.number(), editingIcon,
                name.isEmpty() ? pinName(editingIcon) : name, editing.x(), editing.z()), false));
        clearCard();
    }

    void travelCancelled(WorldAtlas.Marker marker) {
        toast = Component.translatable("screen.yuanxian.atlas.travel.cancelled", marker.name()).getString();
        toastUntil = Util.getMillis() + 3000;
    }

    // 输入

    private Mark at(double x, double y) {
        Mark best = null;
        double nearest = Double.MAX_VALUE;
        for (var spot : drawn) {
            double reach = Math.max(spot.halfWidth, spot.halfHeight) + 5, d = Math.hypot(spot.x - x, spot.y - y);
            if (d < reach && d < nearest + (spot.mark.weight >= 8 ? 2 : 0)) {
                nearest = d;
                best = spot.mark;
            }
        }
        return best;
    }

    private double mapX(double x) { return (x - left) / scale - X; }
    private double mapY(double y) { return (y - top) / scale - Y; }
    private boolean inMap(double x, double y) {
        return AtlasTextures.base() != null && ready() && mapX(x) >= 0 && mapY(y) >= 0 && mapX(x) < W && mapY(y) < H;
    }

    private boolean onRail(double x, double y) {
        double dx = (x - left) / scale - RAIL_X, dy = (y - top) / scale - RAIL_TOP;
        return ready() && Math.abs(dx) < 14 && dy > -4 && dy < RAIL_HEIGHT + 4;
    }

    private void slide(double y) {
        double t = Math.clamp(1 - ((y - top) / scale - RAIL_TOP) / RAIL_HEIGHT, 0, 1);
        flight = null;
        view.zoomAt(Math.pow(AtlasViewport.MAX_ZOOM, t) / view.zoom(), W / 2.0, H / 2.0);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (overCard((x - left) / scale, (y - top) / scale)) return true;
        if (button == 0 && onRail(x, y)) {
            clearCard();
            sliding = true;
            slide(y);
            return true;
        }
        if (!inMap(x, y)) return false;
        flight = null;
        if (button == 0) {
            var mark = at(mapX(x), mapY(y));
            gesture.press(x, y, mark == null ? null : mark.id);
            return true;
        }
        if (button == 1) {
            edit(new AtlasNotes.Pin(0, "flag", "", (int) Math.round(view.worldX(mapX(x))), (int) Math.round(view.worldZ(mapY(y)))));
            return true;
        }
        return false;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && sliding) {
            sliding = false;
            return true;
        }
        if (button == 0 && gesture.held()) {
            var mark = at(mapX(x), mapY(y));
            boolean dragged = gesture.dragged();
            var clicked = gesture.release(x, y, mark == null ? null : mark.id);
            if (clicked.isPresent()) drawn.stream().filter(d -> d.mark == mark).findFirst().ifPresent(this::open);
            else if (!dragged) {
                clearCard();
                long now = Util.getMillis();
                if (now - lastClick < 300 && Math.hypot(x - lastX, y - lastY) < 6) zoomInAt(mapX(x), mapY(y));
                lastClick = now;
                lastX = x;
                lastY = y;
            }
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    /** 双击处留在原位，放大一倍。 */
    private void zoomInAt(double x, double y) {
        double next = Math.min(view.zoom() * 2, AtlasViewport.MAX_ZOOM), keep = view.zoom() / next;
        double wx = view.worldX(x), wz = view.worldZ(y);
        fly(wx + (view.x() - wx) * keep, wz + (view.z() - wz) * keep, next, 260);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && sliding) {
            slide(y);
            return true;
        }
        if (button == 0 && gesture.held()) {
            var delta = gesture.drag(x, y);
            if (gesture.dragged() && cardHeight > 0) clearCard();
            view.pan(delta.x() / scale, delta.y() / scale);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || !inMap(x, y) || overCard((x - left) / scale, (y - top) / scale)) return super.mouseScrolled(x, y, horizontal, vertical);
        gesture.suppressClick();
        clearCard();
        flight = null;
        view.zoomAt(Math.pow(1.25, Math.clamp(vertical, -3, 3)), mapX(x), mapY(y));
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (editor != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                save();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                clearCard();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && cardHeight > 0) {
            clearCard();
            return true;
        }
        if (ClientCultivationKeyMappings.OPEN_PROFILE.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void onClose() {
        gesture.cancel();
        AtlasTextures.closed();
        minecraft.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float tick) { }
}
