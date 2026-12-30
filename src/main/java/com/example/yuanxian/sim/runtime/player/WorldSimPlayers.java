package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.sim.Admission;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.PlayerMemberView;
import com.example.yuanxian.sim.PlayerQualification;
import com.example.yuanxian.sim.SectView;
import com.example.yuanxian.sim.SimData;
import com.example.yuanxian.sim.SimEvent;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.example.yuanxian.sim.runtime.WorldSimText;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The runtime side of player sect membership (player sect entry, slice 1): reads a player's
 * qualification from the cultivation profile, joins and leaves through the {@code WorldSim}
 * facade, marks {@code WorldSimSavedData} dirty, sends the player's chat lines and logs
 * {@code SECT_ENTRY player=<name> intent=JOIN|LEAVE sect=<id> result=ok|<reason>}.
 * {@link #register()} registers every player's social identity and refreshes existing membership
 * snapshots on login and on settlement days, and tells an online
 * player the day's {@code player_*} events about them and the day's news of their sect
 * ({@link SectNews}, slice 4) wherever they are ({@link #announce}).
 *
 * <p>Admission is the ledger's ({@code WorldSim.joinSect}, with {@code force} for the admin
 * command); the command path logs the same {@code SECT_ENTRY} line as the dialogue. Sect tasks and
 * apprenticeship (slice 3) are {@link SectTasks}, which logs its intents with the same line;
 * {@link #masterGuidanceBasisPoints} is the master's meditation factor.
 */
public final class WorldSimPlayers {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldSimPlayers.class);
    static final String JOINED_KEY = "message.yuanxian.world.sect.joined";
    static final String LEFT_KEY = "message.yuanxian.world.sect.left";
    /** The event types sent to the player they name ({@code params[0]}). */
    static final String PLAYER_EVENT_PREFIX = "player_";
    /** {@link #masterGuidanceBasisPoints} without a master: the factor 1. */
    static final int NO_GUIDANCE = 10_000;

    private WorldSimPlayers() {
    }

    /** The outcome of a join or leave; {@code reason} is an {@code Admission} reason or "ok". */
    public record Result(boolean ok, String reason) {
    }

    /**
     * Subscribes the login and settlement-day listeners, and the sect-task progress hooks of
     * {@link SectTasks} (beast kills, the courier check every second). Called from
     * {@code WorldSimRuntime.register()}.
     */
    public static void register() {
        NeoForge.EVENT_BUS.addListener(WorldSimPlayers::onLoggedIn);
        NeoForge.EVENT_BUS.addListener(SectTasks::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(SectTasks::onServerTick);
        WorldSimRuntime.addListener(WorldSimPlayers::onDaySettled);
    }

    // ------------------------------------------------------------------ listeners

    static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Optional<WorldSim> sim = WorldSimRuntime.sim();
        if (sim.isEmpty()) {
            return;
        }
        if (refresh(sim.get(), player)) {
            markDirty(player.getServer());
        }
        if (sim.get().playerMember(player.getUUID().toString()).filter(PlayerMemberView::inSect).isPresent()) {
            com.example.yuanxian.journey.JourneyTriggers.sectJoined(player);
        }
    }

    static void onDaySettled(MinecraftServer server, WorldSim sim, List<SimEvent> events) {
        registerOnline(server, sim);
        announce(server, sim, events);
        for (var player : server.getPlayerList().getPlayers()) {
            var news = sim.mentorship().notice(player.getStringUUID());
            if (news.returned()) player.sendSystemMessage(Component.literal("师父已经回宗。"));
            if (!news.newBooks().isEmpty()) {
                var titles = news.newBooks().stream().filter(key -> !MentorCopies.known(player, key))
                        .map(key -> "《" + MentorCopies.name(player, key) + "》").toList();
                if (!titles.isEmpty()) player.sendSystemMessage(Component.literal("师父可以传授新卷了：" + String.join("、", titles) + "。"));
            }
            if (news.withdrawn()) player.sendSystemMessage(Component.literal("师门托付已经撤下，物品仍由你保管。"));
            if (news.successorFound()) player.sendSystemMessage(Component.literal("有同脉前辈可以接着教你了，去「天下」查看师承记录。"));
        }
    }

    /**
     * Registers already-online players when the ledger activates and at settlement. Never creates
     * a PlayerMember for a player who has not joined a sect. The caller may invoke this at startup.
     */
    public static void registerOnline(MinecraftServer server, WorldSim sim) {
        boolean changed = false;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            changed |= refresh(sim, player);
        }
        if (changed) markDirty(server);
    }

    /**
     * Tells each online player, in event order, the {@code player_*} events that name them
     * ({@code params[0]}) and, as a {@link SectNews#NEWS_KEY} line, the events that are news of
     * their sect ({@link SectNews#relevant}), wherever they are. Called for every settled day and
     * by the admin acts ({@code world sect <a> war <b>}, {@code world sect <id> destroy}), whose
     * events no settled day returns. Offline players are not told later.
     */
    public static void announce(MinecraftServer server, WorldSim sim, List<SimEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String name = player.getGameProfile().getName();
            Optional<PlayerMemberView> me = sim.playerMember(player.getUUID().toString());
            for (SimEvent e : events) {
                if (e.type().startsWith(PLAYER_EVENT_PREFIX)) {
                    if (!e.params().isEmpty() && e.params().get(0).equals(name)) {
                        player.sendSystemMessage(WorldSimText.event(e));
                    }
                } else if (me.isPresent() && (SectNews.relevant(e, me.get())
                        || me.get().masterId() >= 0 && e.subject() == me.get().masterId()
                        && (e.type().equals("breakthrough") || e.type().equals("breakthrough_fail")))) {
                    player.sendSystemMessage(Component.translatable(SectNews.NEWS_KEY, WorldSimText.event(e)));
                    LOGGER.info("SECT_NEWS player={} event={} type={} sects={}", name, e.id(), e.type(), e.sects());
                }
            }
        }
    }

    /** Registers social identity for everyone; refreshes qualification only for existing members. */
    private static boolean refresh(WorldSim sim, ServerPlayer player) {
        String id = player.getUUID().toString();
        boolean changed = sim.registerPlayerActor(id, player.getGameProfile().getName());
        if (sim.playerMember(id).isEmpty()) {
            return changed;
        }
        sim.updatePlayerQualification(id, player.getGameProfile().getName(), qualification(player));
        return true;
    }

    // ------------------------------------------------------------------ qualification

    /** The player's qualification as the ledger judges it, from their cultivation profile. */
    public static PlayerQualification qualification(ServerPlayer player) {
        CultivationProfile profile = CultivationService.getProfile(player);
        int stage = 0;
        Optional<Registry<RealmDefinition>> realms = player.registryAccess().registry(ModCultivationRegistries.REALMS);
        RealmDefinition realm = realms.map(r -> r.get(profile.realmId())).orElse(null);
        if (realm != null) {
            for (int i = 0; i < realm.stages().size(); i++) {
                if (realm.stages().get(i).id().equals(profile.stageId())) {
                    stage = i;
                    break;
                }
            }
        }
        int rootPeak = profile.spiritualRoot()
                .map(root -> root.points().values().stream().mapToInt(Integer::intValue).max().orElse(0))
                .orElse(0);
        return new PlayerQualification(profile.realmId().getPath(), stage, profile.awakened(), Math.max(0, rootPeak));
    }

    /** The player's ledger record, or empty when the ledger is inactive or has none. */
    public static Optional<PlayerMemberView> member(ServerPlayer player) {
        return WorldSimRuntime.sim().flatMap(sim -> sim.playerMember(player.getUUID().toString()));
    }

    // ------------------------------------------------------------------ master guidance (slice 3)

    /**
     * The meditation progress factor the player's master gives, in basis points (10000 = none):
     * {@code 10000 × (1 + rules.cultivation.master_guidance)} while the player has a master who is
     * alive and still in the player's sect, else 10000. {@code MeditationManager} multiplies it into
     * its progress factor.
     */
    public static int masterGuidanceBasisPoints(ServerPlayer player) {
        Optional<WorldSim> active = WorldSimRuntime.sim();
        Optional<SimData> data = WorldSimRuntime.data();
        if (active.isEmpty() || data.isEmpty()) {
            return NO_GUIDANCE;
        }
        try {
            WorldSim sim = active.get();
            Optional<PlayerMemberView> me = sim.playerMember(player.getUUID().toString());
            if (me.isEmpty() || me.get().masterId() < 0) {
                return NO_GUIDANCE;
            }
            Optional<PersonView> master = sim.person(me.get().masterId());
            return SectTasks.guidanceBasisPoints(me.get().sectId(), me.get().masterId(),
                    master.map(PersonView::alive).orElse(false), master.map(PersonView::sectId).orElse(-1),
                    data.get().rules().cultivation().masterGuidance());
        } catch (RuntimeException ex) {
            LOGGER.warn("WorldSimPlayers: master guidance of {} unreadable", player.getGameProfile().getName(), ex);
            return NO_GUIDANCE;
        }
    }

    // ------------------------------------------------------------------ join and leave

    /**
     * Joins the player to the sect through {@code WorldSim.joinSect}, whose refusal (an
     * IllegalArgumentException carrying the {@link Admission} reason) is returned as the reason.
     * {@code force} (admin command) is passed on: the ledger then only needs the sect to be active
     * and the player not already its member (a member elsewhere leaves that sect first, without
     * penalty); cooldown, standing, awakening, realm and selectivity are skipped.
     */
    public static Result join(ServerPlayer player, int sectId, boolean force) {
        String name = player.getGameProfile().getName();
        Optional<WorldSim> active = WorldSimRuntime.sim();
        if (active.isEmpty()) {
            return logged(name, "JOIN", sectId, new Result(false, SectDialogueKeys.INACTIVE));
        }
        WorldSim sim = active.get();
        String id = player.getUUID().toString();
        PlayerQualification q = qualification(player);
        sim.updatePlayerQualification(id, name, q);
        try {
            sim.joinSect(id, name, sectId, q, force,
                    com.example.yuanxian.cultivation.fate.FateService.has(player,"yuanxian:sect_kinship"));
        } catch (IllegalArgumentException ex) {
            return logged(name, "JOIN", sectId, new Result(false, reasonOf(ex)));
        }
        markDirty(player.getServer());
        String sectName = sim.sect(sectId).map(SectView::name).orElse(String.valueOf(sectId));
        player.sendSystemMessage(Component.translatable(JOINED_KEY, sectName));
        com.example.yuanxian.journey.JourneyTriggers.sectJoined(player);
        return logged(name, "JOIN", sectId, new Result(true, Admission.OK));
    }

    /** The player leaves their sect. */
    public static Result leave(ServerPlayer player) {
        String name = player.getGameProfile().getName();
        Optional<WorldSim> active = WorldSimRuntime.sim();
        if (active.isEmpty()) {
            return logged(name, "LEAVE", -1, new Result(false, SectDialogueKeys.INACTIVE));
        }
        WorldSim sim = active.get();
        String id = player.getUUID().toString();
        Optional<PlayerMemberView> me = sim.playerMember(id);
        if (me.isEmpty() || !me.get().inSect()) {
            return logged(name, "LEAVE", -1, new Result(false, SectDialogueKeys.NOT_MEMBER));
        }
        int sectId = me.get().sectId();
        String sectName = me.get().sectName();
        sim.updatePlayerQualification(id, name, qualification(player));
        try {
            sim.leaveSect(id, name);
        } catch (IllegalArgumentException ex) {
            return logged(name, "LEAVE", sectId, new Result(false, reasonOf(ex)));
        }
        markDirty(player.getServer());
        player.sendSystemMessage(Component.translatable(LEFT_KEY, sectName));
        return logged(name, "LEAVE", sectId, new Result(true, Admission.OK));
    }

    static String reasonOf(IllegalArgumentException ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() || message.contains(" ") ? "refused" : message;
    }

    /** Logs {@code SECT_ENTRY player=<name> intent=<intent> sect=<id> result=ok|<reason>} and returns the result. */
    static Result logged(String player, String intent, int sectId, Result result) {
        LOGGER.info("SECT_ENTRY player={} intent={} sect={} result={}", player, intent, sectId,
                result.ok() ? Admission.OK : result.reason());
        return result;
    }

    static void markDirty(MinecraftServer server) {
        if (server != null) {
            WorldSimSavedData.get(server.overworld()).setDirty();
        }
    }
}
