package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.aptitude.AptitudeCultivation;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.npc.MentorPage;
import com.example.yuanxian.npc.MentorPage.Action;
import com.example.yuanxian.npc.MentorPage.Row;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.PlayerMemberView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.mentorship.MentorRules.Gift;
import com.example.yuanxian.sim.mentorship.MentorRules.Path;
import com.example.yuanxian.sim.mentorship.MentorSchools.Teacher;
import com.example.yuanxian.sim.mentorship.MentorState;
import com.example.yuanxian.sim.mentorship.Mentorship;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.economy.EconomyInventory;
import com.example.yuanxian.sim.runtime.net.MentorRoster;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 详情和点击各生成一次。动作只在当次服务端调用内存在，不跨帧持有玩家或化身。 */
public final class MentorshipRuntime {
    public record Reply(String tab, String focus, String message, boolean close) {}
    static final Reply CLOSE = new Reply("", "", "", true);
    static final String BOOK = "yuanxian:cultivation_handbook";
    static final String LETTER = "yuanxian:mountain_rubbing";
    final ServerPlayer player;
    final NpcEntity npc;
    final PersonView speaker;
    final WorldSim sim;
    final Mentorship school;
    final MentorRules rules = MentorRules.get();
    final String id;
    final PlayerMemberView member;
    final MentorState.View state;
    final boolean steward;
    final boolean own;
    final List<Row> rows = new ArrayList<>();
    final MentorLibrary library;
    private final Map<String, Supplier<Reply>> actions = new HashMap<>();
    private String specialty = "";
    private String recommended = "";

    private MentorshipRuntime(ServerPlayer player, WorldSim sim, PersonView speaker, NpcEntity npc) {
        this.player = player;
        this.npc = npc;
        this.speaker = speaker;
        this.sim = sim;
        this.school = sim.mentorship();
        id = player.getStringUUID();
        member = sim.playerMember(id).orElse(null);
        state = school.view(id);
        own = school.here(id, speaker.id());
        steward = sim.stewardOf(speaker.sectId()).map(PersonView::id).orElse(-1) == speaker.id();
        library = new MentorLibrary(player, sim, member, state);
    }

    private static MentorshipRuntime conversation(ServerPlayer player, WorldSim sim, NpcEntity npc, PersonView person) {
        if (sim == null || person == null || !person.alive() || person.sectId() < 0
                || !person.status().equals("at_sect") || sim.combatEngaged(person.id())
                || sim.sect(person.sectId()).filter(s -> s.state().equals("active")).isEmpty()) return null;
        var view = new MentorshipRuntime(player, sim, person, npc);
        view.populate();
        return view;
    }

    public static MentorPage page(ServerPlayer player, WorldSim sim, NpcEntity npc, PersonView person,
                                  String tab, String focus) {
        var view = conversation(player, sim, npc, person);
        if (view == null || view.rows.isEmpty()) return MentorPage.EMPTY;
        String requested = tab.equals("lesson") ? "授业" : tab;
        String open = requested.isEmpty() || view.rows.stream().anyMatch(row -> row.tab().equals(requested))
                ? requested : view.rows.getFirst().tab();
        return new MentorPage(open, focus.isEmpty() ? view.recommended : focus, view.specialty, view.rows);
    }

    /** 先由 NPC 会话验证实体、nonce、距离、已发选项；再按此刻的条件重建报价和交付对象。 */
    public static Reply choose(ServerPlayer player, WorldSim sim, NpcEntity npc, String choice) {
        var person = sim.person(npc.ledgerPersonId()).orElse(null);
        var current = conversation(player, sim, npc, person);
        if (current != null) {
            if (choice.equals("mentor_home") && !current.rows.isEmpty())
                return new Reply(current.rows.getFirst().tab(), current.recommended, "", false);
            var execute = current.actions.get(choice);
            if (execute != null) return execute.get();
        }
        return new Reply("师承", "", "师门事务已有变化，请重新查看。", false);
    }

    public static MentorRoster roster(ServerPlayer player, WorldSim sim, boolean withCatalogue) {
        String id = player.getStringUUID();
        var member = sim.playerMember(id).orElse(null);
        if (member == null) return MentorRoster.EMPTY;
        var state = sim.mentorship().view(id);
        return new MentorLibrary(player, sim, member, state).roster(withCatalogue);
    }

    public static boolean cancelOrder(ServerPlayer player, WorldSim sim, long serial) {
        if (!player.isAlive() || player.isSpectator() || !sim.mentorship().cancel(player.getStringUUID(), serial))
            return false;
        WorldSimPlayers.markDirty(player.getServer());
        player.displayClientMessage(Component.literal("已放弃师门托付。"), true);
        return true;
    }

    private void populate() {
        if (member == null) return;
        boolean sameSect = member.inSect() && member.sectId() == speaker.sectId();
        if (sameSect && (own || speaker.rank().equals("elder") || speaker.rank().equals("sect_master"))) {
            var teacher = school.teachers(speaker.sectId()).stream()
                    .filter(t -> t.id() == speaker.id()).findFirst().orElse(null);
            if (teacher != null) {
                tracks(teacher);
                if (own) {
                    lessons();
                    MentorTasks.show(this);
                    support(true);
                    leaving(teacher);
                }
            }
        }
        if (!own && state.order() != null && state.order().target() == speaker.id()
                && state.order().duty() == MentorState.Duty.TEACH) MentorTasks.show(this);
        if (steward) {
            if (sameSect && !own && school.active(id, member.masterId()) && !school.here(id, member.masterId())) {
                MentorTasks.show(this);
                support(false);
            }
            if (sameSect || !state.history().isEmpty()) library.deposits(this);
        }
        library.referrals(this);
    }

    private void tracks(Teacher teacher) {
        var primary = own ? state.path() : teacher.tracks().keySet().iterator().next();
        var main = rules.path(primary);
        specialty = AptitudeRuntime.name(main.skill()) + "  " + sim.aptitudes(teacher.id()).get(main.skill());
        var paths = new ArrayList<>(teacher.tracks().keySet());
        paths.remove(primary);
        paths.addFirst(primary);
        for (String pathId : paths) {
            var path = rules.path(pathId);
            int count = teacher.taught(pathId);
            for (int i = 0; i < count; i++) volume(path, i);
            if (count < path.volumes().size()) {
                String key = path.key(count);
                rows.add(new Row(own ? "传法" : "师承", pathId + "_next", MentorCopies.name(player, key),
                        realm(count) + " · 待续学", LETTER, "", path.name(),
                        List.of("这位师长目前只传到《" + MentorCopies.name(player, path.key(count - 1))
                                + "》。学完主修后，可请师父引荐同脉前辈。"), List.of()));
            }
        }
        for (var key : teacher.extras()) library.extra(this, key);
    }

    private void volume(Path path, int index) {
        String key = path.key(index), name = MentorCopies.name(player, key);
        String slot = path.id() + "_" + index;
        String tab = own ? "传法" : "师承";
        var book = library.volume(path, index, speaker.id());
        var lines = new ArrayList<String>();
        var choices = new ArrayList<Action>();
        if (!book.description().isBlank()) lines.add(book.description());
        if (book.available() && recommended.isEmpty()) recommended = slot;
        if (!own && member.masterId() < 0) {
            boolean inner = !member.rank().equals("outer");
            String technique = book.technique();
            var mine = WorldSimPlayers.qualification(player);
            int myRealm = rules.realms().indexOf(mine.realmId());
            int theirRealm = rules.realms().indexOf(speaker.realmId());
            boolean match = theirRealm > myRealm || theirRealm == myRealm && speaker.stage() >= mine.stageIndex();
            if (inner && match && book.available() && !technique.isEmpty()) {
                var techniqueId = ResourceLocation.parse(technique);
                var def = ModCultivationRegistries.technique(player.registryAccess(), techniqueId);
                if (def.filter(d -> MentorTrial.canDemonstrate(techniqueId, d)).isPresent()) {
                    choices.add(action("trial_" + slot, "同境试招", "", true,
                            () -> MentorTrial.start(player, npc, techniqueId) ? CLOSE : reply(tab, slot, "")));
                }
            }
            var bonus = sim.masterGuidancePercent();
            choices.add(action("join_" + slot, "拜师", "拜" + speaker.name() + "为师，主修" + path.name()
                    + "。打坐修为增加 " + bonus + "%，从下一个修行月起可领资助。", inner, () -> {
                var result = SectTasks.apprentice(player, speaker.sectId(), speaker.id(), path.id());
                return result.ok() ? reply("传法", slot, "") : reply(tab, slot, "当前不能拜师，请核对宗门身份。");
            }));
        } else if (own && book.available()) {
            choices.add(library.grantButton(this, path.id(), key, slot, -1));
        }
        if (!book.reason().isEmpty()) lines.add("!" + book.reason());
        String detail = path.name() + (own && state.path().equals(path.id()) ? "（主修）" : "") + "　" + realm(index);
        rows.add(new Row(tab, slot, name, realm(index) + " · " + book.status(), book.icon(), book.technique(),
                detail, lines, choices));
    }

    private void lessons() {
        var course = CultivationService.aptitudes(player).training().orElse(null);
        if (course != null && course.kind().equals("teaching")) {
            rows.add(new Row("授业", "stop", "正在听讲", AptitudeRuntime.name(course.aptitude()), BOOK, "",
                    speaker.name(), List.of("中断后保留灵石和本次授业机会。"),
                    List.of(action("stop", "停止听讲", "", true, () -> {
                        AptitudeCultivation.stop(player);
                        return reply("授业", "", "已停止听讲。");
                    }))));
            return;
        }
        String primary = rules.path(state.path()).skill();
        var lessons = new ArrayList<>(AptitudeCultivation.lessons(player, npc));
        lessons.sort(java.util.Comparator.comparingInt(l -> l.id().equals(primary) ? 0 : 1));
        for (var l : lessons) {
            var lines = new ArrayList<String>();
            String fee = l.cost() == 0 ? "免学费" : l.cost() + " 枚下品灵石";
            String sub = l.gain() == 0 ? l.current() + "　已达上限" : "+" + l.gain() + "　" + fee;
            if (l.gain() > 0) {
                lines.add("=" + l.current() + " → " + (l.current() + l.gain()));
                lines.add(l.cost() == 0 ? "+本次免收学费" : "本次学费　" + fee);
                if (l.cost() > 0) lines.add("随身灵石　" + l.funds() + " 枚");
            }
            if (!l.blocked().isEmpty()) lines.add("!" + l.blocked());
            else {
                var r = AptitudeRules.get();
                lines.add("听讲需 " + r.growth("teaching_duration_ticks") / 20 + " 秒，间隔 "
                        + r.growth("teaching_cooldown_days") + " 个修行日。");
            }
            String token = "lesson_" + l.id() + "_" + l.current() + "_" + l.cost() + "_" + l.gain();
            var begin = action(token, "请教" + l.name(), "", l.blocked().isEmpty(), () ->
                    AptitudeCultivation.beginLesson(player, npc, l.id(), l.cost()) ? CLOSE : reply("授业", l.id(), ""));
            rows.add(new Row("授业", l.id(), l.name(), sub, lessonIcon(l.id()), "", "师父的" + l.name()
                    + "　" + l.teacher(), lines, List.of(begin)));
        }
    }

    private static String lessonIcon(String id) {
        return "yuanxian:" + switch (id) {
            case "sword" -> "qingfeng_sword";
            case "spear" -> "xuantie_spear";
            case "fist" -> "xuantie_gauntlet";
            case "alchemy" -> "formula_ningshen";
            case "forging" -> "pattern_qingfeng_sword";
            case "talisman" -> "talisman_ward";
            case "metal" -> "xuantie_ingot";
            case "wood" -> "spirit_leaf";
            case "fire" -> "sunroot";
            case "water" -> "dew_blossom";
            default -> "mountain_rubbing";
        };
    }

    private void support(boolean present) {
        var path = rules.path(state.path());
        int teacher = member.masterId();
        var gift = path.gift();
        boolean can = school.canClaimMonth(id, teacher);
        String status = can ? "本月可领" : state.claimed() == school.month() ? "本月已领" : "下月可领";
        String tab = present ? "资助" : "代办";
        var choices = can ? List.of(action("month_" + teacher + "_" + school.month(), "领取资助", "", true,
                () -> give(gift, commit -> school.claimMonth(id, teacher, school.month(), commit), tab, "month"))) : List.<Action>of();
        rows.add(new Row(tab, "month", "每月资助", status, "yuanxian:" + gift.item(), "",
                member.masterName() + " · " + path.name(), List.of(goods(gift)), choices));
        if (!present) return;
        var profile = CultivationService.getProfile(player);
        String realm = profile.realmId().getPath();
        int tier = rules.realms().indexOf(realm);
        if (tier < 0 || tier >= rules.remedies().size()) return;
        var current = player.registryAccess().registryOrThrow(ModCultivationRegistries.REALMS).get(profile.realmId());
        var stage = current == null ? null : current.stage(profile.stageId()).orElse(null);
        boolean ready = stage != null && stage.id().equals(current.stages().getLast().id())
                && stage.cultivationCap().isPresent() && profile.cultivationProgress() >= stage.cultivationCap().get()
                && stage.advancement().filter(a -> profile.stability() >= a.requiredStability()).isPresent();
        boolean experienced = rules.realms().indexOf(speaker.realmId()) > tier;
        boolean received = state.protectedRealms().contains(realm);
        var lines = new ArrayList<String>();
        var aid = new Gift(rules.protection().get(tier), 1);
        var buttons = new ArrayList<Action>();
        if (received) lines.add("你已领过本境界的破境资助。");
        else if (!experienced) lines.add("师父还未突破到" + realm(tier + 1) + "期。");
        else if (!ready) lines.add("修至" + realm(tier) + "圆满后，师父可以帮你准备破境。");
        else {
            var pill = item(rules.remedies().get(tier));
            if (player.getInventory().items.stream().noneMatch(s -> s.is(pill.getItem())))
                lines.add("还缺一枚" + itemName(pill) + "，可自行炼制或向商行购买。");
            lines.add("师父备下了" + goods(aid) + "。");
            buttons.add(action("shield_" + realm, "领取护身符", "", true,
                    () -> give(aid, commit -> school.claimProtection(id, teacher, realm, commit), tab, "protection")));
        }
        rows.add(new Row(tab, "protection", "破境准备", "突破至" + realm(tier + 1), "yuanxian:" + aid.item(),
                "", received ? "已领取" : realm(tier) + "期", lines, buttons));
    }

    private void leaving(Teacher teacher) {
        var path = rules.path(state.path());
        int count = teacher.taught(path.id());
        if (count <= 0) return;
        String last = path.key(count - 1);
        boolean ready = MentorCopies.known(player, last);
        String reason = ready ? "已学完本脉传承" : "还需学会《" + MentorCopies.name(player, last) + "》。";
        var lines = new ArrayList<String>();
        lines.add(ready ? reason : "!" + reason);
        if (count < path.volumes().size())
            lines.add("出师后可凭荐书续学《" + MentorCopies.name(player, path.key(count)) + "》。");
        String effects = "已学功法和抄本保留。打坐加成、授业和每月资助结束。"
                + (state.order() == null ? "" : "未办完的托付将撤销。");
        var graduate = action("graduate_" + path.id() + "_" + count, "出师", "向" + speaker.name() + "请辞出师。" + effects,
                ready, () -> end(true));
        rows.add(new Row("出师", "graduate", "出师", ready ? "已学完" : "尚未学完", LETTER, "", path.name(),
                lines, List.of(graduate)));
        var remaining = path.volumes().stream().limit(count).map(v -> path.kind() + ":" + v)
                .filter(key -> !MentorCopies.known(player, key)).map(key -> MentorCopies.name(player, key)).toList();
        var advice = new ArrayList<String>();
        if (!remaining.isEmpty()) advice.add("尚未学会：" + String.join("、", remaining));
        advice.add(effects);
        rows.add(new Row("出师", "resign", "辞师", "无荐书", BOOK, "", speaker.name(), advice,
                List.of(action("resign", "辞师", "与" + speaker.name() + "解除师徒关系，本次不写荐书。" + effects,
                        true, () -> end(false)))));
    }

    private Reply end(boolean graduate) {
        if (!school.depart(id, speaker.id(), graduate, key -> MentorCopies.known(player, key))) return changed();
        return saved("师承", "", graduate ? "已出师，可在天下查看师承记录。" : "已辞师。");
    }

    Action action(String token, String label, String confirm, boolean enabled, Supplier<Reply> callback) {
        String name = "mentor_" + token;
        if (enabled && actions.putIfAbsent(name, callback) != null) throw new IllegalStateException("重复的师门操作：" + name);
        return new Action(name, label, confirm, enabled);
    }

    static String realm(int index) { return NpcDialogueText.of(WorldSimText.realm(MentorRules.get().realms().get(index))); }
    static ItemStack item(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("yuanxian", path)));
    }
    static String itemName(ItemStack stack) { return NpcDialogueText.of(stack.getHoverName()); }
    static String goods(Gift gift) { return itemName(item(gift.item())) + " × " + gift.count(); }

    Reply give(Gift gift, Predicate<BooleanSupplier> claim, String tab, String focus) {
        var stack = item(gift.item());
        if (stack.isEmpty()) return changed();
        var plan = EconomyInventory.goods(player, stack, gift.count());
        if (!plan.ready()) return reply(tab, focus, "背包空间不足，请腾出空位再领。");
        if (!claim.test(plan::commit)) return changed();
        return saved(tab, focus, "已领取" + goods(gift) + "。");
    }

    Reply saved(String tab, String focus, String message) {
        WorldSimPlayers.markDirty(player.getServer());
        player.containerMenu.broadcastChanges();
        return reply(tab, focus, message);
    }
    static Reply changed() { return reply("师承", "", "师门事务已有变化，请重新查看。"); }
    static Reply reply(String tab, String focus, String message) { return new Reply(tab, focus, message, false); }
}
