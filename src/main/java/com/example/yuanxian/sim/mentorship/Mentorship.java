package com.example.yuanxian.sim.mentorship;

import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.mentorship.MentorRules.Gift;
import com.example.yuanxian.sim.mentorship.MentorState.Copy;
import com.example.yuanxian.sim.mentorship.MentorState.End;
import com.example.yuanxian.sim.mentorship.MentorState.History;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.PlayerMember;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** 由 WorldSim 持有。所有写操作在服务器线程重查当下的师徒、卷目与收据。 */
public final class Mentorship {
    private final SimContext ctx;
    private final Map<String, BeforeDay> before = new HashMap<>();

    public Mentorship(SimContext ctx) { this.ctx = ctx; }

    private record BeforeDay(int master, boolean atHome, Set<String> books, boolean hadOrder,
                             List<History> waiting) {}
    public record Notice(boolean returned, List<String> newBooks, boolean withdrawn, boolean successorFound) {}

    private static Set<String> subjects(Person master) {
        var books = new LinkedHashSet<>(MentorSchools.teacher(master).extras());
        master.teachings.forEach((id, count) -> {
            var path = MentorRules.get().path(id);
            for (int i = 0; i < count; i++) books.add(path.key(i));
        });
        return books;
    }

    /** 只比较这次日结前后的命簿，不把提醒写成重复的天下纪事。 */
    public void beforeDay() {
        before.clear();
        for (var m : ctx.state.playerMembers.values()) {
            if (m.masterId < 0 && m.mentorship.history.isEmpty()) continue;
            var teacher = master(ctx, m);
            var waiting = m.mentorship.history.values().stream()
                    .filter(h -> h.next() >= 0 && successor(h) < 0).toList();
            if (teacher == null && waiting.isEmpty()) continue;
            before.put(m.playerId, new BeforeDay(m.masterId, teacher != null && teacher.status.equals("at_sect"),
                    teacher == null ? Set.of() : subjects(teacher), m.mentorship.order != null, waiting));
        }
    }

    public Notice notice(String player) {
        var prior = before.get(player);
        var m = ctx.state.playerMembers.get(player);
        if (prior == null || m == null) return new Notice(false, List.of(), false, false);
        boolean found = prior.waiting.stream().anyMatch(h -> successor(h) >= 0);
        var teacher = master(ctx, m);
        if (teacher == null || teacher.id != prior.master) return new Notice(false, List.of(), false, found);
        var books = subjects(teacher);
        books.removeAll(prior.books);
        return new Notice(!prior.atHome && teacher.status.equals("at_sect"), List.copyOf(books),
                prior.hadOrder && m.mentorship.order == null, found);
    }

    public static void bind(SimContext ctx, PlayerMember member, Person master, String path) {
        if (master.teachings.isEmpty()) MentorSchools.staff(ctx);
        if (path.isEmpty()) path = master.teachings.keySet().stream().findFirst().orElseThrow();
        if (!master.teachings.containsKey(path)) throw new IllegalArgumentException("master_not_here");
        member.masterId = master.id;
        var record = member.mentorship;
        record.path = path;
        record.since = Math.max(0, ctx.state.sectStipendMonth);
        record.order = null;
        record.result = "";
    }

    public static void end(SimContext ctx, PlayerMember member, End reason) {
        int id = member.masterId;
        if (id < 0) return;
        var record = member.mentorship;
        if (member.inSect() && !record.path.isEmpty()) {
            var path = MentorRules.get().path(record.path);
            var master = ctx.state.persons.get(id);
            if (ctx.state.tombstones.containsKey(id)) reason = End.DIED;
            int next = -1;
            if (reason == End.GRADUATED && master != null)
                next = master.teachings.getOrDefault(path.id(), 0);
            if (reason == End.DIED) {
                next = 0;
                while (next < path.volumes().size() && record.copies.containsKey(path.key(next))) next++;
            }
            if (next >= path.volumes().size()) next = -1;
            boolean uncollected = record.copies.values().stream().anyMatch(c -> c.teacher() == id && !c.held());
            var history = new History(id, member.sectId, ctx.nameOf(id), path.id(), reason, ctx.day(), next,
                    reason == End.DIED && !uncollected);
            if (reason == End.RESIGNED || reason == End.LEFT)
                record.history.putIfAbsent(id, history);
            else record.history.put(id, history);
        }
        member.masterId = -1;
        record.path = "";
        record.since = -1;
        record.order = null;
        record.result = "";
    }

    public static void reconcile(SimContext ctx) {
        MentorSchools.staff(ctx);
        for (var member : ctx.state.playerMembers.values()) {
            var master = ctx.state.persons.get(member.masterId);
            if (member.masterId < 0 || master == null || master.sectId != member.sectId) continue;
            if (member.mentorship.path.isEmpty() && !master.teachings.isEmpty()) bind(ctx, member, master, "");
            MentorDuties.refresh(ctx, member);
        }
    }

    public MentorState.View view(String player) {
        var m = ctx.state.playerMembers.get(player);
        return (m == null ? new MentorState() : m.mentorship).view();
    }

    public List<MentorSchools.Teacher> teachers(int sect) { return MentorSchools.list(ctx, sect); }
    public List<String> studied(int person) { return MentorSchools.studied(ctx.state.persons.get(person)); }
    public int successor(History entry) { return MentorSchools.successor(ctx, entry); }
    public long month() { return Math.max(0, ctx.state.sectStipendMonth); }

    static Person master(SimContext ctx, PlayerMember m) {
        if (m == null || !m.inSect() || m.masterId < 0 || m.rank.equals("outer") || m.mentorship.path.isEmpty()) return null;
        var teacher = ctx.state.persons.get(m.masterId);
        return teacher != null && teacher.sectId == m.sectId && ctx.sect(m.sectId).active() ? teacher : null;
    }

    public boolean active(String player, int teacher) {
        var current = master(ctx, ctx.state.playerMembers.get(player));
        return current != null && current.id == teacher;
    }

    public boolean here(String player, int teacher) {
        return active(player, teacher) && ctx.state.persons.get(teacher).status.equals("at_sect");
    }

    public boolean depart(String player, int teacher, boolean graduate, Predicate<String> known) {
        var member = ctx.state.playerMembers.get(player);
        if (!here(player, teacher)) return false;
        var path = MentorRules.get().path(member.mentorship.path);
        int count = ctx.state.persons.get(teacher).teachings.getOrDefault(path.id(), 0);
        if (graduate && (count < 1 || !known.test(path.key(count - 1)))) return false;
        end(ctx, member, graduate ? End.GRADUATED : End.RESIGNED);
        return true;
    }

    public boolean hasFreeLesson(String player) {
        var member = ctx.state.playerMembers.get(player);
        return member != null && member.mentorship.free > 0;
    }

    public boolean consumeFreeLesson(String player, int teacher) {
        if (!here(player, teacher) || !hasFreeLesson(player)) return false;
        ctx.state.playerMembers.get(player).mentorship.free--;
        return true;
    }

    public boolean validCopy(String player, String key, long serial) {
        var m = ctx.state.playerMembers.get(player);
        if (m == null || serial <= 0) return false;
        var copy = m.mentorship.copies.get(key);
        return copy != null && copy.held() && copy.serial() == serial;
    }

    public boolean learnedSeal(String player, String key) {
        var m = ctx.state.playerMembers.get(player);
        return m != null && m.mentorship.seals.contains(key);
    }

    public boolean learnSeal(String player, String key, long serial) {
        return key.startsWith("talisman:") && validCopy(player, key, serial)
                && ctx.state.playerMembers.get(player).mentorship.seals.add(key);
    }

    /** 新卷须由当面亲授或持荐书求学；容量不足时先记为寄存，不能生成有效抄本。 */
    public boolean grant(String player, int teacher, String pathId, String key, int referral,
                         boolean handedOut, BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(player);
        var person = ctx.state.persons.get(teacher);
        if (member == null || person == null || !person.status.equals("at_sect")) return false;
        var record = member.mentorship;
        if (record.copies.containsKey(key)) return false;
        History letter = null;
        int next = -1;
        if (referral >= 0) {
            letter = record.history.get(referral);
            if (letter == null || !letter.path().equals(pathId) || successor(letter) != teacher) return false;
            var path = MentorRules.get().path(pathId);
            if (!path.key(letter.next()).equals(key)) return false;
            if (letter.next() + 1 < path.volumes().size()) next = letter.next() + 1;
        } else {
            if (!here(player, teacher)) return false;
            if (pathId.isEmpty()) {
                if (!MentorSchools.teacher(person).extras().contains(key)) return false;
            } else {
                int count = person.teachings.getOrDefault(pathId, 0);
                if (count <= 0) return false;
                int index = MentorRules.get().path(pathId).index(key);
                if (index < 0 || index >= count) return false;
            }
        }
        var copy = new Copy(teacher, pathId, 1, handedOut);
        if (!commit.getAsBoolean()) return false;
        record.copies.put(key, copy);
        if (letter != null) record.history.put(referral, letter.continued(next));
        return true;
    }

    /** 已领取的卷换发时废止原序号；背包提交失败则原件继续有效。 */
    public boolean replaceCopy(String player, String key, Copy old, BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(player);
        if (member == null || old == null || !old.equals(member.mentorship.copies.get(key))) return false;
        var next = new Copy(old.teacher(), old.path(), Math.incrementExact(old.serial()), true);
        if (!commit.getAsBoolean()) return false;
        member.mentorship.copies.put(key, next);
        return true;
    }

    public boolean canClaimMonth(String player, int teacher) {
        var member = ctx.state.playerMembers.get(player);
        return active(player, teacher) && month() > member.mentorship.since && month() > member.mentorship.claimed;
    }

    public boolean claimMonth(String player, int teacher, long expected, BooleanSupplier commit) {
        if (expected != month() || !canClaimMonth(player, teacher) || !commit.getAsBoolean()) return false;
        ctx.state.playerMembers.get(player).mentorship.claimed = expected;
        return true;
    }

    public boolean claimProtection(String player, int teacher, String realm, BooleanSupplier commit) {
        int tier = MentorRules.get().realms().indexOf(realm);
        if (!here(player, teacher) || tier < 0 || ctx.state.persons.get(teacher).realm <= tier) return false;
        var received = ctx.state.playerMembers.get(player).mentorship.protectedRealms;
        if (received.contains(realm) || !commit.getAsBoolean()) return false;
        return received.add(realm);
    }

    public boolean claimLegacy(String player, History expected, BooleanSupplier commit) {
        var member = ctx.state.playerMembers.get(player);
        if (member == null || !expected.legacy() || !expected.equals(member.mentorship.history.get(expected.master()))
                || !commit.getAsBoolean()) return false;
        member.mentorship.history.put(expected.master(), expected.collected());
        return true;
    }

    public boolean continueLetter(String player, History expected, int teacher, Predicate<String> known) {
        var m = ctx.state.playerMembers.get(player);
        if (m == null || expected.next() < 0 || !expected.equals(m.mentorship.history.get(expected.master()))
                || teacher < 0 || successor(expected) != teacher
                || !ctx.state.persons.get(teacher).status.equals("at_sect")) return false;
        var path = MentorRules.get().path(expected.path());
        String key = path.key(expected.next());
        if (!known.test(key) && !m.mentorship.copies.containsKey(key)) return false;
        int next = expected.next() + 1;
        m.mentorship.history.put(expected.master(), expected.continued(next < path.volumes().size() ? next : -1));
        return true;
    }

    public List<MentorState.Order> offers(String player, boolean canImprove) {
        return MentorDuties.offers(ctx, ctx.state.playerMembers.get(player), canImprove);
    }
    public boolean current(String player, MentorState.Order order) {
        var member = ctx.state.playerMembers.get(player);
        return member != null && order != null && order.equals(member.mentorship.order)
                && MentorDuties.current(ctx, member, order);
    }
    public boolean take(String player, MentorState.Order order, boolean canImprove) {
        var m = ctx.state.playerMembers.get(player);
        if (m == null || m.mentorship.pending != null || !offers(player, canImprove).contains(order)) return false;
        if (current(player, m.mentorship.order)) return false;
        m.mentorship.orderSerial = Math.incrementExact(m.mentorship.orderSerial);
        m.mentorship.order = order;
        m.mentorship.result = "";
        return true;
    }
    /** 同一份托付放弃再接也有新的收据，行迹页的旧确认不能撤掉新单。 */
    public boolean cancel(String player, long serial) {
        var member = ctx.state.playerMembers.get(player);
        if (member == null || serial <= 0 || serial != member.mentorship.orderSerial
                || !current(player, member.mentorship.order)) return false;
        member.mentorship.order = null;
        member.mentorship.result = "";
        return true;
    }
    public boolean complete(String player, MentorState.Order order, BooleanSupplier commit) {
        return current(player, order) && MentorDuties.complete(ctx, ctx.state.playerMembers.get(player), order, commit);
    }
    public boolean claimThanks(String player, Gift expected, BooleanSupplier commit) {
        var m = ctx.state.playerMembers.get(player);
        if (m == null || expected == null || !expected.equals(m.mentorship.pending) || !commit.getAsBoolean()) return false;
        m.mentorship.pending = null;
        return true;
    }
}
