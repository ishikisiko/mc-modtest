package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.network.MentorTrialState;
import com.example.yuanxian.combat.network.MentorTrialState.Phase;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.npc.NpcDialogue;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.data.SimJson;
import com.example.yuanxian.sim.data.SimResources;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 长老留在原处。约定只保留命簿编号和外观，赴约期间不占用化身或宗门大比的席位。 */
public final class MentorTrial {
    private static final Map<UUID, MentorTrial> TRIALS = new HashMap<>();
    private static final Rules RULES = Rules.load();

    record Rules(int travel, int ready, int guideInterval, int guard, int dodgeRecovery, int airStep, int flight, double distance) {
        static Rules load() {
            String path = "data/yuanxian/world_sim/mentor_trial.json";
            try (var input = SimResources.open(path)) {
                if (input == null) throw new IllegalStateException("缺少 " + path);
                var fields = SimJson.Fields.root(path, SimJson.parseStrict(path, new InputStreamReader(input, StandardCharsets.UTF_8)),
                        Set.of("travel_ticks", "ready_ticks", "guide_interval_ticks", "guard_ticks",
                                "dodge_recovery_ticks", "air_step_ticks", "flight_ticks", "player_projection_distance"));
                return new Rules(fields.positiveInteger("travel_ticks"), fields.positiveInteger("ready_ticks"),
                        fields.positiveInteger("guide_interval_ticks"), fields.positiveInteger("guard_ticks"),
                        fields.positiveInteger("dodge_recovery_ticks"), fields.positiveInteger("air_step_ticks"),
                        fields.positiveInteger("flight_ticks"), fields.positiveNumber("player_projection_distance"));
            } catch (IOException ex) {
                throw new IllegalStateException(path, ex);
            }
        }
    }

    private final UUID ticket = UUID.randomUUID();
    private final ServerPlayer player;
    private final SectTournamentCourt court;
    private final int person;
    private final String name, look;
    private final int colours;
    private final ResourceLocation technique;
    private final TechniqueDefinition definition;
    private final RealmKey realm;
    private Phase phase = Phase.TRAVEL;
    private long deadline;
    private MentorTrialAction action;

    private MentorTrial(ServerPlayer player, SectTournamentCourt court, NpcEntity master, PersonView teacher,
                        ResourceLocation technique, TechniqueDefinition definition, RealmKey realm) {
        this.player = player;
        this.court = court;
        this.person = teacher.id();
        this.name = teacher.name();
        this.look = master.look();
        this.colours = master.packedColours();
        this.technique = technique;
        this.definition = definition;
        this.realm = realm;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post event) -> {
            if (TRIALS.isEmpty()) return;
            var sim = WorldSimRuntime.sim().orElse(null);
            for (var trial : List.copyOf(TRIALS.values())) trial.tick(sim);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TRIALS.remove(player.getUUID());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) cancel(player, "离开本宗后，试招已取消。");
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) cancel(player, "本次试招已结束。");
            if (event.getEntity() instanceof NpcEntity npc && !npc.level().isClientSide() && npc.isLedgerAvatar()) {
                for (var trial : List.copyOf(TRIALS.values())) {
                    if (trial.person == npc.ledgerPersonId()) trial.finish("长老已身故，本次试招已取消。");
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> TRIALS.clear());
    }

    public static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(MentorTrialState.TYPE, MentorTrialState.CODEC,
                (state, context) -> context.enqueueWork(state::receive));
        registrar.playToServer(MentorTrialState.Intent.TYPE, MentorTrialState.Intent.CODEC,
                (intent, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    var trial = TRIALS.get(player.getUUID());
                    if (trial == null || trial.player != player || !trial.ticket.equals(intent.ticket())) return;
                    if (intent.cancel()) trial.finish("已退出试招。");
                    else trial.practice();
                }));
    }

    public static boolean canDemonstrate(ResourceLocation id, TechniqueDefinition definition) {
        if (id == null || definition == null) return false;
        if (definition.category() == TechniqueCategory.MOVEMENT && AirMovementRules.isManual(id)) return true;
        return switch (SkillBindingRules.kind(id, definition)) {
            case ART -> ArtDefinition.find(id).filter(art -> !art.family().equals("legacy")).isPresent();
            case MOVEMENT, GUARD, WAVE -> true;
            default -> false;
        };
    }

    public static boolean reservesPrimary(ServerPlayer player) {
        var trial = TRIALS.get(player.getUUID());
        return trial != null && trial.phase != Phase.TRAVEL;
    }

    /** 对话入口已经核定该卷的主修、前卷、资质和传授资格。 */
    public static boolean start(ServerPlayer player, NpcEntity master, ResourceLocation technique) {
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null) return refuse(player, "宗门命簿尚未就绪。");
        if (TRIALS.containsKey(player.getUUID())) return refuse(player, "已有试招约定，请先完成或退出。");
        if (!NpcDialogue.valid(player, master) || !master.isLedgerAvatar())
            return refuse(player, "请当面向长老或宗主约定试招。");
        var teacher = sim.person(master.ledgerPersonId()).orElse(null);
        if (!available(teacher)) return refuse(player, "这位长老或宗主目前不在宗门。");
        var member = sim.playerMember(player.getStringUUID()).orElse(null);
        if (member == null || !member.inSect() || member.sectId() != teacher.sectId())
            return refuse(player, "只能向本宗长老或宗主约定试招。");
        if (member.masterId() >= 0) return refuse(player, "同境试招只在拜师前开放。");
        var realm = playerRealm(player);
        if (realm == null) return refuse(player, "无法确认你当前的小境界。");
        if (!canMatch(teacher, realm)) return refuse(player, "长老的修为低于你，无法同境试招。");
        var definition = technique == null ? null : ModCultivationRegistries.technique(player.registryAccess(), technique).orElse(null);
        if (!canDemonstrate(technique, definition)) return refuse(player, "这门功法没有可试用的招式。");
        var level = player.serverLevel();
        if (level != level.getServer().overworld()) return refuse(player, "请回到本宗驻地约定试招。");
        var court = sim.sect(teacher.sectId()).map(sect -> SectTournamentCourt.resolve(level, sect)).orElse(null);
        if (court == null) return refuse(player, "本宗比试院尚未建成。");
        if (SectTournamentBouts.fighting(player) || SectTournamentBouts.occupied(court.sect()))
            return refuse(player, "宗门大比正在进行，请等本场结束后再试招。");
        var trial = new MentorTrial(player, court, master, teacher, technique, definition, realm);
        TRIALS.put(player.getUUID(), trial);
        var entrance = court.entrance();
        trial.change(Phase.TRAVEL, Vec3.atBottomCenterOf(entrance), 0, RULES.travel());
        if (!court.onRing(player)) {
            player.sendSystemMessage(Component.literal("请到比试院入口（" + entrance.getX() + "，"
                    + entrance.getY() + "，" + entrance.getZ() + "）。登台后，" + teacher.name() + "的化身会自动演示。按 Esc 可取消。"));
        }
        return true;
    }

    private static boolean available(PersonView teacher) {
        return teacher != null && teacher.alive() && teacher.status().equals("at_sect")
                && (teacher.rank().equals("elder") || teacher.rank().equals("sect_master"));
    }

    private static RealmKey playerRealm(ServerPlayer player) {
        var profile = CultivationService.getProfile(player);
        try {
            return StatsRules.bundled().playerKey(profile.realmId().toString(), profile.stageId().toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static boolean canMatch(PersonView teacher, RealmKey realm) {
        var rules = StatsRules.bundled();
        var teacherRealm = rules.realmKey(teacher.realmId(), teacher.stage());
        int order = Integer.compare(rules.definition(teacherRealm).order(), rules.definition(realm).order());
        return order > 0 || order == 0 && teacherRealm.stage() >= realm.stage();
    }

    private boolean validate(WorldSim sim) {
        if (sim == null || player.isRemoved() || !player.isAlive() || player.isSpectator() || player.level() != court.level())
            return finish("本次试招已结束。");
        if (SectTournamentBouts.fighting(player) || SectTournamentBouts.occupied(court.sect()))
            return finish("宗门大比已经开始，本次试招已取消。");
        if (phase != Phase.TRAVEL && !court.onRing(player)) return finish("你已离开擂台，试招结束。");
        var member = sim.playerMember(player.getStringUUID()).orElse(null);
        if (member == null || member.sectId() != court.sect() || member.masterId() >= 0)
            return finish("你已离宗或拜师，本次试招已取消。");
        var teacher = sim.person(person).orElse(null);
        if (!available(teacher) || teacher.sectId() != court.sect()) return finish("长老已离开本宗，试招结束。");
        if (!realm.equals(playerRealm(player)) || !canMatch(teacher, realm))
            return finish("当前修为已不符合约定，请重新约定试招。");
        if (!definition.equals(ModCultivationRegistries.technique(player.registryAccess(), technique).orElse(null)))
            return finish("功法内容发生变化，请重新约定试招。");
        return true;
    }

    private void tick(WorldSim sim) {
        long now = court.level().getGameTime();
        if (phase == Phase.TRAVEL && !court.onRing(player) && now < deadline && now % RULES.guideInterval() != 0) return;
        if (!validate(sim)) return;
        if (phase == Phase.TRAVEL) {
            if (now >= deadline) {
                finish("试招约定已过期，可再次找长老约定。");
            } else if (court.onRing(player)) {
                if (!court.ready() || !court.equals(sim.sect(court.sect()).map(s -> SectTournamentCourt.resolve(court.level(), s)).orElse(null))) {
                    finish("擂台已变动或落脚处被阻挡，无法试招。");
                    return;
                }
                Vec3 a = Vec3.atBottomCenterOf(court.first()), b = Vec3.atBottomCenterOf(court.second());
                Vec3 origin = player.distanceToSqr(a) > player.distanceToSqr(b) ? a : b;
                player.lookAt(EntityAnchorArgument.Anchor.EYES, origin.add(0, player.getEyeHeight() / 2, 0));
                cast(Phase.DEMONSTRATE, origin, CombatAim.yaw(player.position().subtract(origin), 0));
            } else {
                var here = player.blockPosition();
                var at = court.entrance();
                int dx = at.getX() - here.getX(), dz = at.getZ() - here.getZ();
                String route = (dx == 0 ? "" : (dx > 0 ? "向东" : "向西") + Math.abs(dx) + " 格 ")
                        + (dz == 0 ? "" : (dz > 0 ? "向南" : "向北") + Math.abs(dz) + " 格 ");
                player.displayClientMessage(Component.literal("比试院入口：" + route + "高度 " + at.getY() + "，登台开始试招"), true);
            }
            return;
        }
        if (phase == Phase.READY && now < deadline && (deadline - now) % RULES.guideInterval() == 0) {
            player.displayClientMessage(Component.literal("按 ").append(Component.keybind("key.yuanxian.art_primary"))
                    .append(" 试用《").append(Component.translatable(definition.translationKey())).append("》，按 Esc 退出"), true);
        }
        if (action != null && !action.advance(now)) return;
        if (now < deadline) return;
        switch (phase) {
            case DEMONSTRATE -> {
                action = null;
                change(Phase.READY, player.position(), player.getYRot(), RULES.ready());
            }
            case READY -> finish("试招已超时。");
            case PRACTICE -> finish("试招结束。");
            default -> { }
        }
    }

    private void practice() {
        if (phase != Phase.READY || !validate(WorldSimRuntime.sim().orElse(null))) return;
        if (court.level().getGameTime() >= deadline) {
            finish("试招已超时。");
            return;
        }
        float yaw = player.getYRot();
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        // 给第一人称留出看清剑阵落点的视线。
        Vec3 origin = player.position().add(forward.scale(RULES.distance()))
                .add(forward.z * player.getBbWidth(), 0, -forward.x * player.getBbWidth());
        cast(Phase.PRACTICE, origin, yaw);
    }

    private void cast(Phase next, Vec3 origin, float yaw) {
        action = new MentorTrialAction(technique, definition, RULES, court.level().dimension().location(), yaw);
        action.advance(court.level().getGameTime());
        change(next, origin, yaw, action.ticks());
    }

    private void change(Phase next, Vec3 origin, float yaw, int ticks) {
        phase = next;
        deadline = court.level().getGameTime() + ticks;
        PacketDistributor.sendToPlayer(player, new MentorTrialState(ticket, phase, technique, realm, name, look, colours, origin, yaw, ticks));
    }

    private static boolean refuse(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
        return false;
    }

    private static void cancel(ServerPlayer player, String message) {
        var trial = TRIALS.get(player.getUUID());
        if (trial != null) trial.finish(message);
    }

    private boolean finish(String message) {
        TRIALS.remove(player.getUUID(), this);
        action = null;
        if (!player.isRemoved()) {
            change(Phase.END, player.position(), 0, 0);
            player.displayClientMessage(Component.literal(message), true);
        }
        return false;
    }
}
