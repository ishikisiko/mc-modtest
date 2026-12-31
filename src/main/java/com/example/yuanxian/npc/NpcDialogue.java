package com.example.yuanxian.npc;

import com.example.yuanxian.housing.CityResidency;
import com.example.yuanxian.tide.BeastTideRuntime;

import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.portrait.PortraitAssign;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.sim.life.LifeEngine;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import com.example.yuanxian.sim.runtime.commerce.NpcCommerce;
import com.example.yuanxian.sim.runtime.life.NpcLifeInteraction;
import com.example.yuanxian.sim.runtime.player.SectDialogue;
import com.example.yuanxian.sim.runtime.player.SectTournamentRuntime;
import com.example.yuanxian.sim.runtime.player.MentorshipRuntime;
import com.example.yuanxian.story.StoryRuntime;
import com.example.yuanxian.story.StorySessions;
import com.example.yuanxian.story.net.StoryDialoguePayload;
import com.example.yuanxian.story.net.StoryDialoguePayload.Option;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Shared server entry. Existing services keep their own final authorization and mutation rules. */
public final class NpcDialogue {
    private static final StorySessions SESSIONS = new StorySessions();
    private static final Map<UUID, Long> LAST = new LinkedHashMap<>();
    private NpcDialogue() { }

    public static boolean valid(ServerPlayer p, NpcEntity npc) {
        if (npc == null || npc instanceof net.minecraft.world.entity.monster.Enemy
                || p.isRemoved() || !p.isAlive() || p.isSpectator() || p.getServer() == null
                || p.getServer().getPlayerList().getPlayer(p.getUUID()) != p
                || npc.isRemoved() || !npc.isAlive() || npc.combatEngaged() || npc.getTarget() != null
                || npc.level() != p.level() || p.serverLevel().getEntity(npc.getUUID()) != npc
                || !NpcCombatRuntime.managed(npc) || !NpcCombatRuntime.canTick(npc)
                || p.distanceToSqr(npc) > Math.pow(NpcInteractionRules.get().range(), 2)
                || !p.hasLineOfSight(npc)) return false;
        if (!npc.isLedgerAvatar()) return true;
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null || sim.person(npc.ledgerPersonId()).filter(PersonView::alive).isEmpty()) return false;
        var life = sim.life(npc.ledgerPersonId()).orElse(null);
        return life == null || life.embodied() && WorldSimAvatars.isManagedLife(npc, life.epoch());
    }

    private static StorySessions.Identity identity(ServerPlayer p, NpcEntity npc) {
        var sim = WorldSimRuntime.sim().orElse(null);
        var person = sim == null ? null : sim.person(npc.ledgerPersonId()).orElse(null);
        var life = sim == null ? null : sim.life(npc.ledgerPersonId()).orElse(null);
        String role = person == null ? "rogue" : person.sectId() + ":" + person.rank() + ":" + person.status();
        String site = (life == null ? "" : life.siteId() + ":" + life.role() + ":" + life.epoch())
                + ":capital:" + com.example.yuanxian.story.capital.CapitalOpeningRuntime.progress(p).revision()
                + ":estate:" + com.example.yuanxian.estate.EstateRuntime.dialogueIdentity(npc);
        return new StorySessions.Identity(npc.getUUID(), npc.getId(), npc.ledgerPersonId(), npc.combatEpoch(),
                role, p.level().dimension().location().toString(), 0, site);
    }

    private static boolean allow(ServerPlayer p) {
        long now = p.getServer().getTickCount();
        Long old = LAST.get(p.getUUID());
        if (old != null && now >= old && now - old < NpcInteractionRules.get().intentCooldownTicks()) return false;
        LAST.put(p.getUUID(), now);
        while (LAST.size() > NpcInteractionRules.get().maxSessions()) {
            UUID first = LAST.keySet().iterator().next(); LAST.remove(first); SESSIONS.forget(first);
        }
        return true;
    }

    public static void open(ServerPlayer p, NpcEntity npc) {
        if (!valid(p, npc) || !allow(p)) return;
        if (com.example.yuanxian.housing.HousingRuntime.interactSteward(p, npc)) return;
        var tournament = SectTournamentRuntime.interact(p, npc, "");
        if (tournament.isPresent()) {
            send(p, npc, tournament.get().lines(), tournament.get().options());
            return;
        }
        if (CityResidency.registrar(npc).isPresent()) {
            send(p, npc, List.of(), NpcDialogueOptions.home());
            return;
        }
        var estate = com.example.yuanxian.estate.EstateRuntime.interact(p,npc,"estate_home");
        if (estate.isPresent()) { send(p,npc,estate.get().lines(),estate.get().options()); return; }
        var sim = npc.isLedgerAvatar() ? WorldSimRuntime.sim().orElse(null) : null;
        String greeting = "道友，有事不妨直说。我只是路过此地的一介散修。";
        if (sim != null) {
            sim.registerPlayerActor(p.getUUID().toString(), p.getGameProfile().getName());
            var context = sim.conversationContext(npc.ledgerPersonId(), p.getUUID().toString());
            greeting = context.metBefore() ? "又见面了，道友。今日想聊些什么？" : "初次见面，在下" + context.npcName() + "。道友有何见教？";
            sim.rememberConversation(npc.ledgerPersonId(), p.getUUID().toString());
            WorldSimSavedData.get(p.getServer().overworld()).setDirty();
        }
        var opening = com.example.yuanxian.story.capital.CapitalOpeningRuntime.interact(p, npc, "capital_intro");
        if (opening.isPresent()) send(p, npc, opening.get().lines(), opening.get().options());
        else send(p, npc, List.of(greeting), NpcDialogueOptions.home());
    }

    /** 宗门事务和手册也从同一个有距离、视线和化身租约校验的会话进入。 */
    public static void openMentorship(ServerPlayer p, NpcEntity npc, String tab) {
        if (!valid(p, npc) || !npc.isLedgerAvatar()) return;
        send(p, npc, List.of("想问哪件事？"), NpcDialogueOptions.home(), tab, "");
    }

    public static NpcDialogueOptions.Capabilities capabilities(ServerPlayer p, NpcEntity npc) {
        var sim = npc.isLedgerAvatar() ? WorldSimRuntime.sim().orElse(null) : null;
        var person = sim == null ? null : sim.person(npc.ledgerPersonId()).orElse(null);
        var life = sim == null ? null : sim.life(npc.ledgerPersonId()).orElse(null);
        boolean sect = person != null && person.sectId() >= 0
                && sim.sect(person.sectId()).filter(s -> s.state().equals("active")).isPresent();
        return new NpcDialogueOptions.Capabilities(person != null, sect,
                sect && SectDialogue.hasOffice(sim, person),
                life != null && CommerceRules.ROLES.contains(life.role()) && sim.commerce(life.siteId()).isPresent(),
                StoryRuntime.canDiscuss(p, npc) || com.example.yuanxian.story.capital.CapitalOpeningRuntime.canDiscuss(p, npc),
                life != null && life.role().equals("guide"));
    }

    public static void choose(ServerPlayer p, NpcDialogueIntent intent) {
        var c = intent.choice();
        var old = SESSIONS.current(p.getUUID());
        if (old == null || old.nonce() != c.nonce() || old.identity().entityId() != c.entityId()) return;
        // Reading the dossier may outlast the conversation. Closing it must never send a new page.
        String option = c.optionId();
        if (option.equals("close")) {
            SESSIONS.forget(p.getUUID());
            if (p.serverLevel().getEntity(c.entityId()) instanceof NpcEntity spoken) spoken.endConversation(p);
            return;
        }
        var entity = p.serverLevel().getEntity(c.entityId());
        var npc = entity instanceof NpcEntity n ? n : null;
        if (!valid(p, npc)) { SESSIONS.forget(p.getUUID()); return; }
        if (!allow(p)) {
            send(p, npc, List.of("道友，慢慢说。"), NpcDialogueOptions.home()); return;
        }
        var consumed = SESSIONS.consume(p.getUUID(), c.nonce(), option, identity(p, npc),
                p.serverLevel().getGameTime(), true);
        if (consumed == null) {
            if (npc.getUUID().equals(old.identity().entity()))
                send(p, npc, List.of("眼下情形有些变化，道友想问什么？"), NpcDialogueOptions.home());
            return;
        }
        if (option.startsWith("mentor_")) {
            var sim = WorldSimRuntime.sim().orElse(null);
            if (sim == null || !npc.isLedgerAvatar()) return;
            var answer = MentorshipRuntime.choose(p, sim, npc, option);
            if (!answer.message().isBlank()) p.sendSystemMessage(Component.literal(answer.message()));
            if (answer.close()) npc.endConversation(p);
            else send(p, npc, List.of(answer.message().isBlank() ? "还有什么事？" : answer.message()),
                    NpcDialogueOptions.home(), answer.tab(), answer.focus());
            return;
        }
        if (option.equals("settle_here")) {
            CityResidency.registrar(npc).ifPresent(site -> {
                BeastTideRuntime.settle(p, site.city().cityId());
                send(p, npc, List.of("已为你登记在" + site.city().bundle().displayName + "定居。"),
                        List.of(new Option("close", "告辞")));
            });
            return;
        }
        if (option.equals(SectTournamentRuntime.SIGN_UP) || option.equals(SectTournamentRuntime.NEXT_BOUT)) {
            SectTournamentRuntime.interact(p, npc, option).ifPresent(page -> send(p, npc, page.lines(), page.options()));
            return;
        }
        if (com.example.yuanxian.estate.EstateRuntime.steward(npc).isPresent()) {
            var page = option.equals("estate_confirm") ? com.example.yuanxian.estate.EstateRuntime.confirm(npc)
                    : com.example.yuanxian.estate.EstateRuntime.interact(p,npc,option);
            if (page.isPresent()) send(p,npc,page.get().lines(),page.get().options());
            return;
        }
        if (option.equals("home")) { send(p, npc, List.of("道友还有何事？"), NpcDialogueOptions.home()); return; }
        if (option.equals(NpcDialogueOptions.FIGHT)) {
            var warning = new ArrayList<>(List.of("道友这是要与我动手？刀剑无眼，你我各凭本事。"));
            WorldSimRuntime.sim().filter(s -> npc.isLedgerAvatar()).flatMap(s -> s.person(npc.ledgerPersonId()))
                    .filter(person -> person.sectId() >= 0).ifPresent(person -> warning.add("话说在前头，我若死在你手上，"
                            + person.sectName() + "不会再卖你东西，也不会收你入门。"));
            send(p, npc, warning, NpcDialogueOptions.fightPage());
            return;
        }
        if (option.equals(NpcDialogueOptions.FIGHT_CONFIRM)) {
            if (NpcCombatRuntime.quarrel(npc, p)) {
                SESSIONS.forget(p.getUUID());
                npc.endConversation(p);
            } else send(p, npc, List.of("眼下不是动手的时候。"), NpcDialogueOptions.home());
            return;
        }
        var caps = capabilities(p, npc);
        if (option.startsWith("capital_") || option.equals("story") && com.example.yuanxian.story.capital.CapitalOpeningRuntime.canDiscuss(p, npc)) {
            var page = com.example.yuanxian.story.capital.CapitalOpeningRuntime.interact(p, npc, option);
            if (page.isPresent()) { send(p, npc, page.get().lines(), page.get().options()); return; }
        }
        if (option.startsWith("services_")) {
            int index = Integer.parseInt(option.substring("services_".length())); // only server-offered IDs reach here
            send(p, npc, List.of(NpcDialogueOptions.services(caps).isEmpty()
                    ? "我在此闲逛歇脚，暂时没有可托付的事务。" : "道友想谈哪件事？"), NpcDialogueOptions.servicesPage(caps, index));
            return;
        }
        if (option.equals("status") || option.startsWith("status_")) {
            int index = option.equals("status") ? 0 : Integer.parseInt(option.substring("status_".length()));
            var page = NpcDialogueOptions.statusPage(lines(p, npc, "status"), index);
            send(p, npc, page.lines(), page.options());
            return;
        }
        if (option.equals("chat")) {
            send(p, npc, lines(p, npc, option), List.of(new Option("home", "返回交谈"), new Option("close", "告辞")));
            return;
        }
        if (NpcDialogueOptions.services(caps).stream().noneMatch(o -> o.id().equals(option))) {
            send(p, npc, List.of("此事眼下不便办理。"), NpcDialogueOptions.home()); return;
        }
        // The client has dismissed the shared page before requesting a different menu.
        if (option.equals("trade")) {
            if (NpcCommerce.valid(p, npc, WorldSimRuntime.sim().orElse(null)) && NpcCommerce.openDialogue(p, npc)) return;
            send(p, npc, List.of("我眼下没有在岗，暂时无法交易。等我回到店中当值时再来吧。"), NpcDialogueOptions.home()); return;
        }
        if (option.equals("story") && StoryRuntime.interact(p, npc)) return;
        if (option.equals("sect_office") && SectDialogue.open(p, npc)) return;
        if (option.equals("guide")) {
            NpcLifeInteraction.interact(p, npc); // Retain the guide's configured per-player cooldown.
            send(p, npc, List.of("行路修行的建议可在交谈记录中参详，不必急着赶路。"), NpcDialogueOptions.home()); return;
        }
        send(p, npc, option.equals("sect_topic") ? sectLines(npc) : List.of("此事眼下不便办理，请稍后再来。"),
                List.of(new Option("home", "返回交谈"), new Option("close", "告辞")));
    }

    private static List<String> lines(ServerPlayer p, NpcEntity npc, String topic) {
        WorldSim sim = npc.isLedgerAvatar() ? WorldSimRuntime.sim().orElse(null) : null;
        PersonView person = sim == null ? null : sim.person(npc.ledgerPersonId()).orElse(null);
        LifeResidentView life = sim == null ? null : sim.life(npc.ledgerPersonId()).orElse(null);
        if (person == null) return List.of(topic.equals("status")
                ? "近日只在这一带走走，累了便歇脚，暂时没有远行的打算。"
                : "我独来独往，不依附宗门。路上能遇到同道，说上几句，也是缘分。");
        if (topic.equals("status")) {
            if (life != null) {
                var out = new ArrayList<String>();
                if (!LifeEngine.isStrolling(life)) {
                    out.add("我眼下的安排是" + NpcDialogueText.of(NpcLifeInteraction.activityText(life))
                            + "，目前" + NpcDialogueText.of(Component.translatable("message.yuanxian.life.phase." + life.phase())) + "。");
                }
                out.add(life.reason().equals("none") || life.reason().isEmpty() ? "道友有话请讲。"
                        : NpcDialogueText.of(NpcLifeInteraction.reasonText(life)));
                sim.profession(person.id()).ifPresentOrElse(view -> out.addAll(NpcProfessionText.resident(view)),
                        () -> out.add("我在此担任" + NpcProfessionText.role(life.role()) + "。"));
                out.addAll(NpcProfessionText.supply(sim, life.siteId()));
                return List.copyOf(out);
            }
            var out = new ArrayList<>(List.of("我眼下" + NpcDialogueText.of(WorldSimText.status(person.status())) + "。",
                    person.injury() > 0 ? "身上有伤，还需静养。" : "近日无恙，多谢道友挂念。"));
            sim.profession(person.id()).ifPresent(view -> out.addAll(NpcProfessionText.resident(view)));
            return List.copyOf(out);
        }
        var context = sim.conversationContext(person.id(), p.getUUID().toString());
        String familiar = context.familiarity() > 1 ? "与道友也算渐渐熟悉了。" : "同道相逢，且聊几句。";
        String disposition = person.traits().size() < 5 ? "修行各有机缘，循序而进便好。"
                : switch (person.traits().indexOf(Collections.max(person.traits()))) {
                    case 0 -> "路还长，我总想再向上走一层。";
                    case 1 -> "遇事总须有些担当，不过动手之前也该想清后果。";
                    case 2 -> "出门在外，先看清地势与人情，再做打算。";
                    case 3 -> "比起久坐一处，我更愿沿途看看不同的山水。";
                    default -> "修行路上，旧友与承诺都该放在心上。";
                };
        return List.of(familiar, "如今修至" + NpcDialogueText.of(WorldSimText.realm(person.realmId())) + "，仍有许多功课要做。", disposition);
    }

    private static List<String> sectLines(NpcEntity npc) {
        var sim = WorldSimRuntime.sim().orElseThrow();
        var person = sim.person(npc.ledgerPersonId()).orElseThrow();
        var sect = sim.sect(person.sectId()).orElseThrow();
        var level = sim.sectProgression().tier(sect.tierId());
        return List.of("我出自" + sect.name() + "，在门中是" + NpcDialogueText.of(WorldSimText.rank(person.rank())) + "。",
                "本门是" + level.name() + "，现有" + sect.memberCount() + "位修士，宗主是" + sect.masterName() + "。",
                "我每月的供奉是" + level.stipend(person.rank()) + " " + com.example.yuanxian.sim.runtime.player.SectBenefitsRuntime.stoneName(level.stone()) + "。",
                SectDialogue.hasOffice(sim, person) ? "若要办理门中事务，道友可另行问我。" : "入门与门中差事，要请守山执事作主；拜师还须长老亲自允诺。");
    }

    private static void send(ServerPlayer p, NpcEntity npc, List<String> lines, List<Option> options) {
        send(p, npc, lines, options, "", "");
    }

    private static void send(ServerPlayer p, NpcEntity npc, List<String> lines, List<Option> options, String tab, String focus) {
        var registrar = CityResidency.registrar(npc);
        if (registrar.isPresent() && options.equals(NpcDialogueOptions.home())) {
            var site = registrar.get();
            lines = List.of("你可以在" + site.city().bundle().displayName + "登记定居。兽潮来袭时，这里就是你的定居城。",
                    "街坊留地在 " + site.origin().toShortString() + "，可自由使用。用归府符回洞天，右键洞天管家可选住宅。");
            options = List.of(new Option("settle_here", "在本城定居"), new Option("close", "告辞"));
        } else if (options.equals(NpcDialogueOptions.home())) {
            var estate = com.example.yuanxian.estate.EstateRuntime.interact(p,npc,"estate_home");
            if (estate.isPresent()) { lines=estate.get().lines(); options=estate.get().options(); }
            else if (NpcCombatRuntime.canQuarrel(npc, p)) options = NpcDialogueOptions.homeWithFight();
        }
        var rules = NpcInteractionRules.get();
        npc.pauseConversation(rules.pauseTicks(), p, rules.sessionTicks());
        var sim = npc.isLedgerAvatar() ? WorldSimRuntime.sim().orElse(null) : null;
        var person = sim == null ? null : sim.person(npc.ledgerPersonId()).orElse(null);
        var mentor = MentorshipRuntime.page(p, sim, npc, person, tab, focus);
        if (!mentor.rows().isEmpty()) {
            var choices = new ArrayList<>(options);
            if (options.equals(NpcDialogueOptions.home()) || options.equals(NpcDialogueOptions.homeWithFight())) {
                // 能切磋时首页已有五项，把近况放进事务页，保留原本的对话能力。
                if (choices.size() == StoryDialoguePayload.MAX_OPTIONS) choices.removeIf(o -> o.id().equals("status"));
                String label = switch (mentor.rows().getFirst().tab()) {
                    case "代办" -> "师门代办";
                    case "荐书" -> "凭荐书求学";
                    case "师承" -> "查看师承";
                    default -> "师门";
                };
                choices.add(1, new Option("mentor_home", label));
            } else if (choices.size() < StoryDialoguePayload.MAX_OPTIONS
                    && choices.stream().anyMatch(o -> o.id().equals("home"))
                    && choices.stream().anyMatch(o -> o.id().equals("sect_office") || o.id().equals("sect_topic"))) {
                choices.add(new Option("status", "询问近况"));
            }
            options = List.copyOf(choices);
        }
        if (sim != null && sim.life(npc.ledgerPersonId()).isPresent()) {
            sim.pauseLife(npc.ledgerPersonId(), rules.pauseTicks());
            WorldSimSavedData.get(p.getServer().overworld()).setDirty();
        }
        npc.getNavigation().stop(); npc.getLookControl().setLookAt(p, 30, 30);
        var ids = new HashSet<String>(); options.forEach(o -> ids.add(o.id())); ids.add("close");
        for (var row : mentor.rows()) for (var action : row.actions()) if (action.enabled()) ids.add(action.id());
        var session = SESSIONS.open(p.getUUID(), identity(p, npc), p.serverLevel().getGameTime(), rules.sessionTicks(), ids, false);
        var portrait = person == null ? PortraitAssign.of(npc.getUUID().hashCode() & Integer.MAX_VALUE,
                npc.look().startsWith("f_"), "qi_refining", "rogue", -1, 20,
                new int[]{2000,2000,2000,2000,2000}, new int[]{50,50,50,50,50}, 0, true)
                : PortraitAssign.of(person, sim.day(), WorldSimRuntime.daysPerYear());
        String name = person == null ? npc.hasCustomName() ? npc.getCustomName().getString() : "无名散修" : person.name();
        String role = person == null || person.sectId() < 0 ? "散修" : person.sectName() + " · " + NpcDialogueText.of(WorldSimText.rank(person.rank()));
        if (registrar.isPresent()) role = registrar.get().city().bundle().displayName;
        else if (com.example.yuanxian.estate.EstateRuntime.steward(npc).isPresent()) role="庄园管家";
        if (sim != null) {
            var life = sim.life(npc.ledgerPersonId());
            if (life.isPresent()) role = NpcProfessionText.role(life.get().role()) + " · " + role;
        }
        PacketDistributor.sendToPlayer(p, new NpcDialoguePayload(new StoryDialoguePayload(npc.getId(), session.nonce(),
                clip(role, 64), clip(name, 64), portrait, "与" + clip(name, 60) + "交谈", lines, options),
                npc.innateFates(), NpcDialogueDetails.capture(npc, person), mentor));
    }
    private static String clip(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
    public static void forget(UUID player) { SESSIONS.forget(player); LAST.remove(player); }
    public static void clear() { SESSIONS.clear(); LAST.clear(); }
}
