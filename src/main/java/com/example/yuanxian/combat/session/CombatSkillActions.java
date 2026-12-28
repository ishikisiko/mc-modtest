package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtCooldowns;
import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.definition.WeaponDefinition;
import com.example.yuanxian.combat.network.CombatSkillStatePayload;
import com.example.yuanxian.combat.network.CombatSkillStatePayload.Phase;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatFeedbackService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.cultivation.fate.FateActors;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import net.minecraft.resources.ResourceLocation;
import com.example.yuanxian.combat.runtime.CombatCaster;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** 人物只持有蓄力和挥剑动作。已付费的剑气沿原出射方向独立飞行。 */
public final class CombatSkillActions {
    private static final Logger LOGGER = LoggerFactory.getLogger(CombatSkillActions.class);
    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();
    private static final ArtCooldowns COOLDOWNS = new ArtCooldowns();
    private CombatSkillActions() {}
    public record Choice(ResourceLocation technique, int grade, CombatSkillDefinition skill, int baseCost) {}
    private record Entry(CombatSkillSession state, ItemStack held, int slot, ResourceLocation dimension,
                         net.minecraft.world.entity.Entity airTarget, boolean airSneak) {}
    private record Flight(CombatSkillSession state, CombatSession hits, CombatDamageService.WaveWeapon weapon) {}

    public static boolean has(LivingEntity player) { return ENTRIES.containsKey(player.getUUID()); }

    public static Object castIdentity(LivingEntity player) {
        var entry = ENTRIES.get(player.getUUID());
        return entry == null ? null : entry.state();
    }

    static boolean charging(LivingEntity player) {
        Entry e = ENTRIES.get(player.getUUID()); return e != null && e.state().charging();
    }

    static int chargeTicks(LivingEntity actor) {
        Entry e = ENTRIES.get(actor.getUUID());
        return e != null && e.state().charging() ? e.state().skill().chargeTicks() : 0;
    }

    static CombatSkillSession charge(LivingEntity actor) {
        Entry e = ENTRIES.get(actor.getUUID());
        return e != null && e.state().charging() ? e.state() : null;
    }
    static Optional<Choice> choose(Collection<ResourceLocation> learned,
            Function<ResourceLocation, Optional<TechniqueDefinition>> lookup,
            Function<ResourceLocation, Optional<String>> schoolFamily,
            Optional<String> heldFamily, CombatStyles styles) {
        if (heldFamily.isEmpty()) return Optional.empty();
        List<Choice> choices = new ArrayList<>();
        for (ResourceLocation id : learned) {
            Optional<TechniqueDefinition> technique = lookup.apply(id);
            if (technique.isEmpty() || technique.get().category() != TechniqueCategory.ACTIVE) continue;
            Optional<TechniqueEffects.Active> active = technique.get().effects().flatMap(TechniqueEffects::active);
            if (active.isEmpty()) continue;
            Optional<CombatSkillDefinition> skill = styles.skill(active.get().skill());
            if (skill.isEmpty() || !technique.get().school().equals(Optional.of(skill.get().school()))
                    || !heldFamily.equals(schoolFamily.apply(skill.get().school()))) continue;
            choices.add(new Choice(id, technique.get().grade(), skill.get(), active.get().qiCost()));
        }
        return choices.stream().sorted(Comparator.comparingInt(Choice::grade).reversed()
                .thenComparing(c -> c.technique().toString())).findFirst();
    }
    public static Optional<Choice> choice(LivingEntity player) {
        CombatStyles styles = CombatStyles.bundled();
        return choose(CombatCaster.profile(player).learnedTechniques().keySet(),
                id -> ModCultivationRegistries.technique(player.registryAccess(), id),
                id -> ModCultivationRegistries.school(player.registryAccess(), id).flatMap(s -> s.weaponFamily()),
                styles.weapon(player.getMainHandItem()).flatMap(WeaponDefinition::family), styles);
    }
    public static Optional<Choice> choice(LivingEntity player,ResourceLocation id) {
        if(!CombatCaster.profile(player).learnedTechniques().containsKey(id))return Optional.empty();
        if(player instanceof com.example.yuanxian.entity.npc.NpcEntity
                && !ModCultivationRegistries.technique(player.registryAccess(),id).filter(t->CombatCaster.eligible(player,t)).isPresent())return Optional.empty();
        var styles=CombatStyles.bundled();
        return choose(List.of(id),key->ModCultivationRegistries.technique(player.registryAccess(),key),
                school->ModCultivationRegistries.school(player.registryAccess(),school).flatMap(s->s.weaponFamily()),
                styles.weapon(player.getMainHandItem()).flatMap(WeaponDefinition::family),styles);
    }
    public record Presentation(int remaining,int total,int charge,long cost) {}
    public static Presentation presentation(LivingEntity player,Choice choice) {
        Entry e=ENTRIES.get(player.getUUID());
        long now = CombatCaster.level(player).getGameTime();
        if (e == null || !e.state().technique().equals(choice.technique())) {
            String id = choice.technique().toString();
            return new Presentation(COOLDOWNS.remaining(player.getUUID(), id, now), COOLDOWNS.duration(player.getUUID(), id),
                    -1,com.example.yuanxian.cultivation.growth.TechniqueGrowth.cost(choice.baseCost(),
                    com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth.of(player, choice.technique()).costMultiplier()));
        }
        var state=e.state();
        if(state.charging())return new Presentation(0,0,
                (int)Math.clamp((now-state.chargeStartTick())*100/state.skill().chargeTicks(),0,100),state.costAt(now));
        int total=state.skill().cooldownTicks(state.chargeLevel());
        int remaining=(int)Math.clamp(state.releaseTick()+total-now,0,total);
        return new Presentation(remaining,total,-1,state.costAt(now));
    }
    static boolean start(LivingEntity player, CombatSession session) {
        return start(player,session,choice(player));
    }
    static boolean start(LivingEntity player,CombatSession session,Optional<Choice> choice) {
        if (choice.isEmpty()) return reject(player, "NO_TECHNIQUE");
        Choice c = choice.get();
        long now = CombatCaster.level(player).getGameTime();
        if (!COOLDOWNS.ready(player.getUUID(), c.technique().toString(), now)) return reject(player, "COOLDOWN");
        CombatSkillSession state = new CombatSkillSession(c.skill(), c.technique(), c.baseCost(), now, session.nextRevision(),
                com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth.of(player, c.technique()));
        boolean air = AirMovement.airborne(player);
        ENTRIES.put(player.getUUID(), new Entry(state, player.getMainHandItem(), CombatCaster.slot(player),
                player.level().dimension().location(), air ? CombatTargetLock.airTarget(player, state.skill().range(255)) : null,
                air && AirMovement.sneaking(player)));
        player.setSprinting(false);
        CombatSessionManager.setCommitment(player, c.skill().movementMultiplier() - 1);
        send(player, state, Phase.CHARGING, player.position().add(0, c.skill().launchHeight(), 0), player.getLookAngle());
        LOGGER.info("SWORD_QI player={} t={} result=charging skill={} revision={}",
                CombatCaster.name(player), now, c.skill().id(), state.revision());
        return true;
    }
    static boolean valid(LivingEntity player) {
        Entry e = ENTRIES.get(player.getUUID());
        return e == null || (e.held() == player.getMainHandItem() && e.slot() == CombatCaster.slot(player)
                && e.dimension().equals(player.level().dimension().location())
                && choice(player,e.state().technique()).isPresent());
    }
    static void tickCharge(LivingEntity player) {
        Entry e = ENTRIES.get(player.getUUID());
        if (e == null || !e.state().charging()) return;
        player.setSprinting(false);
        if (e.state().releasePending() || e.state().full(CombatCaster.level(player).getGameTime()))
            CombatSessionManager.handleReleaseIntent(player);
    }
    static Optional<CombatSession.StartEvent> release(LivingEntity player, CombatSession session) {
        Entry e = ENTRIES.get(player.getUUID());
        if (e == null || !e.state().charging()) return Optional.empty();
        CombatSkillSession state = e.state();
        long now = CombatCaster.level(player).getGameTime();
        long cost = com.example.yuanxian.equipment.traits.InnateGearCombat.artCost(player, state.costAt(now));
        if (!CombatCaster.spend(player, cost)) {
            send(player, state, Phase.REJECTED, player.position(), player.getLookAngle());
            stop(player, "POWER");
            session.discardPendingAction();
            reject(player, "POWER");
            CombatSessionManager.clearCommitment(player);
            return Optional.empty();
        }
        var origin = player.position().add(0, state.skill().launchHeight(), 0);
        Vec3 direction = player.getLookAngle();
        if (CombatTargetLock.visible(player, e.airTarget(), state.skill().range(state.levelAt(now)))) {
            Vec3 toward = CombatTargetLock.point(e.airTarget()).subtract(origin);
            if (toward.lengthSqr() > 1e-8) direction = toward.normalize();
        }
        state.release(now, origin, direction,
                cost, FateService.effect(player, "skill_refund_fraction"));
        int cooldown = state.skill().cooldownTicks(state.chargeLevel());
        COOLDOWNS.start(player.getUUID(), state.technique().toString(), now, cooldown);
        if(player instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc,state.technique(),now+cooldown);
        CombatSession.StartEvent start = session.startExternal(com.example.yuanxian.combat.runtime.CombatDisciplines.scale(
                        state.skill().releaseMove(CombatStyles.bundled(), state.chargeLevel()),
                        com.example.yuanxian.combat.runtime.CombatDisciplines.consume(player, "sword") * state.growthDamageMultiplier(), 0), now,
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()),
                e.dimension(), player.getYRot(), cost > 0, new CombatSession.HeartContact(state.technique(), cost));
        session.heartContact().recordAirSneak(e.airSneak() || AirMovement.airborne(player) && AirMovement.sneaking(player));
        if (state.braced()) session.heartContact().brace();
        if (state.usedDodge()) session.heartContact().dodge();
        FLIGHTS.put(player.getUUID(), new Flight(state, session.waveLedger(), CombatDamageService.WaveWeapon.capture(player)));
        // Metadata precedes START so the client can use skill timing for the ordinary release clip.
        send(player, state, Phase.RELEASED, state.origin(), state.direction());
        LOGGER.info("SWORD_QI player={} t={} result=released skill={} revision={} charge={} cost={}",
                CombatCaster.name(player), now, state.skill().id(), state.revision(), state.chargeLevel(), cost);
        return Optional.of(start);
    }
    static void tickWaves(MinecraftServer server) {
        COOLDOWNS.prune(server.overworld().getGameTime());
        for (var id : List.copyOf(FLIGHTS.keySet())) {
            var flight = FLIGHTS.get(id);
            if (flight == null) continue;
            var player = FateActors.find(server, id);
            if (player == null || !CombatCaster.active(player)
                    || !flight.hits().worldId().equals(player.level().dimension().location())) {
                if (player == null) FLIGHTS.remove(id);
                else cancelFlight(player);
                continue;
            }
            if (!flight.state().waveActive(player.level().getGameTime())) continue;
            TechniqueGrowthRuntime.withCombatAction(flight.state(), () -> resolve(player, flight));
            if (flight.state().waveStopped()) FLIGHTS.remove(id, flight);
        }
    }

    private static void resolve(LivingEntity player, Flight flight) {
        CombatSkillSession state = flight.state();
        CombatSession session = flight.hits();
        long now = CombatCaster.level(player).getGameTime();
        Vec3 extents = CombatWaveResolver.extents(state.direction(), session.facingYaw(),
                state.skill().halfWidth() * state.scale(), state.skill().halfHeight() * state.scale());
        CombatWaveResolver.Resolution result = CombatWaveResolver.resolve(player, session, state.position(),
                state.nextPosition(), extents, state.skill().maximumTargets());
        var move = session.currentMove();
        List<CombatHitResolver.TargetContact> successful = new ArrayList<>();
        var variant = com.example.yuanxian.cultivation.growth.TechniqueVariantData.route(state.technique())
                .filter(r -> state.masteryStage() == 4 && r.form().equals("projectile") && !r.family().equals("fist"))
                .map(com.example.yuanxian.cultivation.growth.TechniqueVariantData::rule).orElse(null);
        for (CombatWaveResolver.Contact contact : result.contacts()) {
            boolean extra = variant != null && session.attemptedTargetCount() >= state.skill().maximumTargets() - 1;
            if (!session.markAttempted(CombatTargets.hitId(contact.target()))) continue;
            var extraMove = extra ? com.example.yuanxian.combat.runtime.CombatDisciplines.scale(
                    state.skill().releaseMove(CombatStyles.bundled(), state.chargeLevel()),
                    variant.get("damage") * state.growthDamageMultiplier(), 0) : null;
            var damage = CombatDamageService.applyWave(player, contact.target(), extra ? extraMove : move,
                    session, flight.weapon(), extra);
            // Enchantment retaliation/death can synchronously interrupt the owner inside hurt().
            if (FLIGHTS.get(player.getUUID()) != flight || !player.isAlive()) return;
            if (damage.successful()) {
                if (extra) continue;
                if (damage.actualDamage() > 0 && state.claimMastery()) com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.hit(player, state.technique());
                long refund = state.claimHitRefund();
                if (refund > 0) {
                    long beforeRefund = CombatCaster.power(player);
                    boolean refunded = CombatCaster.recover(player, refund);
                    LOGGER.info("SWORD_QI player={} t={} result=hit_refund skill={} revision={} paid={} refund={} recovered={} success={}",
                            CombatCaster.name(player), now, state.skill().id(), state.revision(),
                            state.paidPower(), refund, Math.max(0, CombatCaster.power(player) - beforeRefund),
                            refunded);
                }
                successful.add(new CombatHitResolver.TargetContact(contact.target(),
                        state.origin().distanceToSqr(contact.position()), contact.position()));
                LOGGER.info("SWORD_QI player={} t={} result=hit revision={} target={} damage={}",
                        CombatCaster.name(player), now, state.revision(), contact.target().getId(), damage.actualDamage());
            }
        }
        CombatFeedbackService.hit(player, move, session.revision(), successful);
        state.advance(result.position(), result.blocked());
        send(player, state, Phase.WAVE, result.position(), state.direction());
        if (state.waveStopped()) {
            LOGGER.info("SWORD_QI player={} t={} result=wave_stop revision={} reason={} x={} y={} z={}",
                    CombatCaster.name(player), now, state.revision(), result.blocked() ? "WALL" : "RANGE",
                    result.position().x, result.position().y, result.position().z);
        }
    }
    static void stop(LivingEntity player, String reason) {
        Entry e = ENTRIES.remove(player.getUUID());
        if (e == null) return;
        CombatSkillSession state = e.state();
        if (!state.charging()) {
            LOGGER.info("SWORD_QI player={} t={} result=swing_end reason={} revision={}",
                    CombatCaster.name(player), player.level().getGameTime(), reason, state.revision());
            return;
        }
        send(player, state, Phase.STOPPED, player.position(), player.getLookAngle());
        LOGGER.info("SWORD_QI player={} t={} result=cancelled reason={} revision={}",
                CombatCaster.name(player), CombatCaster.level(player).getGameTime(), reason, state.revision());
    }
    static void cancelFlight(LivingEntity player) {
        var flight = FLIGHTS.remove(player.getUUID());
        if (flight == null) return;
        var state = flight.state();
        send(player, state, Phase.STOPPED, state.position(), state.direction());
    }
    static void remove(UUID id) { ENTRIES.remove(id); FLIGHTS.remove(id); }
    static void clear() { ENTRIES.clear(); FLIGHTS.clear(); COOLDOWNS.clear(); }
    static boolean reject(LivingEntity player, String reason) {
        LOGGER.info("SWORD_QI player={} t={} result=rejected reason={}",
                CombatCaster.name(player), CombatCaster.level(player).getGameTime(), reason);
        return false;
    }
    private static void send(LivingEntity player, CombatSkillSession state, Phase phase, Vec3 origin, Vec3 direction) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new CombatSkillStatePayload(player.getId(),
                state.skill().id(), state.revision(), CombatCaster.level(player).getGameTime(), phase, origin, direction,
                state.levelAt(CombatCaster.level(player).getGameTime()), state.masteryStage(), state.refinementSteps()));
    }
}
