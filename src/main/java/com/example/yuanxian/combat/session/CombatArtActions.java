package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.*;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.elemental.*;
import com.example.yuanxian.combat.definition.*;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.combat.runtime.*;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueTraits;
import com.example.yuanxian.cultivation.technique.TechniqueRequirementEvaluator;
import com.example.yuanxian.forging.ForgedEquipment;
import com.example.yuanxian.stats.DamageType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.example.yuanxian.combat.runtime.CombatCaster;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import com.example.yuanxian.legacy.LegacyRuntime;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;

/** Metadata subordinate to CombatSessionManager. Never ticks/moves an independent attack session. */
public final class CombatArtActions {
    private static final Logger LOG = LoggerFactory.getLogger(CombatArtActions.class);
    private static final Map<UUID,Entry> ENTRIES = new HashMap<>();
    private static final ArtCooldowns COOLDOWNS = new ArtCooldowns();
    private static final Map<UUID,Long> LAST_REQUEST = new HashMap<>();
    private static final ResourceLocation PIERCING_SWORD = ResourceLocation.parse("yuanxian:gengjin_jianjue");
    private static final ResourceLocation SWORD_ARRAY = ResourceLocation.parse("yuanxian:tiangang_jiandian");
    private static final ResourceLocation SWORD_JUDGMENT = ResourceLocation.parse("yuanxian:taibai_jianjing");
    private CombatArtActions() {}
    private static final class Entry {
        final ArtDefinition art;
        final ItemStack held;
        final int slot;
        final ResourceLocation dimension;
        final CombatSession session;
        final CombatSession.HeartContact heartContact;
        final boolean paidArt;
        final boolean sneakingAtStart;
        final boolean airborne;
        final TechniqueCombatGrowth growth;
        boolean variantUsed;
        Entity terminalVictim, terminalTip;
        Vec3 terminalPoint;
        int phase;
        boolean counter;
        boolean masteryAwarded;
        boolean spearForceSpent;
        double disciplineMultiplier = 1;
        net.minecraft.world.damagesource.DamageSource guardedSource;
        long guardedTick;
        net.minecraft.world.entity.Entity lockTarget;
        Vec3 lockAnchor;
        Vec3 releaseAim;
        Vec3 phaseAim;
        Entity releaseTarget;
        float releaseYaw, releasePitch;
        int nextStrike;
        ElementalActions.Cast elementalCast;
        ElementalTravel travel;
        ElementalCombos.Step hand;
        boolean handBuffered;
        FinisherStep handStep = FinisherStep.NONE;
        FinisherStep nextHandStep = FinisherStep.NONE;
        GoldenCoreActions.Cast goldenCast;
        EarlyRealmActions.Cast earlyCast;
        AscendantArts.Cast ascendantCast;
        RealmArtCast realmCast;
        MentorshipSwordFields.Aim swordAim;
        Entry(LivingEntity player,ArtDefinition art,CombatSession session,long spiritSpent) {
            this(player, art, session, spiritSpent, null);
        }
        Entry(LivingEntity player, ArtDefinition art, CombatSession session, long spiritSpent, ElementalCombos.Step hand) {
            this.hand = hand;
            this.heartContact = hand == null ? new CombatSession.HeartContact(art.id(), spiritSpent)
                    : CombatSession.HeartContact.hand(PoiseRules.get().hand(art.id(), hand.poiseStep()));
            this.art=art;this.held=player.getMainHandItem();this.slot=CombatCaster.slot(player);
            this.dimension=player.level().dimension().location();this.session=session;
            this.paidArt=spiritSpent>0;
            this.sneakingAtStart=AirMovement.sneaking(player);
            this.airborne=AirMovement.airborne(player);
            heartContact.recordAirSneak(airborne && sneakingAtStart);
            this.growth=TechniqueCombatGrowth.of(player, art.id());
        }
    }
    private static long clock(LivingEntity player) { return CombatCaster.level(player).getServer().overworld().getGameTime(); }
    public static boolean has(LivingEntity player) { return ENTRIES.containsKey(player.getUUID()); }
    public static Object castIdentity(LivingEntity player) {
        var entry = ENTRIES.get(player.getUUID());
        return entry == null || entry.hand != null ? null : entry.heartContact;
    }
    public static boolean airborne(LivingEntity player) {
        var entry = ENTRIES.get(player.getUUID());
        return entry != null && entry.airborne;
    }

    static void resumeAfterDodge(LivingEntity actor) {
        Entry e = ENTRIES.get(actor.getUUID());
        if (e != null && e.realmCast != null) e.realmCast.resumeAfterDodge();
        if (e != null && e.elementalCast != null) e.elementalCast.resume(actor);
    }

    public static boolean traveling(LivingEntity actor) {
        Entry e = ENTRIES.get(actor.getUUID());
        return e != null && (e.travel != null && e.travel.moving() || e.realmCast != null && e.realmCast.moving());
    }

    static boolean striking(LivingEntity actor, int frame) {
        Entry e = ENTRIES.get(actor.getUUID());
        if (e == null) return false;
        if (e.realmCast != null) return e.realmCast.spec.strikes().stream().anyMatch(s -> s.tick() == frame);
        if (e.art.lock().isPresent()) return e.art.lock().get().strikeDue(frame, e.nextStrike);
        if (e.elementalCast != null) {
            var spell = e.elementalCast.spell;
            return frame >= spell.windup() && frame <= spell.lastStrike() && (frame - spell.windup()) % spell.interval() == 0;
        }
        return e.session.currentMove().isActiveTick(frame);
    }

    static boolean hasFollowup(LivingEntity actor, int frame) {
        Entry e = ENTRIES.get(actor.getUUID());
        if (e == null) return false;
        if (e.realmCast != null) return e.realmCast.pending(frame);
        if (e.elementalCast != null && e.elementalCast.flying()) return true;
        return e.phase + 1 < e.art.phases().size() || frame <= e.session.currentMove().activeEndTick();
    }
    public static boolean elemental(LivingEntity player) {
        Entry e=ENTRIES.get(player.getUUID());return e!=null && e.art.elementType().isPresent();
    }
    public static boolean unrestricted(LivingEntity player) {
        Entry e=ENTRIES.get(player.getUUID());return e!=null && (e.art.elementType().isPresent()||e.art.family().equals("legacy"));
    }
    public static boolean locked(LivingEntity player) {
        Entry e=ENTRIES.get(player.getUUID());return e!=null && e.art.lock().isPresent();
    }
    private static boolean selectedHand(LivingEntity actor, ArtDefinition art) {
        return actor instanceof ServerPlayer player && ElementalCombos.canHold(player.getMainHandItem())
                && ElementalCombos.selected(CombatCaster.profile(player), CombatService.getPreference(player).handArt())
                        .filter(art.id()::equals).isPresent();
    }

    /** Buffer at most one more actual left click. A forged key slot can never enter this path. */
    static boolean bufferHand(ServerPlayer player, FinisherStep step) {
        var e = ENTRIES.get(player.getUUID());
        if (e == null || e.hand == null || e.handBuffered || !e.session.hasActiveAction()) return false;
        if (e.session.actionEndTick() - player.serverLevel().getGameTime() > ElementalCombos.bufferTicks()
                || !valid(player)) return false;
        e.handBuffered = true;
        e.nextHandStep = step;
        return true;
    }

    static Optional<CombatSession.StartEvent> startHand(LivingEntity player, CombatSession session, ArtDefinition art,
                                                               FinisherStep direction) {
        if (!selectedHand(player,art) || !authorized(player,art) || !CombatCaster.inventoryFree(player)
                || CombatReactionService.isStaggered(player) || CombatDodgeService.isDodging(player)) return Optional.empty();
        int number = session.handStep(art.id(),player.getMainHandItem(),CombatCaster.slot(player),clock(player));
        var tier = BasicCombat.tier(player);
        var step = ElementalCombos.step(art.id(), player.getMainHandItem(), number, tier)
                .or(() -> ElementalCombos.step(art.id(), player.getMainHandItem(), 1, tier)).orElseThrow();
        var e = new Entry(player,art,session,0,step);
        e.handStep = direction;
        e.releaseAim = player.getLookAngle();
        e.phaseAim = e.releaseAim;
        e.elementalCast = ElementalActions.beginHand(player,session,step,e.growth);
        e.lockAnchor = e.elementalCast.anchor;
        ENTRIES.put(player.getUUID(),e);
        LOG.debug("ELEMENTAL player={} result=hand art={} step={}",CombatCaster.name(player),art.id(),number);
        return Optional.of(beginPhase(player,e));
    }
    public static boolean intentDue(LivingEntity player,int slot) {
        if (!ArtMath.validSlot(slot)) return false;
        long now=clock(player);
        Long last=LAST_REQUEST.put(player.getUUID(),now);
        return last==null || now-last>=2;
    }
    static Optional<CombatSession.StartEvent> start(LivingEntity player,CombatSession session,int slot) {
        Optional<String> family=CombatStyles.bundled().weapon(player.getMainHandItem()).flatMap(WeaponDefinition::family);
        Optional<ArtDefinition> found=family.flatMap(f -> ArtDefinition.forSlot(f,slot));
        if (found.isEmpty()) return Optional.empty();
        return start(player,session,found.get());
    }
    static Optional<CombatSession.StartEvent> start(LivingEntity player,CombatSession session,ArtDefinition art) {
        if (!authorized(player,art)) {
            refuse(player,"unlearned",Component.translatable(art.translationKey()));return Optional.empty();
        }
        if (!CombatCaster.inventoryFree(player)) return Optional.empty();
        if (!footingAllows(player, art)) {
            refuse(player,"ground",Component.empty());return Optional.empty();
        }
        var legacyPlan=art.family().equals("legacy") && player instanceof ServerPlayer user ?LegacyRuntime.prepare(user,art.id()):Optional.<LegacyRuntime.Plan>empty();
        if(art.family().equals("legacy") && legacyPlan.isEmpty())return Optional.empty();
        int remaining=cooldownRemaining(player,art);
        if (remaining>0) {
            sendCooldown(player,art,remaining);
            refuse(player,"cooldown",Component.literal(String.format(java.util.Locale.ROOT,"%.1f",remaining/20.0)));
            return Optional.empty();
        }
        net.minecraft.world.entity.Entity target=null;
        if(art.lock().isPresent()) {
            target=LockedSwordTargets.acquire(player,session,art.lock().get(),
                    TechniqueCombatGrowth.of(player, art.id()).reach(art.lock().get().range())).orElse(null);
            if(target==null) {refuse(player,"no_target",Component.empty());return Optional.empty();}
        }
        var sword = MentorshipSwordArt.find(art.id()).orElse(null);
        var swordAim = sword == null ? null : MentorshipSwordFields.prepare(player, art, sword);
        if (sword != null && swordAim == null) {
            CombatCaster.message(player, Component.literal(sword.kind() == MentorshipSwordArt.Kind.SANCTUARY
                    ? "请瞄准施法范围内的地面。" : "前方没有可布阵的地面。"), true);
            return Optional.empty();
        }
        var goldenAim = art.goldenCore().isPresent() ? GoldenCoreActions.prepare(player, session, art) : null;
        var earlyAim = art.earlyRealm().isPresent() ? EarlyRealmActions.prepare(player, session, art) : null;
        var ascendantAim = art.ascendant().isPresent() ? AscendantArts.prepare(player, session, art) : null;
        if ((art.goldenCore().isPresent() && goldenAim == null) || (art.earlyRealm().isPresent() && earlyAim == null)
                || (art.ascendant().isPresent() && ascendantAim == null)) {
            refuse(player, "no_target", Component.empty());
            return Optional.empty();
        }
        if (CombatTargetLock.hasSelection(player) && art.elemental().isPresent()
                && CombatTargetingRules.phase(art.id(), 0).has(CombatTargetingRules.Mode.LOCK)
                && CombatTargetLock.preferred(player, session,
                        TechniqueCombatGrowth.of(player, art.id()).reach(art.elemental().orElseThrow().range())) == null) {
            refuse(player, "no_target", Component.empty());
            return Optional.empty();
        }
        ElementalTravel travel = null;
        if (art.elemental().filter(ElementalSpell::utility).isPresent()) {
            travel = ElementalTravel.prepare(player,art,TechniqueCombatGrowth.of(player,art.id()));
            if (travel == null) return Optional.empty();
        }
        long cost=cost(player,art);
        boolean fullPowerAtStart = art.elementType().orElse(null) == DamageType.WOOD
                && CombatCaster.power(player) >= CombatCaster.capacity(player);
        // All validation precedes the single atomic spend. Interrupted casts are not refunded.
        if (!CombatCaster.spend(player,cost)) {
            refuse(player,"power",Component.literal(Long.toString(cost)));return Optional.empty();
        }
        if(legacyPlan.isPresent()&&!LegacyRuntime.activate((ServerPlayer) player,legacyPlan.get())) {
            if(cost>0)CombatCaster.recover(player,cost);
            return Optional.empty();
        }
        Entry e=new Entry(player,art,session,cost);ENTRIES.put(player.getUUID(),e);
        e.travel=travel;
        e.swordAim = swordAim;
        e.releaseAim = player.getLookAngle();
        e.phaseAim = e.releaseAim;
        if (sword == null && art.realmTimeline().isEmpty() && art.lock().isEmpty() && art.elemental().isEmpty()
                && !art.family().equals("legacy")) {
            double aimRange = 0;
            for (int phase = 0; phase < art.phases().size(); phase++) {
                if (e.airborne || CombatTargetingRules.phase(art.id(), phase).has(CombatTargetingRules.Mode.AIM))
                    aimRange = Math.max(aimRange, e.growth.reach(art.phases().get(phase).reach()) + 2);
            }
            if (aimRange > 0) {
                e.releaseTarget = CombatTargetLock.preferred(player, session, aimRange);
                if (e.releaseTarget == null && !CombatTargetLock.hasSelection(player)) {
                    e.releaseTarget = CombatTargetLock.candidates(player, player.getEyePosition(), e.releaseAim,
                            aimRange, e.airborne ? AirMovementRules.get().aim().halfAngle() : CombatTargetingRules.tuning(0).halfAngle())
                            .stream().filter(candidate -> CombatHitResolver.legalTarget(player, candidate, session))
                            .findFirst().orElse(null);
                }
            }
        }
        int cooldown = e.growth.cooldown(art.cooldownTicks());
        if (legacyPlan.isEmpty() || !legacyPlan.get().recast())
            COOLDOWNS.start(player.getUUID(), art.id().toString(), clock(player), cooldown);
        if (player instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc, art.id(), clock(player) + cooldown);
        if (art.realmTimeline().isPresent()) {
            e.realmCast = new RealmArtCast(player, art, session, cost > 0);
            e.lockAnchor = e.realmCast.start.origin();
        }
        if (goldenAim != null) {
            e.goldenCast = new GoldenCoreActions.Cast(player, art, goldenAim, session, cost > 0);
            e.lockAnchor = goldenAim.anchor();
        }
        if (earlyAim != null) {
            e.earlyCast = new EarlyRealmActions.Cast(player, art, session, earlyAim, cost > 0, fullPowerAtStart);
            e.lockAnchor = earlyAim.anchor();
        }
        if (ascendantAim != null) {
            e.ascendantCast = new AscendantArts.Cast(player, art, session, ascendantAim, cost > 0);
            e.lockAnchor = ascendantAim.anchor();
        }
        if(art.elemental().isPresent()) {
            var spell=art.elemental().get();
            e.elementalCast=ElementalActions.begin(player,session,spell,e.paidArt,fullPowerAtStart,e.growth);
            e.lockAnchor=e.elementalCast.anchor;
        }
        if(target!=null) {
            e.lockTarget=target;e.lockAnchor=target.position();
            if(target instanceof ServerPlayer victim) victim.displayClientMessage(
                    Component.translatable("combat.yuanxian.art.threat",Component.translatable(art.translationKey())),true);
            LOG.info("LOCKED_SWORD player={} t={} result=locked art={} target={} x={} y={} z={}",
                    CombatCaster.name(player),CombatCaster.level(player).getGameTime(),art.id(),target.getId(),
                    target.getX(),target.getY(),target.getZ());
        }
        CombatCaster.message(player,Component.translatable(art.translationKey()),true);
        if (player instanceof ServerPlayer user) com.example.yuanxian.cultivation.nascent.NascentTrial.observeTechnique(user);
        if (art.family().equals("fist") && art.slot()==0) e.disciplineMultiplier=CombatDisciplines.consume(player,"fist");
        LOG.info("ADVANCED_ART player={} result=start art={} cost={}",CombatCaster.name(player),art.id(),cost);
        return Optional.of(beginPhase(player,e));
    }
    private static CombatSession.StartEvent beginPhase(LivingEntity player,Entry e) {
        AttackMoveDefinition move=e.art.move(e.phase, e.growth);
        if (e.hand != null) move = e.hand.spell().move(move);
        float facing = player.getYRot();
        Vec3 direction = e.goldenCast != null ? e.goldenCast.aim.direction()
                : e.earlyCast != null ? e.earlyCast.aim.forward()
                : e.ascendantCast != null ? e.ascendantCast.aim.forward() : null;
        var targeting = CombatTargetingRules.phase(e.art.id(), e.phase);
        if (!targeting.has(CombatTargetingRules.Mode.INHERIT)
                && targeting.geometry() != CombatTargetingRules.Geometry.INHERIT) {
            e.phaseAim = e.releaseAim;
            if ((e.airborne || targeting.has(CombatTargetingRules.Mode.AIM)) && e.releaseTarget != null) {
                var phase = e.growth.phase(e.art.phases().get(e.phase));
                if (CombatTargetLock.visible(player, CombatTargets.owner(e.releaseTarget), phase.reach() + 2)) {
                    e.phaseAim = CombatTargetLock.point(e.releaseTarget)
                            .subtract(player.position().add(0, phase.height(), 0)).normalize();
                }
            }
        }
        boolean usesAim = targeting.tilted() || targeting.has(CombatTargetingRules.Mode.AIM)
                || targeting.has(CombatTargetingRules.Mode.INHERIT)
                || targeting.geometry() == CombatTargetingRules.Geometry.INHERIT;
        e.releaseYaw = usesAim || e.airborne ? CombatAim.yaw(e.phaseAim, facing) : facing;
        e.releasePitch = e.airborne ? CombatAim.pitch(e.phaseAim) : switch (targeting.geometry()) {
            case TILT, MELEE, INHERIT -> Math.clamp(CombatAim.pitch(e.phaseAim), -45, 45);
            default -> 0;
        };
        if (direction != null) facing = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        if (e.airborne && e.releaseTarget != null) facing = e.releaseYaw;
        e.terminalVictim = e.terminalTip = null;
        e.terminalPoint = null;
        var start=e.session.startExternal(move,CombatCaster.level(player).getGameTime(),
                BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()),e.dimension,facing,e.paidArt,e.heartContact);
        if (e.airborne) e.session.attackPitch(e.releasePitch);
        if (e.earlyCast != null) e.earlyCast.revision = e.session.revision();
        if (e.ascendantCast != null) e.ascendantCast.revision = e.session.revision();
        send(player,e,CombatArtStatePayload.START,e.lockAnchor==null?player.position():e.lockAnchor);
        if (e.realmCast != null) e.realmCast.begin();
        return start;
    }
    /** Recheck current registry facts and realm after reload/admin changes, not just learned IDs. */
    public static boolean authorized(LivingEntity player,ArtDefinition art) {
        var profile=CombatCaster.profile(player);
        var technique=ModCultivationRegistries.technique(player.registryAccess(),art.id());
        var family=CombatStyles.bundled().weapon(player.getMainHandItem()).flatMap(WeaponDefinition::family);
        return profile.learnedTechniques().containsKey(art.id()) && technique.isPresent()
                && technique.get().category()==TechniqueCategory.ACTIVE
                && technique.get().school().equals(Optional.of(art.school()))
                && (art.family().equals("legacy") ? player instanceof ServerPlayer user && LegacyRuntime.allowedItem(user,art.id())
                    && ModCultivationRegistries.school(player.registryAccess(),art.school()).flatMap(s->s.runtime()).equals(Optional.of(com.example.yuanxian.cultivation.data.SchoolRuntime.SPELL))
                    : art.elementType().isPresent()
                    ? ModCultivationRegistries.school(player.registryAccess(),art.school())
                        .filter(s -> s.runtime().equals(Optional.of(com.example.yuanxian.cultivation.data.SchoolRuntime.SPELL))
                            && s.elementLean().contains(ResourceLocation.parse("yuanxian:"+art.elementType().orElseThrow().id()))).isPresent()
                    : family.equals(Optional.of(art.family())) && ModCultivationRegistries.school(player.registryAccess(),art.school())
                        .flatMap(s -> s.weaponFamily()).equals(family))
                && technique.get().effects().flatMap(e -> e.active())
                    .filter(a -> a.skill().equals(art.id()) && a.qiCost()==art.qiCost()).isPresent()
                && CombatCaster.eligible(player,technique.get());
    }
    static boolean valid(LivingEntity player) {
        Entry e=ENTRIES.get(player.getUUID());
        return e==null || (e.held==player.getMainHandItem() && e.slot==CombatCaster.slot(player)
                && e.dimension.equals(player.level().dimension().location())
                && CombatCaster.inventoryFree(player) && authorized(player,e.art)
                && (e.hand == null || selectedHand(player,e.art)));
    }
    static void resolve(LivingEntity player,CombatSession session,Optional<CombatHitResolver.StepSweep> step, int frame) {
        Entry e=ENTRIES.get(player.getUUID());if(e==null)return;
        if (e.swordAim != null) {
            if (frame == session.currentMove().activeStartTick())
                MentorshipSwordFields.release(player, e.art, e.swordAim, e.growth, session);
            return;
        }
        if (e.realmCast != null) {
            if (e.realmCast.resolve(frame) && ENTRIES.get(player.getUUID()) == e) awardMastery(player, e);
            return;
        }
        if(e.art.family().equals("legacy"))return;
        if (e.goldenCast != null) {
            GoldenCoreActions.resolve(e.goldenCast, frame);
            return;
        }
        if (e.earlyCast != null) {
            EarlyRealmActions.resolve(e.earlyCast, frame);
            return;
        }
        if (e.ascendantCast != null) {
            AscendantArts.resolve(e.ascendantCast, frame);
            return;
        }
        if(e.art.elemental().isPresent()) {
            int age=frame;
            var spell=e.elementalCast.spell;
            if (e.travel != null) {
                if (e.travel.resolve(session,frame,e.elementalCast.variantBase(),e.growth)
                        && ENTRIES.get(player.getUUID()) == e) {
                    boolean moving = e.travel.protectedBy(DamageType.WATER) || e.travel.protectedBy(DamageType.EARTH);
                    send(player,e,moving ? CombatArtStatePayload.WARD : CombatArtStatePayload.PULSE,player.position());
                }
                return;
            }
            if(age<spell.lastStrike() && age%ElementalRules.integer("telegraph_interval_ticks",1,20)==0)
                send(player,e,CombatArtStatePayload.WARD,ElementalActions.origin(player,spell,e.elementalCast));
            if (ElementalActions.resolve(player,session,e.art,e.elementalCast,age)) {
                var origin = ElementalActions.origin(player, spell, e.elementalCast);
                send(player,e,CombatArtStatePayload.PULSE,origin);
                if (spell.element() == DamageType.WOOD) {
                    var hit = e.elementalCast.variantContact;
                    if (hit != null) ElementalFields.vine(player,hit.position());
                    if (spell.shape().equals("field") || spell.handAttack() && spell.shape().equals("burst"))
                        ElementalFields.vine(player,origin);
                }
                if (!e.variantUsed && e.hand == null && !spell.utility()
                        && age >= spell.lastStrike() && session.hasActiveAction()) {
                    boolean field = spell.shape().equals("field") || spell.shape().equals("burst");
                    var target = e.elementalCast.variantContact;
                    e.variantUsed = MasteryVariants.fire(player, e.art, session, e.growth,
                            MasteryVariants.route(e.art, field, spell.pulses() > 1), origin, e.elementalCast.direction,
                            field ? e.growth.radius(spell.radius()) : e.growth.reach(spell.range()), spell.arc(), 1.5,
                            spell.targets() == 1, target, origin, null, spell.damage() * e.growth.damage(), e.elementalCast.variantBase());
                }
            }
            return;
        }
        if(e.art.lock().isPresent()) {resolveLocked(player,e);return;}
        int age=session.actionTick(CombatCaster.level(player).getGameTime());
        ArtDefinition.Phase phase=e.growth.phase(e.art.phases().get(e.phase));
        Vec3 origin=step.map(s -> s.originAt(age)).orElseGet(player::position);
        if (e.airborne && phase.shape().equals("ring")) {
            Vec3 from = player.getEyePosition();
            var spot = GoldenCoreGeometry.clip(player, from, from.add(e.releaseAim.scale(phase.reach())));
            if (CombatTargetLock.visible(player, e.releaseTarget, phase.reach())) origin = e.releaseTarget.position();
            else if (spot != null && spot.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) origin = spot.getLocation();
            else origin = from.add(e.releaseAim.scale(phase.reach()));
            e.releasePitch = 0;
        }
        if (ArtMath.guarding(e.phase,age,session.currentMove().activeStartTick(),e.art.guardReduction()) && age%2==0)
            send(player,e,CombatArtStatePayload.WARD,origin);
        if (!session.currentMove().isActiveTick(age)) return;
        AttackMoveDefinition damageMove=phase.move(CombatStyles.bundled(),e.growth.damage()*e.disciplineMultiplier*(e.counter?e.art.counterMultiplier():1));
        List<CombatHitResolver.TargetContact> successful=new ArrayList<>();
        for (var contact:ArtHitResolver.resolve(player, session, phase, origin, e.releaseYaw, e.releasePitch)) {
            if (!session.markAttempted(CombatTargets.hitId(contact.target()))) continue;
            // Ring reactions radiate away from the caster; a rear target must not be pulled inward.
            Vec3 radial=contact.target().position().subtract(origin);
            float reactionYaw=phase.shape().equals("ring") && radial.horizontalDistanceSqr()>1e-8
                    ? (float)Math.toDegrees(Math.atan2(-radial.x,radial.z)) : session.facingYaw();
            var traits = TechniqueContactTraits.prepare(player, contact.target(), e.art.id(),
                    !e.masteryAwarded, !e.spearForceSpent);
            var appliedMove = traits.multiplier() == 1 ? damageMove : CombatDisciplines.scale(damageMove, traits.multiplier(), 0);
            boolean tip = e.art.family().equals("spear") && CombatDisciplines.spearTip(player, contact.target());
            var damage=CombatDamageService.apply(player,contact.target(),appliedMove,session,reactionYaw);
            // Thorns and other synchronous callbacks can remove this entry during hurt().
            if (ENTRIES.get(player.getUUID())!=e || !session.hasActiveAction()) return;
            if (damage.successful()) {
                successful.add(contact);
                if (damage.actualDamage() > 0) {
                    if (e.terminalVictim == null) {
                        e.terminalVictim = contact.target();
                        e.terminalPoint = contact.target().getBoundingBox().getCenter();
                    }
                    if (tip && e.terminalTip == null) e.terminalTip = contact.target();
                    traits.accepted(player, contact.target(), 0);
                    if (traits.spend() == TechniqueTraits.ContactState.SPEAR_FORCE) e.spearForceSpent = true;
                    awardMastery(player,e);
                }
            }
        }
        CombatFeedbackService.hit(player,damageMove,session.revision(),successful);
        if (!e.variantUsed && e.phase == e.art.phases().size() - 1 && age == session.currentMove().activeEndTick()) {
            var victim = e.terminalVictim;
            var impact = victim == null ? phase.shape().equals("ring") && player.onGround() ? origin : null : e.terminalPoint;
            e.variantUsed = MasteryVariants.fire(player, e.art, session, e.growth,
                    MasteryVariants.route(e.art, phase.shape().equals("ring"), e.art.phases().size() > 1),
                    origin, Vec3.directionFromRotation(e.releasePitch, e.releaseYaw), phase.reach(),
                    phase.shape().equals("fan") ? phase.arc() : 0, phase.height(), phase.targets() == 1, victim,
                    impact, e.terminalTip, phase.damage() * e.growth.damage(), 0);
        }
        send(player,e,CombatArtStatePayload.PULSE,origin);
    }

    private static void resolveLocked(LivingEntity player,Entry e) {
        var lock=e.art.lock().orElseThrow();
        int age=e.session.actionTick(CombatCaster.level(player).getGameTime());
        var target=e.lockTarget;
        // Losing visibility, range, identity or permissions ends the lock; never snap to a new victim.
        boolean array=lock.mode().equals("array");
        double reach=e.growth.reach(lock.range());
        double radius=e.growth.radius(lock.radius());
        if(array && player.position().distanceToSqr(e.lockAnchor)>reach*reach) {
            e.nextStrike=lock.strikes();return;
        }
        if(!array && (target==null || !CombatHitResolver.legalTarget(player,target,e.session)
                || !LockedSwordTargets.within(player,target,reach) || !LockedSwordTargets.visible(player,target))) {
            if(e.nextStrike<lock.strikes()) LOG.info("LOCKED_SWORD player={} result=lost art={}",CombatCaster.name(player),e.art.id());
            e.nextStrike=lock.strikes();return;
        }
        Vec3 origin=array?e.lockAnchor:target.position();
        if(e.nextStrike<lock.strikes() && age%lock.telegraphInterval()==0) {
            send(player,e,CombatArtStatePayload.WARD,origin);
            if(array && lock.slowTicks()>0) for(var candidate:LockedSwordTargets.inArray(player,e.session,origin,
                    radius,e.growth.targets(e.art.phases().getFirst().targets()))) {
                var owner=CombatTargets.owner(candidate);
                if(owner instanceof net.minecraft.world.entity.LivingEntity living
                        && !CombatDodgeService.isDodging(living))
                    living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,lock.slowTicks(),lock.slowAmplifier(),false,false,true),player);
            }
        }
        if(!lock.strikeDue(age,e.nextStrike))return;
        if (array) CombatDodgeService.areaShadows(player, origin, radius);
        int pulse=e.nextStrike++;
        var phase=e.art.phases().getFirst();
        boolean focus = e.art.id().equals(SWORD_JUDGMENT) && e.sneakingAtStart && target != null
                && CombatTraitStates.active(player, target, CombatTraitStates.Kind.PURSUIT);
        if (!array && lock.hasSplash() && !focus) CombatDodgeService.areaShadows(player, origin, radius);
        List<net.minecraft.world.entity.Entity> targets=array
                ?LockedSwordTargets.inArray(player,e.session,origin,radius,e.growth.targets(phase.targets()))
                :lock.hasSplash() && !focus
                        ?LockedSwordTargets.impact(player,e.session,target,origin,radius,e.growth.targets(phase.targets())):List.of(target);
        var move=e.art.move(0, lock.pulseMultiplier(pulse) * e.growth.damage()
                * (focus ? TechniqueTraits.number("pursuit_focus_multiplier") : 1));
        List<CombatHitResolver.TargetContact> successes=new ArrayList<>();
        for(var victim:targets) {
            var owner=CombatTargets.owner(victim);
            double fraction=owner instanceof LivingEntity living?CombatDodgeService.lockedArtDamageFraction(living):1;
            // An invulnerable hit goes through the existing cancellation hook for dodge/fate receipts.
            double impactScale=lock.targetMultiplier(CombatTargets.hitId(victim)==CombatTargets.hitId(target));
            var victimMove=impactScale==1?move:e.art.move(0,lock.pulseMultiplier(pulse)*impactScale*e.growth.damage());
            var result=CombatDamageService.applyMitigated(player,victim,victimMove,e.session,fraction==0?1:fraction);
            if(ENTRIES.get(player.getUUID())!=e || !e.session.hasActiveAction())return;
            if(result.successful() && result.actualDamage()>0) {
                awardMastery(player,e);
                successes.add(new CombatHitResolver.TargetContact(victim,victim.distanceToSqr(player),victim.position()));
                if (owner instanceof LivingEntity living) {
                    boolean brokeArmor = SwordArmorBreak.apply(living,lock.armorBreakFraction()*fraction,lock.armorBreakTicks());
                    if (brokeArmor && e.art.id().equals(PIERCING_SWORD))
                        CombatTraitStates.grant(player, victim, CombatTraitStates.Kind.PURSUIT);
                    if (e.art.id().equals(SWORD_ARRAY)) CombatTraitStates.extendPursuit(player, victim);
                }
                if (focus) CombatTraitStates.consume(player, victim, CombatTraitStates.Kind.PURSUIT);
            }
            if(owner instanceof ServerPlayer defender && fraction<1) defender.displayClientMessage(
                    Component.translatable(fraction==0?"combat.yuanxian.art.evaded":"combat.yuanxian.art.partial"),true);
            LOG.info("LOCKED_SWORD player={} t={} result=strike art={} pulse={} target={} fraction={} success={} damage={}",
                    CombatCaster.name(player),CombatCaster.level(player).getGameTime(),e.art.id(),pulse,victim.getId(),
                    fraction,result.successful(),result.actualDamage());
        }
        CombatFeedbackService.hit(player,move,e.session.revision(),successes);
        if (!e.variantUsed && e.nextStrike == lock.strikes()) {
            var victim = successes.isEmpty() ? null : successes.getFirst().target();
            boolean direct = !array && !lock.hasSplash();
            Vec3 from = direct ? player.position() : origin;
            e.variantUsed = MasteryVariants.fire(player, e.art, e.session, e.growth,
                    MasteryVariants.route(e.art, !direct, lock.strikes() > 1), from,
                    Vec3.directionFromRotation(0, e.session.facingYaw()), direct ? reach : radius,
                    0, phase.height(), direct || focus, victim, origin, null, move.damageMultiplier(), 0);
        }
        send(player,e,CombatArtStatePayload.PULSE,origin);
    }
    private static void awardMastery(LivingEntity player,Entry e) {
        if(e.masteryAwarded)return;e.masteryAwarded=true;
        com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.hit(player,e.art.id());
    }
    public static boolean footingAllows(LivingEntity actor, ArtDefinition art) {
        if (art.id().getPath().equals("rudi_dun") && actor instanceof ServerPlayer player)
            return com.example.yuanxian.cultivation.fate.WindStepRuntime.grounded(player);
        return !art.requiresGround() || actor.onGround() || AirMovement.airborne(actor);
    }

    public static boolean handAttack(LivingEntity actor) {
        Entry entry = ENTRIES.get(actor.getUUID());
        return entry != null && entry.hand != null;
    }

    static boolean handFinisher(LivingEntity player) {
        var e = ENTRIES.get(player.getUUID());
        return e != null && e.hand != null && e.hand.spell().gainsCharge();
    }

    static void handFootwork(LivingEntity caster, CombatSession session, int frame) {
        var e = ENTRIES.get(caster.getUUID());
        if (e == null || e.hand == null) return;
        if (frame == e.hand.spell().windup()) e.elementalCast.resume(caster);
        if (!e.hand.spell().gainsCharge() || e.handStep == FinisherStep.NONE
                || frame != e.hand.spell().windup() - 1) return;
        boolean retreat = e.handStep == FinisherStep.RETREAT;
        double distance = BasicCombat.hand(retreat ? "retreat_distance" : "forward_distance", 0.1, 1.6);
        CombatStepService.basicFinisher(caster, new StepDefinition(frame, distance, 1), session.facingYaw(), retreat);
    }

    static void finishHand(LivingEntity player) {
        Entry e = ENTRIES.get(player.getUUID());
        stop(player, "COMPLETED");
        if (!e.hand.spell().gainsCharge()) {
            e.session.continueHand(e.art.id(), e.held, e.slot, e.hand.number() + 1,
                    clock(player) + ElementalCombos.timeoutTicks());
        }
    }

    static Optional<CombatSession.StartEvent> advance(LivingEntity player) {
        Entry e=ENTRIES.get(player.getUUID());if(e==null)return Optional.empty();
        if (e.hand != null) {
            finishHand(player);
            return e.handBuffered ? startHand(player,e.session,e.art,e.nextHandStep) : Optional.empty();
        }
        if (e.phase+1>=e.art.phases().size()) { stop(player,"COMPLETED");return Optional.empty(); }
        e.phase++;e.guardedSource=null;
        return Optional.of(beginPhase(player,e));
    }
    public static boolean traveling(LivingEntity actor, DamageType element) {
        if (actor.level().isClientSide()) return false;
        var e = ENTRIES.get(actor.getUUID());
        return e != null && e.travel != null && e.session.hasActiveAction() && e.travel.protectedBy(element)
                && e.held == actor.getMainHandItem() && e.slot == CombatCaster.slot(actor)
                && e.dimension.equals(actor.level().dimension().location());
    }

    /** Called for every incoming hit, before the existing positive-damage interruption hook. */
    public static void guard(LivingIncomingDamageEvent event) {
        EarlyRealmEffects.guard(event);
        AscendantWards.stance(event);
        LivingEntity player=event.getEntity();
        Entry e=ENTRIES.get(player.getUUID());
        if (e != null) e.guardedSource = null;
        if (!player.level().isClientSide() && player.isAlive()) {
            for (Entry active : ENTRIES.values()) {
                var cast = active.realmCast;
                if (cast == null || !active.session.hasActiveAction() || cast.caster.level() != player.level()
                        || !com.example.yuanxian.combat.runtime.CombatActors.allied(cast.caster, player)) continue;
                long tick = CombatCaster.level(player).getGameTime();
                if (cast.guard(event, active.session.actionTick(tick))) {
                    if (e != null && e.realmCast != null) {
                        e.guardedTick = tick;
                        e.guardedSource = event.getSource();
                    }
                    return;
                }
            }
        }
        if (com.example.yuanxian.cultivation.fate.CompanionSwordRuntime.guard(event)) return;
        if(e==null)return;
        if (!player.isAlive() || !valid(player) || !e.session.hasActiveAction()) return;
        int age=e.session.actionTick(CombatCaster.level(player).getGameTime());
        if (!ArtMath.guarding(e.phase,age,e.session.currentMove().activeStartTick(),e.art.guardReduction())) return;
        var source=event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.getEntity()==null || source.getSourcePosition()==null || !(event.getAmount()>0)) return;
        Vec3 delta=source instanceof com.example.yuanxian.combat.runtime.CombatImpact.SpiritSword sword
                ? sword.getSourcePosition().subtract(player.position()) : source.getEntity().position().subtract(player.position());
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getDeltaMovement().horizontalDistanceSqr()>.0001)
            delta=projectile.getDeltaMovement().scale(-1);
        if (!ArtMath.inArc(delta.x,delta.z,e.session.facingYaw(),e.art.guardArc())) return;
        event.setAmount((float)(event.getAmount()*(1-e.art.guardReduction())));
        if (source instanceof com.example.yuanxian.combat.runtime.CombatImpact.SpiritSword sword) sword.deflect();
        e.guardedSource=source;e.guardedTick=CombatCaster.level(player).getGameTime();
    }

    public static void realmProjectile(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow)
                || arrow.level().isClientSide() || arrow.isRemoved()
                || arrow instanceof net.minecraft.world.entity.projectile.ThrownTrident
                || !(arrow.getOwner() instanceof LivingEntity attacker)
                || arrow.getDeltaMovement().lengthSqr() < .01) return;
        for (Entry entry : List.copyOf(ENTRIES.values())) {
            var cast = entry.realmCast;
            if (cast != null && entry.session.hasActiveAction() && cast.caster.level() == arrow.level()
                    && cast.caster.distanceToSqr(arrow) < Math.pow(cast.spec.range() + 4, 2)
                    && cast.projectile(arrow, attacker,
                            entry.session.actionTick(CombatCaster.level(cast.caster).getGameTime()))) {
                if (cast.hasDamage() && ENTRIES.get(cast.caster.getUUID()) == entry) awardMastery(cast.caster, entry);
                return;
            }
        }
        com.example.yuanxian.cultivation.fate.CompanionSwordRuntime.intercept(arrow, attacker);
    }

    public static void guardRetreat(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        Entry entry = ENTRIES.get(event.getEntity().getUUID());
        if (entry != null && entry.goldenCast != null) GoldenCoreActions.guardRetreat(entry.goldenCast, event);
    }
    /** Match the exact source and tick, so another simultaneous hit cannot borrow a guard. */
    static void confirmGuard(LivingEntity player,net.minecraft.world.damagesource.DamageSource source) {
        if (EarlyRealmEffects.confirmGuard(player, source)) return;
        Entry e=ENTRIES.get(player.getUUID());
        if(e==null) return;
        if(source!=null && e.guardedSource==source && e.guardedTick==CombatCaster.level(player).getGameTime()) {
            e.guardedSource=null;e.counter=true;
            CombatCaster.message(player,Component.translatable("combat.yuanxian.art.counter"),true);
            CombatDisciplines.guarded(player,e.session.revision());
            if(player instanceof ServerPlayer user)com.example.yuanxian.wilderness.ExpeditionCombat.guarded(user);
        }
    }
    static void stop(LivingEntity player,String reason) {
        Entry e=ENTRIES.remove(player.getUUID());if(e==null)return;
        MasteryVariants.stop(e.heartContact, reason);
        send(player,e,CombatArtStatePayload.STOP,player.position());
        LOG.info("ADVANCED_ART player={} result=stop art={} reason={}",CombatCaster.name(player),e.art.id(),reason);
    }
    static AscendantArts.Cast ascendant(LivingEntity actor) {
        Entry entry = ENTRIES.get(actor.getUUID());
        return entry == null ? null : entry.ascendantCast;
    }
    static void remove(UUID player) {
        MentorshipSwordFields.forget(player);
        ElementalFields.forget(player);
        MasteryVariants.forget(player);
        ENTRIES.remove(player);LAST_REQUEST.remove(player); GoldenCoreActions.forget(player); EarlyRealmEffects.forget(player);
        AscendantFields.forget(player); AscendantWards.forget(player);
    }
    static void clear() {
        MentorshipSwordFields.clear();
        ElementalFields.clear();
        MasteryVariants.clear();
        ENTRIES.clear();LAST_REQUEST.clear();COOLDOWNS.clear(); GoldenCoreActions.clear(); EarlyRealmEffects.clearAll();
        AscendantFields.clearAll(); AscendantWards.clearAll();
    }
    static void prune(long now) { COOLDOWNS.prune(now); }
    public static int cooldownRemaining(LivingEntity player,ArtDefinition art) {
        if ((art.goldenCore().isPresent() && GoldenCoreActions.recastReady(player, art))
                || (art.earlyRealm().isPresent() && EarlyRealmEffects.recastReady(player, art))
                || (art.ascendant().isPresent() && AscendantFields.recastReady(player, art))) return 0;
        if(art.family().equals("legacy") && player instanceof ServerPlayer user && LegacyRuntime.recast(user,art.id()))return 0;
        int own=COOLDOWNS.remaining(player.getUUID(),art.id().toString(),clock(player));
        if(player instanceof com.example.yuanxian.entity.npc.NpcEntity npc)own=Math.max(own,com.example.yuanxian.entity.npc.NpcSkillRuntime.cooldown(npc,art.id()));
        return own;
    }
    public static long cost(LivingEntity player,ArtDefinition art) {
        if(art.family().equals("legacy") && player instanceof ServerPlayer user && LegacyRuntime.recast(user,art.id())) return 0;
        if ((art.goldenCore().isPresent() && GoldenCoreActions.recastReady(player, art))
                || (art.earlyRealm().isPresent() && EarlyRealmEffects.recastReady(player, art))
                || (art.ascendant().isPresent() && AscendantFields.recastReady(player, art))) return 0;
        long base = art.elementType().isPresent() || art.family().equals("legacy") ? art.qiCost()
                : com.example.yuanxian.equipment.traits.InnateGearCombat.artCost(player,art.qiCost());
        return TechniqueGrowth.cost(base, TechniqueCombatGrowth.of(player, art.id()).costMultiplier());
    }
    public static void syncCooldowns(LivingEntity player) {
        for (var art:ArtDefinition.all()) sendCooldown(player,art,COOLDOWNS.remaining(player.getUUID(),art.id().toString(),clock(player)));
    }
    private static void sendCooldown(LivingEntity player,ArtDefinition art,int remaining) {
        if (!(player instanceof ServerPlayer user))return;
        PacketDistributor.sendToPlayer(user,new CombatArtStatePayload(player.getId(),art.id(),
                CombatArtStatePayload.COOLDOWN,0,0,0,CombatCaster.level(player).getGameTime(),player.position(),player.getYRot(),remaining));
    }
    private static void send(LivingEntity player,Entry e,int kind,Vec3 origin) {
        int age=Math.max(0,e.session.actionTick(CombatCaster.level(player).getGameTime()));
        boolean aimedWeapon = e.realmCast == null && e.art.lock().isEmpty() && !e.art.family().equals("legacy");
        float yaw=e.art.elemental().map(spell->ElementalActions.facingYaw(spell,e.elementalCast,e.session.facingYaw()))
                .orElse(aimedWeapon ? e.releaseYaw : e.session.facingYaw());
        float pitch = aimedWeapon && e.art.elemental().isEmpty() ? e.releasePitch
                : e.airborne && e.elementalCast != null && e.elementalCast.spell.shape().equals("cone")
                ? CombatAim.pitch(e.elementalCast.direction) : 0;
        // Elemental books have exactly one normal phase (0). Positive numbers describe a hand step.
        int phase = e.hand == null ? e.phase : e.hand.phase();
        int remaining = e.hand == null ? COOLDOWNS.remaining(player.getUUID(),e.art.id().toString(),clock(player)) : 0;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,new CombatArtStatePayload(player.getId(),e.art.id(),
                kind,phase,age,e.session.revision(),CombatCaster.level(player).getGameTime(),origin,yaw,
                remaining,e.growth.stage(),e.growth.steps(),pitch));
    }
    static void refuse(LivingEntity player,String why,Component detail) {
        LOG.info("ADVANCED_ART player={} result=rejected reason={}",CombatCaster.name(player),why);
        CombatCaster.message(player,Component.translatable("combat.yuanxian.art."+why,detail),true);
    }
}
