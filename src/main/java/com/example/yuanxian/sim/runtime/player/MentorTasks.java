package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.npc.MentorPage.Action;
import com.example.yuanxian.npc.MentorPage.Row;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.mentorship.MentorState;
import com.example.yuanxian.sim.mentorship.MentorState.Duty;
import com.example.yuanxian.sim.mentorship.MentorState.Order;
import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.sim.runtime.player.MentorshipRuntime.Reply;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import static com.example.yuanxian.sim.runtime.player.MentorshipRuntime.*;

final class MentorTasks {
    private MentorTasks() {}

    private static String title(Duty duty) {
        return switch (duty) {
            case HEAL -> "替师疗伤";
            case PREPARE -> "筹备突破";
            case BOOK -> "补全传承";
            case TEACH -> "代传功法";
            case SUPPLY -> "代师制备";
            case HUNT -> "代师除患";
        };
    }

    private static String receipt(Order order) {
        // 编号只用于匹配服务器本次确实发过的选项，不从客户端读取物品、数量或目标坐标。
        String change = switch (order.duty()) {
            case BOOK, TEACH -> order.need();
            default -> Long.toString(order.incident(), 36);
        };
        return order.duty().name() + "_" + order.target() + "_" + change + (order.tuition() ? "_free" : "");
    }

    private static boolean needsItem(Order order) {
        return order.duty() != Duty.TEACH && order.duty() != Duty.HUNT;
    }

    private static boolean accepts(ServerPlayer player, Order order, ItemStack stack) {
        if (stack.isEmpty() || MentorCopies.bound(stack)) return false;
        if (order.duty() == Duty.BOOK) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", order.need());
            return stack.getItem() instanceof TechniqueManualItem
                    && TechniqueManualItem.technique(stack, player.registryAccess()).filter(id::equals).isPresent();
        }
        return stack.is(item(order.need()).getItem())
                && (order.duty() != Duty.HEAL || PillQuality.get(stack) >= MentorRules.get().healQuality());
    }

    private static int slot(ServerPlayer player, Order order, List<ItemStack> inventory) {
        int best = -1;
        for (int i = 0; i < 36; i++) {
            var stack = inventory.get(i);
            if (!accepts(player, order, stack)) continue;
            if (order.duty() == Duty.BOOK) return i;
            if (best < 0 || PillQuality.get(stack) < PillQuality.get(inventory.get(best))) best = i;
        }
        return best;
    }

    private static String ready(ServerPlayer p, WorldSim sim, Order order) {
        if (order.duty() == Duty.TEACH)
            return MentorCopies.known(p, "art:" + order.need()) ? "" : "请先学会这门功法。";
        if (order.duty() == Duty.HUNT)
            return sim.person(order.target()).filter(PersonView::alive).isPresent() ? "目标尚未击败。" : "";
        if (slot(p, order, p.getInventory().items) >= 0) return "";
        if (order.duty() == Duty.BOOK) return "请把可转授的完整秘籍放入背包。";
        return "背包里缺少符合要求的丹药。";
    }

    private static String targetName(WorldSim sim, int id) {
        return sim.person(id).map(PersonView::name).orElse("同门");
    }

    private static String recipient(WorldSim sim, Order order) {
        if (order.duty() == Duty.TEACH) return targetName(sim, order.target());
        return sim.person(order.master()).filter(p -> p.status().equals("at_sect"))
                .map(PersonView::name).orElse("守山执事");
    }

    private static String objective(ServerPlayer player, WorldSim sim, Order order) {
        String who = recipient(sim, order);
        return switch (order.duty()) {
            case TEACH -> "向" + who + "传授《" + MentorCopies.name(player, "art:" + order.need()) + "》。";
            case HUNT -> "击败" + targetName(sim, order.target()) + "，再向" + who + "复命。";
            case BOOK -> "把一部《" + MentorCopies.name(player, "art:" + order.need()) + "》全本交给" + who + "。";
            case HEAL -> "交给" + who + "一枚" + NpcDialogueText.of(PillQuality.name(MentorRules.get().healQuality()))
                    + "或更好的回春丹。";
            case PREPARE, SUPPLY -> "交给" + who + "一枚" + itemName(item(order.need())) + "。";
        };
    }

    private static String benefit(WorldSim sim, Order order) {
        var rules = MentorRules.get();
        int injury = sim.person(order.master()).map(PersonView::injury).orElse(0);
        return switch (order.duty()) {
            case HEAL -> "师父的伤势　" + injury + " → " + Math.max(0, injury - rules.healPoints());
            case BOOK -> "师父学会后，门下弟子都可以来求学。";
            case PREPARE -> "这枚丹药能提高师父下次冲关的胜算。";
            case TEACH -> "教会后，师弟或师妹就能使用这门功法。";
            case SUPPLY -> "师父服下后，最多恢复 " + rules.supplyPower() + " 点灵力。";
            case HUNT -> "此人曾打伤你的师父。";
        };
    }

    private static String reward(Order order) {
        return order.tuition() ? "下次授业免学费" : goods(order.thanks());
    }

    record Notes(List<String> lines, int target, long serial) {}

    static Notes notes(ServerPlayer p, WorldSim sim, MentorState.View state) {
        var order = state.order();
        var lines = new ArrayList<String>();
        int target = -1;
        long serial = 0;
        if (order != null && sim.mentorship().current(p.getStringUUID(), order)) {
            serial = state.orderSerial();
            String blocked = ready(p, sim, order);
            lines.add(title(order.duty()));
            lines.add(objective(p, sim, order));
            lines.add(blocked.isEmpty() ? "可办理" : blocked);
            lines.add("答谢：" + reward(order));
            boolean visit = order.duty() == Duty.TEACH || order.duty() == Duty.HUNT && !blocked.isBlank();
            target = visit ? order.target() : order.master();
            if (!visit && !sim.mentorship().here(p.getStringUUID(), order.master())) {
                var m = sim.playerMember(p.getStringUUID());
                target = m.flatMap(v -> sim.stewardOf(v.sectId())).map(PersonView::id).orElse(-1);
            }
        } else if (order != null) lines.add("此事已经解决，无须再交物品。");
        else if (!state.result().isEmpty()) lines.add(state.result());
        if (state.pending() != null) lines.add("待领答谢：" + goods(state.pending()));
        if (state.free() > 0) lines.add("可免学费 " + state.free() + " 次");
        return new Notes(List.copyOf(lines), target, serial);
    }

    static void show(MentorshipRuntime c) {
        String tab = c.steward && !c.own ? "代办" : "托付";
        if (c.state.pending() != null) {
            thanks(c, tab);
            return;
        }
        var order = c.state.order();
        boolean taken = c.school.current(c.id, order);
        if (taken) {
            display(c, tab, order, true);
            return;
        }
        if (!c.own && !c.steward) return;
        if (!c.state.result().isEmpty() || order != null) {
            String result = order == null ? c.state.result() : "此事已经解决，无须再交物品。";
            c.rows.add(new Row(tab, "receipt", "上次托付", "结果", LETTER, "", c.member.masterName(),
                    List.of(result), List.of()));
        }
        var stats = c.sim.aptitudes(c.member.masterId());
        boolean canImprove = AptitudeRules.get().ids().stream().anyMatch(k -> stats.get(k) > AptitudeRuntime.score(c.player, k));
        var offers = c.school.offers(c.id, canImprove);
        for (var o : offers) display(c, tab, o, false);
        if (offers.isEmpty() && order == null && c.state.result().isEmpty())
            c.rows.add(new Row(tab, "none", "师门托付", "暂无", BOOK, "", c.member.masterName(),
                    List.of("师父目前没有需要你帮忙的事。"), List.of()));
    }

    static void thanks(MentorshipRuntime c, String tab) {
        var gift = c.state.pending();
        var lines = new ArrayList<String>();
        if (!c.state.result().isBlank()) lines.add(c.state.result());
        lines.add(goods(gift));
        c.rows.add(new Row(tab, "thanks", "师门答谢", "待领取", "yuanxian:" + gift.item(), "", "已办妥", lines,
                List.of(c.action("thanks", "领取答谢", "", true,
                        () -> c.give(gift, commit -> c.school.claimThanks(c.id, gift, commit), tab, "")))));
    }

    private static void display(MentorshipRuntime c, String tab, Order order, boolean taken) {
        String slot = receipt(order);
        var labels = new ArrayList<String>();
        labels.add(objective(c.player, c.sim, order));
        labels.add(benefit(c.sim, order));
        labels.add("+答谢：" + reward(order));
        var buttons = new ArrayList<Action>();
        String status = "可接取";
        if (!taken) {
            buttons.add(c.action("take_" + slot, "接下托付", "", true, () ->
                    c.school.take(c.id, order, order.tuition()) ? c.saved(tab, slot, "已接下「" + title(order.duty()) + "」。") : changed()));
        } else {
            String reason = ready(c.player, c.sim, order);
            boolean place = order.duty() != Duty.TEACH || c.speaker.id() == order.target();
            if (!reason.isBlank()) labels.add("!" + reason);
            status = reason.isBlank() && place ? "可以交付" : "进行中";
            long serial = c.state.orderSerial();
            buttons.add(c.action("cancel_" + serial, "放弃", "放弃「" + title(order.duty()) + "」？物品会留在背包里。",
                    true, () -> c.school.cancel(c.id, serial) ? c.saved(tab, "", "已放弃托付。") : changed()));
            if (place) {
                String submit = order.duty() == Duty.TEACH ? "传授" : order.duty() == Duty.HUNT ? "复命" : "交付";
                buttons.add(c.action("finish_" + serial, submit, "", reason.isEmpty(), () -> complete(c, order, tab)));
            }
        }
        String icon = switch (order.duty()) {
            case TEACH, BOOK -> MentorCopies.icon(c.player, "art:" + order.need());
            case HUNT -> "yuanxian:qingfeng_sword";
            default -> "yuanxian:" + order.need();
        };
        c.rows.add(new Row(tab, slot, title(order.duty()), status, icon, "", "交给" + recipient(c.sim, order), labels, buttons));
    }

    private static Reply complete(MentorshipRuntime c, Order order, String tab) {
        if (!ready(c.player, c.sim, order).isEmpty()) return changed();
        BooleanSupplier commit = () -> true;
        if (needsItem(order)) {
            var access = SpiritStoneSources.open(c.player);
            var items = access.copies();
            int at = slot(c.player, order, items);
            if (at < 0) return changed();
            items.get(at).shrink(1);
            commit = () -> access.commit(items);
        }
        if (!c.school.complete(c.id, order, commit)) return changed();
        if (order.duty() == Duty.HEAL) {
            // 近场化身也要收到同一次疗伤，防止接下来保存位置时写回旧气血。
            for (var body : NpcCombatRuntime.loadedBodies()) {
                if (!body.isLedgerAvatar() || body.ledgerPersonId() != order.master() || !NpcCombatRuntime.managed(body)) continue;
                c.sim.combatProfile(order.master()).ifPresent(profile -> {
                    body.setHealth((float)Math.min(body.getMaxHealth(), profile.health()));
                    NpcCombatRuntime.checkpoint(body);
                });
                break;
            }
        }
        var result = c.school.view(c.id);
        String feedback = result.result();
        if (result.pending() != null) {
            var gift = result.pending();
            var plan = EconomyInventory.goods(c.player, item(gift.item()), gift.count());
            if (plan.ready() && c.school.claimThanks(c.id, gift, plan::commit)) feedback += "已获得" + goods(gift) + "。";
            else feedback += "答谢留待领取。";
        } else feedback += "下次授业免学费。";
        return c.saved(tab, "receipt", feedback);
    }
}
