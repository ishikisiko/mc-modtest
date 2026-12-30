package com.example.yuanxian.sim.mentorship;

import com.example.yuanxian.sim.engine.Cultivation;
import com.example.yuanxian.sim.engine.NpcCultivation;
import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.mentorship.MentorState.Duty;
import com.example.yuanxian.sim.mentorship.MentorState.Order;
import com.example.yuanxian.sim.model.Boon;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.PlayerMember;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** 同一件伤病、缺书或冲关准备属于师父。答谢和是否已接下则属于弟子。 */
final class MentorDuties {
    private MentorDuties() {}

    static List<Order> offers(SimContext ctx, PlayerMember member, boolean canImprove) {
        var p = Mentorship.master(ctx, member);
        if (p == null) return List.of();
        var rules = MentorRules.get();
        var path = rules.path(member.mentorship.path);
        var gift = path.gift();
        var result = new ArrayList<Order>();
        if (needsHealing(p)) result.add(new Order(Duty.HEAL, p.id, p.id, rules.healItem(), p.injuryEventId, false, gift));
        if (needsPill(ctx, p)) result.add(new Order(Duty.PREPARE, p.id, p.id, rules.remedies().get(p.realm), p.realm, false, gift));
        var extras = rules.studyExtras();
        for (int k = 0; k < extras.size(); k++) {
            String id = extras.get(Math.floorMod(p.id + k, extras.size()));
            if (needsBook(p, id)) {
                result.add(new Order(Duty.BOOK, p.id, p.id, id, 0, canImprove, gift));
                break;
            }
        }
        if (path.kind().equals("art")) {
            String first = path.volumes().getFirst();
            ctx.members(p.sectId).stream().filter(q -> pupil(p, q) && needsBook(q, first))
                    .findFirst().ifPresent(q -> result.add(new Order(Duty.TEACH, p.id, q.id, first, 0, canImprove, gift)));
        }
        if (needsSupplies(ctx, p))
            result.add(new Order(Duty.SUPPLY, p.id, p.id, rules.supplyItem(), ctx.state.sectStipendMonth, false, gift));
        var threat = ctx.state.persons.get(p.injurerId);
        if (threat != null && p.injury > 0 && threat.sectId != p.sectId && threat.id != p.id
                && threat.realm <= ctx.realms.indexOf(member.realmId))
            result.add(new Order(Duty.HUNT, p.id, threat.id, "", p.injuryEventId, false, gift));
        return List.copyOf(result);
    }

    private static boolean needsHealing(Person p) {
        return p.injury > 0 && p.injuryEventId != p.lastTreatment;
    }
    private static boolean needsPill(SimContext ctx, Person p) {
        return p.realm < MentorRules.get().remedies().size() && Cultivation.atRealmCap(ctx, p)
                && p.boons.stream().noneMatch(b -> b.kind.equals(Boon.BREAKTHROUGH_PILL));
    }
    private static boolean needsBook(Person p, String book) {
        return p.purchasedManuals.size() < Person.PURCHASED_MANUAL_LIMIT
                && !p.purchasedManuals.containsKey("yuanxian:" + book) && !MentorSchools.knows(p, book);
    }
    private static boolean pupil(Person master, Person q) {
        return q != null && q.masterId == master.id && q.sectId == master.sectId;
    }
    private static boolean needsSupplies(SimContext ctx, Person p) {
        return ctx.state.sectStipendMonth > p.lastSupplyMonth
                && p.spiritualPower < NpcCultivation.powerCap(ctx, p);
    }

    private static boolean slainBy(SimContext ctx, PlayerMember member, Order order) {
        var tomb = ctx.state.tombstones.get(order.target());
        return tomb != null && tomb.killerActor.equals("player:" + member.playerId);
    }

    static boolean current(SimContext ctx, PlayerMember m, Order order) {
        Person p = Mentorship.master(ctx, m);
        if (p == null || p.id != order.master()) return false;
        var target = ctx.state.persons.get(order.target());
        return switch (order.duty()) {
            case HEAL -> needsHealing(p) && order.incident() == p.injuryEventId;
            case BOOK -> needsBook(p, order.need());
            case PREPARE -> p.realm == order.incident() && needsPill(ctx, p);
            case TEACH -> pupil(p, target) && needsBook(target, order.need());
            case SUPPLY -> needsSupplies(ctx, p) && p.lastSupplyMonth < order.incident();
            case HUNT -> slainBy(ctx, m, order) || target != null && p.injury > 0
                    && p.injurerId == target.id && p.injuryEventId == order.incident() && p.sectId != target.sectId;
        };
    }

    static void refresh(SimContext ctx, PlayerMember m) {
        var record = m.mentorship;
        if (record.order != null && !current(ctx, m, record.order)) {
            record.order = null;
            record.result = "先前的托付已撤下，物品仍由你保管。";
        }
    }

    /** 消耗物品和答谢入账只在最后复核后进行。答谢可留待有空间时领取。 */
    static boolean complete(SimContext ctx, PlayerMember m, Order order, BooleanSupplier commit) {
        var record = m.mentorship;
        var p = ctx.state.persons.get(order.master());
        var rules = MentorRules.get();
        if (record.pending != null || order.duty() == Duty.HUNT && !slainBy(ctx, m, order)
                || order.tuition() && record.free == Integer.MAX_VALUE || !commit.getAsBoolean()) return false;
        record.result = switch (order.duty()) {
            case HEAL -> {
                int before = p.injury;
                com.example.yuanxian.sim.engine.NpcCombatLedger.applyTreatment(ctx, p, rules.healPoints());
                yield "师父服下回春丹，伤势从 " + before + " 降到 " + p.injury + "。";
            }
            case PREPARE -> {
                p.boons.add(new Boon(Boon.BREAKTHROUGH_PILL, "弟子所赠", rules.breakthroughBonus(), -1));
                yield "师父收下了破境丹，下次冲关时使用。";
            }
            case BOOK -> {
                // 和拍卖所得一样，交书不代表学会。由命簿逐日研读后才可传给弟子。
                p.purchasedManuals.put("yuanxian:" + order.need(), false);
                yield "师父收下了典籍，研读完毕后会传给门下弟子。";
            }
            case TEACH -> {
                var pupil = ctx.state.persons.get(order.target());
                pupil.purchasedManuals.put("yuanxian:" + order.need(), true);
                yield pupil.name() + "已学会这门功法。";
            }
            case SUPPLY -> {
                p.lastSupplyMonth = ctx.state.sectStipendMonth;
                NpcCultivation.recover(ctx, p.id, rules.supplyPower());
                yield "师父服下回灵丹，恢复了灵力。";
            }
            case HUNT -> "伤害师父的修士已被你击败。";
        };
        if (order.tuition()) record.free++;
        else record.pending = order.thanks();
        record.order = null;
        return true;
    }
}
