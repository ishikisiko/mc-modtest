package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.net.MentorRoster;
import com.example.yuanxian.sim.runtime.net.MentorRoster.Teacher;
import com.example.yuanxian.sim.runtime.net.MentorRoster.Volume;
import com.example.yuanxian.sim.runtime.net.WorldSimQuery;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot.PersonSummary;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** 天下的本宗师承页。按人排座，右栏切换同一人的传承；所有授业操作都留在当面对话。 */
final class MentorPage extends MenuPage {
    private static final List<String> CATEGORIES = List.of("全部", "武技", "五行术法", "心法与身法", "炼丹", "炼器", "制符");
    private static final List<String> ICONS = List.of("self", "atk", "fire", "airstep", "pill", "anvil", "feather");
    private static final int SEATS = 7, ROWS = 3;
    private static final double CY = 404, RADIUS = 246;
    private final MentorData data = new MentorData(WorldSimQuery.mentors());
    private final Field search = new Field(WorldSimQuery.MAX_TEXT);
    private final Runnable back;
    private final IntConsumer inspect;
    private List<List<Teacher>> people = List.of();
    private int category, selected = -1, volume;
    private String path = "", lastSearch = "";

    MentorPage(HMenuScreen menu, Runnable back, IntConsumer inspect) {
        super(menu);
        this.back = back;
        this.inspect = inspect;
    }

    @Override void tick() { data.tick(); }

    private static boolean matches(Teacher t, String word) {
        return word.isEmpty() || t.name().contains(word) || t.path().contains(word) || t.specialty().contains(word)
                || t.volumes().stream().anyMatch(v -> v.name().contains(word));
    }

    private void choose(Teacher teacher) {
        selected = teacher.personId();
        path = teacher.path();
        volume = teacher.volumes().size() > 1 ? 1 : 0;
        var word = search.text.strip();
        if (word.isEmpty()) return;
        for (int i = 0; i < teacher.volumes().size(); i++) {
            if (teacher.volumes().get(i).name().contains(word)) {
                volume = i;
                break;
            }
        }
    }

    private void clear() {
        search.focus(false);
        search.set("");
        category = 0;
    }

    @Override void build(Board b, PanelContext c) {
        double x = b.skin.left, side = x + 1200;
        var snapshot = data.snapshot();
        var roster = data.roster();
        b.node(x + 36, 100, 34, "gate2", Node.PLAIN);
        b.text(x + 90, 100, "本宗师承", 40).middle().title();
        b.node(x + 1104, 92, 26, "back", Node.PLAIN);
        b.circle(x + 1104, 92, 32).tip("返回天下").click(this::close);
        b.tile(x, 166, 384, 64, search.focused ? Tile.ON : Tile.PLAIN);
        b.icon("search", x + 34, 198, 32);
        b.live.add(ui -> search.draw(ui, x + 66, 198, 304, 26, "搜索人名或功法"));
        b.panel(x + 1160, 64, 500, 952);
        if (snapshot == null || snapshot.mentorship() == null) {
            b.dim(side + 210, 500, snapshot == null ? "正在翻阅命簿" : "命簿暂不可用", 26).centre();
            return;
        }
        var word = search.text.strip();
        var matches = roster.teachers().stream().filter(t -> matches(t, word)).toList();
        filters(b, x, matches);
        relationship(b, c, x, snapshot, roster);
        var byPerson = new LinkedHashMap<Integer, List<Teacher>>();
        for (var t : matches) {
            if (category == 0 || t.category().equals(CATEGORIES.get(category)))
                byPerson.computeIfAbsent(t.personId(), id -> new ArrayList<>()).add(t);
        }
        people = List.copyOf(byPerson.values());
        if (people.isEmpty()) {
            boolean filtered = !word.isEmpty() || category != 0;
            b.dim(side + 210, 480, filtered ? "没有符合条件的老师" : snapshot.mine() == null
                    ? "入门后可查看本宗师承" : "本宗暂无可授业的前辈", 26).centre().shrink(420);
            if (filtered) {
                b.button(side, 906, 420, 72, false);
                b.text(side + 210, 942, "清除筛选", 28).centre().middle();
                b.spot(side, 906, 420, 72).click(this::clear);
            }
            if (!roster.history().isBlank()) {
                b.accent(x + 456, 180, "求学记录", 32);
                b.text(x + 456, 242, roster.history(), 25).within(620).lines(15);
            }
            return;
        }
        var paths = byPerson.getOrDefault(selected, byPerson.getOrDefault(roster.masterId(), people.getFirst()));
        Teacher teacher = paths.stream().filter(t -> t.path().equals(path)).findFirst().orElse(paths.getFirst());
        if (teacher.personId() != selected || !teacher.path().equals(path) || !word.equals(lastSearch)) choose(teacher);
        lastSearch = word;
        int page = people.indexOf(paths) / SEATS;
        ring(b, x, snapshot, page);
        detail(b, c, side, snapshot, paths, teacher);
    }

    private void filters(Board b, double x, List<Teacher> matches) {
        for (int i = 0; i < CATEGORIES.size(); i++) {
            int index = i;
            String name = CATEGORIES.get(i);
            long count = matches.stream().filter(t -> index == 0 || t.category().equals(name)).map(Teacher::personId).distinct().count();
            double y = 266 + i * 70;
            if (category == i) b.tile(x, y, 384, 62, Tile.FLAT_ON);
            else if (i > 0 && category != i - 1) b.line(x + 10, y - 4, x + 374, y - 4);
            b.icon(ICONS.get(i), x + 40, y + 31, 37);
            b.text(x + 80, y + 31, name, 27).middle().color(category == i ? Board.ACCENT : 0xffe8e4dd);
            b.dim(x + 356, y + 31, count, 23).middle().right();
            b.spot(x, y, 384, 62).click(() -> {
                search.focus(false);
                category = index;
            });
        }
    }

    static PersonSummary person(WorldSimSnapshot snapshot, int id) {
        return snapshot.persons().stream().filter(p -> p.id() == id).findFirst().orElse(null);
    }

    private void relationship(Board b, PanelContext c, double x, WorldSimSnapshot snapshot, MentorRoster roster) {
        var master = person(snapshot, roster.masterId());
        String relationship = roster.relationship().isBlank() ? "尚未拜师" : roster.relationship();
        b.tile(x, 778, 384, 238, Tile.PLAIN);
        b.node(x + 56, 841, 36, master == null ? "master" : null, Node.PLAIN);
        if (master != null) WorldPage.portrait(b, master, x + 56, 841, 32);
        b.accent(x + 110, 797, master == null ? "我的师父" : "师父 · " + master.name(), 26).shrink(254);
        b.text(x + 110, 838, relationship, 22).within(254).lines(2);
        b.line(x + 20, 918, x + 364, 918);
        if (!roster.history().isBlank()) b.dim(x + 20, 964, roster.history(), 21).middle().within(344).lines(2);
        else if (snapshot.mine() != null) {
            String rank = WorldSimText.rank(snapshot.mine().rank()).getString();
            if (c.profile() != null) rank += " · " + c.stageName(c.profile().realmId(), c.profile().stageId()).getString();
            b.dim(x + 192, 964, rank, 23).middle().centre().shrink(350);
        }
        var spot = b.spot(x, 778, 384, 238).tip(() -> Tip.of("师承记录").text(relationship).text(roster.history()));
        if (master != null) spot.click(() -> {
            clear();
            var first = roster.teachers().stream().filter(t -> t.personId() == master.id()).findFirst();
            if (first.isPresent()) choose(first.get());
            else inspect.accept(master.id());
        });
    }

    private void ring(Board b, double x, WorldSimSnapshot snapshot, int page) {
        double cx = x + 775;
        int start = page * SEATS, count = Math.min(SEATS, people.size() - start);
        b.custom("mentor web", (g, skin) -> skin.web(g, cx, CY, RADIUS));
        for (int i = 0; i < count; i++) {
            var paths = people.get(start + i);
            var first = paths.getFirst();
            boolean on = first.personId() == selected;
            var shown = on ? paths.stream().filter(t -> t.path().equals(path)).findFirst().orElse(first) : first;
            var p = person(snapshot, first.personId());
            double angle = (2 * i - (count == 1 ? 0 : 1)) * Math.PI / count - Math.PI / 2;
            double dx = Math.cos(angle) * RADIUS * 1.16, dy = Math.sin(angle) * RADIUS;
            double px = cx + dx, py = CY + dy, length = Math.hypot(dx, dy);
            double ux = dx / length, uy = dy / length, mid = (length + 46) / 2;
            b.custom(List.of("mentor link", px, py, on), (g, skin) -> skin.link(g,
                    Draw.line(cx + ux * 108, CY + uy * 108, px - ux * 62, py - uy * 62), on ? skin.accent : skin.dim));
            int icon = Math.max(0, CATEGORIES.indexOf(shown.category()));
            b.node(cx + ux * mid, CY + uy * mid, 22, ICONS.get(icon), Node.PLAIN.on(on));
            b.node(px, py, 60, p == null ? "self" : null, Node.PLAIN.on(on).rim(on ? b.skin.accent : b.skin.me));
            if (p != null) WorldPage.portrait(b, p, px, py, 55);
            b.text(px, py + (py < CY - 90 ? -84 : 84), first.name(), 23).centre().middle().plate().shrink(128)
                    .color(on ? Board.ACCENT : 0xffe8e4dd);
            b.circle(px, py, 64).tip(() -> {
                var tip = Tip.of(first.name(), first.rank() + " · " + first.realm()).text(first.location());
                for (var t : paths) tip.text(t.path(), Board.ACCENT);
                return tip;
            }).click(() -> {
                search.focus(false);
                if (!on) choose(first);
            });
        }
        String sect = snapshot.mine() == null ? "师承" : snapshot.mine().sectName();
        b.node(cx, CY, 106, null, Node.PLAIN.large());
        b.icon(Sects.icon(sect), cx, CY - 24, 90);
        b.text(cx, CY + 50, sect, 27).centre().middle().shrink(165);
        b.circle(cx, CY, 106).tip(sect);
        if (people.size() > SEATS) pager(b, x + 1040, 742, page, Math.ceilDiv(people.size(), SEATS),
                next -> choose(people.get(next * SEATS).getFirst()));
    }

    private void pager(Board b, double x, double y, int page, int total, IntConsumer select) {
        b.dim(x, y, (page + 1) + " / " + total, 21).centre().middle();
        for (int step : new int[]{-1, 1}) {
            double at = x + step * 65;
            int next = page + step;
            boolean enabled = next >= 0 && next < total;
            b.node(at, y, 19, step < 0 ? "back" : "go", Node.PLAIN.dim(!enabled));
            if (enabled) b.circle(at, y, 25).click(() -> {
                search.focus(false);
                select.accept(next);
            });
        }
    }

    private void detail(Board b, PanelContext c, double x, WorldSimSnapshot snapshot, List<Teacher> paths, Teacher t) {
        var p = person(snapshot, t.personId());
        b.text(x, 104, t.name(), 50).title().shrink(308);
        String role = t.personId() == data.roster().masterId() ? "师父" : t.rank();
        b.dim(x, 183, role + " · " + t.realm(), 26).shrink(310);
        b.node(x + 372, 155, 44, "master", Node.PLAIN);
        b.circle(x + 372, 155, 48).tip("查看" + t.name() + "的人物关系").click(() -> {
            search.focus(false);
            inspect.accept(t.personId());
        });
        b.line(x, 239, x + 420, 239);
        b.icon("roots", x + 23, 290, 35);
        b.text(x + 64, 290, t.specialty(), 25).middle().shrink(356);
        b.icon("map", x + 23, 358, 35);
        b.text(x + 64, 358, t.location(), 24).middle().within(356).lines(2);
        b.spot(x, 250, 420, 150).tip(() -> Tip.of(t.name(), t.rank()).text(t.specialty()).text(t.location()));
        b.line(x, 412, x + 420, 412);
        b.accent(x, 458, t.path(), 30).middle().shrink(paths.size() > 1 ? 234 : 420);
        if (paths.size() > 1) pager(b, x + 334, 458, paths.indexOf(t), paths.size(), next -> choose(paths.get(next)));
        var books = t.volumes();
        if (books.isEmpty()) b.dim(x, 548, "暂无可查看的传承", 24);
        else {
            volume = Math.clamp(volume, 0, books.size() - 1);
            int start = volume / ROWS * ROWS;
            for (int i = start; i < Math.min(books.size(), start + ROWS); i++)
                book(b, c, x, 500 + (i - start) * 110, books.get(i), i);
            if (books.size() > ROWS) pager(b, x + 210, 837, volume / ROWS, Math.ceilDiv(books.size(), ROWS),
                    next -> volume = next * ROWS);
            var book = books.get(volume);
            double left = b.skin.left + 434;
            b.line(left, 788, left + 688, 788);
            b.accent(left, 810, book.name(), 30).shrink(395);
            b.dim(left + 688, 830, book.status(), 23).right().middle().shrink(274);
            b.text(left, 866, description(book), 24).within(688).lines(4);
            b.spot(left, 806, 688, 210).tip(() -> Tip.of(book.name()).text(book.status(), Board.ACCENT).text(description(book)));
        }
        MentorTracker.button(b, menu, x, snapshot, p);
    }

    private void book(Board b, PanelContext c, double x, double y, Volume book, int index) {
        b.tile(x, y, 420, 96, index == volume ? Tile.ON : Tile.PLAIN);
        var item = book.icon().isEmpty() ? null : ResourceLocation.tryParse(book.icon());
        var stack = item == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(item).map(ItemStack::new).orElse(ItemStack.EMPTY);
        var art = book.technique().isEmpty() ? null : ResourceLocation.tryParse(book.technique());
        if (!stack.isEmpty()) b.item(stack, x + 16, y + 20, 56);
        else if (art != null) b.tech(x + 44, y + 48, 56, ArtPage.look(c, art), false);
        else b.icon("scroll", x + 44, y + 48, 48);
        boolean longText = book.name().length() > 8 || book.status().length() > 6;
        b.text(x + 88, y + (longText ? 28 : 48), book.name(), 25).middle().shrink(longText ? 312 : 180);
        b.dim(x + 402, y + (longText ? 68 : 48), book.status(), 21).middle().right().shrink(longText ? 312 : 125)
                .color(index == volume ? Board.ACCENT : Tip.argb(b.skin.dim));
        b.spot(x, y, 420, 96).tip(() -> Tip.of(book.name()).text(book.status(), Board.ACCENT).text(description(book))).click(() -> {
            search.focus(false);
            volume = index;
        });
    }

    private static String description(com.example.yuanxian.sim.runtime.net.MentorRoster.Volume book) {
        if (book.technique().isEmpty()) return book.description();
        var id = ResourceLocation.tryParse(book.technique());
        String effect = id == null ? "" : com.example.yuanxian.client.cultivation.panel.PanelAssets.brief(id);
        return (effect + " " + book.description()).strip();
    }

    private void close() {
        leave();
        back.run();
    }

    @Override void leave() { search.focus(false); }

    @Override boolean press(double x, double y, int button) {
        if (button == 1) close();
        else search.focus(x >= menu.skin().left && x < menu.skin().left + 384 && y >= 166 && y < 230);
        return true;
    }

    @Override boolean wheel(double x, double y, double amount) {
        if (people.isEmpty() || x < menu.skin().left + 400) return false;
        int by = (int) -Math.signum(amount);
        for (int i = 0; i < people.size(); i++) {
            var paths = people.get(i);
            if (paths.getFirst().personId() != selected) continue;
            if (x >= menu.skin().left + 1160) {
                var t = paths.stream().filter(each -> each.path().equals(path)).findFirst().orElse(paths.getFirst());
                volume = Math.clamp(volume + by, 0, Math.max(0, t.volumes().size() - 1));
            } else {
                int next = (i / SEATS + by) * SEATS;
                if (next >= 0 && next < people.size()) choose(people.get(next).getFirst());
            }
            return true;
        }
        return false;
    }

    @Override boolean key(int key, int scan, int modifiers) {
        if (!search.focused) {
            if (key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_BACKSPACE) return false;
            close();
        } else if (key == GLFW.GLFW_KEY_ESCAPE) {
            search.set("");
            search.focus(false);
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) search.focus(false);
        else search.key(key);
        return true;
    }

    @Override boolean typed(char code, int modifiers) { return search.typed(code); }
}
