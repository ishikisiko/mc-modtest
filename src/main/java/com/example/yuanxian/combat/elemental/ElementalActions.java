package com.example.yuanxian.combat.elemental;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.runtime.*;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import net.minecraft.core.particles.DustParticleOptions;
import com.example.yuanxian.cultivation.technique.HeartPassives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
        public Vec3 eye;
        public Vec3 anchor, direction;
        private boolean airborne;
        private Vec3 look;
        public boolean flying() { return shot != null && !shot.finished(); }
        public void resume(LivingEntity caster) {
            if (shot == null && pulse == 0) eye = caster.getEyePosition();
        }
        public final ElementalSpell spell;
        final ElementalCombos.Step hand;
        final Entity target;
        private CombatSeekingShot shot;
        private Vec3 impact;
        final int charges;
        final double base;
        final double directBonus;
        final boolean sneakingAtStart;
        final boolean fullPowerAtStart;
        int pulse;
        boolean charged;
        boolean masteryAwarded;
        private TechniqueCombatGrowth growth = BASE_GROWTH;
        public Entity variantContact;
        public double variantBase() { return base + directBonus; }
        Cast(ElementalSpell spell,ElementalCombos.Step hand,Vec3 eye,Vec3 anchor,Vec3 direction,Entity target,int charges,double base,double directBonus,
             boolean sneakingAtStart,boolean fullPowerAtStart) {
            this.spell=spell;this.hand=hand;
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
        return beginGrown(p, session, spell.grown(growth), paid, fullPowerAtStart, growth, null);
    }

    public static Cast beginHand(LivingEntity player, CombatSession session, ElementalCombos.Step step, TechniqueCombatGrowth growth) {
        return beginGrown(player,session,step.spell().grown(growth),false,false,growth,step);
    }

    private static Cast beginGrown(LivingEntity p, CombatSession session, ElementalSpell spell, boolean paid,
                                   boolean fullPowerAtStart, TechniqueCombatGrowth growth, ElementalCombos.Step hand) {
        Vec3 eye=p.getEyePosition(),look=p.getLookAngle();
        boolean air = AirMovement.airborne(p);
        boolean fixed = p instanceof com.example.yuanxian.entity.npc.NpcEntity npc && npc.tactics().fixedAirAim();
        double reach = spell.shape().equals("cone") ? spell.footprintRadius() : spell.range();
        Entity target=fixed || spell.shape().equals("self")?null:air ? CombatTargetLock.airTarget(p, reach)
                : CombatCaster.level(p).getEntities(p,p.getBoundingBox().inflate(spell.range()),
                e->CombatHitResolver.legalTarget(p,e,session)).stream()
                .filter(e->LockedSwordTargets.within(p,e,spell.range())&&LockedSwordTargets.visible(p,e)
                        && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look)>=Math.cos(Math.toRadians(spell.arc()/2)))
                .min(Comparator.<Entity>comparingDouble(e->-e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look))
                        .thenComparingDouble(e->e.distanceToSqr(p)).thenComparingInt(Entity::getId)).orElse(null);
        if (!fixed && !spell.shape().equals("self")) {
            Entity locked = CombatTargetLock.preferred(p, session, spell.shape().equals("cone")
                    ? spell.footprintRadius() : spell.range());
            if (CombatTargetLock.hasSelection(p)) target = locked;
        }
        Vec3 endpoint=eye.add(look.scale(spell.range()));
        var hit=p.level().clip(new ClipContext(eye,endpoint,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(hit.getType()==HitResult.Type.BLOCK)endpoint=hit.getLocation();
        boolean surface = hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP;
        boolean area = spell.shape().equals("field") || spell.shape().equals("burst");
        Vec3 anchor=spell.casterCentered()?p.position():target==null || !air && area && surface ? endpoint:target.position();
        Vec3 direction=target==null?look:target.getBoundingBox().getCenter().subtract(eye).normalize();
        int charges=spell.consumes()?ElementalEffects.consume(p,spell.element()):0;
        double base=ElementalEffects.base(p,spell.element())
                + com.example.yuanxian.stats.runtime.StatsRuntime.heartAttackAddition(p);
        double directBonus = com.example.yuanxian.cultivation.technique.HeartTechniques.attackExtra(
                p, "", spell.element(), hand == null, paid);
        if (hand == null) LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} t={} result=cast element={} role={} charges={} base={}",
                CombatCaster.name(p),CombatCaster.level(p).getGameTime(),spell.element().id(),spell.role(),charges,base);
        var cast = new Cast(spell,hand,eye,anchor,direction,target,charges,base,directBonus,AirMovement.sneaking(p),fullPowerAtStart);
        cast.growth = growth;
        cast.airborne = air;
        cast.look = look;
        return cast;
    }
    public static Vec3 origin(LivingEntity player,ElementalSpell spell,Cast cast) {
        if (cast.impact != null) return cast.impact;
        return cast.shot != null ? cast.shot.position() : spell.casterCentered()?player.position():cast.anchor;
    }
    public static float facingYaw(ElementalSpell spell,Cast cast,float fallback) {
        return spell.shape().equals("cone") && cast.direction.horizontalDistanceSqr()>1e-8
                ?(float)Math.toDegrees(Math.atan2(-cast.direction.x,cast.direction.z)):fallback;
    }
    public static boolean resolve(LivingEntity p,CombatSession session,ArtDefinition art,Cast cast,int age) {
        var spell=cast.spell;
        if (cast.airborne && cast.pulse == 0 && cast.shot == null && age <= spell.windup()) {
            cast.eye = p.getEyePosition();
            double range = spell.shape().equals("cone") ? spell.footprintRadius() : spell.range();
            if (CombatTargetLock.visible(p, cast.target, range)) {
                cast.direction = CombatTargetLock.point(cast.target).subtract(cast.eye).normalize();
                if (!spell.casterCentered()) cast.anchor = cast.target.position();
            } else {
                cast.direction = cast.look;
                if (!spell.casterCentered()) {
                    var hit = p.level().clip(new ClipContext(cast.eye, cast.eye.add(cast.look.scale(range)),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                    cast.anchor = hit.getLocation();
                }
            }
        }
        if(!spell.due(age,cast.pulse))return false;
        var rule = CombatTargetingRules.phase(art.id(), 0);
        List<Entity> contacts;
        if (spell.projectile() && (cast.hand != null || !rule.has(CombatTargetingRules.Mode.LOCK))) {
            if (cast.shot == null) {
                var tuning = CombatTargetingRules.tuning(cast.growth.steps());
                if (!rule.has(CombatTargetingRules.Mode.GUIDE) && !rule.has(CombatTargetingRules.Mode.LOCK))
                    tuning = new CombatTargetingRules.Tuning(tuning.halfAngle(), 1, 0);
                double width = cast.growth.width(ElementalRules.number("aim_width", .05, 2)) * .6;
                if (cast.hand != null) width *= cast.hand.width();
                var color = new org.joml.Vector3f(art.red(), art.green(), art.blue());
                cast.shot = new CombatSeekingShot(cast.eye, cast.direction, cast.target, spell.range(), width,
                        Math.max(1, spell.recovery() - 1), spell.range(), tuning,
                        new net.minecraft.core.particles.DustParticleOptions(color, 1.1F));
            }
            var flight = cast.shot.advance(p, session, cast.hand != null ? 1 : spell.targets());
            contacts = flight.contacts().stream().map(CombatWaveResolver.Contact::target).toList();
            if (contacts.isEmpty() && !cast.shot.finished() && age < spell.totalTicks() - 2) return false;
            if (cast.hand != null) {
                cast.impact = contacts.isEmpty() ? flight.position() : flight.contacts().getFirst().position();
                if (spell.shape().equals("return")) cast.impact = p.position();
                if (spell.shape().equals("return") || spell.shape().equals("impact")) {
                    contacts = contacts.isEmpty()
                            ? LockedSwordTargets.inArray(p,session,cast.impact,spell.radius(),spell.targets())
                            : LockedSwordTargets.impact(p,session,contacts.getFirst(),cast.impact,spell.radius(),spell.targets());
                }
            }
        } else if (cast.hand != null && spell.shape().equals("ray")) {
            contacts = needles(p,session,art,cast);
        } else {
            contacts = targets(p, session, spell, cast);
        }
        cast.variantContact = null;
        int pulse=cast.pulse++;
        double scale = 1;
        if (spell.role().equals("burst")) {
            double bonus = HeartPassives.stackBonus(p, HeartPassives.elementalCharge(spell.element()),
                    ElementalRules.number("charge_bonus", 0, 1));
            scale = ElementalCharge.multiplier(cast.charges, bonus);
        }
        AttackMoveDefinition move=CombatDisciplines.scale(session.currentMove(), cast.growth.damage(), 0);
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
                if(cast.hand == null && !cast.masteryAwarded){cast.masteryAwarded=true;
                    com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.hit(p,art.id());}
                if (cast.variantContact == null) cast.variantContact = target;
                successes++;
                if(spell.harvest())ElementalEffects.harvest(p,target,spell.element());
                boolean converted = cast.hand == null && cast.sneakingAtStart && art.id().equals(WOOD_SEED)
                        && com.example.yuanxian.cultivation.technique.HeartTraitRuntime.convertWoodPulse(p,
                            ElementalEffects.pendingPulse(p, target, spell.element()), cast.fullPowerAtStart);
                if(spell.dot() && !converted)ElementalEffects.seed(p,target,spell.element(),cast.base);
                var owner=CombatTargets.owner(target);
                if(owner instanceof LivingEntity living) {
                    if (spell.element() == com.example.yuanxian.stats.DamageType.WATER && spell.slowTicks() > 0) {
                        ElementalEffects.waterChill(p, living, spell.slowTicks(), 0.15 * (spell.slowAmplifier() + 1));
                    } else if(spell.slowTicks()>0 && !CombatReactionService.isControlImmune(living)) {
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,spell.slowTicks(),spell.slowAmplifier(),false,false,true),p);
                        com.example.yuanxian.combat.foundation.ControlService.refreshSlow(living);
                    }
                    if(spell.armorBreak()>0)SwordArmorBreak.apply(living,spell.armorBreak(),spell.armorTicks());
                }
                if(spell.push()>0 && (!spell.shape().equals("return") || target.distanceToSqr(p) <= spell.radius()*spell.radius())) {
                    Vec3 center = spell.shape().equals("impact") ? cast.impact : p.position();
                    push(p,target,center,spell.push());
                }
                if (spell.element() == com.example.yuanxian.stats.DamageType.FIRE)
                    com.example.yuanxian.combat.session.GoldenCoreActions.onDirectFire(p, target, art.id());
            }
            if (cast.hand == null) LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} t={} result=hit art={} pulse={} target={} element={} charges={} harvest={} success={} damage={}",
                    CombatCaster.name(p),CombatCaster.level(p).getGameTime(),art.id(),pulse,target.getId(),spell.element().id(),cast.charges,harvest,result.successful(),result.actualDamage());
        }
        if(successes>0 && spell.gainsCharge() && !cast.charged) {cast.charged=true;ElementalEffects.gain(p,spell.element());}
        if (cast.hand == null) LoggerFactory.getLogger(ElementalActions.class).info("ELEMENTAL player={} result=pulse art={} pulse={} hits={}",CombatCaster.name(p),art.id(),pulse,successes);
        return true;
    }

    /** Sweep each needle separately. A wide target may intersect several rays, but takes one hit. */
    private static List<Entity> needles(LivingEntity caster, CombatSession session, ArtDefinition art, Cast cast) {
        var rays = new ArrayList<CombatWaveResolver.Contact>();
        int count = cast.hand.rays();
        Vec3 side = cast.direction.cross(new Vec3(0,1,0)).normalize();
        if (side.lengthSqr() < .01) side = Vec3.directionFromRotation(0, caster.getYRot() + 90);
        double spacing = ElementalRules.number("needle_spacing", .05, 2);
        double width = cast.growth.width(ElementalRules.number("aim_width",.05,2)) * .6 * cast.hand.width();
        var size = new Vec3(width,width,width);
        var dust = new DustParticleOptions(new org.joml.Vector3f(art.red(),art.green(),art.blue()),.82f);
        for (int i=0; i<count; i++) {
            var from = cast.eye.add(side.scale((i-(count-1)*.5)*spacing));
            if (!LockedSwordTargets.clear(caster,cast.eye,from)) continue;
            var end = from.add(cast.direction.scale(cast.spell.range()));
            var ray = CombatWaveResolver.resolve(caster,session,from,end,size,cast.spell.targets());
            rays.addAll(ray.contacts());
            for (int j=1; j<=12; j++) {
                var point = from.lerp(ray.position(),j/12.0);
                CombatCaster.level(caster).sendParticles(dust,point.x,point.y,point.z,1,0,0,0,0);
            }
        }
        rays.sort(Comparator.comparingDouble(CombatWaveResolver.Contact::fraction));
        if (!rays.isEmpty()) cast.impact = rays.getFirst().position();
        return CombatTargets.firstDistinct(rays, c -> CombatTargets.hitId(c.target()), cast.spell.targets())
                .stream().map(CombatWaveResolver.Contact::target).toList();
    }
    private static List<Entity> targets(LivingEntity p,CombatSession session,ElementalSpell spell,Cast cast) {
        if(spell.shape().equals("bolt"))return cast.target!=null && CombatHitResolver.legalTarget(p,cast.target,session)
                && LockedSwordTargets.within(p,cast.target,spell.range())&&LockedSwordTargets.visible(p,cast.target)
                ?List.of(cast.target):List.of();
        if(spell.shape().equals("field")||spell.shape().equals("burst")) {
            if(p.position().distanceToSqr(cast.anchor)>spell.range()*spell.range()
                    && (!cast.airborne || cast.eye.distanceToSqr(cast.anchor) > spell.range()*spell.range()+1e-5))return List.of();
            CombatDodgeService.areaShadows(p, cast.anchor, spell.radius());
            return LockedSwordTargets.inArray(p,session,cast.anchor,spell.radius(),spell.targets());
        }
        if(spell.shape().equals("cone")) {
            double radius = spell.footprintRadius();
            java.util.function.Predicate<AABB> cone = box -> box.getCenter().subtract(p.getEyePosition())
                    .normalize().dot(cast.direction) >= Math.cos(Math.toRadians(cast.growth.angle(120) / 2)) - 1e-8;
            CombatDodgeService.shadows(p, p.getEyePosition(), (actor, box) -> cone.test(box)
                    && box.getCenter().distanceToSqr(p.position().add(0, box.getYsize()/2, 0)) <= radius * radius);
            return LockedSwordTargets.inArray(p,session,p.position(),radius,spell.targets(), e -> cone.test(e.getBoundingBox()));
        }
        // Fixed initial ray, bounded by actual block collision at resolution as well as per-target LOS.
        Vec3 end=cast.eye.add(cast.direction.scale(spell.range()));
        var wall=p.level().clip(new ClipContext(cast.eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(wall.getType()==HitResult.Type.BLOCK)end=wall.getLocation();
        final Vec3 finalEnd=end;
        double width=cast.growth.width(ElementalRules.number("aim_width",.05,2));
        CombatDodgeService.shadows(p, cast.eye, (actor, box) -> box.inflate(width).clip(cast.eye, finalEnd).isPresent());
        var list=CombatCaster.level(p).getEntities(p,new AABB(cast.eye,end).inflate(width+1),e->CombatHitResolver.legalTarget(p,e,session)).stream()
                .filter(e->LockedSwordTargets.within(p,e,spell.range())&&LockedSwordTargets.visible(p,e)
                        && e.getBoundingBox().inflate(width).clip(cast.eye,finalEnd).isPresent()
                        && LockedSwordTargets.clear(p,cast.eye,e.getBoundingBox().getCenter()))
                .sorted(Comparator.comparingDouble((Entity e)->e.distanceToSqr(cast.eye)).thenComparingInt(Entity::getId)).toList();
        Set<Integer> seen=new HashSet<>();return list.stream().filter(e->seen.add(CombatTargets.hitId(e))).limit(spell.targets()).toList();
    }
    private static void push(LivingEntity p,Entity target,double strength) {
        push(p,target,p.position(),strength);
    }
    public static void push(LivingEntity p, Entity target, Vec3 center, double strength) {
        // Never move multipart parents, and keep the target's native knockback resistance.
        if(!(target instanceof LivingEntity living) || target instanceof net.neoforged.neoforge.entity.PartEntity<?>)return;
        if(com.example.yuanxian.combat.runtime.StaggerResistant.resists(living))return;
        if(target instanceof ServerPlayer defender && CombatDodgeService.isDodging(defender))return;
        if (!com.example.yuanxian.combat.foundation.ControlService.canControl(p,living)) return;
        var delta=target.position().subtract(center);
        if (delta.horizontalDistanceSqr() < 1e-6) delta=p.getLookAngle();
        living.knockback(strength,-delta.x,-delta.z);
        if(target instanceof ServerPlayer defender)defender.connection.send(new ClientboundSetEntityMotionPacket(defender));
    }
}
