package com.example.yuanxian.combat.elemental;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.runtime.*;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.cultivation.technique.HeartPassives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.slf4j.LoggerFactory;
import java.util.*;

/** A subordinate cast owned and advanced only by CombatSessionManager/CombatArtActions. */
public final class ElementalActions {
    private static final net.minecraft.resources.ResourceLocation WOOD_SEED =
            net.minecraft.resources.ResourceLocation.parse("yuanxian:lingzhong_shu");
    private static final com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth BASE_GROWTH =
            new com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth(0, 0, 10000, 10000);
    public static final class Cast {
        public final Vec3 eye,anchor,direction;
        final Entity target;
        private CombatSeekingShot shot;
        final int charges;
        final double base;
        final double directBonus;
        final boolean sneakingAtStart;
        final boolean fullPowerAtStart;
        int pulse;
        boolean charged;
        boolean masteryAwarded;
        private com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth growth = BASE_GROWTH;
        public Entity variantContact;
        public double variantBase() { return base + directBonus; }
        Cast(Vec3 eye,Vec3 anchor,Vec3 direction,Entity target,int charges,double base,double directBonus,
             boolean sneakingAtStart,boolean fullPowerAtStart) {
            this.eye=eye;this.anchor=anchor;this.direction=direction;this.target=target;this.charges=charges;this.base=base;
            this.directBonus=directBonus;
            this.sneakingAtStart=sneakingAtStart;
            this.fullPowerAtStart=fullPowerAtStart;
        }
    }
    private ElementalActions() {}
    public static Cast begin(LivingEntity p,CombatSession session,ElementalSpell spell,boolean paid,
                             boolean fullPowerAtStart) {
        return begin(p, session, spell, paid, fullPowerAtStart, BASE_GROWTH);
    }

    public static Cast begin(LivingEntity p, CombatSession session, ElementalSpell spell, boolean paid,
                             boolean fullPowerAtStart, com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth growth) {
        return beginGrown(p, session, spell.grown(growth), paid, fullPowerAtStart, growth);
    }

    private static Cast beginGrown(LivingEntity p, CombatSession session, ElementalSpell spell, boolean paid,
                                   boolean fullPowerAtStart, com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth growth) {
        Vec3 eye=p.getEyePosition(),look=p.getLookAngle();
        Entity target=spell.shape().equals("self")?null:CombatCaster.level(p).getEntities(p,p.getBoundingBox().inflate(spell.range()),
                e->CombatHitResolver.legalTarget(p,e,session)).stream()
                .filter(e->LockedSwordTargets.within(p,e,spell.range())&&LockedSwordTargets.visible(p,e)
                        && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look)>=Math.cos(Math.toRadians(spell.arc()/2)))
                .min(Comparator.<Entity>comparingDouble(e->-e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))
                        .thenComparingDouble(e->e.distanceToSqr(p)).thenComparingInt(Entity::getId)).orElse(null);
        if (!spell.shape().equals("self")) {
            Entity locked = CombatTargetLock.preferred(p, session, spell.shape().equals("cone")
                    ? spell.footprintRadius() : spell.range());
            if (CombatTargetLock.hasSelection(p)) target = locked;
        }
        Vec3 endpoint=eye.add(look.scale(spell.range()));
        var hit=p.level().clip(new ClipContext(eye,endpoint,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(hit.getType()==HitResult.Type.BLOCK)endpoint=hit.getLocation();
        boolean surface = hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP;
        boolean area = spell.shape().equals("field") || spell.shape().equals("burst");
        Vec3 anchor=spell.casterCentered()?p.position():target==null || area && surface ? endpoint:target.position();
        Vec3 direction=target==null?look:target.getBoundingBox().getCenter().subtract(eye).normalize();
        int charges=spell.consumes()?ElementalEffects.consume(p,spell.element()):0;
        double base=ElementalEffects.base(p,spell.element())
                + com.example.yuanxian.stats.runtime.StatsRuntime.heartAttackAddition(p);
        double directBonus = com.example.yuanxian.cultivation.technique.HeartTechniques.attackExtra(
                p, "", spell.element(), true, paid);
        LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} t={} result=cast element={} role={} charges={} base={}",
                CombatCaster.name(p),CombatCaster.level(p).getGameTime(),spell.element().id(),spell.role(),charges,base);
        var cast = new Cast(eye,anchor,direction,target,charges,base,directBonus,p.isShiftKeyDown(),fullPowerAtStart);
        cast.growth = growth;
        return cast;
    }
    public static Vec3 origin(LivingEntity player,ElementalSpell spell,Cast cast) {
        return cast.shot != null ? cast.shot.position() : spell.casterCentered()?player.position():cast.anchor;
    }
    public static float facingYaw(ElementalSpell spell,Cast cast,float fallback) {
        return spell.shape().equals("cone") && cast.direction.horizontalDistanceSqr()>1e-8
                ?(float)Math.toDegrees(Math.atan2(-cast.direction.x,cast.direction.z)):fallback;
    }
    public static boolean resolve(LivingEntity p,CombatSession session,ArtDefinition art,Cast cast,int age) {
        var spell=art.elemental().orElseThrow().grown(cast.growth);if(!spell.due(age,cast.pulse))return false;
        var rule = CombatTargetingRules.phase(art.id(), 0);
        List<Entity> contacts;
        if (spell.shape().equals("bolt") && !rule.has(CombatTargetingRules.Mode.LOCK)) {
            if (cast.shot == null) {
                var tuning = CombatTargetingRules.tuning(cast.growth.steps());
                if (!rule.has(CombatTargetingRules.Mode.GUIDE))
                    tuning = new CombatTargetingRules.Tuning(tuning.halfAngle(), 1, 0);
                double width = cast.growth.width(ElementalRules.number("aim_width", .05, 2)) * .6;
                var color = new org.joml.Vector3f(art.red(), art.green(), art.blue());
                cast.shot = new CombatSeekingShot(cast.eye, cast.direction, cast.target, spell.range(), width,
                        Math.max(1, spell.recovery() - 1), spell.range(), tuning,
                        new net.minecraft.core.particles.DustParticleOptions(color, 1.1F));
            }
            var flight = cast.shot.advance(p, session, spell.targets());
            contacts = flight.contacts().stream().map(CombatWaveResolver.Contact::target).toList();
            if (contacts.isEmpty() && !cast.shot.finished() && age < spell.totalTicks() - 2) return false;
        } else {
            contacts = spell.role().equals("ward") ? List.of() : targets(p, session, spell, cast);
        }
        cast.variantContact = null;
        int pulse=cast.pulse++;
        if(spell.role().equals("ward")) {
            ElementalEffects.ward(p,spell,cast.charges,art.red(),art.green(),art.blue());
            if(spell.push()>0)for(var target:LockedSwordTargets.inArray(p,session,p.position(),spell.radius(),spell.targets()))push(p,target,spell.push());
            LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} result=ward art={} charges={} reduction={}",CombatCaster.name(p),art.id(),cast.charges,spell.wardFraction());
            return true;
        }
        double scale = 1;
        if (spell.role().equals("burst")) {
            double bonus = HeartPassives.stackBonus(p, HeartPassives.elementalCharge(spell.element()),
                    ElementalRules.number("charge_bonus", 0, 1));
            scale = ElementalCharge.multiplier(cast.charges, bonus);
        }
        AttackMoveDefinition move=CombatDisciplines.scale(art.move(0,1), cast.growth.damage(), 0);
        int successes=0;
        for(var target:contacts) {
            double harvest=spell.harvest()?ElementalEffects.harvestDamage(p,target,spell.element()):0;
            // Harvest is folded into this one hit, so defenses and i-frames are resolved exactly once.
            double base=(cast.base+cast.directBonus)*scale+harvest/Math.max(.01,move.damageMultiplier());
            var traits = TechniqueContactTraits.prepare(p, target, art.id(), !cast.masteryAwarded);
            var appliedMove = traits.multiplier() == 1 ? move : CombatDisciplines.scale(move, traits.multiplier(), 0);
            var result=CombatDamageService.applyElemental(p,target,appliedMove,session,ElementalRules.source(p,spell.element()),base);
            if(!session.hasActiveAction() || !p.isAlive())break;
            if(result.successful() && result.actualDamage()>0) {
                traits.accepted(p, target, cast.base);
                if(!cast.masteryAwarded){cast.masteryAwarded=true;
                    com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.hit(p,art.id());}
                if (cast.variantContact == null) cast.variantContact = target;
                successes++;
                if(spell.harvest())ElementalEffects.harvest(p,target,spell.element());
                boolean converted = cast.sneakingAtStart && art.id().equals(WOOD_SEED)
                        && com.example.yuanxian.cultivation.technique.HeartTraitRuntime.convertWoodPulse(p,
                            ElementalEffects.pendingPulse(p, target, spell.element()), cast.fullPowerAtStart);
                if(spell.dot() && !converted)ElementalEffects.seed(p,target,spell.element(),cast.base);
                var owner=CombatTargets.owner(target);
                if(owner instanceof LivingEntity living) {
                    if (spell.element() == com.example.yuanxian.stats.DamageType.WATER && spell.slowTicks() > 0) {
                        ElementalEffects.waterChill(p, living, spell.slowTicks(), 0.15 * (spell.slowAmplifier() + 1));
                    } else if(spell.slowTicks()>0) {
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,spell.slowTicks(),spell.slowAmplifier(),false,false,true),p);
                        com.example.yuanxian.combat.foundation.ControlService.refreshSlow(living);
                    }
                    if(spell.armorBreak()>0)SwordArmorBreak.apply(living,spell.armorBreak(),spell.armorTicks());
                }
                if(spell.push()>0)push(p,target,spell.push());
                if (spell.element() == com.example.yuanxian.stats.DamageType.FIRE)
                    com.example.yuanxian.combat.session.GoldenCoreActions.onDirectFire(p, target, art.id());
            }
            LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} t={} result=hit art={} pulse={} target={} element={} charges={} harvest={} success={} damage={}",
                    CombatCaster.name(p),CombatCaster.level(p).getGameTime(),art.id(),pulse,target.getId(),spell.element().id(),cast.charges,harvest,result.successful(),result.actualDamage());
        }
        if(successes>0 && spell.role().equals("basic") && !cast.charged) {cast.charged=true;ElementalEffects.gain(p,spell.element());}
        LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} result=pulse art={} pulse={} hits={}",CombatCaster.name(p),art.id(),pulse,successes);
        return true;
    }
    private static List<Entity> targets(LivingEntity p,CombatSession session,ElementalSpell spell,Cast cast) {
        if(spell.shape().equals("bolt"))return cast.target!=null && CombatHitResolver.legalTarget(p,cast.target,session)
                && LockedSwordTargets.within(p,cast.target,spell.range())&&LockedSwordTargets.visible(p,cast.target)
                ?List.of(cast.target):List.of();
        if(spell.shape().equals("field")||spell.shape().equals("burst")) {
            if(p.position().distanceToSqr(cast.anchor)>spell.range()*spell.range())return List.of();
            return LockedSwordTargets.inArray(p,session,cast.anchor,spell.radius(),spell.targets());
        }
        if(spell.shape().equals("cone"))return LockedSwordTargets.inArray(p,session,p.position(),spell.footprintRadius(),spell.targets(),
                e->e.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize().dot(cast.direction)
                        >= Math.cos(Math.toRadians(cast.growth.angle(120) / 2)) - 1e-8);
        // Fixed initial ray, bounded by actual block collision at resolution as well as per-target LOS.
        Vec3 end=cast.eye.add(cast.direction.scale(spell.range()));
        var wall=p.level().clip(new ClipContext(cast.eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(wall.getType()==HitResult.Type.BLOCK)end=wall.getLocation();
        final Vec3 finalEnd=end;
        double width=cast.growth.width(ElementalRules.number("aim_width",.05,2));
        var list=CombatCaster.level(p).getEntities(p,new AABB(cast.eye,end).inflate(width+1),e->CombatHitResolver.legalTarget(p,e,session)).stream()
                .filter(e->LockedSwordTargets.within(p,e,spell.range())&&LockedSwordTargets.visible(p,e)
                        && e.getBoundingBox().inflate(width).clip(cast.eye,finalEnd).isPresent()
                        && LockedSwordTargets.clear(p,cast.eye,e.getBoundingBox().getCenter()))
                .sorted(Comparator.comparingDouble((Entity e)->e.distanceToSqr(cast.eye)).thenComparingInt(Entity::getId)).toList();
        Set<Integer> seen=new HashSet<>();return list.stream().filter(e->seen.add(CombatTargets.hitId(e))).limit(spell.targets()).toList();
    }
    private static void push(LivingEntity p,Entity target,double strength) {
        // Never move multipart parents, and keep the target's native knockback resistance.
        if(!(target instanceof LivingEntity living) || target instanceof net.neoforged.neoforge.entity.PartEntity<?>)return;
        if(com.example.yuanxian.combat.runtime.StaggerResistant.resists(living))return;
        if(target instanceof ServerPlayer defender && CombatDodgeService.isDodging(defender))return;
        var delta=target.position().subtract(p.position());
        living.knockback(strength,-delta.x,-delta.z);
        if(target instanceof ServerPlayer defender)defender.connection.send(new ClientboundSetEntityMotionPacket(defender));
    }
}
