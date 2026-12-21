package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.RealmArtTimeline.Footprint;
import com.example.yuanxian.combat.elemental.ElementalActions;
import com.example.yuanxian.combat.elemental.ElementalEffects;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.elemental.ElementalSpell;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Finite effects left by a resolved spell. No block placement, entity AI or independent action clock. */
final class ElementalFields {
    private record Key(UUID owner, ResourceLocation art) {}
    private record Vine(LivingEntity owner, ServerLevel level, Vec3 root, long until) {}
    private static final Map<Key, Circle> CIRCLES = new HashMap<>();
    private static final Map<Key, Wall> WALLS = new HashMap<>();
    private static final Map<UUID, List<Vine>> VINES = new HashMap<>();

    private ElementalFields() {}

    static void vine(LivingEntity owner, Vec3 point) {
        Vec3 root = GoldenCoreGeometry.ground(owner,point);
        if (root == null || !RealmArtGeometry.clear(owner,owner.getEyePosition(),root.add(0,.6,0))) return;
        var vines = VINES.computeIfAbsent(owner.getUUID(), ignored -> new ArrayList<>());
        vines.removeIf(vine -> vine.root().distanceToSqr(root) < 1);
        int limit = ElementalRules.integer("maximum_vines",1,32);
        if (vines.size() >= limit) vines.removeFirst();
        vines.add(new Vine(owner,CombatCaster.level(owner),root,
                ElementalEffects.clock(owner)+ElementalRules.integer("vine_duration_ticks",1,400)));
    }

    static List<Vec3> roots(LivingEntity owner) {
        long now = ElementalEffects.clock(owner);
        return VINES.getOrDefault(owner.getUUID(),List.of()).stream()
                .filter(v -> v.owner() == owner && v.level() == owner.level() && v.until() > now)
                .map(Vine::root).toList();
    }

    static void circle(LivingEntity caster, ArtDefinition art, ElementalSpell spell, Vec3 start, double base) {
        String duration = spell.role().equals("aura") ? "fire_ring_ticks"
                : spell.element() == DamageType.WATER ? "water_pool_ticks" : "fire_trail_ticks";
        var field = new Circle(caster,art,spell,start,base,ElementalEffects.clock(caster)+ElementalRules.integer(duration,1,400));
        CIRCLES.put(new Key(caster.getUUID(),art.id()),field);
    }

    static void wall(LivingEntity caster, ArtDefinition art, RealmArtGeometry.Area area, Footprint line, String duration) {
        WALLS.put(new Key(caster.getUUID(),art.id()),new Wall(caster,CombatCaster.level(caster),art,
                caster.getEyePosition(),area.plane(),line,ElementalEffects.clock(caster)+ElementalRules.integer(duration,1,400)));
    }

    private static boolean valid(LivingEntity caster, ServerLevel level, long now, long until) {
        return now < until && caster.level() == level && CombatCaster.active(caster);
    }

    static void tick(long now) {
        boolean draw = now % ElementalRules.integer("field_particle_ticks",1,20) == 0;
        for (var key : List.copyOf(CIRCLES.keySet())) {
            var circle = CIRCLES.get(key);
            if (circle == null) continue;
            if (!valid(circle.caster,circle.level,now,circle.until)) CIRCLES.remove(key);
            else circle.tick(now,draw);
        }
        WALLS.values().removeIf(w -> !valid(w.caster,w.level,now,w.until));
        for (var wall : List.copyOf(WALLS.values())) wall.tick(draw);
        VINES.values().removeIf(vines -> {
            vines.removeIf(v -> !valid(v.owner,v.level,now,v.until));
            if (draw) for (var vine : vines) {
                var root = vine.root;
                if (vine.level.hasChunkAt(BlockPos.containing(root)))
                    vine.level.sendParticles(ParticleTypes.HAPPY_VILLAGER,root.x,root.y+.45,root.z,2,.18,.4,.18,0);
            }
            return vines.isEmpty();
        });
    }

    private static List<LivingEntity> enemies(LivingEntity caster, AABB bounds, Vec3 origin) {
        return caster.level().getEntitiesOfClass(LivingEntity.class,bounds,
                        target -> target != caster && target.isAttackable() && !target.isRemoved()
                                && CombatActors.mayHarm(caster,target) && !CombatDodgeService.isDodging(target))
                .stream().sorted(Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(origin))
                        .thenComparingInt(LivingEntity::getId)).toList();
    }

    private static final class Circle {
        final LivingEntity caster;
        final ServerLevel level;
        final ArtDefinition art;
        final ElementalSpell spell;
        final Vec3 start;
        final double base;
        final long until;
        final Map<UUID,Long> touched = new HashMap<>();
        boolean awarded;

        Circle(LivingEntity caster, ArtDefinition art, ElementalSpell spell, Vec3 start, double base, long until) {
            this.caster = caster;
            this.level = CombatCaster.level(caster);
            this.art = art;
            this.spell = spell;
            this.start = start;
            this.base = base;
            this.until = until;
        }

        void tick(long now, boolean draw) {
            Vec3 center = spell.role().equals("aura") ? caster.position() : start;
            if (!level.hasChunkAt(BlockPos.containing(center))) return;
            if (draw) GoldenCoreGeometry.markRing(caster,art,center,spell.radius(),false);
            var box = new AABB(center,center).inflate(spell.radius(),2.5,spell.radius());
            for (var target : enemies(caster,box,center)) {
                if (!CombatCaster.active(caster)) break;
                var last = touched.get(target.getUUID());
                if (last == null && touched.size() >= spell.targets()) continue;
                if (last != null && now-last < ElementalRules.integer("field_repeat_ticks",1,60)) continue;
                if (!GoldenCoreGeometry.withinRadius(center,target.getBoundingBox(),spell.radius())
                        || !RealmArtGeometry.clear(caster,center.add(0,.65,0),target.getBoundingBox().getCenter())) continue;
                if (spell.element() == DamageType.WATER) {
                    if (!ControlService.slow(caster,target,art.id(),spell.slowTicks(),
                            ElementalRules.number("water_pool_slow",.01,1))) continue;
                } else {
                    if (last == null) {
                        float damage = StatsRuntime.outgoing(caster,base,spell.damage()*RealmArtCombat.pvpDamage(caster,target));
                        if (!CombatDamageService.hurtElementalTick(caster,target,
                                ElementalRules.source(caster,DamageType.FIRE),damage)) continue;
                    }
                    ElementalActions.push(caster,target,center,spell.push());
                }
                touched.put(target.getUUID(),now);
                if (!awarded) {
                    awarded = true;
                    TechniqueGrowthRuntime.hit(caster,art.id());
                }
            }
        }
    }

    /** Use the actual released line, including its authored turn and any growth-scaled width. */
    private record Wall(LivingEntity caster, ServerLevel level, ArtDefinition art, Vec3 eye, RealmArtGeometry.Plane plane,
                        Footprint line, long until) {
        void tick(boolean draw) {
            Vec3 from = plane.world(line.start()), to = plane.world(line.at(line.a(),0));
            if (draw) {
                for (int i=0; i<=line.a(); i++) {
                    Vec3 at = plane.world(line.at(i,0)).add(0,.65,0);
                    if (RealmArtGeometry.clear(caster,eye,at))
                        level.sendParticles(ParticleTypes.FLAME,at.x,at.y,at.z,3,.14,.48,.14,.015);
                }
            }
            int limit = ElementalRules.integer("field_target_limit",1,32);
            var bounds = new AABB(from,to).inflate(line.b()*.5,2.5,line.b()*.5);
            for (var target : enemies(caster,bounds,plane.world(line.center()))) {
                Vec3 local = plane.local(target.position());
                if (!line.contains(local,target.getBbWidth()*.5)) continue;
                Vec3 near = plane.world(line.at(Math.clamp(line.along(local),0,line.a()),0));
                if (!RealmArtGeometry.clear(caster,eye,near.add(0,.65,0))
                        || !RealmArtGeometry.clear(caster,near.add(0,.65,0),target.getBoundingBox().getCenter())) continue;
                if (ControlService.isRooted(target) || !ControlService.root(caster,target,art.id(),
                        ElementalRules.integer("wall_hold_ticks",1,80))) continue;
                ElementalActions.push(caster,target,near,ElementalRules.number("wall_push",.01,2));
                if (--limit == 0) break;
            }
        }
    }

    static void forget(UUID id) {
        CIRCLES.keySet().removeIf(key -> key.owner().equals(id));
        WALLS.keySet().removeIf(key -> key.owner().equals(id));
        VINES.remove(id);
    }

    static void clear() {
        CIRCLES.clear();
        WALLS.clear();
        VINES.clear();
    }
}
