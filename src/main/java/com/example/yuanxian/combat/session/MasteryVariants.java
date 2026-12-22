package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.RealmArtTimeline.Footprint;
import com.example.yuanxian.combat.art.RealmArtTimeline.Form;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatDisciplines;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData.Route;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData.Rule;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class MasteryVariants {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(MasteryVariants.class);
    private static final List<Pending> PENDING = new ArrayList<>();
    private MasteryVariants() { }

    static Route route(ArtDefinition art, boolean field, boolean multi) {
        return TechniqueVariantData.route(art.id()).orElseGet(() -> art.elementType().isPresent()
                ? new Route("elemental", field ? "field" : multi ? "finish" : "direct") : null);
    }

    static boolean fire(LivingEntity caster, ArtDefinition art, CombatSession original, TechniqueCombatGrowth growth,
                        Route route, Vec3 origin, Vec3 direction, double originalRange, double originalAngle, double originalHeight,
                        boolean single, Entity contact, Vec3 impactPoint, Entity spearTip, double multiplier, double elementalBase) {
        if (!growth.mastered() || route == null || single && contact == null) return false;
        var rule = TechniqueVariantData.rule(route);
        String shape = rule.shape();
        if (shape.isEmpty() || shape.equals("impact") && impactPoint == null) return false;
        Vec3 from = shape.equals("impact") ? impactPoint : origin;
        if (from == null || direction.lengthSqr() < 1e-9) return false;
        boolean directed = !route.family().equals("fist") && route.form() != null && !route.form().equals("field");
        Vec3 forward = directed ? direction.normalize() : direction.multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < 1e-9) return false;
        double yaw = Math.toDegrees(Math.atan2(-forward.x, forward.z));
        double reach = shape.equals("impact") ? rule.get("radius") : Math.min(rule.get("cap"), originalRange + rule.get("extra"));
        if (reach <= 0) return false;
        double height = rule.get("height") > 0 ? rule.get("height") : originalHeight;
        var session = new CombatSession(original.style());
        var move = art.move(0, 1);
        var level = CombatCaster.level(caster);
        session.startExternal(move, level.getGameTime(), BuiltInRegistries.ITEM.getKey(caster.getMainHandItem().getItem()),
                level.dimension().location(), (float) yaw, original.paidArt(), original.heartContact());

        var effect = new Pending(caster, caster.getMainHandItem(), CombatCaster.slot(caster), art, session, move,
                rule, route, from, forward, yaw, originalAngle, height, reach, multiplier, elementalBase, single ? contact : null, spearTip,
                level.getGameTime() + rule.whole("delay"));
        if (rule.get("delay") > 0 || shape.equals("wave")) {
            if (PENDING.size() >= 512 || PENDING.stream().filter(p -> p.caster == caster).count() >= 4) return false;
            PENDING.add(effect);
            if (rule.get("delay") > 0) effect.draw(from, reach);
        } else effect.area();
        return true;
    }

    static void tick(MinecraftServer server) {
        for (var effect : List.copyOf(PENDING)) {
            if (effect.caster.getServer() != server || !effect.valid()) { PENDING.remove(effect); continue; }
            if (CombatCaster.level(effect.caster).getGameTime() < effect.due) continue;
            if (effect.rule.shape().equals("wave")) {
                if (effect.wave()) PENDING.remove(effect);
            } else {
                PENDING.remove(effect);
                effect.area();
            }
        }
    }

    static void stop(CombatSession.HeartContact cast, String reason) {
        // 后续动作的打断不能误删上一招正常收招后仍在飞行的派生波。
        PENDING.removeIf(effect -> {
            if (effect.session.heartContact() != cast) return false;
            if (!effect.rule.shape().equals("wave")) return true;
            boolean completed = "COMPLETED".equals(reason);
            LOG.debug("MASTERY_WAVE art={} action={} continue={}", effect.art.id(), reason, completed);
            return !completed;
        });
    }

    static void forget(UUID actor) { PENDING.removeIf(p -> p.caster.getUUID().equals(actor)); }
    static void clear() { PENDING.clear(); }

    private static final class Pending {
        final LivingEntity caster;
        final ItemStack held;
        final int slot;
        final ArtDefinition art;
        final CombatSession session;
        final AttackMoveDefinition move;
        final Rule rule;
        final Route route;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        final Vec3 origin, direction;
        final double yaw, angle, height, reach, multiplier, elementalBase;
        final Entity locked, tip;
        final long due;
        Vec3 position;
        double traveled;
        int hits;

        Pending(LivingEntity caster, ItemStack held, int slot, ArtDefinition art, CombatSession session,
                AttackMoveDefinition move, Rule rule, Route route, Vec3 origin, Vec3 direction, double yaw, double angle, double height,
                double reach, double multiplier, double elementalBase, Entity locked, Entity tip, long due) {
            this.caster = caster; this.held = held; this.slot = slot; this.art = art; this.session = session;
            this.move = move; this.rule = rule; this.route = route; this.origin = origin; this.direction = direction;
            this.yaw = yaw; this.angle = angle; this.height = height; this.reach = reach; this.multiplier = multiplier;
            this.elementalBase = elementalBase; this.locked = locked; this.tip = tip; this.due = due;
            dimension = caster.level().dimension();
            position = origin.add(0, Math.min(1, height * .65), 0);
        }
        boolean valid() {
            return CombatCaster.active(caster) && caster.getMainHandItem() == held
                    && CombatCaster.slot(caster) == slot && caster.level().dimension().equals(dimension);
        }
        boolean candidate(Entity target) {
            return (locked == null || CombatTargets.hitId(locked) == CombatTargets.hitId(target))
                    && CombatHitResolver.legalTarget(caster, target, session);
        }
        void strike(Entity target) {
            if (!valid() || hits >= rule.whole("targets") || !candidate(target)
                    || !session.markAttempted(CombatTargets.hitId(target))) return;
            double scale = rule.get("damage");
            if (hits == 0 && tip != null && rule.get("tip") > 0 && CombatTargets.hitId(tip) == CombatTargets.hitId(target))
                scale = rule.get("tip");
            else if (hits > 0 && rule.get("other") > 0) scale = rule.get("other");
            var struck = CombatDisciplines.scale(move, scale * multiplier / move.damageMultiplier(), 0);
            var source = art.elementType().map(element -> ElementalRules.source(caster, element)).orElse(null);
            TechniqueGrowthRuntime.withCombatAction(session.heartContact(), () -> {
                var result = CombatDamageService.applyMasteryVariant(caster, target, struck, session,
                        RealmArtCombat.pvpDamage(caster, target), source, elementalBase);
                if (result.successful()) hits++;
            });
        }

        boolean wave() {
            double distance = Math.min(rule.get("speed"), reach - traveled);
            if (distance <= 0 || hits >= rule.whole("targets")) return true;
            Vec3 extents = CombatWaveResolver.extents(direction, (float) yaw, rule.get("width") * .5, height * .5);
            var result = CombatWaveResolver.resolve(caster, session, position,
                    position.add(direction.scale(distance)), extents, Math.max(1, rule.whole("targets") - hits));
            for (var contact : result.contacts()) strike(contact.target());
            traveled += position.distanceTo(result.position());
            position = result.position();
            var lateral = new Vec3(direction.z, 0, -direction.x);
            for (int i = -2; i <= 2; i++) particle(position.add(lateral.scale(i * rule.get("width") / 4)));
            if (!result.blocked() && traveled < reach - .001 && hits < rule.whole("targets")) return false;
            LOG.debug("MASTERY_WAVE art={} stop={} position={} hits={}", art.id(),
                    result.blocked() ? "WALL" : hits >= rule.whole("targets") ? "TARGETS" : "RANGE", position, hits);
            return true;
        }

        List<Footprint> parts() {
            double width = rule.get("width");
            return switch (rule.shape()) {
                case "line" -> List.of(new Footprint(Form.LINE, 0, 0, reach, width, 0));
                case "cross" -> List.of(new Footprint(Form.LINE, 0, -reach, reach * 2, width, 0),
                        new Footprint(Form.LINE, -reach, 0, reach * 2, width, 90));
                case "fan" -> List.of(new Footprint(Form.FAN, 0, 0, reach,
                        angle > 0 ? Math.min(150, angle + rule.get("angle")) : rule.get("line_angle"), 0));
                default -> List.of(new Footprint(Form.DISC, 0, 0, reach, 0, 0));
            };
        }
        void area() {
            var plane = new RealmArtGeometry.Plane(origin, yaw, com.example.yuanxian.combat.runtime.CombatAim.pitch(direction));
            double lower = rule.shape().equals("impact") || route.family().equals("fist") ? -height * .5 : -.25;
            double upper = lower < -.25 ? height * .5 : height;
            var area = new RealmArtGeometry.Area(plane, parts(), List.of(), lower, upper);
            var world = CombatCaster.level(caster);
            com.example.yuanxian.combat.runtime.CombatDodgeService.shadows(caster,
                    origin.add(0, Math.min(.65, height * .4), 0),
                    (actor, box) -> hits < rule.whole("targets") && candidate(actor) && area.contact(box) != null);
            var targets = world.getEntities(caster, area.bounds(),
                    target -> candidate(target) && area.contact(target) != null
                        && RealmArtGeometry.clear(caster, origin.add(0, Math.min(.65, height * .4), 0), target.getBoundingBox().getCenter()));
            targets.sort(Comparator.<Entity>comparingDouble(t -> rule.shape().equals("line")
                    ? t.getBoundingBox().getCenter().subtract(origin).dot(direction) : t.distanceToSqr(origin))
                    .thenComparingInt(Entity::getId));
            for (var target : targets) {
                if (hits >= rule.whole("targets")) break;
                strike(target);
            }
            draw(origin, reach);
        }
        void draw(Vec3 at, double range) {
            var plane = new RealmArtGeometry.Plane(at, yaw);
            if (rule.shape().equals("line") || rule.shape().equals("cross")) {
                for (var part : parts()) for (int i = 0; i <= 12; i++) particle(plane.world(part.at(i * part.a() / 12, 0)).add(0, .65, 0));
                return;
            }
            double arc = rule.shape().equals("fan") ? parts().getFirst().b() : 360;
            for (int i = 0; i < 18; i++) {
                double rad = Math.toRadians(-arc / 2 + i * arc / 17);
                var point = plane.world(new Vec3(Math.sin(rad) * range, .15, Math.cos(rad) * range));
                if (RealmArtGeometry.clear(caster, at.add(0, .15, 0), point)) particle(point);
            }
        }
        void particle(Vec3 point) {
            var type = switch (route.family()) {
                case "sword" -> ParticleTypes.SWEEP_ATTACK;
                case "spear" -> ParticleTypes.CRIT;
                case "fist" -> ParticleTypes.CLOUD;
                default -> ParticleTypes.END_ROD;
            };
            var level = CombatCaster.level(caster);
            if (level.hasChunkAt(net.minecraft.core.BlockPos.containing(point)))
                level.sendParticles(type, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }
}
