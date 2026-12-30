package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.WorldReadouts;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import com.example.yuanxian.client.portrait.PortraitTextures;
import com.example.yuanxian.client.sim.ClientWorldSimState;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.net.WorldSimQuery;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot.EventLine;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot.PersonSummary;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot.SectSummary;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** 天下：宗门、人物、此地和纪事。中间是正在看的人或宗门，四周是和他有关的。 */
final class WorldPage extends MenuPage {
    private enum Kind { WORLD, HERE, SECT, PERSON }

    private record Focus(Kind kind, int id) {
        WorldSimQuery query() {
            return switch (kind) {
                case WORLD -> WorldSimQuery.overview();
                case HERE -> WorldSimQuery.here();
                case SECT -> WorldSimQuery.sect(id);
                case PERSON -> WorldSimQuery.person(id);
            };
        }
    }

    /** 四周的一个。value 是交情，只在有意义时写进说明。 */
    private record Near(Focus to, String kind, String name, int value) { }

    private static final Focus WORLD = new Focus(Kind.WORLD, -1), HERE = new Focus(Kind.HERE, -1);
    private static final int RING = 8, ROWS = 4, SHOWN = 3;
    private static final double CX = 775, CY = 404, R = 246;
    private static final Map<String, String> COLORS = Map.of("master", "#f2dfa8", "pupil", "#f2dfa8", "friend", "#86dcc2", "foe", "#f0705c",
            "member", "#a3aec2", "seat", "#a3aec2", "crown", "#f2dfa8");
    private static final Map<String, String> SIGNS = Map.of("master", "master", "pupil", "pupil", "friend", "friend", "foe", "foe",
            "member", "token", "seat", "flag", "crown", "crown");

    private static Focus focus;
    private static final ArrayDeque<Focus> BACK = new ArrayDeque<>();

    private final Field search = new Field(WorldSimQuery.MAX_TEXT);
    private final Map<Integer, PersonSummary> people = new HashMap<>();
    private final Map<Integer, SectSummary> sects = new HashMap<>();
    private final Map<WorldSimQuery, Integer> asked = new HashMap<>();
    private List<Near> near = List.of();
    private WorldSimSnapshot found;
    private int age, wait, row, turn, event;
    private final MentorPage mentors;
    private boolean choosing;

    WorldPage(HMenuScreen menu) {
        super(menu);
        mentors = new MentorPage(menu, () -> choosing = false, id -> {
            choosing = false;
            visit(person(id));
        });
    }

    // 数据

    @Override void tick() {
        age++;
        if (--wait > 0) return;
        if (choosing) {
            mentors.tick();
            return;
        }
        if (!search.text.isBlank() && ask(WorldSimQuery.personSearch(search.text), 200)) return;
        if (focus != null && ask(focus.query(), 60)) return;
        if (ask(WorldSimQuery.overview(), 100) || ask(WorldSimQuery.sects(), 200)) return;
        if (focus != null && focus.kind == Kind.WORLD && ask(WorldSimQuery.chronicle(), 200)) return;
        for (var each : near) if (each.to.kind == Kind.PERSON && !people.containsKey(each.to.id) && ask(each.to.query(), 400)) return;
    }

    /** 服务器丢弃同一玩家四刻以内的下一次查询，所以一次只问一件。 */
    private boolean ask(WorldSimQuery query, int every) {
        var at = asked.get(query);
        if (at != null && age - at < (ClientWorldSimState.latest(query).isEmpty() ? 60 : every)) return false;
        if (!ClientWorldSimState.request(query)) return false;
        asked.put(query, age);
        wait = 5;
        return true;
    }

    private WorldSimSnapshot latest(WorldSimQuery query) {
        var got = ClientWorldSimState.latest(query).filter(WorldSimSnapshot::active).orElse(null);
        if (got == null) return null;
        got.persons().forEach(p -> people.put(p.id(), p));
        got.sects().forEach(s -> sects.put(s.id(), s));
        if (got.person() != null) people.put(got.person().summary().id(), got.person().summary());
        if (got.sect() != null) sects.put(got.sect().summary().id(), got.sect().summary());
        return got;
    }

    private void visit(Focus next) {
        if (next == null || next.id < 0 && next.kind != Kind.WORLD && next.kind != Kind.HERE || next.equals(focus)) return;
        if (focus != null) BACK.push(focus);
        while (BACK.size() > 40) BACK.removeLast();
        show(next);
    }

    private void show(Focus next) {
        focus = next;
        search.focus(false);
        turn = event = 0;
        wait = 0;
    }

    static void look(int sect) { aim(sect(sect)); }
    static void meet(int person) { aim(person(person)); }

    static void clearFocus() {
        focus = null;
        BACK.clear();
    }

    private static void aim(Focus next) {
        if (focus != null && !focus.equals(next)) BACK.push(focus);
        focus = next;
    }

    private void back() { if (!BACK.isEmpty()) show(BACK.pop()); }

    private static Focus person(int id) { return new Focus(Kind.PERSON, id); }
    private static Focus sect(int id) { return new Focus(Kind.SECT, id); }

    private List<Near> around(WorldSimSnapshot now, WorldSimSnapshot home) {
        var out = new ArrayList<Near>();
        switch (focus.kind) {
            case WORLD -> now.persons().forEach(p -> out.add(new Near(person(p.id()), "crown", p.name(), 0)));
            case HERE -> {
                now.sects().forEach(s -> out.add(new Near(sect(s.id()), "seat", s.name(), 0)));
                now.persons().forEach(p -> out.add(new Near(person(p.id()), "member", p.name(), 0)));
            }
            case SECT -> {
                var d = now.sect();
                if (d == null) return out;
                d.relations().stream().filter(r -> r.value() != 0 || !"none".equals(r.state()))
                        .sorted(Comparator.comparingInt(r -> -Math.abs(r.value())))
                        .forEach(r -> out.add(new Near(sect(r.otherSectId()), !"none".equals(r.state()) || r.value() < 0 ? "foe" : "friend", r.otherSectName(), r.value())));
                int first = Math.min(4, out.size());
                var members = new ArrayList<Near>();
                now.persons().forEach(p -> members.add(new Near(person(p.id()), p.id() == d.masterId() ? "master" : "member", p.name(), 0)));
                members.sort(Comparator.comparing(m -> !"master".equals(m.kind)));
                out.addAll(first, members);
            }
            case PERSON -> {
                var d = now.person();
                if (d == null) return out;
                // 四种关系轮着来，免得一屏全是仇家。
                var groups = WorldReadouts.groupRelations(d.relations());
                for (int i = 0; out.size() < d.relations().size(); i++) {
                    int before = out.size();
                    for (var group : groups.entrySet()) if (i < group.getValue().size()) {
                        var r = group.getValue().get(i);
                        out.add(new Near(person(r.otherId()), kind(group.getKey()), r.otherName(), r.strength()));
                    }
                    if (out.size() == before) break;
                }
                if (out.size() < 5 && home != null) for (var p : home.persons()) {
                    if (out.size() >= 6) break;
                    if (p.id() != focus.id && out.stream().noneMatch(n -> n.to.equals(person(p.id())))) out.add(new Near(person(p.id()), "member", p.name(), 0));
                }
            }
        }
        return out;
    }

    private static String kind(String relation) {
        return switch (relation) {
            case "master" -> "master";
            case "disciple" -> "pupil";
            case "friend" -> "friend";
            case "enemy" -> "foe";
            default -> "member";
        };
    }

    private String kindName(String kind) {
        return switch (kind) {
            case "master" -> focus.kind == Kind.SECT ? "掌门" : "师父";
            case "pupil" -> "弟子";
            case "friend" -> focus.kind == Kind.SECT ? "交好" : "好友";
            case "foe" -> focus.kind == Kind.SECT ? "交恶" : "仇家";
            case "seat" -> "坐镇此地";
            case "crown" -> "当世翘楚";
            default -> focus.kind == Kind.HERE ? "身在此地" : focus.kind == Kind.SECT ? "门人" : "同门";
        };
    }

    // 文字

    private static String date(WorldSimSnapshot s, long day) {
        return WorldSimText.date(WorldReadouts.date(day, s.prehistoryDays(), s.daysPerYear())).getString();
    }
    private static String realm(String id) { return id == null || id.isEmpty() ? "无人入道" : WorldSimText.realm(id).getString(); }
    private static String stage(PersonSummary p) { return WorldSimText.stage(p.realmId(), p.stage()).getString(); }
    private static String standing(PersonSummary p) {
        String rank = WorldSimText.rank(p.rank()).getString();
        return p.sectName() == null || p.sectName().isEmpty() ? rank : p.sectName() + " " + rank;
    }
    private static String or(String text, String other) { return text == null || text.isBlank() ? other : text; }
    private static String signed(int value) { return (value > 0 ? "+" : "") + value; }

    private static String text(EventLine e) {
        var args = e.params().stream().map(p -> p.startsWith("@") ? Component.translatable(p.substring(1)) : Component.literal(p)).toArray();
        return Component.translatable(e.textKey(), args).getString();
    }

    private static String sign(EventLine e) {
        String k = e.textKey();
        String[][] table = {{"death", "skull"}, {"slain", "skull"}, {"extinct", "skull"}, {"fail", "crack"}, {"wound", "crack"}, {"breakthrough", "up"}, {"stage_up", "up"},
                {"genesis", "gate2"}, {"found", "gate2"}, {"recruit", "token"}, {"entrant", "trail"}, {"promote", "crown"}, {"succession", "crown"}, {"disciple", "pupil"},
                {"friend", "friend"}, {"quarrel", "foe"}, {"war", "flag"}, {"peace", "friend"}, {"beast", "beast"}, {"fight", "slash"}, {"spar", "slash"},
                {"fortune", "chest"}, {"travel", "trail"}, {"seclusion", "sit"}, {"sect", "world"}};
        for (String[] each : table) if (k.contains(each[0])) return each[1];
        return "scroll";
    }

    private static Tip tip(PersonSummary p, String note) {
        var tip = Tip.of(p.name(), stage(p), Board.ACCENT);
        if (!p.alive()) tip.pair("已故", "");
        tip.pair("身份", standing(p));
        if (!note.isEmpty()) tip.pair("关系", note);
        return tip;
    }

    private static Tip tip(SectSummary s, String note) {
        var tip = Tip.of(s.name(), s.tierName(), Board.ACCENT).icon(Sects.icon(s.name()));
        if (!s.active()) tip.text("已经覆灭", Board.BAD);
        tip.pair("坐镇", s.regionName()).pair("掌门", or(s.masterName(), "空缺")).pair("门人", s.memberCount() + " 人")
                .pair("最高境界", realm(s.topRealmId())).pair("声望", String.valueOf(s.prestige()));
        if (s.distance() >= 0) tip.pair("离你", s.distance() + " 格，" + bearing(s.bearing()));
        if (!note.isEmpty()) tip.pair("关系", note);
        return tip;
    }

    private static String bearing(String id) { return id.isEmpty() ? "就在脚下" : Component.translatableWithFallback("world_sim.bearing." + id, id).getString(); }

    // 排版

    @Override void build(Board b, PanelContext c) {
        if (choosing) {
            mentors.build(b, c);
            return;
        }
        double x = b.skin.left;
        var over = latest(WorldSimQuery.overview());
        var mine = over == null ? null : over.mine();
        if (focus == null && over != null) focus = mine != null ? sect(mine.sectId()) : WORLD;
        var now = focus == null ? null : latest(focus.query());
        if (now != null && (focus.kind == Kind.SECT && now.sect() == null || focus.kind == Kind.PERSON && now.person() == null || focus.kind == Kind.HERE && now.region() == null)) {
            BACK.remove(focus);
            if (focus.kind != Kind.HERE) {
                show(WORLD);
                now = latest(focus.query());
            }
        }
        b.tile(x, 64, 384, 50, search.focused ? Tile.ON : Tile.PLAIN);
        b.icon("search", x + 30, 89, 26);
        b.live.add(ui -> search.draw(ui, x + 56, 89, 316, 24, "搜索人物"));
        if (search.text.isBlank()) grid(b, x, mine);
        else results(b, x);
        own(b, x, over, mine);

        node(b, x + 446, 92, "world", "天下大势", focus != null && focus.kind == Kind.WORLD, () -> visit(WORLD));
        node(b, x + 516, 92, "locate", "看此地", focus != null && focus.kind == Kind.HERE, () -> visit(HERE));
        if (!BACK.isEmpty()) node(b, x + 1104, 92, "back", "退回上一个", false, this::back);

        b.panel(x + 1160, 64, 500, 952);
        if (now == null) {
            var closed = focus == null ? ClientWorldSimState.latest(WorldSimQuery.overview()).filter(s -> !s.active()).orElse(null) : null;
            b.custom(List.of("web"), (g, skin) -> skin.web(g, x + CX, CY, R));
            b.node(x + CX, CY, 106, "world", Node.PLAIN.large());
            b.dim(x + CX, 846, closed == null ? "正在翻阅命簿" : Component.translatable("commands.yuanxian.world.inactive", closed.inactiveReason()).getString(), 26).centre().within(660).lines(3);
            near = List.of();
            return;
        }
        var home = focus.kind == Kind.PERSON && now.person() != null && now.person().summary().sectId() >= 0 ? latest(WorldSimQuery.sect(now.person().summary().sectId())) : null;
        var all = around(now, home);
        turn = Math.clamp(turn, 0, Math.max(0, (all.size() - 1) / RING * RING));
        near = List.copyOf(all.subList(turn, Math.min(all.size(), turn + RING)));
        for (var each : near) if (each.to.kind == Kind.PERSON && !people.containsKey(each.to.id)) latest(each.to.query());
        web(b, x, now, all.size());
        events(b, x, now);
        double q = x + 1200;
        switch (focus.kind) {
            case WORLD -> world(b, q, now, c);
            case HERE -> here(b, q, now);
            case SECT -> sect(b, q, now, mine);
            case PERSON -> person(b, q, now, c);
        }
    }

    private static void node(Board b, double x, double y, String icon, String name, boolean on, Runnable click) {
        b.node(x, y, 26, icon, Node.PLAIN.on(on));
        b.circle(x, y, 30).tip(name).click(click);
    }

    private void grid(Board b, double x, WorldSimSnapshot.MySect mine) {
        var snapshot = latest(WorldSimQuery.sects());
        if (snapshot == null) return;
        var list = new ArrayList<>(snapshot.sects());
        if (mine != null) list.sort(Comparator.comparing(s -> s.id() != mine.sectId()));
        if (list.isEmpty()) b.dim(x + 192, 300, "还没有宗门", 24).centre();
        int most = Math.max(0, (list.size() + 3) / 4 - ROWS);
        row = Math.clamp(row, 0, most);
        int own = focus != null && focus.kind == Kind.PERSON && people.containsKey(focus.id) ? people.get(focus.id).sectId() : -1;
        for (int i = row * 4; i < Math.min(list.size(), (row + ROWS) * 4); i++) {
            var s = list.get(i);
            int cell = i - row * 4;
            double tx = x + cell % 4 * 100, ty = 136 + cell / 4 * 124;
            boolean on = focus != null && focus.equals(sect(s.id()));
            b.tile(tx, ty, 84, 84, on ? Tile.ON : s.id() == own ? Tile.HALF : Tile.PLAIN);
            b.icon(Sects.icon(s.name()), tx + 42, ty + 42, 52, Skin.icon(.22, !s.active(), .5, null));
            b.text(tx + 42, ty + 90, s.name().substring(s.name().indexOf('·') + 1), 20).centre().shrink(98).color(on ? Board.ACCENT : !s.active() ? Board.OFF : i == 0 && mine != null ? 0xffe8e4dd : Tip.argb(b.skin.dim));
            b.spot(tx, ty, 84, 112).tip(() -> tip(s, "")).click(() -> visit(sect(s.id())));
        }
        if (most > 0) scroll(b, x + 396, 136, 490, row, most, ROWS);
    }

    static void scroll(Board b, double x, double y, double height, int at, int most, int shown) {
        double part = height * shown / (most + shown), top = y + (height - part) * at / most;
        b.custom(List.of("scroll", x, y, height, at, most), (g, skin) -> {
            g.wire(Draw.line(x, y, x, y + height), 1.4, .4);
            g.shell(Draw.line(x, top, x, top + part), skin.accent, 4);
        });
    }

    private void results(Board b, double x) {
        var query = WorldSimQuery.personSearch(search.text);
        var got = latest(query);
        if (got != null) found = got;
        if (found == null) return;
        var list = found.persons();
        if (list.isEmpty()) b.dim(x + 192, 300, "查无此人", 24).centre();
        for (int i = 0; i < Math.min(9, list.size()); i++) {
            var p = list.get(i);
            double y = 130 + i * 56;
            portrait(b, p, x + 28, y + 26, 23);
            b.text(x + 64, y + 26, p.name(), 24).middle().shrink(150).color(p.alive() ? 0xffe8e4dd : Board.OFF);
            b.dim(x + 384, y + 26, p.alive() ? stage(p) : "已故", 20).middle().right();
            b.spot(x, y, 384, 52).tip(() -> tip(p, "")).click(() -> pick(p));
        }
    }

    private void pick(PersonSummary p) {
        search.set("");
        search.focus(false);
        visit(person(p.id()));
    }

    private void own(Board b, double x, WorldSimSnapshot over, WorldSimSnapshot.MySect mine) {
        b.tile(x, 650, 384, 366, Tile.PLAIN);
        if (over == null) return;
        if (mine == null) {
            b.node(x + 62, 718, 40, "hat", Node.PLAIN);
            b.text(x + 122, 682, "散修", 34).title();
            b.dim(x + 122, 728, "还没有宗门", 22);
            b.text(x + 28, 800, "到山门口找守山执事，可以拜入宗门。", 24).within(330).lines(3).color(Board.SOFT);
            mentorButton(b, x, 936, "师承记录");
            return;
        }
        b.node(x + 62, 718, 40, Sects.icon(mine.sectName()), Node.PLAIN.rim(b.skin.accent));
        b.text(x + 122, 682, mine.sectName(), 34).title().shrink(236);
        b.dim(x + 122, 728, mine.sectActive() ? WorldSimText.rank(mine.rank()).getString() : "已经覆灭", 22);
        b.spot(x + 10, 664, 364, 108).tip(() -> {
            var tip = Tip.of(mine.sectName(), WorldSimText.rank(mine.rank()).getString(), Board.ACCENT).icon(Sects.icon(mine.sectName()));
            return tip.pair("入门", date(over, mine.joinedDay())).pair("师父", or(mine.masterName(), "还没有"));
        }).click(() -> visit(sect(mine.sectId())));
        mentorButton(b, x, 772, "本宗师承");
        String[] icons = {"token", "friend", "herb"}, names = {"贡献", "交情", or(mine.taskName(), "没有事务")};
        for (int i = 0; i < 3; i++) {
            double y = 852 + i * 58;
            b.icon(icons[i], x + 46, y, 40);
            b.dim(x + 84, y, names[i], 23).middle().shrink(i < 2 ? 120 : mine.taskName().isEmpty() ? 200 : 124);
        }
        b.text(x + 214, 852, mine.contribution(), 30).middle();
        b.text(x + 214, 910, signed(mine.standing()), 30).middle().color(mine.standing() < 0 ? Board.BAD : 0xffe8e4dd);
        b.spot(x + 14, 823, 356, 58).tip(() -> Tip.of("贡献", mine.contribution() + " 点", Board.ACCENT).icon("token").text("做本门事务会涨，用来换藏经阁的功法和宗门库里的东西。"));
        b.spot(x + 14, 881, 356, 58).tip(() -> Tip.of("交情", signed(mine.standing()), Board.ACCENT).icon("friend").text("照顾本门生意会涨，伤了门里的人会跌。低于零，宗门就不和你做买卖了。"));
        if (!mine.taskName().isEmpty()) {
            double share = mine.taskCount() <= 0 ? 0 : mine.taskProgress() / (double) mine.taskCount();
            b.bar(x + 214, 963, 70, 10, share, "#8fe0c8");
            b.dim(x + 364, 968, mine.taskProgress() + " / " + mine.taskCount(), 22).middle().right().shrink(74);
            b.spot(x + 14, 939, 356, 58).tip(() -> Tip.of(mine.taskName(), mine.taskProgress() + " / " + mine.taskCount(), Board.ACCENT).icon("herb")
                    .text(mine.taskProgress() >= mine.taskCount() ? "已经做完，回山门找执事交办。" : "做够数量回山门找执事交办。"));
        }
    }

    private void mentorButton(Board b, double x, double y, String label) {
        b.button(x + 22, y, 340, 50, false);
        b.icon("master", x + 118, y + 25, 34);
        b.accent(x + 212, y + 25, label, 26).centre().middle();
        b.spot(x + 22, y, 340, 50).click(() -> {
            search.focus(false);
            choosing = true;
        });
    }

    /** 圆形头像，画在圆环里面。 */
    static void portrait(Board b, PersonSummary p, double x, double y, double r) {
        b.live.add(ui -> {
            ui.circle(x, y, r, 0xff3a3a42);
            ui.disc(ui.texture(r < 14 ? PortraitTextures.thumbnail(p.portrait()) : PortraitTextures.texture(p.portrait())), x, y, r, 0, 0, 1, 1);
            if (!p.alive()) ui.circle(x, y, r, 0x90101014);
        });
    }

    private void web(Board b, double left, WorldSimSnapshot now, int total) {
        double cx = left + CX;
        int n = near.size();
        double[][] at = new double[n][];
        for (int i = 0; i < n; i++) {
            double a = (double) i / n * Math.PI * 2 - Math.PI / 2 + (n % 2 == 1 ? 0 : Math.PI / n);
            at[i] = new double[]{cx + Math.cos(a) * R * 1.16, CY + Math.sin(a) * R};
        }
        var kinds = near.stream().map(Near::kind).toList();
        b.custom(List.of("web", kinds), (g, skin) -> {
            skin.web(g, cx, CY, R);
            for (int i = 0; i < at.length; i++) {
                double dx = at[i][0] - cx, dy = at[i][1] - CY, l = Math.hypot(dx, dy), ux = dx / l, uy = dy / l;
                skin.link(g, Draw.line(cx + ux * 118, CY + uy * 118, cx + ux * (l - 66), CY + uy * (l - 66)), COLORS.get(kinds.get(i)));
            }
        });
        for (int i = 0; i < n; i++) {
            var each = near.get(i);
            double x = at[i][0], y = at[i][1], dx = x - cx, dy = y - CY, l = Math.hypot(dx, dy), m = (118 + l - 66) / 2;
            boolean house = each.to.kind == Kind.SECT;
            var p = house ? null : people.get(each.to.id);
            var s = house ? sects.get(each.to.id) : null;
            b.node(x, y, 56, house ? Sects.icon(each.name) : p == null ? "self" : null, Node.PLAIN.rim(COLORS.get(each.kind)));
            if (p != null) portrait(b, p, x, y, 52);
            b.node(cx + dx / l * m, CY + dy / l * m, 19, SIGNS.get(each.kind), Node.PLAIN.zoom(1.3));
            b.text(x, y + (y < CY - 20 ? -94 : 66), each.name, 22).centre().plate();
            String note = kindName(each.kind) + (each.value == 0 ? "" : " " + signed(each.value));
            b.circle(cx + dx / l * m, CY + dy / l * m, 22).tip(note);
            b.circle(x, y, 58).tip(() -> p != null ? tip(p, note) : s != null ? tip(s, note) : Tip.of(each.name, note)).click(() -> visit(each.to));
        }
        var self = focus.kind == Kind.PERSON ? now.person().summary() : null;
        String icon = switch (focus.kind) {
            case WORLD -> "world";
            case HERE -> "locate";
            case SECT -> Sects.icon(now.sect().summary().name());
            case PERSON -> null;
        };
        b.node(cx, CY, 106, icon, Node.PLAIN.large());
        if (self != null) {
            portrait(b, self, cx, CY, 101);
            b.circle(cx, CY, 106).tip(() -> tip(self, ""));
        } else if (focus.kind == Kind.SECT) b.circle(cx, CY, 106).tip(() -> tip(now.sect().summary(), ""));
        if (total > RING) b.dim(left + 1112, 744, (turn / RING + 1) + " / " + ((total + RING - 1) / RING), 20).right();
        if (n == 0) b.dim(cx, 560, focus.kind == Kind.HERE ? "四下没有修士" : "没有往来的人", 22).centre();
    }

    private void events(Board b, double x, WorldSimSnapshot now) {
        var source = focus.kind == Kind.WORLD ? latest(WorldSimQuery.chronicle()) : now;
        var list = source == null ? List.<EventLine>of() : WorldReadouts.newestFirst(source.events());
        int most = Math.max(0, list.size() - SHOWN);
        event = Math.clamp(event, 0, most);
        if (list.isEmpty()) {
            b.dim(x + CX, 870, source == null ? "正在翻阅命簿" : "近来没有动静", 24).centre().middle();
            return;
        }
        for (int i = 0; i < Math.min(SHOWN, list.size()); i++) {
            var e = list.get(event + i);
            double y = 796 + i * 78;
            String text = text(e), when = date(source, e.day());
            if (i > 0) b.line(x + 430, y - 39, x + 1120, y - 39);
            b.node(x + 458, y, 25, sign(e), Node.PLAIN);
            b.dim(x + 504, y - 38, when, 17);
            var words = b.text(x + 504, y - 17, text, 21).within(600).lines(2);
            words.leading = 1.16;
            if (e.importance() >= 3) words.color(Board.ACCENT);
            var cause = source.causeOf(e);
            boolean go = e.subjectId() >= 0 && !(focus.kind == Kind.PERSON && focus.id == e.subjectId());
            var spot = b.spot(x + 430, y - 36, 690, 72).tip(() -> {
                var tip = Tip.of(when).icon(sign(e)).text(text);
                return cause == null ? tip : tip.rule().dim("起因：" + text(cause));
            });
            if (go) spot.click(() -> visit(person(e.subjectId())));
        }
        if (most > 0) scroll(b, x + 1130, 762, 228, event, most, SHOWN);
    }

    // 右栏

    private static void row(Board b, double q, double y, String icon, String label, String value, int color) {
        b.icon(icon, q + 26, y, 46);
        if (label.isEmpty()) b.text(q + 70, y, value, 28).middle().shrink(350).color(color);
        else {
            b.dim(q + 70, y - 27, label, 19);
            b.text(q + 70, y + 12, value, 27).middle().shrink(350).color(color);
        }
    }

    private void world(Board b, double q, WorldSimSnapshot now, PanelContext c) {
        var o = now.overview();
        b.text(q, 96, "天下", 60).title();
        if (o == null) return;
        b.accent(q, 176, date(now, now.day()), 28);
        b.dim(q, 216, "在世 " + o.population() + " 人，已故 " + o.deadCount() + " 人", 23);
        b.node(q + 392, 140, 38, "world", Node.PLAIN);
        b.line(q, 254, q + 420, 254);
        int largest = Math.max(1, WorldReadouts.largestCount(o.livingByRealm()));
        for (int i = 0; i < Math.min(7, o.livingByRealm().size()); i++) {
            var r = o.livingByRealm().get(i);
            double y = 306 + i * 62;
            b.text(q, y, realm(r.realmId()), 26).middle();
            b.bar(q + 110, y - 5, 230, 10, WorldReadouts.share(r.count(), largest), "#cdbcff");
            b.text(q + 420, y, r.count(), 26).middle().right();
            b.spot(q - 10, y - 28, 440, 56).tip(() -> Tip.of(realm(r.realmId())).pair("在世", r.count() + " 人")
                    .pair("占比", WorldReadouts.percent((double) r.count() / Math.max(1, o.population())) + "%"));
        }
        b.line(q, 760, q + 420, 760);
        row(b, q, 822, "torii", "宗门", o.activeSects() + " 家" + (o.destroyedSects() > 0 ? "，覆灭 " + o.destroyedSects() + " 家" : ""), 0xffe8e4dd);
        row(b, q, 908, "scroll", "纪事", o.eventCount() + " 条", 0xffe8e4dd);
    }

    private void here(Board b, double q, WorldSimSnapshot now) {
        var r = now.region();
        if (r == null) {
            b.text(q, 96, "化外之地", 60).title();
            b.dim(q, 180, "这里不在八州之内。", 24);
            return;
        }
        b.text(q, 96, r.displayName(), 60).title().shrink(330);
        b.accent(q, 176, "你在这里", 28);
        b.node(q + 392, 140, 38, "map", Node.PLAIN);
        b.circle(q + 392, 140, 42).tip("到地图上看").click(() -> menu.go(HMenuScreen.MAP));
        b.line(q, 254, q + 420, 254);
        row(b, q, 322, "qi", "灵气", r.qiLo() + " 到 " + r.qiHi(), 0xffe8e4dd);
        row(b, q, 410, "skull", "凶险", r.dangerLo() + " 到 " + r.dangerHi(), 0xffe8e4dd);
        row(b, q, 498, "self", "修士", r.livingCount() + " 人", 0xffe8e4dd);
        row(b, q, 586, "torii", "宗门", now.sects().isEmpty() ? r.admitsSects() ? "没有宗门坐镇" : "立不了宗门" : now.sects().size() + " 家", 0xffe8e4dd);
        row(b, q, 674, "up", "位阶", "第 " + r.tier() + " 阶", 0xffe8e4dd);
    }

    private void sect(Board b, double q, WorldSimSnapshot now, WorldSimSnapshot.MySect mine) {
        var d = now.sect();
        var s = d.summary();
        long friends = d.relations().stream().filter(r -> "none".equals(r.state()) && r.value() > 0).count(),
                foes = d.relations().stream().filter(r -> !"none".equals(r.state()) || r.value() < 0).count();
        b.text(q, 96, s.name(), 60).title().shrink(330);
        b.accent(q, 176, s.active() ? s.regionName() + "，" + s.tierName() : "已经覆灭", 28).shrink(330);
        b.dim(q, 216, "交好 " + friends + "　交恶 " + foes, 23);
        b.node(q + 388, 140, 38, "map", Node.PLAIN);
        b.circle(q + 388, 140, 42).tip("在地图上看山门").click(() -> menu.map(s.gateX(), s.gateZ()));
        b.line(q, 254, q + 420, 254);
        row(b, q, 316, "crown", "掌门", or(s.masterName(), "空缺"), 0xffe8e4dd);
        if (d.masterId() >= 0) b.spot(q - 10, 278, 440, 74).tip("看" + s.masterName()).click(() -> visit(person(d.masterId())));
        row(b, q, 402, "token", "门人", s.memberCount() + " 人", 0xffe8e4dd);
        row(b, q, 488, "up", "最高境界", realm(s.topRealmId()), 0xffe8e4dd);
        row(b, q, 574, "art", "镇派功法", or(d.signatureTechniqueName(), "没有"), 0xffe8e4dd);
        b.spot(q - 10, 536, 440, 74).tip(() -> Tip.of(or(d.signatureTechniqueName(), "没有镇派功法")).icon("art").pair("传承", or(d.heritageName(), "没有")));
        row(b, q, 660, "gate2", "山门", s.distance() >= 0 ? s.distance() + " 格，" + bearing(s.bearing()) : s.gateX() + "，" + s.gateZ(), 0xffe8e4dd);
        b.spot(q - 10, 622, 440, 74).tip(() -> Tip.of("山门", s.gateRealized() ? "已经立起来" : "还没有立起来").icon("gate2").pair("横", String.valueOf(s.gateX())).pair("纵", String.valueOf(s.gateZ())))
                .click(() -> menu.map(s.gateX(), s.gateZ()));
        b.line(q, 736, q + 420, 736);
        b.icon("flag", q + 26, 800, 46);
        b.dim(q + 70, 800, "声望", 23).middle();
        b.bar(q + 138, 795, 200, 10, Math.clamp(s.prestige() / 100.0, 0, 1), "#f2dfa8");
        b.text(q + 420, 800, s.prestige(), 30).middle().right();
        b.icon("stone", q + 26, 870, 46);
        b.dim(q + 70, 870, "资财", 23).middle();
        b.text(q + 420, 870, d.resources(), 30).middle().right();
        String founder = or(d.founderName(), "");
        b.dim(q, 946, "开派 " + date(now, d.foundedDay()) + (founder.isEmpty() ? "" : "，" + founder), 21).middle().shrink(420);
        var spot = b.spot(q - 10, 916, 440, 60).tip(() -> {
            var tip = Tip.of("来历").icon("scroll").pair("开派", date(now, d.foundedDay())).pair("开派祖师", or(founder, "已不可考"));
            if (d.parentSectId() >= 0) tip.pair("分出自", d.parentSectName());
            if (d.destroyedDay() >= 0) tip.pair("覆灭", date(now, d.destroyedDay()));
            return tip;
        });
        if (d.parentSectId() >= 0) spot.click(() -> visit(sect(d.parentSectId())));
        else if (d.founderId() >= 0) spot.click(() -> visit(person(d.founderId())));
    }

    private void person(Board b, double q, WorldSimSnapshot now, PanelContext c) {
        var d = now.person();
        var p = d.summary();
        long years = WorldReadouts.age(p.alive(), d.birthDay(), d.deathDay(), now.day(), now.daysPerYear());
        b.text(q, 96, p.name(), 60).title().shrink(330).color(p.alive() ? 0xffe8e4dd : 0xffa39ea2);
        b.accent(q, 176, stage(p), 28).tail(or(p.title(), ""), 22, Tip.argb(b.skin.dim));
        b.dim(q, 216, p.alive() ? standing(p) : "已故，生前是" + standing(p), 23).shrink(330);
        b.node(q + 392, 140, 38, p.sectId() < 0 ? "hat" : Sects.icon(p.sectName()), Node.PLAIN);
        var badge = b.circle(q + 392, 140, 42);
        if (p.sectId() < 0) badge.tip("散修");
        else badge.tip("看" + p.sectName()).click(() -> visit(sect(p.sectId())));
        b.bar(q, 250, 420, 8, p.alive() ? WorldReadouts.progress(d.progress()) : 0, "#cdbcff");
        if (p.alive()) b.spot(q - 6, 240, 432, 26).tip(() -> Tip.of("本阶修为", WorldReadouts.percent(d.progress()) + "%", Board.ACCENT));
        String[] order = {"metal", "wood", "water", "fire", "earth"};
        for (int i = 0; i < 5; i++) {
            String element = SelfPage.ELEMENTS[i];
            int slot = List.of(order).indexOf(element), points = slot < d.root().size() && d.root().get(slot) != null ? Math.max(0, d.root().get(slot)) : 0;
            double x = q + 32 + i * 89;
            b.node(x, 322, 30, element, Node.PLAIN.gauge(Math.min(1, points / 200.0), SelfPage.ELEMENT_COLORS[i]).dim(points == 0));
            if (points > 0) b.text(x, 362, points, 24).centre();
            String name = AptitudeRuntime.name(element), grade = d.rootGrade().isEmpty() ? "" : WorldSimText.rootGrade(d.rootGrade()).getString();
            b.circle(x, 322, 38).tip(() -> Tip.of(points > 0 ? name + " " + points : "没有" + name, grade).icon(element));
        }
        b.line(q, 408, q + 420, 408);
        int plain = 0xffe8e4dd;
        row(b, q, 460, "life", "", years + " 岁", plain);
        b.spot(q - 10, 424, 440, 72).tip(() -> {
            var tip = Tip.of(p.alive() ? "年岁" : "享年", years + " 岁", Board.ACCENT).icon("life").pair("生于", date(now, d.birthDay()));
            return p.alive() ? tip : tip.pair("卒于", date(now, d.deathDay()));
        });
        if (p.alive()) row(b, q, 536, "map", "", or(d.regionName(), "行踪不明") + "，" + WorldSimText.status(d.status()).getString(), plain);
        else row(b, q, 536, "skull", "", WorldSimText.cause(d.deathCause()).getString(), Board.BAD);
        b.spot(q - 10, 500, 440, 72).tip(() -> Tip.of(p.alive() ? "身在何处" : "死因").icon(p.alive() ? "map" : "skull"));
        row(b, q, 612, "art", "", d.techniqueName() == null || d.techniqueName().isEmpty() ? "没有主修功法" : "《" + d.techniqueName() + "》", plain);
        b.spot(q - 10, 576, 440, 72).tip(() -> Tip.of("主修功法", or(d.techniqueName(), "没有")).icon("art").pair("师承", or(d.masterName(), "没有师父")));
        if (p.alive()) {
            row(b, q, 688, d.injury() > 0 ? "crack" : "hp", "", d.injury() > 0 ? "伤势 " + d.injury() : "无伤", d.injury() > 0 ? Board.BAD : plain);
            b.spot(q - 10, 652, 440, 72).tip(() -> Tip.of("伤势").icon("hp").text(d.injury() > 0 ? "带伤的人打不出全力，冲关也更容易出事。" : "身上没有伤。"));
        } else if (d.killerId() >= 0 || !or(d.killerName(), "").isEmpty()) {
            row(b, q, 688, "foe", "", or(d.killerName(), "无名之人"), plain);
            var spot = b.spot(q - 10, 652, 440, 72).tip("死于其手");
            if (d.killerId() >= 0) spot.click(() -> visit(person(d.killerId())));
        }
        b.line(q, 742, q + 420, 742);
        if (d.fates() != null) for (int i = 0; i < d.fates().selected().size(); i++) {
            String id = d.fates().selected().get(i);
            var def = c.fateDefinitions().get(id);
            double x = q + 70 + i * 140;
            b.node(x, 802, 34, Fates.icon(id), Node.PLAIN.rim(def == null ? null : Fates.tint(def)));
            if (def != null) b.dim(x, 846, Component.translatable(def.translationKey()).getString(), 19).centre().shrink(132);
            b.circle(x, 802, 40).tip(() -> Fates.describe(id, def, ""));
        }
        int slot = 0;
        for (String weapon : AptitudeRules.get().weapons()) {
            if (!d.aptitudes().values().containsKey(weapon) || slot >= 3) continue;
            double x = q + 26 + slot++ * 146;
            String icon = switch (weapon) { case "sword" -> "swordring"; case "spear" -> "spear"; default -> "fist"; };
            int score = d.aptitudes().get(weapon);
            b.icon(icon, x, 926, 40);
            b.text(x + 32, 926, score, 26).middle();
            b.spot(x - 26, 892, 130, 68).tip(() -> Tip.of(AptitudeRuntime.name(weapon) + "资质 " + score).icon(icon)
                    .pair("这类功法的伤害", StatSheet.percent(AptitudeRules.get().multiplier(score) - 1)));
        }
    }

    // 操作

    private double left() { return menu.skin().left; }

    @Override boolean press(double x, double y, int button) {
        if (choosing) return mentors.press(x, y, button);
        if (button == 1) {
            back();
            return true;
        }
        boolean in = x >= left() && x < left() + 384 && y >= 64 && y < 114;
        if (in && !search.focused) {
            search.focus(true);
            return true;
        }
        if (!in && search.focused) search.focus(false);
        return in;
    }

    @Override boolean wheel(double x, double y, double amount) {
        if (choosing) return mentors.wheel(x, y, amount);
        int by = (int) -Math.signum(amount);
        double px = x - left();
        if (px < 410) {
            if (y < 640) row += by;
        } else if (px < 1150) {
            if (y > 755) event = Math.max(0, event + by);
            else turn = Math.max(0, turn + by * RING);
        }
        return true;
    }

    @Override boolean key(int key, int scan, int modifiers) {
        if (choosing) return mentors.key(key, scan, modifiers);
        if (!search.focused) {
            if (key != GLFW.GLFW_KEY_BACKSPACE || BACK.isEmpty()) return false;
            back();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            search.set("");
            search.focus(false);
        } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && found != null && !found.persons().isEmpty()) pick(found.persons().getFirst());
        else search.key(key);
        return true;
    }

    @Override boolean typed(char code, int modifiers) {
        return choosing ? mentors.typed(code, modifiers) : search.typed(code);
    }
    @Override void leave() {
        search.focus(false);
        mentors.leave();
        choosing = false;
    }
}
