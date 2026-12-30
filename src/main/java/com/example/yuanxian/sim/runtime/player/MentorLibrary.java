package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.npc.MentorPage.Action;
import com.example.yuanxian.npc.MentorPage.Row;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.PlayerMemberView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.mentorship.MentorRules.Path;
import com.example.yuanxian.sim.mentorship.MentorState;
import com.example.yuanxian.sim.mentorship.MentorState.Copy;
import com.example.yuanxian.sim.mentorship.MentorState.History;
import com.example.yuanxian.sim.mentorship.Mentorship;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.sim.runtime.net.MentorRoster;
import com.example.yuanxian.sim.runtime.player.MentorshipRuntime.Reply;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import static com.example.yuanxian.sim.runtime.player.MentorshipRuntime.*;

/** 天下查询和当面传法使用同一套资格。客户端无权指定抄本、物资和授课人。 */
final class MentorLibrary {
    private final ServerPlayer player;
    private final String id;
    private final WorldSim sim;
    private final Mentorship school;
    private final PlayerMemberView member;
    private final MentorState.View state;
    private final MentorRules rules = MentorRules.get();
    private final int tier;

    MentorLibrary(ServerPlayer player, WorldSim sim, PlayerMemberView member, MentorState.View state) {
        this.player = player;
        this.id = player.getStringUUID();
        this.sim = sim;
        this.school = sim.mentorship();
        this.member = member;
        this.state = state;
        this.tier = rules.realms().indexOf(CultivationService.getProfile(player).realmId().getPath());
    }

    record Volume(String icon, String technique, String status, String reason, String description, boolean available) {}

    private static String technique(String key) {
        return key.startsWith("art:") ? "yuanxian:" + key.substring(4) : "";
    }

    private String detail(String key) {
        if (key.startsWith("alchemy:")) return "学会后可在相应品阶的丹炉中炼制。";
        if (key.startsWith("forging:")) return "学会后可在锻台上按器谱打造。";
        if (key.startsWith("talisman:")) return "学会后，在制符案绘制此境界的护身符可少运功 "
                + rules.sealPulseReduction() + " 次。";
        return "";
    }

    private String missing(Path path, int index, String key) {
        if (index > tier) return "需达到" + realm(index) + "期。";
        if (index > 0 && !MentorCopies.known(player, path.key(index - 1)))
            return "请先学会《" + MentorCopies.name(player, path.key(index - 1)) + "》。";
        return MentorCopies.blocked(player, key);
    }

    Volume volume(Path path, int index, int teacher) {
        return assess(path.key(index), teacher, path, index);
    }

    /** 兼授的单卷没有本脉卷次，仍需满足功法自己的境界、前置和资质要求。 */
    private Volume assess(String key, int teacher, Path path, int index) {
        String status, reason = "";
        boolean available = false;
        var old = state.copies().get(key);
        if (MentorCopies.known(player, key)) status = "已学会";
        else if (old != null) {
            status = old.held() ? "待研读" : "已寄存";
            if (!old.held()) reason = "请向守山执事领取抄本。";
        } else if (member.rank().equals("outer")) {
            status = "需入内门";
            reason = "晋入内门后可拜师。";
        } else if (member.masterId() >= 0 && member.masterId() != teacher) {
            status = "需改拜";
            reason = "你已拜" + member.masterName() + "为师。";
        } else {
            reason = path == null ? MentorCopies.blocked(player, key) : missing(path, index, key);
            available = reason.isEmpty();
            if (available) status = member.masterId() == teacher ? "可学" : "拜师可学";
            else if (tier < index) status = "境界不足";
            else status = index > 0 && !MentorCopies.known(player, path.key(index - 1)) ? "未学前卷" : "条件不足";
        }
        return new Volume(technique(key).isEmpty() ? MentorCopies.icon(player, key) : "", technique(key),
                status, reason, detail(key), available);
    }

    void extra(MentorshipRuntime page, String key) {
        String name = MentorCopies.name(player, key);
        if (name.isEmpty()) return;
        String slot = "extra_" + key.substring(4);
        var book = assess(key, page.speaker.id(), null, -1);
        var choices = page.own && book.available()
                ? List.of(grantButton(page, "", key, slot, -1)) : List.<Action>of();
        var lines = new ArrayList<String>();
        if (!book.reason().isEmpty()) lines.add("!" + book.reason());
        if (!page.own && book.available()) lines.add("选定一脉拜师后，也可以请教这一卷。");
        page.rows.add(new Row(page.own ? "传法" : "师承", slot, name, book.status(), "", book.technique(),
                page.speaker.name() + "兼授", lines, choices));
    }

    Action grantButton(MentorshipRuntime page, String path, String key, String slot, int referrer) {
        String tab = referrer >= 0 ? "荐书" : "传法";
        return page.action("grant_" + slot, "领取抄本", "", true, () -> {
            var copy = MentorCopies.make(player, key, 1);
            if (copy.isEmpty()) return changed();
            var plan = EconomyInventory.goods(player, copy, 1);
            boolean delivered = plan.ready();
            if (!school.grant(id, page.speaker.id(), path, key, referrer, delivered,
                    () -> !delivered || plan.commit())) return changed();
            return page.saved(tab, slot, delivered ? "已领到《" + MentorCopies.name(player, key) + "》抄本，请手持右键研读。"
                    : "背包已满，抄本由守山执事代存。");
        });
    }

    void deposits(MentorshipRuntime page) {
        int shown = 0;
        for (var entry : state.copies().entrySet()) {
            String key = entry.getKey();
            Copy copy = entry.getValue();
            if (MentorCopies.known(player, key)) continue;
            String name = MentorCopies.name(player, key);
            if (name.isEmpty()) continue;
            String slot = copy.path().isEmpty() ? "copy_" + key
                    : "copy_" + copy.path() + "_" + rules.path(copy.path()).index(key);
            String blocked = MentorCopies.blocked(player, key);
            var button = page.action(slot + "_" + copy.serial(), copy.held() ? "补领抄本" : "取回抄本",
                    copy.held() ? "补领《" + name + "》后，旧抄本会失效。" : "", blocked.isEmpty(), () -> {
                        var stack = MentorCopies.make(player, key, copy.serial() + 1);
                        if (stack.isEmpty()) return changed();
                        var plan = EconomyInventory.goods(player, stack, 1);
                        if (!plan.ready()) return reply("代办", slot, "背包空间不足，抄本仍由执事保管。");
                        if (!school.replaceCopy(id, key, copy, plan::commit)) return changed();
                        return page.saved("代办", slot, "已领取《" + name + "》。");
                    });
            page.rows.add(new Row("代办", slot, name, copy.held() ? "遗失补领" : "待领取",
                    MentorCopies.icon(player, key), technique(key), "授卷人：" + personName(copy.teacher()),
                    blocked.isEmpty() ? List.of() : List.of("!" + blocked), List.of(button)));
            if (++shown >= 80) break;
        }
        if (state.pending() != null && !page.own && page.rows.stream().noneMatch(r -> r.key().equals("thanks")))
            MentorTasks.thanks(page, "代办");
    }

    void referrals(MentorshipRuntime page) {
        for (var h : history()) {
            if (h.legacy() && page.steward) {
                var gift = rules.path(h.path()).gift();
                String slot = "legacy_" + h.master();
                String cause = sim.person(h.master()).filter(p -> !p.alive()).map(p ->
                        NpcDialogueText.of(WorldSimText.cause(p.deathCause()))).orElse("");
                page.rows.add(new Row("代办", slot, h.name() + "的遗泽", "待领取", "yuanxian:" + gift.item(),
                        "", cause.isEmpty() ? "先师遗泽" : "先师身故：" + cause, List.of(goods(gift)),
                        List.of(page.action(slot, "领取遗泽", "", true,
                                () -> page.give(gift, commit -> school.claimLegacy(id, h, commit), "代办", slot)))));
            }
            if (h.next() < 0) continue;
            int target = school.successor(h);
            Path path = rules.path(h.path());
            String key = path.key(h.next()), name = MentorCopies.name(player, key);
            String slot = "letter_" + h.master() + "_" + h.next();
            if (target == page.speaker.id()) {
                String blocked = missing(path, h.next(), key);
                var lines = new ArrayList<String>();
                var actions = new ArrayList<Action>();
                if (MentorCopies.known(player, key) || state.copies().containsKey(key)) {
                    lines.add("已取得这一卷，可请前辈引荐后续传人。");
                    actions.add(page.action("continue_" + slot, "续荐", "", true,
                            () -> school.continueLetter(id, h, target, k -> MentorCopies.known(player, k))
                                    ? page.saved("荐书", "", "已更新续学记录。") : changed()));
                } else if (blocked.isEmpty()) actions.add(grantButton(page, path.id(), key, slot, h.master()));
                else lines.add("!" + blocked);
                page.rows.add(new Row("荐书", slot, name, h.name() + "一脉", MentorCopies.icon(player, key), technique(key),
                        realm(h.next()) + " · " + path.name(), lines, actions));
            } else if (page.steward) {
                page.rows.add(new Row("代办", slot, "续学《" + name + "》", h.name() + "一脉", LETTER, "",
                        path.name(), List.of(destination(h)), List.of()));
            }
            if (page.rows.size() >= 124) break;
        }
    }

    private String personName(int person) { return sim.person(person).map(PersonView::name).orElse("前辈"); }

    private List<History> history() {
        return state.history().values().stream().sorted(Comparator.comparingLong(History::day).reversed()).toList();
    }
    private String destination(History h) {
        return sim.person(school.successor(h)).map(p -> "可向" + p.sectName() + "的" + p.name() + "求学。")
                .orElse("同脉师长尚未掌握这一卷，执事已记下你的求学意愿。");
    }
    private String record() {
        var text = new ArrayList<String>();
        for (var entry : history()) {
            String title = switch (entry.end()) {
                case DIED -> "先师" + entry.name() + (entry.legacy() ? "的遗泽可向守山执事领取。" : "已故。");
                case GRADUATED -> "已从" + entry.name() + "门下出师。";
                case RESIGNED, LEFT -> "曾拜" + entry.name() + "为师。";
            };
            if (entry.next() >= 0)
                title += "续学《" + MentorCopies.name(player, rules.path(entry.path()).key(entry.next())) + "》：" + destination(entry);
            text.add(title);
            if (text.size() >= 6) break;
        }
        return String.join("\n", text);
    }

    private String location(PersonView teacher) {
        if (teacher.status().equals("at_sect")) return "在宗 · " + teacher.sectName();
        String region = WorldSimRuntime.regionName(teacher.regionId());
        return NpcDialogueText.of(WorldSimText.status(teacher.status())) + (region.isBlank() ? "" : " · " + region);
    }

    private void appendExtras(List<MentorRoster.Teacher> roster, PersonView person, List<String> extras) {
        var groups = new LinkedHashMap<String, List<MentorRoster.Volume>>();
        for (String key : extras) {
            var book = assess(key, person.id(), null, -1);
            var def = ModCultivationRegistries.technique(player.registryAccess(), ResourceLocation.parse(book.technique()));
            if (def.isEmpty()) continue;
            String category = switch (def.get().category()) {
                case CORE, MOVEMENT -> "心法与身法";
                case ACTIVE -> def.get().elements().isEmpty() ? "武技" : "五行术法";
                case BODY -> "武技";
            };
            groups.computeIfAbsent(category, ignored -> new ArrayList<>()).add(new MentorRoster.Volume(
                    MentorCopies.name(player, key), "", book.technique(), book.status(), book.reason()));
        }
        groups.forEach((category, books) -> roster.add(new MentorRoster.Teacher(person.id(), person.name(),
                NpcDialogueText.of(WorldSimText.rank(person.rank())),
                NpcDialogueText.of(WorldSimText.stage(person.realmId(), person.stage())), location(person),
                "兼授" + category, category, "兼授 " + books.size() + " 卷", books)));
    }

    private List<MentorRoster.Teacher> catalogue() {
        var roster = new ArrayList<MentorRoster.Teacher>();
        for (var teacher : school.teachers(member.sectId())) {
            var person = sim.person(teacher.id()).orElseThrow();
            var aptitudes = sim.aptitudes(person.id());
            var tracks = new ArrayList<>(teacher.tracks().entrySet());
            if (teacher.id() == member.masterId())
                tracks.sort(Comparator.comparing(t -> !t.getKey().equals(state.path())));
            for (var track : tracks) {
                var path = rules.path(track.getKey());
                var books = new ArrayList<MentorRoster.Volume>();
                for (int i = 0; i < track.getValue(); i++) {
                    var book = volume(path, i, teacher.id());
                    String info = String.join(" ", book.description(), book.reason()).strip();
                    books.add(new MentorRoster.Volume(MentorCopies.name(player, path.key(i)), book.icon(), book.technique(),
                            realm(i) + " · " + book.status(), info));
                }
                int next = track.getValue();
                if (next < path.volumes().size()) {
                    String key = path.key(next);
                    books.add(new MentorRoster.Volume(MentorCopies.name(player, key), LETTER, technique(key),
                            "续学 · " + realm(next), "这位师长还不能传授此卷。学完本脉后可请他引荐。"));
                }
                String skill = AptitudeRuntime.name(path.skill()) + "  " + aptitudes.get(path.skill());
                roster.add(new MentorRoster.Teacher(teacher.id(), person.name(), NpcDialogueText.of(WorldSimText.rank(person.rank())),
                        NpcDialogueText.of(WorldSimText.stage(person.realmId(), person.stage())), location(person),
                        path.name(), path.category(), skill, books));
            }
            appendExtras(roster, person, teacher.extras());
        }
        return roster;
    }

    MentorRoster roster(boolean withCatalogue) {
        List<MentorRoster.Teacher> roster = withCatalogue ? catalogue() : List.of();
        var origins = new LinkedHashMap<String, String>();
        state.copies().forEach((key, copy) -> {
            if (!key.startsWith("art:")) return;
            String note = "师承：" + personName(copy.teacher());
            if (!copy.path().isEmpty()) {
                var path = rules.path(copy.path());
                int at = path.index(key);
                note += " · " + path.name();
                if (at >= 0 && at + 1 < path.volumes().size())
                    note += "　下一卷：《" + MentorCopies.name(player, path.key(at + 1)) + "》";
            }
            origins.put(technique(key), note);
        });
        var task = MentorTasks.notes(player, sim, state);
        String relationship = member.masterId() < 0 ? "尚未拜师" : "师父：" + member.masterName();
        if (!state.path().isBlank()) relationship += " · " + rules.path(state.path()).name();
        return new MentorRoster(member.masterId(), relationship, record(), roster, task.lines(), task.target(),
                task.serial(), origins);
    }
}
