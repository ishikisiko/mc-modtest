package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.atlas.ClientAtlasNotes;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import com.example.yuanxian.client.sim.ClientWorldSimState;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.client.townmap.TownMapData;
import com.example.yuanxian.sim.runtime.net.WorldSimQuery;
import com.example.yuanxian.worldplan.atlas.AtlasDetail.PlaceKind;
import com.example.yuanxian.worldplan.atlas.AtlasNotes;
import com.example.yuanxian.worldplan.atlas.AtlasPinIntent;
import com.example.yuanxian.worldplan.atlas.AtlasRelief;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.example.yuanxian.worldplan.travel.AtlasCityTravelRules;
import com.example.yuanxian.network.AtlasCityTravelPayload;
import com.example.yuanxian.network.AtlasSectTravelPayload;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 地图：八州舆图和所在州城。舆图用图上单位，见 AtlasRelief。 */
final class MapPage extends MenuPage {
    /** 整个天下刚好放进画面时，一图上单位占多少设计稿像素。 */
    static final double K0 = .0665;
    private static final double MOST = 12, LEAST = .9;

    private enum Layer {
        CITY("州城", "city", 0, 21), SECT("宗门", "torii", 0, 14), WONDER("奇观", "stair", 0, 18), SITE("古迹", "tomb", 0, 15),
        VILLAGE("村落", "inn", 2, 12), CAVERN("大矿洞", "cave", 1.7, 14), MINE("矿口", "mine", 3.4, 11), ARENA("首领", "skull", 1.7, 14),
        ROAD("官道", "road", 0, 0), PIN("我的标记", "flag", 0, 14);

        final String label, icon;
        /** 从这一倍率起显示。 */
        final double from, size;

        Layer(String label, String icon, double from, double size) {
            this.label = label;
            this.icon = icon;
            this.from = from;
            this.size = size;
        }
    }

    /** x、z 是世界坐标。source 为州城或宗门时可以传送。 */
    private record Mark(String id, Layer layer, String icon, String name, String title, String kind, String note, double x, double y, double z,
                        double namedFrom, WorldAtlas.Marker source, AtlasNotes.State state, AtlasNotes.Pin pin) { }
    private record Dot(Mark mark, double x, double y, double r) { }
    private record Flight(double x, double z, double k, double toX, double toZ, double toK, long start, int millis) { }

    private static final Set<Layer> SHOWN = EnumSet.allOf(Layer.class);
    private static double x, z, k = K0;
    private static String picked = "";
    private static boolean city;

    private final Field name = new Field(AtlasNotes.MAX_NAME);
    private final Map<String, double[]> names = new HashMap<>();
    private WorldAtlas atlas;
    private byte[] cells;
    private List<Mark> marks = List.of();
    private List<Dot> dots = List.of();
    private Flight flight;
    private double[] aim;
    private AtlasNotes.Pin editing;
    private String editingIcon = "flag";
    private int place;
    private boolean pressed, dragged;
    private long clickedAt;
    private Dot over;
    private Board.Spot spot;

    MapPage(HMenuScreen menu) { super(menu); }

    // 数据

    private boolean ready() { return atlas != null && atlas.status() == WorldAtlas.Status.READY; }
    private static boolean overworld() {
        return mc().player != null && mc().level != null && mc().level.dimension().equals(Level.OVERWORLD);
    }
    private double unit() { return atlas.coreRadius() / AtlasRelief.CORE; }
    private double u(double world) { return world / unit(); }

    @Override void open() {
        ClientWorldSimState.request(WorldSimQuery.atlas());
        if (ClientTownMap.view() == null) city = false;
    }

    @Override void leave() {
        editing = null;
        name.focus(false);
        flight = null;
    }

    /** 从别的页翻过来，对准一处。 */
    void aim(double worldX, double worldZ) {
        aim = new double[]{worldX, worldZ};
        city = false;
        editing = null;
    }

    @Override void tick() {
        var latest = ClientWorldSimState.latest(WorldSimQuery.atlas()).map(s -> s.atlas()).orElse(null);
        if (latest != null && latest != atlas) {
            if (atlas == null || !atlas.fingerprint().equals(latest.fingerprint())) names.clear();
            atlas = latest;
            cells = ready() ? atlas.cells() : null;
        }
        if (atlas == null || atlas.status() == WorldAtlas.Status.LOADING) ClientWorldSimState.request(WorldSimQuery.atlas());
    }

    @Override void frame(Ui ui) {
        if (!ready()) return;
        Terrain.prepare(atlas);
        if (aim != null) {
            double[] to = aim;
            aim = null;
            marks = marks();
            marks.stream().filter(m -> Math.hypot(m.x - to[0], m.z - to[1]) < 160).min(Comparator.comparingDouble(m -> Math.hypot(m.x - to[0], m.z - to[1])))
                    .ifPresent(m -> picked = m.id);
            fly(u(to[0]), u(to[1]), Math.max(k, K0 * 4), 620);
        }
        if (flight == null) return;
        double t = Math.clamp((Util.getMillis() - flight.start) / (double) flight.millis, 0, 1), e = t < .5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
        look(flight.x + (flight.toX - flight.x) * e, flight.z + (flight.toZ - flight.z) * e, flight.k * Math.pow(flight.toK / flight.k, e));
        if (t >= 1) flight = null;
    }

    private void look(double nextX, double nextZ, double nextK) {
        k = Math.clamp(nextK, K0 * LEAST, K0 * MOST);
        x = Math.clamp(nextX, -7300, 7300);
        z = Math.clamp(nextZ, -7300, 7300);
    }

    private void fly(double toX, double toZ, double toK, int millis) {
        flight = new Flight(x, z, k, toX, toZ, Math.clamp(toK, K0 * LEAST, K0 * MOST), Util.getMillis(), millis);
    }

    private double sx(double world) { return menu.skin().mapX + (u(world) - x) * k; }
    private double sy(double world) { return menu.skin().mapY + (u(world) - z) * k; }
    private double wx(double px) { return ((px - menu.skin().mapX) / k + x) * unit(); }
    private double wz(double py) { return ((py - menu.skin().mapY) / k + z) * unit(); }

    private String region(String id) { return atlas.regions().stream().filter(r -> r.id().equals(id)).map(WorldAtlas.Region::name).findFirst().orElse(id); }

    private String regionAt(double worldX, double worldZ) {
        int n = atlas.resolution(), cx = (int) Math.round((worldX + atlas.radius()) / (2.0 * atlas.radius()) * (n - 1)), cz = (int) Math.round((worldZ + atlas.radius()) / (2.0 * atlas.radius()) * (n - 1));
        if (cx < 0 || cz < 0 || cx >= n || cz >= n) return "外域";
        int at = cells[cz * n + cx] & 127;
        return at == 0 ? "外域" : atlas.regions().get(at - 1).name();
    }

    private static String ruin(String kind) {
        return switch (kind) { case "pagoda" -> "pagoda"; case "fort" -> "fort"; default -> "tomb"; };
    }

    private static String pinIcon(String icon) {
        return switch (icon) { case "camp" -> "lantern"; case "herb" -> "herb"; case "ore" -> "mine"; case "risk" -> "skull"; case "star" -> "star"; default -> "flag"; };
    }

    private static String pinName(String icon) {
        return switch (icon) { case "camp" -> "落脚"; case "herb" -> "药草"; case "ore" -> "矿脉"; case "risk" -> "险地"; case "star" -> "要紧"; default -> "去处"; };
    }

    private List<Mark> marks() {
        var out = new ArrayList<Mark>();
        for (var each : atlas.detail().places()) {
            var layer = switch (each.kind()) { case VILLAGE -> Layer.VILLAGE; case CAVERN -> Layer.CAVERN; case MINE -> Layer.MINE; case WONDER -> Layer.WONDER; case ARENA -> Layer.ARENA; };
            String note = switch (each.kind()) {
                case VILLAGE -> "官道边的村子，能歇脚。";
                case CAVERN -> "竖井经三层矿道，直通洞厅。";
                case MINE -> "井楼下行 45 格，分三层矿道。";
                case WONDER -> "自登阶镇起步，经五座战台上到峰顶。";
                case ARENA -> Component.translatable("entity.yuanxian." + each.opponent()).getString() + "守在这里。";
            };
            boolean great = each.kind() == PlaceKind.CAVERN || each.kind() == PlaceKind.WONDER || each.kind() == PlaceKind.ARENA;
            out.add(new Mark(each.id(), layer, layer.icon, each.name(), each.name(), region(each.regionId()) + "　" + layer.label, note, each.x(), each.y(), each.z(),
                    great ? 0 : layer == Layer.VILLAGE ? 3 : 5.5, each, null, null));
        }
        for (var each : atlas.sects()) out.add(new Mark(each.id(), Layer.SECT, Sects.icon(each.name()), each.name(), each.name(), region(each.regionId()) + "　宗门", "", each.x(), each.y(), each.z(), 1.7, each, null, null));
        var notes = ClientAtlasNotes.get();
        for (var each : notes.ruins()) {
            String note = switch (each.state()) {
                case LEAD -> "罗盘记下的地方，还没去过。";
                case SEEN -> "去过了，赤匣还没全打开。";
                case DONE -> "三只赤匣都打开了。";
            };
            out.add(new Mark(each.id(), Layer.SITE, ruin(each.kind()), each.name(), each.title(), region(each.regionId()) + "　" + (each.layout().isEmpty() ? "古迹" : each.layout()), note,
                    each.x(), each.y(), each.z(), 0, each, each.state(), null));
        }
        for (var each : atlas.cities()) out.add(new Mark(each.id(), Layer.CITY, "city", each.name().substring(each.name().indexOf('·') + 1), each.name().substring(each.name().indexOf('·') + 1),
                region(each.regionId()) + "　州城", "", each.x(), each.y(), each.z(), 0, each, null, null));
        for (var each : notes.pins()) out.add(new Mark(each.id(), Layer.PIN, pinIcon(each.icon()), each.name(), each.name(), regionAt(each.x(), each.z()) + "　我的标记", "", each.x(), 0, each.z(), 0, null, null, each));
        return out;
    }

    private Mark picked() {
        for (var mark : marks) if (mark.id.equals(picked)) return mark;
        var target = ClientTownMap.target();
        if (target != null) for (var mark : marks) if (mark.id.equals(target.id())) return mark;
        double px = overworld() ? mc().player.getX() : 0, pz = overworld() ? mc().player.getZ() : 0;
        return marks.stream().filter(m -> m.layer == Layer.CITY).min(Comparator.comparingDouble(m -> Math.hypot(m.x - px, m.z - pz))).orElse(null);
    }

    // 底图

    private double[] town(ClientTownMap.View view) {
        var skin = menu.skin();
        double scale = Math.min(900.0 / view.data().depth(), 960.0 / view.data().width()), w = view.data().width() * scale, h = view.data().depth() * scale;
        return new double[]{(skin.map[0] + skin.map[2] - w) / 2, 560 - h / 2, w, h, scale};
    }

    @Override Stage.View view() {
        var town = city ? ClientTownMap.view() : null;
        if (town != null) {
            double[] t = town(town);
            return new Stage.View(0, 0, 1, true, false, t[0], t[1], t[2], t[3]);
        }
        return new Stage.View(x, z, k, false, SHOWN.contains(Layer.ROAD), 0, 0, 0, 0);
    }

    @Override int texture() {
        var town = city ? ClientTownMap.view() : null;
        if (town == null) return Terrain.texture();
        var texture = mc().getTextureManager().getTexture(town.data().texture());
        texture.setFilter(true, false);
        return texture.getId();
    }

    // 排版

    @Override void build(Board b, PanelContext c) {
        double left = b.skin.left, q = left + 1200;
        var town = ClientTownMap.view();
        if (town == null) city = false;
        b.panel(left + 1160, 64, 500, 952);
        tab(b, left + 30, "天下", !city, () -> city = false);
        if (town != null) tab(b, left + 116, town.data().name(), city, () -> {
            city = true;
            editing = null;
        });
        if (city) {
            town(b, q, town);
            return;
        }
        if (!ready() || Terrain.relief() == null) {
            String key = atlas == null || atlas.status() == WorldAtlas.Status.LOADING ? "正在展开舆图" : Terrain.failed() || atlas.status() == WorldAtlas.Status.FAILED ? "舆图展不开，日志里有原因。"
                    : atlas.status() == WorldAtlas.Status.UNAVAILABLE ? "这个世界没有八州，也就没有舆图。" : "正在描山画海";
            b.dim(b.skin.mapX, 540, key, 28).centre().middle();
            return;
        }
        marks = marks();
        b.live.add(this::chart);
        for (var layer : Layer.values()) {
            double at = left + 34 + layer.ordinal() * 62;
            boolean on = SHOWN.contains(layer), far = on && k / K0 < layer.from;
            b.node(at, 960, 25, layer.icon, Node.PLAIN.zoom(1.3).on(on && !far).dim(!on));
            b.circle(at, 960, 29).tip(() -> {
                var tip = Tip.of((on ? "隐藏" : "显示") + layer.label);
                return far ? tip.dim("再放大一些才看得到") : tip;
            }).click(() -> {
                if (!SHOWN.remove(layer)) SHOWN.add(layer);
            });
        }
        double tools = b.skin.map[2] - 68;
        String[] icons = {"plus", "minus", "locate"}, tips = {"放大", "缩小", "回到自己"};
        Runnable[] acts = {() -> fly(x, z, k * 1.6, 260), () -> fly(x, z, k / 1.6, 260), this::home};
        for (int i = 0; i < 3; i++) {
            b.node(tools, 832 + i * 64, 26, icons[i], Node.PLAIN.zoom(1).solid("#e8e4dd"));
            b.circle(tools, 832 + i * 64, 30).tip(tips[i]).click(acts[i]);
        }
        if (editing != null) edit(b, q);
        else mark(b, q, picked());
    }

    private void home() {
        if (overworld()) fly(u(mc().player.getX()), u(mc().player.getZ()), Math.max(k, K0 * 2.2), 620);
    }

    private static void tab(Board b, double x, String name, boolean on, Runnable click) {
        b.text(x, 86, name, 30).plate().color(on ? Board.ACCENT : Tip.argb(b.skin.dim));
        var spot = b.spot(x - 12, 78, name.length() * 30 + 24, 50);
        if (!on) spot.click(click);
    }

    private static String bearing(double dx, double dz) {
        String[] names = {"东", "东南", "南", "西南", "西", "西北", "北", "东北"};
        return names[Math.floorMod((int) Math.round(Math.atan2(dz, dx) * 4 / Math.PI), 8)];
    }

    private static String way(double toX, double toZ) {
        if (!overworld()) return "不在主世界";
        double dx = toX - mc().player.getX(), dz = toZ - mc().player.getZ(), far = Math.hypot(dx, dz);
        return far < 12 ? "就在脚下" : "往" + bearing(dx, dz) + " " + Math.round(far) + " 格";
    }

    private static Tip tip(Mark mark) {
        var tip = Tip.of(mark.title, mark.kind, Board.ACCENT).icon(mark.icon);
        if (!mark.note.isEmpty()) tip.text(mark.note);
        return tip.pair("离你", way(mark.x, mark.z)).pair("坐标", Math.round(mark.x) + "，" + Math.round(mark.z));
    }

    private void mark(Board b, double q, Mark mark) {
        if (mark == null) return;
        double middle = q + 210;
        b.node(middle, 226, 104, mark.icon, Node.PLAIN.large().zoom(1.2).dim(mark.state == AtlasNotes.State.LEAD));
        b.text(middle, 352, mark.title, 50).title().centre().shrink(430);
        b.dim(middle, 430, mark.kind, 25).centre();
        b.line(q, 500, q + 420, 500);
        double y = 548;
        if (!mark.note.isEmpty()) {
            b.text(q + 4, 526, mark.note, 23).within(412).lines(2).color(Board.SOFT);
            y = 636;
        }
        b.icon("trail", q + 26, y, 42);
        b.text(q + 72, y, way(mark.x, mark.z), 28).middle().shrink(340);
        b.icon("locate", q + 26, y + 74, 42, Layers.Icon.PLAIN.raised(.2).in("#e8e4dd"));
        b.text(q + 72, y + 74, Math.round(mark.x) + "，" + Math.round(mark.z), 28).middle();
        var target = ClientTownMap.target();
        boolean tracking = target != null && target.id().equals(mark.id);
        record Act(String icon, String label, String note, boolean on, Runnable run) { }
        var acts = new ArrayList<Act>();
        boolean canTravel = mc().player != null && AtlasCityTravelRules.bundled().allows(
                mc().player.getGameProfile().getName(), mc().player.isCreative(), mc().player.hasPermissions(2));
        if (canTravel && (mark.layer == Layer.CITY || mark.layer == Layer.SECT))
            acts.add(new Act("go", "传送", "传送到入口附近的安全处", false, () -> travel(mark)));
        acts.add(new Act("target", tracking ? "停止" : "追踪", tracking ? "停止追踪" : "在画面上方指方向", tracking, () -> {
            if (tracking) ClientTownMap.stop();
            else ClientTownMap.follow(mark.id, mark.name, position(mark));
        }));
        if (mark.source instanceof WorldAtlas.Sect sect) acts.add(new Act("world", "门中", "翻到天下页看这家宗门", false, () -> menu.sect(sect.sectId())));
        if (mark.pin != null) {
            acts.add(new Act("quill", "改名", "改名字和图样", false, () -> edit(mark.pin)));
            acts.add(new Act("cross", "删除", "删掉这个标记", false, () -> PacketDistributor.sendToServer(new AtlasPinIntent(mark.pin, true))));
        } else acts.add(new Act("flag", "标记", "在这里插一个自己的标记", false, () -> edit(new AtlasNotes.Pin(0, "flag", "", (int) Math.round(mark.x), (int) Math.round(mark.z)))));
        double w = (420 - (acts.size() - 1) * 14.0) / acts.size();
        b.line(q, 764, q + 420, 764);
        for (int i = 0; i < acts.size(); i++) {
            var act = acts.get(i);
            double ax = q + i * (w + 14);
            b.button(ax, 808, w, 120, act.on);
            b.icon(act.icon, ax + w / 2, 850, 48);
            b.text(ax + w / 2, 884, act.label, 23).centre().color(act.on ? Board.ACCENT : 0xffe8e4dd);
            b.spot(ax, 808, w, 120).tip(act.note).click(act.run);
        }
        String notice = !overworld() ? "你在别的维度，这是主世界的舆图。" : Math.hypot(mc().player.getX(), mc().player.getZ()) > atlas.coreRadius() + 950 ? "你已经走出图外。" : "";
        if (!notice.isEmpty()) b.dim(middle, 968, notice, 22).centre();
    }

    private void travel(Mark mark) {
        menu.popup(new Popup("传送到" + mark.name + "？", menu.mouseX() - 220, 620, 1, List.of(
                new Popup.Entry("go", "传送", "落在入口附近的安全处", true, null, () -> {
                    if (mc().getConnection() == null) return;
                    if (mark.source instanceof WorldAtlas.Sect sect) PacketDistributor.sendToServer(new AtlasSectTravelPayload(sect.sectId(), atlas.fingerprint()));
                    else PacketDistributor.sendToServer(new AtlasCityTravelPayload(mark.source.id(), atlas.fingerprint()));
                    // 准备要几秒，结果写在聊天栏，收起面板才看得到。
                    menu.onClose();
                }), new Popup.Entry("back", "不去了", "", true, null, () -> { }))));
    }

    private Vec3 position(Mark mark) {
        var relief = Terrain.relief();
        double y = mark.pin == null ? mark.y : relief == null ? mc().player.getY() : Math.max(atlas.detail().seaLevel(), relief.heightAt(mark.x, mark.z)) + 1;
        return new Vec3(mark.x + .5, y, mark.z + .5);
    }

    // 改标记

    private void edit(AtlasNotes.Pin pin) {
        editing = pin;
        editingIcon = pin.icon();
        name.set(pin.name());
        name.focus(true);
    }

    private void save() {
        String text = name.text.strip();
        PacketDistributor.sendToServer(new AtlasPinIntent(new AtlasNotes.Pin(editing.number(), editingIcon, text.isEmpty() ? pinName(editingIcon) : text, editing.x(), editing.z()), false));
        SHOWN.add(Layer.PIN);
        editing = null;
        name.focus(false);
    }

    private void edit(Board b, double q) {
        b.node(q + 210, 226, 104, pinIcon(editingIcon), Node.PLAIN.large().zoom(1.2).rim(b.skin.accent));
        b.text(q + 210, 352, editing.number() == 0 ? "插个标记" : "改标记", 50).title().centre();
        b.dim(q + 210, 430, regionAt(editing.x(), editing.z()) + "　" + editing.x() + "，" + editing.z(), 25).centre();
        b.line(q, 500, q + 420, 500);
        for (int i = 0; i < AtlasNotes.ICONS.size(); i++) {
            String icon = AtlasNotes.ICONS.get(i);
            double at = q + i * 71.2;
            b.tile(at, 534, 64, 64, icon.equals(editingIcon) ? Tile.ON : Tile.PLAIN);
            b.icon(pinIcon(icon), at + 32, 566, 42);
            b.spot(at, 534, 64, 64).tip(pinName(icon)).click(() -> editingIcon = icon);
        }
        b.tile(q, 632, 420, 62, name.focused ? Tile.ON : Tile.PLAIN);
        String hint = pinName(editingIcon);
        b.live.add(ui -> name.draw(ui, q + 20, 663, 380, 27, hint));
        b.spot(q, 632, 420, 62).click(() -> name.focus(true));
        b.button(q, 808, 203, 72, true);
        b.text(q + 101, 844, "保存", 27).centre().middle().color(Board.ACCENT);
        b.spot(q, 808, 203, 72).click(this::save);
        b.button(q + 217, 808, 203, 72, false);
        b.text(q + 318, 844, "不改了", 27).centre().middle();
        b.spot(q + 217, 808, 203, 72).click(() -> {
            editing = null;
            name.focus(false);
        });
    }

    // 标记和名字，每帧跟着镜头走

    private record Medal(int r, boolean lacquer, boolean on, String rim) { }

    static void medal(Ui ui, Skin skin, String icon, double x, double y, double r, boolean on, String rim, boolean faded) {
        int size = Math.max(6, ui.pixels(r));
        var key = new Medal(size, skin.lacquer(), on, rim);
        ui.sprite(Sprites.get(key, () -> {
            int n = size + 5;
            var image = new BufferedImage(2 * n, 2 * n, BufferedImage.TYPE_INT_ARGB);
            var g = Sprites.brush(image);
            g.setPaint(new RadialGradientPaint(n, n + 1.5f, n, new float[]{.72f, 1}, new Color[]{new Color(0, 0, 0, 170), new Color(0, 0, 0, 0)}));
            g.fill(Draw.circle(n, n, n));
            double line = Math.max(1.6, size * .13);
            Color edge = rim != null ? Color.decode(rim) : on ? Color.decode(skin.accent) : new Color(skin.lacquer() ? 0xc3b48f : 0xcfae74);
            g.setPaint(new LinearGradientPaint(n - size, n - size, n + size, n + size, new float[]{0, .5f, 1},
                    new Color[]{new Color(Math.min(255, edge.getRed() + 34), Math.min(255, edge.getGreen() + 34), Math.min(255, edge.getBlue() + 30)), edge, edge.darker().darker()}));
            g.fill(Draw.circle(n, n, size));
            g.setPaint(new RadialGradientPaint(n, n + size * .5f, size * 1.5f, new float[]{0, 1},
                    skin.lacquer() ? new Color[]{new Color(0x33262d), new Color(0x0c080a)} : new Color[]{new Color(0x37322a), new Color(0x100e0b)}));
            g.fill(Draw.circle(n, n, size - line));
            g.setPaint(new Color(0, 0, 0, 120));
            g.setStroke(new BasicStroke(1));
            g.draw(Draw.circle(n, n, size - line));
            g.dispose();
            return image;
        }), x, y, faded ? 0xa0ffffff : -1);
        ui.icon(icon, x, y, r * 1.36, 0, faded ? .5 : 1);
    }

    private void chart(Ui ui) {
        var skin = menu.skin();
        double[] m = skin.map;
        double zoom = k / K0, grow = Math.min(1.35, .9 + .14 * zoom);
        ui.clip(m[0], m[1], m[2] - m[0], m[3] - m[1]);
        // 州名垫在标记下面，拉近后淡去。
        double shade = Math.clamp(1 - (zoom - 3.2) / 1.6, 0, 1);
        if (shade > .03) for (var region : atlas.regions()) {
            double[] at = names.computeIfAbsent(region.id(), id -> clear(region));
            double size = zoom > 1.6 ? 54 : 40, w = ui.measure(region.name(), size, true);
            ui.halo(region.name(), sx(at[0]) - w / 2, Ui.baseline(sy(at[1]), size, true), size, true, (int) (shade * 215) << 24 | 0xe9e0cc);
        }
        var target = ClientTownMap.target();
        boolean here = overworld();
        double px = here ? sx(mc().player.getX()) : 0, py = here ? sy(mc().player.getZ()) : 0;
        if (here && target != null) {
            double tx = sx(target.position().x), ty = sy(target.position().z), length = Math.hypot(tx - px, ty - py);
            for (double at = 22; at < length - 14 && at < 4000; at += 13) {
                double dx = px + (tx - px) * at / length, dy = py + (ty - py) * at / length;
                if (dx > m[0] && dx < m[2] && dy > m[1] && dy < m[3]) ui.circle(dx, dy, 2.2, Tip.argb(skin.me) & 0xb0ffffff);
            }
        }
        var chosen = editing == null ? picked() : null;
        var now = new ArrayList<Dot>();
        for (var mark : marks) {
            if (!SHOWN.contains(mark.layer) || zoom < mark.layer.from) continue;
            double r = mark.layer.size * grow + (chosen != null && mark.id.equals(chosen.id) ? 4 : 0), sx = sx(mark.x), sy = sy(mark.z);
            if (sx > m[0] - r && sx < m[2] + r && sy > m[1] - r && sy < m[3] + r) now.add(new Dot(mark, sx, sy, r));
        }
        now.sort(Comparator.comparingInt(d -> chosen != null && d.mark.id.equals(chosen.id) ? 9 : switch (d.mark.layer) { case CITY -> 5; case PIN -> 6; case SITE -> 4; case WONDER -> 3; default -> 1; }));
        for (var dot : now) {
            boolean on = chosen != null && dot.mark.id.equals(chosen.id);
            medal(ui, skin, dot.mark.icon, dot.x, dot.y, dot.r, on, dot.mark.pin != null ? "#f0705c" : null, dot.mark.state == AtlasNotes.State.LEAD);
            if (dot.mark.state == AtlasNotes.State.DONE) {
                ui.circle(dot.x + dot.r * .75, dot.y - dot.r * .75, 7, 0xff14100f);
                ui.circle(dot.x + dot.r * .75, dot.y - dot.r * .75, 4.6, 0xff8fe0c8);
            }
        }
        if (editing != null) medal(ui, skin, pinIcon(editingIcon), sx(editing.x()), sy(editing.z()), 19, true, "#f0705c", false);
        dots = now;
        if (here) {
            int me = Tip.argb(skin.me);
            ui.circle(px, py, 12, me & 0x30ffffff);
            ui.circle(px, py, 6, me);
            ui.ring(px, py, 14, 2, me & 0x90ffffff);
            ui.ring(px, py, 24, 1.5, me & 0x48ffffff);
        }
        names(ui, skin, zoom, chosen, px, py);
        if (menu.free() && inside(menu.mouseX(), menu.mouseY())) {
            double wx = wx(menu.mouseX()), wz = wz(menu.mouseY());
            String text = regionAt(wx, wz) + "  " + Math.round(wx) + "，" + Math.round(wz);
            double w = ui.measure(text, 19, false);
            ui.round(m[2] - 40 - w, m[1] + 24, w + 20, 32, 5, 0x9c0d090b);
            ui.text(text, m[2] - 30 - w, Ui.baseline(m[1] + 40, 19, false), 19, false, Tip.argb(skin.dim));
        }
        ui.unclip();
    }

    /** 先放要紧的，四个方向里挑一个不压别人的，挑不到就不写。 */
    private void names(Ui ui, Skin skin, double zoom, Mark chosen, double px, double py) {
        double[] m = skin.map;
        var boxes = new ArrayList<double[]>();
        boxes.add(new double[]{skin.left - 20, 918, 660, 90});
        boxes.add(new double[]{skin.left, 64, 300, 74});
        boxes.add(new double[]{m[2] - 112, 790, 100, 210});
        boxes.add(new double[]{px - 14, py - 14, 28, 28});
        var order = new ArrayList<>(dots);
        order.sort(Comparator.comparingInt(d -> chosen != null && d.mark.id.equals(chosen.id) ? 0 : switch (d.mark.layer) { case CITY -> 1; case WONDER -> 2; case PIN -> 3; case SITE -> 4; default -> 5; }));
        for (var dot : order) {
            boolean on = chosen != null && dot.mark.id.equals(chosen.id);
            if (!on && zoom < dot.mark.namedFrom) continue;
            double size = on ? 23 : 21, w = ui.measure(dot.mark.name, size, false) + 18, h = 30, r = dot.r + 5;
            double[][] tries = {{dot.x - w / 2, dot.y + r}, {dot.x - w / 2, dot.y - r - h}, {dot.x + r, dot.y - h / 2}, {dot.x - r - w, dot.y - h / 2}};
            double[] at = null;
            for (double[] t : tries) {
                if (t[0] < m[0] || t[0] + w > m[2] || t[1] < m[1] || t[1] + h > m[3]) continue;
                if (boxes.stream().anyMatch(o -> hit(o, t[0], t[1], w, h))) continue;
                if (dots.stream().anyMatch(o -> o != dot && hit(new double[]{o.x - o.r, o.y - o.r, 2 * o.r, 2 * o.r}, t[0], t[1], w, h))) continue;
                at = t;
                break;
            }
            if (at == null && !on) continue;
            if (at == null) at = tries[0];
            boxes.add(new double[]{at[0], at[1], w, h});
            ui.round(at[0], at[1] + 1, w, h - 2, 5, 0xbc0d090b);
            ui.text(dot.mark.name, at[0] + 9, Ui.baseline(at[1] + h / 2, size, false), size, false, on ? Board.ACCENT : dot.mark.state == AtlasNotes.State.LEAD ? 0xffbdb6b4 : 0xffe8e4dd);
        }
    }

    private static boolean hit(double[] o, double x, double y, double w, double h) { return x < o[0] + o[2] && o[0] < x + w && y < o[1] + o[3] && o[1] < y + h; }

    /** 州名找一处离州心不远、又不压城和宗门的地方。返回世界坐标。 */
    private double[] clear(WorldAtlas.Region region) {
        double q = 1 / K0 * unit(), w = 46 * q, h = 26 * q, step = atlas.coreRadius() / 60.0, best = Double.MAX_VALUE;
        double[] spot = {region.x(), region.z()};
        for (int i = -15; i <= 15; i++) for (int j = -13; j <= 13; j++) {
            double tx = region.x() + j * step, tz = region.z() + i * step, score = Math.hypot(i, j) / 9;
            if (Math.hypot(tx, tz) > atlas.coreRadius() * .86) score += 5;
            for (var c : atlas.cities()) if (Math.abs(c.x() - tx) < w + 60 * q && tz + h > c.z() - 58 * q && tz - h < c.z() + 60 * q) score += 9;
            for (var c : atlas.sects()) if (Math.abs(c.x() - tx) < w + 14 * q && Math.abs(c.z() - tz) < h + 14 * q) score += 4;
            if (!regionAt(tx, tz).equals(region.name())) score += 3;
            if (score < best) {
                best = score;
                spot = new double[]{tx, tz};
            }
        }
        return spot;
    }

    // 城里

    private static String icon(TownMapData.Service service) {
        return switch (service) { case APOTHECARY -> "herb"; case SMITH -> "anvil"; case INN -> "inn"; case GUIDE -> "lantern"; case TIANHENG -> "scale"; };
    }

    private void town(Board b, double q, ClientTownMap.View view) {
        var data = view.data();
        double[] t = town(view);
        var places = data.places();
        place = Math.clamp(place, 0, places.size() - 1);
        b.text(q + 210, 104, data.name(), 46).title().centre().shrink(430);
        var target = ClientTownMap.target();
        for (int i = 0; i < places.size(); i++) {
            var each = places.get(i);
            boolean on = i == place;
            int index = i;
            double x = t[0] + each.entry().getX() * t[4], y = t[1] + each.entry().getZ() * t[4], ty = 190 + i * 92;
            b.node(x, y, on ? 26 : 21, icon(each.service()), Node.PLAIN.marked().on(on));
            b.text(x, y + (on ? 32 : 27), each.service().label, 21).centre().plate().color(on ? Board.ACCENT : 0xffe8e4dd);
            b.circle(x, y, 28).tip(() -> tip(view, each)).click(() -> place = index);
            b.tile(q, ty, 420, 78, on ? Tile.ON : Tile.PLAIN);
            b.icon(icon(each.service()), q + 44, ty + 39, 46);
            b.text(q + 88, ty + 25, each.name(), 26).middle().shrink(230);
            b.dim(q + 88, ty + 56, each.service().label, 19).middle();
            var entry = view.worldEntry(each);
            if (overworld()) b.text(q + 398, ty + 39, Math.round(Math.sqrt(mc().player.blockPosition().distSqr(entry))) + " 格", 22).middle().right();
            b.spot(q, ty, 420, 78).tip(() -> tip(view, each)).click(() -> place = index);
        }
        var now = places.get(place);
        b.text(q, 680, now.service().description, 25).within(420).lines(4).color(Board.SOFT);
        boolean tracking = target != null && target.place() == now;
        b.button(q, 928, 420, 60, tracking);
        b.icon("target", q + (tracking ? 134 : 164), 958, 32);
        b.text(q + 230, 958, tracking ? "停止追踪" : "追踪", 27).centre().middle().color(tracking ? Board.ACCENT : 0xffe8e4dd);
        b.spot(q, 928, 420, 60).click(() -> {
            if (tracking) ClientTownMap.stop();
            else ClientTownMap.follow(view, now);
        });
        b.live.add(ui -> {
            if (!overworld()) return;
            double x = (mc().player.getX() - view.location().origin().getX()) * t[4], y = (mc().player.getZ() - view.location().origin().getZ()) * t[4];
            if (x < 0 || y < 0 || x > t[2] || y > t[3]) return;
            int me = Tip.argb(b.skin.me);
            ui.circle(t[0] + x, t[1] + y, 7, me);
            ui.ring(t[0] + x, t[1] + y, 16, 2, me & 0x90ffffff);
        });
    }

    private static Tip tip(ClientTownMap.View view, TownMapData.Place each) {
        var entry = view.worldEntry(each);
        return Tip.of(each.name(), each.service().label, Board.ACCENT).icon(icon(each.service())).text(each.service().description).pair("离你", way(entry.getX(), entry.getZ()));
    }

    // 操作

    private boolean inside(double px, double py) {
        double[] m = menu.skin().map;
        return !city && ready() && px >= m[0] && py >= m[1] && px < m[2] && py < m[3];
    }

    private Dot dot(double px, double py) {
        Dot best = null;
        double near = Double.MAX_VALUE;
        for (var each : dots) {
            double d = Math.hypot(each.x - px, each.y - py);
            if (d < each.r + 4 && d < near) {
                near = d;
                best = each;
            }
        }
        return best;
    }

    /** 标记随镜头移动，热区现找。 */
    @Override Board.Spot over(double px, double py) {
        var next = city || !inside(px, py) ? null : dot(px, py);
        if (next == null) {
            over = null;
            return spot = null;
        }
        if (over == null || !over.equals(next)) {
            over = next;
            spot = new Board.Spot(next.x - next.r - 2, next.y - next.r - 2, 2 * next.r + 4, 2 * next.r + 4, true).tip(() -> tip(next.mark)).click(() -> pick(next.mark));
        }
        return spot;
    }

    private void pick(Mark mark) {
        picked = mark.id;
        editing = null;
        name.focus(false);
    }

    @Override boolean press(double px, double py, int button) {
        if (editing != null && button == 0) name.focus(false);
        if (!inside(px, py)) return false;
        if (button == 1) {
            edit(new AtlasNotes.Pin(0, "flag", "", (int) Math.round(wx(px)), (int) Math.round(wz(py))));
            return true;
        }
        pressed = button == 0;
        dragged = false;
        flight = null;
        return pressed;
    }

    @Override boolean drag(double px, double py, double dx, double dy) {
        if (!pressed) return false;
        dragged = true;
        look(x - dx / k, z - dy / k, k);
        return true;
    }

    @Override void release(double px, double py, int button) {
        if (!pressed || button != 0) return;
        pressed = false;
        if (dragged) return;
        var hit = dot(px, py);
        long now = Util.getMillis();
        if (hit != null) pick(hit.mark);
        else if (now - clickedAt < 300) {
            double next = Math.min(k * 2, K0 * MOST), keep = k / next, tx = (px - menu.skin().mapX) / k + x, tz = (py - menu.skin().mapY) / k + z;
            fly(tx + (x - tx) * keep, tz + (z - tz) * keep, next, 260);
        }
        clickedAt = now;
    }

    @Override boolean wheel(double px, double py, double amount) {
        if (!inside(px, py)) return false;
        flight = null;
        double tx = (px - menu.skin().mapX) / k + x, tz = (py - menu.skin().mapY) / k + z, next = Math.clamp(k * Math.pow(1.25, Math.clamp(amount, -3, 3)), K0 * LEAST, K0 * MOST);
        look(tx - (px - menu.skin().mapX) / next, tz - (py - menu.skin().mapY) / next, next);
        return true;
    }

    @Override boolean key(int key, int scan, int modifiers) {
        if (editing == null) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            editing = null;
            name.focus(false);
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) save();
        else if (name.focused) name.key(key);
        else return false;
        return true;
    }

    @Override boolean typed(char code, int modifiers) { return editing != null && name.typed(code); }
}
