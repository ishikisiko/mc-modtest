package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.portrait.PortraitAssign;
import com.example.yuanxian.sim.Admission;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.PlayerMemberView;
import com.example.yuanxian.sim.SectView;
import com.example.yuanxian.sim.TaskView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.data.ContentTables;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.sim.runtime.net.SectDialoguePayload;
import com.example.yuanxian.sim.runtime.net.SectIntentPayload;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server side of the sect dialogue (守山执事 and elders). Server-authoritative: a right click
 * on a steward or elder avatar ({@link #open}) and every option the player picks
 * ({@link #handleIntent}) are checked here (same level, the overworld, within
 * {@code rules.player.steward.interact_range}, an active ledger, a living person of an active sect
 * whose ledger role is still steward or elder) before anything is read or changed; the page sent
 * back ({@link SectDialoguePayload}) is built from the ledger alone. Joining and leaving go through
 * {@link WorldSimPlayers}. The decisions themselves are {@link SectDialogueScenes}.
 */
public final class SectDialogue {
    private static final Logger LOGGER = LoggerFactory.getLogger(SectDialogue.class);
    /** Used when the rules are not loaded (the ledger is inactive then anyway). */
    static final double DEFAULT_RANGE = 6.0;
    /** Least server ticks between two handled intents of one player. */
    static final int MIN_TICKS_BETWEEN = 4;
    static final String UNAVAILABLE_KEY = "message.yuanxian.world.sect.unavailable";
    static final String NONE_KEY = "screen.yuanxian.sect_dialogue.none";
    private static final int MAX_TRACKED_PLAYERS = 256;
    /** {@code SectView.Relation.state} of two sects at war. */
    static final String WAR = "war";

    private static final Map<UUID, Integer> LAST_INTENT_TICK = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Integer> eldest) {
            return size() > MAX_TRACKED_PLAYERS;
        }
    };

    private SectDialogue() {
    }

    /** What a checked avatar stands for. */
    private record Speaker(WorldSim sim, NpcEntity npc, PersonView person, SectView sect, String role) {
    }

    /**
     * A player right-clicked an avatar with a dialogue role: checks and sends the opening page.
     * Returns whether a page was sent; when the ledger cannot answer, the player gets one chat line.
     * Opening shares the intents' rate limit ({@link #allow}): a right-click within
     * {@link #MIN_TICKS_BETWEEN} ticks of the last open or choice is ignored.
     */
    public static boolean open(ServerPlayer player, NpcEntity npc) {
        if (!allow(player.getUUID(), player.getServer() == null ? 0 : player.getServer().getTickCount())) {
            return false;
        }
        Optional<Speaker> speaker = check(player, npc);
        if (speaker.isEmpty()) {
            return false;
        }
        Speaker s = speaker.get();
        Optional<PlayerMemberView> me = s.sim().playerMember(player.getUUID().toString());
        Admission admission = admission(s.sim(), player, s.sect().id());
        SectDialogueScenes.Affairs affairs = visitor(s, player.getUUID().toString(), me, affairs(s, player, me));
        SectDialogueScenes.Scene scene = SectDialogueScenes.decide(s.role(), me, admission, s.sect().id(), affairs);
        send(player, s, me, admission, SectDialogueScenes.openingLines(s.role(), scene), scene.options(),
                shownTask(affairs));
        return true;
    }

    /**
     * An option the player picked: checked again, then JOIN/LEAVE through {@link WorldSimPlayers},
     * TASK_ACCEPT/TASK_TURN_IN (steward, member of this sect) and APPRENTICE (elder, member of this
     * sect) through {@link SectTasks}. The ledger judges each; the answer is a new page.
     */
    public static void handleIntent(ServerPlayer player, SectIntentPayload intent) {
        if (!allow(player.getUUID(), player.getServer() == null ? 0 : player.getServer().getTickCount())) {
            return;
        }
        Entity entity = player.serverLevel().getEntity(intent.entityId());
        if (!(entity instanceof NpcEntity npc)) {
            LOGGER.info("SectDialogue: {} chose {} at entity {}, which is gone", name(player), intent.option(),
                    intent.entityId());
            return;
        }
        Optional<Speaker> speaker = check(player, npc);
        if (speaker.isEmpty()) {
            return;
        }
        Speaker s = speaker.get();
        if (s.sect().id() != intent.sectId()) {
            LOGGER.warn("SectDialogue: {} chose {} for sect {} at an avatar of sect {}; ignored", name(player),
                    intent.option(), intent.sectId(), s.sect().id());
            return;
        }
        SectDialogueScenes.Option option = intent.option();
        if (option == SectDialogueScenes.Option.FAREWELL) {
            LOGGER.debug("SectDialogue: {} took leave of {}", name(player), s.person().name());
            npc.endConversation(player);
            return;
        }
        String playerId = player.getUUID().toString();
        Optional<PlayerMemberView> me = s.sim().playerMember(playerId);
        boolean here = me.isPresent() && me.get().inSect() && me.get().sectId() == s.sect().id();
        boolean steward = SectDialogueScenes.ROLE_STEWARD.equals(s.role());
        if (option == SectDialogueScenes.Option.BENEFITS || option == SectDialogueScenes.Option.STIPEND_CLAIM
                || option == SectDialogueScenes.Option.ELDER_TRIAL) {
            if (!here || !steward || player.isSpectator()) return;
            s.sim().updatePlayerQualification(playerId, name(player), WorldSimPlayers.qualification(player));
            SectBenefitsRuntime.dirty(player);
            if (option == SectDialogueScenes.Option.STIPEND_CLAIM) SectBenefitsRuntime.claim(player, s.sim(), s.sect().id());
            if (option == SectDialogueScenes.Option.ELDER_TRIAL) SectBenefitsRuntime.startTrial(player, s.sim());
            sendBenefits(player, s);
            return;
        }
        boolean away = SectDialogueScenes.turnedAway(s.role(), me, s.sect().id(),
                visitor(s, player.getUUID().toString(), me, SectDialogueScenes.Affairs.NONE)).isPresent();
        boolean offered = switch (option) {
            case JOIN -> steward && !here && !away;
            case LEAVE, TASK_ACCEPT, TASK_TURN_IN -> steward && here;
            case APPRENTICE -> SectDialogueScenes.ROLE_ELDER.equals(s.role()) && here;
            case FAREWELL, BENEFITS, STIPEND_CLAIM, ELDER_TRIAL -> false;
        };
        if (!offered) {
            // not an option this page offered: show the page as it stands now
            Admission admission = admission(s.sim(), player, s.sect().id());
            SectDialogueScenes.Affairs affairs = visitor(s, player.getUUID().toString(), me, affairs(s, player, me));
            SectDialogueScenes.Scene scene = SectDialogueScenes.decide(s.role(), me, admission, s.sect().id(),
                    affairs);
            send(player, s, me, admission, scene.lines(), scene.options(), shownTask(affairs));
            return;
        }
        int sectId = s.sect().id();
        // the task the answer talks about: the open one before a turn-in (it is cleared after)
        Optional<TaskView> before = option == SectDialogueScenes.Option.TASK_TURN_IN ? task(s.sim(), playerId)
                : Optional.empty();
        WorldSimPlayers.Result result;
        try {
            result = switch (option) {
                case JOIN -> WorldSimPlayers.join(player, sectId, false);
                case LEAVE -> WorldSimPlayers.leave(player);
                case TASK_ACCEPT -> SectTasks.accept(player, sectId);
                case TASK_TURN_IN -> SectTasks.turnIn(player, sectId);
                case APPRENTICE -> SectTasks.apprentice(player, sectId, s.person().id());
                case FAREWELL, BENEFITS, STIPEND_CLAIM, ELDER_TRIAL -> throw new IllegalStateException("option is dispatched separately");
            };
        } catch (RuntimeException ex) {
            LOGGER.error("SectDialogue: {} of {} at sect {} failed", option, name(player), sectId, ex);
            result = new WorldSimPlayers.Result(false, SectDialogueKeys.INACTIVE);
        }
        SectDialogueScenes.Scene scene = switch (option) {
            case JOIN -> result.ok() ? SectDialogueScenes.welcome() : SectDialogueScenes.refused(result.reason());
            case LEAVE -> result.ok() ? SectDialogueScenes.farewellLeft() : SectDialogueScenes.refused(result.reason());
            case TASK_ACCEPT -> result.ok() ? SectDialogueScenes.taskAccepted()
                    : SectDialogueScenes.taskRefused(result.reason());
            case TASK_TURN_IN -> result.ok() ? SectDialogueScenes.taskDone()
                    : SectDialogueScenes.taskRefused(result.reason());
            case APPRENTICE -> result.ok() ? SectDialogueScenes.apprenticed()
                    : SectDialogueScenes.apprenticeRefused(result.reason());
            case FAREWELL, BENEFITS, STIPEND_CLAIM, ELDER_TRIAL -> throw new IllegalStateException("option is dispatched separately");
        };
        Optional<TaskView> shown = option == SectDialogueScenes.Option.TASK_TURN_IN ? before
                : option == SectDialogueScenes.Option.TASK_ACCEPT ? task(s.sim(), playerId) : Optional.empty();
        Optional<PlayerMemberView> after = s.sim().playerMember(playerId);
        send(player, s, after, admission(s.sim(), player, sectId), scene.lines(), scene.options(), shown);
    }

    // ------------------------------------------------------------------ tasks and apprenticeship

    /**
     * What the scene needs to know of the player's task and master. Only read for a member of the
     * speaker's sect (steward: task, offer, tribute stones; elder: may take them as disciple); a
     * ledger that cannot answer reads as nothing to offer.
     */
    private static SectDialogueScenes.Affairs affairs(Speaker s, ServerPlayer player, Optional<PlayerMemberView> me) {
        boolean here = me.isPresent() && me.get().inSect() && me.get().sectId() == s.sect().id();
        if (!here) {
            return SectDialogueScenes.Affairs.NONE;
        }
        if (SectDialogueScenes.ROLE_ELDER.equals(s.role())) {
            boolean can = SectDialogueScenes.canApprentice(me, s.sect().id(), s.person().rank(), s.person().status());
            return new SectDialogueScenes.Affairs(Optional.empty(), Optional.empty(), false, can);
        }
        String id = player.getUUID().toString();
        Optional<TaskView> task = task(s.sim(), id);
        Optional<TaskView> offer = Optional.empty();
        if (task.isEmpty()) {
            try {
                offer = s.sim().offerTask(id);
            } catch (RuntimeException ex) {
                LOGGER.warn("SectDialogue: task offer for {} failed", name(player), ex);
            }
        }
        boolean tributeReady = task.filter(t -> ContentTables.TASK_TRIBUTE.equals(t.kind()))
                .map(t -> SectTasks.tributeReady(player, t)).orElse(false);
        return new SectDialogueScenes.Affairs(task, offer, tributeReady, false);
    }

    /**
     * The affairs with how the speaker's sect stands with the player (slice 4): at war when the
     * player is in another sect whose relation to this one is {@code war}; the player's standing
     * with this sect; the hostile bar of {@code rules.player.admission} (none without rules).
     */
    private static SectDialogueScenes.Affairs visitor(Speaker s, String playerId, Optional<PlayerMemberView> me,
                                                      SectDialogueScenes.Affairs affairs) {
        int sectId = s.sect().id();
        boolean atWar = me.isPresent() && me.get().inSect() && me.get().sectId() != sectId
                && s.sim().sect(me.get().sectId())
                        .map(mine -> mine.relations().stream().anyMatch(r -> r.otherSectId() == sectId
                                && WAR.equals(r.state())))
                        .orElse(false);
        int standing = me.map(m -> m.standings().getOrDefault(sectId, 0)).orElse(0);
        int below = WorldSimRuntime.data().map(d -> d.rules().player().admission().hostileStandingBelow())
                .orElse(Integer.MIN_VALUE);
        if (s.sim().sectCombatGrudge(sectId, playerId) && below > Integer.MIN_VALUE)
            standing = Math.min(standing, below - 1);
        return affairs.visitor(atWar, standing, below);
    }

    /** The task an opened page talks about: the open one, else the offer. */
    private static Optional<TaskView> shownTask(SectDialogueScenes.Affairs affairs) {
        return affairs.task().isPresent() ? affairs.task() : affairs.offer();
    }

    private static Optional<TaskView> task(WorldSim sim, String playerId) {
        try {
            return sim.task(playerId);
        } catch (RuntimeException ex) {
            LOGGER.warn("SectDialogue: task of {} unreadable", playerId, ex);
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ checks

    private static Optional<Speaker> check(ServerPlayer player, NpcEntity npc) {
        if (!com.example.yuanxian.npc.NpcDialogue.valid(player, npc)) return Optional.empty();
        if (!npc.isLedgerAvatar() || NpcEntity.ROLE_NONE.equals(npc.ledgerRole()) || npc.isRemoved()) {
            return Optional.empty();
        }
        if (player.getServer() == null || player.level() != player.getServer().overworld()
                || npc.level() != player.level()) {
            return Optional.empty();
        }
        double range = WorldSimRuntime.data().map(d -> d.rules().player().steward().interactRange())
                .orElse(DEFAULT_RANGE);
        if (player.distanceToSqr(npc) > range * range) {
            return Optional.empty();
        }
        Optional<WorldSim> active = WorldSimRuntime.sim();
        if (active.isEmpty()) {
            unavailable(player, "the ledger is inactive");
            return Optional.empty();
        }
        WorldSim sim = active.get();
        Optional<PersonView> person = sim.person(npc.ledgerPersonId());
        if (person.isEmpty() || !person.get().alive() || person.get().sectId() < 0) {
            unavailable(player, "person " + npc.ledgerPersonId() + " is gone from the ledger");
            return Optional.empty();
        }
        Optional<SectView> sect = sim.sect(person.get().sectId());
        if (sect.isEmpty() || !"active".equals(sect.get().state())) {
            unavailable(player, "sect " + person.get().sectId() + " is not active");
            return Optional.empty();
        }
        String role = ledgerRole(sim, person.get());
        if (NpcEntity.ROLE_NONE.equals(role)) {
            unavailable(player, "person " + person.get().id() + " no longer has a dialogue role");
            return Optional.empty();
        }
        return Optional.of(new Speaker(sim, npc, person.get(), sect.get(), role));
    }

    /** The person's dialogue role by the ledger: the sect's steward, an elder (master included), or none. */
    static String ledgerRole(WorldSim sim, PersonView person) {
        if (sim.stewardOf(person.sectId()).map(PersonView::id).orElse(-1) == person.id()) {
            return NpcEntity.ROLE_STEWARD;
        }
        return switch (person.rank()) {
            case "elder", "sect_master" -> NpcEntity.ROLE_ELDER;
            default -> NpcEntity.ROLE_NONE;
        };
    }

    public static boolean hasOffice(WorldSim sim, PersonView person) {
        return !NpcEntity.ROLE_NONE.equals(ledgerRole(sim, person));
    }

    private static Admission admission(WorldSim sim, ServerPlayer player, int sectId) {
        try {
            return sim.admission(player.getUUID().toString(), sectId, WorldSimPlayers.qualification(player));
        } catch (RuntimeException ex) {
            LOGGER.warn("SectDialogue: admission of {} to sect {} failed", name(player), sectId, ex);
            return Admission.refused(SectDialogueKeys.INACTIVE);
        }
    }

    private static void unavailable(ServerPlayer player, String why) {
        LOGGER.info("SectDialogue: no dialogue for {}: {}", name(player), why);
        player.sendSystemMessage(Component.translatable(UNAVAILABLE_KEY));
    }

    /** True (and remembered) unless the player's previous intent was under {@link #MIN_TICKS_BETWEEN} ticks ago. */
    static boolean allow(UUID player, int tick) {
        Integer last = LAST_INTENT_TICK.get(player);
        if (last != null && tick >= last && tick - last < MIN_TICKS_BETWEEN) {
            return false;
        }
        LAST_INTENT_TICK.put(player, tick);
        return true;
    }

    // ------------------------------------------------------------------ the page

    private static void send(ServerPlayer player, Speaker s, Optional<PlayerMemberView> me, Admission admission,
                             List<String> bases, List<SectDialogueScenes.Option> options, Optional<TaskView> task) {
        SectView sect = s.sect();
        boolean here = me.isPresent() && me.get().inSect() && me.get().sectId() == sect.id();
        String rank = here ? me.get().rank() : "";
        int standing = me.map(m -> m.standings().getOrDefault(sect.id(), 0)).orElse(0);
        int prestige = (int) Math.round(sect.prestige());
        Object master = sect.masterName() == null || sect.masterName().isEmpty()
                ? Component.translatable(NONE_KEY) : sect.masterName();
        var minimum = s.sim().minimumAdmissionRealm(sect.tierId());
        SectDialogueScenes.Facts facts = new SectDialogueScenes.Facts(sect.name(), prestige, sect.memberCount(),
                master, here ? WorldSimText.rank(rank) : Component.empty(), s.person().name(),
                task.<Object>map(SectTasks::name).orElse(Component.empty()),
                task.<Object>map(SectTasks::brief).orElse(Component.empty()),
                task.map(TaskView::progress).orElse(0), task.map(TaskView::count).orElse(0),
                task.map(TaskView::contribution).orElse(0), WorldSimText.stage(minimum.realm(), minimum.stage()));
        long salt = (long) player.getUUID().hashCode() + s.sim().day();
        List<Component> lines = new ArrayList<>();
        for (String base : bases) {
            if (lines.size() == SectDialoguePayload.MAX_LINES) {
                break;
            }
            lines.add(Component.translatable(SectDialogueKeys.pick(base, salt), SectDialogueScenes.args(base, facts)));
        }
        List<Integer> optionIds = new ArrayList<>();
        if (here && lines.size() < SectDialoguePayload.MAX_LINES) lines.add(Component.literal("当前宗门贡献：" + me.get().contribution() + "。"));
        if (here && task.isPresent() && lines.size() < SectDialoguePayload.MAX_LINES) {
            var reward = s.sim().task(player.getUUID().toString()).isPresent() ? s.sim().sectTaskReward(player.getUUID().toString())
                    : s.sim().offerTask(player.getUUID().toString()).isPresent() ? s.sim().sectTaskOfferReward(player.getUUID().toString()) : null;
            if (reward != null) lines.add(Component.literal("本次奖励：" + com.example.yuanxian.sim.runtime.economy.EconomyInventory.describe(reward) + "。"));
        }
        for (SectDialogueScenes.Option o : options) {
            optionIds.add(o.id());
        }
        if (here && SectDialogueScenes.ROLE_STEWARD.equals(s.role()) && optionIds.size() < SectDialoguePayload.MAX_OPTIONS
                && !optionIds.contains(SectDialogueScenes.Option.BENEFITS.id())) optionIds.add(SectDialogueScenes.Option.BENEFITS.id());
        SectDialoguePayload payload = new SectDialoguePayload(
                s.npc().getId(), sect.id(),
                SectDialoguePayload.clip(sect.name(), SectDialoguePayload.MAX_NAME),
                s.role(),
                SectDialoguePayload.clip(s.person().name(), SectDialoguePayload.MAX_NAME),
                PortraitAssign.of(s.person(), s.sim().day(), WorldSimRuntime.daysPerYear()),
                prestige, sect.memberCount(),
                SectDialoguePayload.clip(sect.masterName(), SectDialoguePayload.MAX_NAME),
                SectDialoguePayload.clip(WorldSimRuntime.regionName(sect.regionId()), SectDialoguePayload.MAX_NAME),
                SectDialoguePayload.clip(rank, SectDialoguePayload.MAX_WORD),
                standing, admission.ok(),
                SectDialoguePayload.clip(admission.reason(), SectDialoguePayload.MAX_REASON),
                lines, optionIds);
        hold(player, s.npc());
        PacketDistributor.sendToPlayer(player, payload);
        LOGGER.info("SectDialogue: {} speaks with {} ({} of sect {}): {} -> options {}", name(player),
                s.person().name(), s.role(), sect.id(), bases, options);
    }

    /** 玩家读这一页时，对方留在原地。 */
    private static void hold(ServerPlayer player, NpcEntity npc) {
        var rules = com.example.yuanxian.npc.NpcInteractionRules.get();
        npc.pauseConversation(rules.pauseTicks(), player, rules.sessionTicks());
    }

    private static void sendBenefits(ServerPlayer player, Speaker s) {
        var sect = s.sect();
        var me = s.sim().playerMember(player.getUUID().toString()).orElseThrow();
        List<Integer> options = new ArrayList<>();
        if (!s.sim().pendingStipend(player.getUUID().toString()).isEmpty()) options.add(SectDialogueScenes.Option.STIPEND_CLAIM.id());
        if (SectBenefitsRuntime.canTrial(player, s.sim())) options.add(SectDialogueScenes.Option.ELDER_TRIAL.id());
        options.add(SectDialogueScenes.Option.FAREWELL.id());
        var payload = new SectDialoguePayload(s.npc().getId(), sect.id(),
                SectDialoguePayload.clip(sect.name(), SectDialoguePayload.MAX_NAME), s.role(),
                SectDialoguePayload.clip(s.person().name(), SectDialoguePayload.MAX_NAME),
                PortraitAssign.of(s.person(), s.sim().day(), WorldSimRuntime.daysPerYear()),
                (int) Math.round(sect.prestige()), sect.memberCount(),
                SectDialoguePayload.clip(sect.masterName(), SectDialoguePayload.MAX_NAME),
                SectDialoguePayload.clip(WorldSimRuntime.regionName(sect.regionId()), SectDialoguePayload.MAX_NAME),
                me.rank(), me.standings().getOrDefault(sect.id(), 0), false, "",
                SectBenefitsRuntime.details(player, s.sim(), sect.id()), options);
        hold(player, s.npc());
        PacketDistributor.sendToPlayer(player, payload);
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().getName();
    }
}
