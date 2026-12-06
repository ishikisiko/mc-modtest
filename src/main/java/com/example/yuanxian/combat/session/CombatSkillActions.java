package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.definition.WeaponDefinition;
import com.example.yuanxian.combat.network.CombatSkillStatePayload;
import com.example.yuanxian.combat.network.CombatSkillStatePayload.Phase;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatFeedbackService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import net.minecraft.resources.ResourceLocation;
import com.example.yuanxian.combat.runtime.CombatCaster;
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

/** Charge/wave metadata. Only CombatSessionManager calls this; no second action authority. */
public final class CombatSkillActions {
    private static final Logger LOGGER = LoggerFactory.getLogger(CombatSkillActions.class);
    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private CombatSkillActions() {}
    public record Choice(ResourceLocation technique, int grade, CombatSkillDefinition skill, int baseCost) {}
    private record Entry(CombatSkillSession state, ItemStack held, int slot, ResourceLocation dimension) {}

    static boolean has(LivingEntity player) { return ENTRIES.containsKey(player.getUUID()); }
    static Object masteryContact(LivingEntity player) {
        Entry entry = ENTRIES.get(player.getUUID());
        return entry == null || entry.state().charging() ? null : entry.state();
    }

    static boolean charging(LivingEntity player) {
        Entry e = ENTRIES.get(player.getUUID()); return e != null && e.state().charging();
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
        if(e==null || !e.state().technique().equals(choice.technique()))
            return new Presentation(0,0,-1,com.example.yuanxian.cultivation.growth.TechniqueGrowth.cost(choice.baseCost(),
                    com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth.of(player, choice.technique()).costMultiplier()));
        var state=e.state();long now=CombatCaster.level(player).getGameTime();
        if(state.charging())return new Presentation(0,0,
                (int)Math.clamp((now-state.chargeStartTick())*100/state.skill().chargeTicks(),0,100),state.costAt(now));
        int total=state.skill().releaseDelay(state.chargeLevel())+state.skill().travelTicks(state.chargeLevel())+state.skill().recoveryTicks();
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
        CombatSkillSession state = new CombatSkillSession(c.skill(), c.technique(), c.baseCost(), now, session.nextRevision(),
                com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth.of(player, c.technique()));
        ENTRIES.put(player.getUUID(), new Entry(state, player.getMainHandItem(), CombatCaster.slot(player),
                player.level().dimension().location()));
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
        if (e != null && e.state().charging() && e.state().full(CombatCaster.level(player).getGameTime())) {
            CombatSessionManager.handleReleaseIntent(player);
        }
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
        state.release(now, player.position().add(0, state.skill().launchHeight(), 0), player.getLookAngle(),
                cost, FateService.effect(player, "skill_refund_fraction"));
        if(player instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc,state.technique(),now+state.skill().releaseDelay(state.chargeLevel())
                    +state.skill().travelTicks(state.chargeLevel())+state.skill().recoveryTicks());
        CombatSession.StartEvent start = session.startExternal(com.example.yuanxian.combat.runtime.CombatDisciplines.scale(
                        state.skill().releaseMove(CombatStyles.bundled(), state.chargeLevel()),
                        com.example.yuanxian.combat.runtime.CombatDisciplines.consume(player, "sword") * state.growthDamageMultiplier(), 0), now,
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()),
                e.dimension(), player.getYRot(), cost > 0, new CombatSession.HeartContact(state.technique(), cost));
        // Metadata precedes START so the client can use skill timing for the ordinary release clip.
        send(player, state, Phase.RELEASED, state.origin(), state.direction());
        LOGGER.info("SWORD_QI player={} t={} result=released skill={} revision={} charge={} cost={}",
                CombatCaster.name(player), now, state.skill().id(), state.revision(), state.chargeLevel(), cost);
        return Optional.of(start);
    }
    static void resolve(LivingEntity player, CombatSession session) {
        Entry e = ENTRIES.get(player.getUUID());
        if (e == null) return;
        CombatSkillSession state = e.state();
        long now = CombatCaster.level(player).getGameTime();
        if (!state.waveActive(now)) return;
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
            CombatDamageService.DamageResult damage = extra
                    ? CombatDamageService.applyMasteryVariant(player, contact.target(), extraMove, session, 1, null, 0)
                    : CombatDamageService.apply(player, contact.target(), move, session);
            // Enchantment retaliation/death can synchronously interrupt the owner inside hurt().
            if (ENTRIES.get(player.getUUID()) != e || !session.hasActiveAction()) return;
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
        send(player, state, Phase.STOPPED, state.charging() ? player.position() : state.position(),
                state.charging() ? player.getLookAngle() : state.direction());
        LOGGER.info("SWORD_QI player={} t={} result=cancelled reason={} revision={}",
                CombatCaster.name(player), CombatCaster.level(player).getGameTime(), reason, state.revision());
    }
    static void remove(UUID id) { ENTRIES.remove(id); }
    static void clear() { ENTRIES.clear(); }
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
