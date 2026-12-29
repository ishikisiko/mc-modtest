package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.DisciplineRules;
import com.example.yuanxian.combat.session.GoldenCoreGeometry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static com.example.yuanxian.cultivation.fate.MartialFate.LINE;
import static com.example.yuanxian.cultivation.fate.MartialFate.WOUND;

public final class SpearFates {
    private static final List<Wound> WOUNDS = new ArrayList<>();
    private static final List<Line> LINES = new ArrayList<>();
    private static final DustParticleOptions SCAR = new DustParticleOptions(Vec3.fromRGB24(0xffb74c).toVector3f(), 1.05f);

    private SpearFates() {}

    /** 仅在招式已确认枪锋部位且实际扣血后调用。多部位目标共用一次冷却。 */
    public static void tip(LivingEntity actor, Entity contact) {
        var fate = WOUND.of(actor).orElse(null);
        if (fate == null || !MartialCombat.valid(actor, contact) || !MartialCombat.holding(actor, "spear")) return;
        var body = (LivingEntity) CombatTargets.owner(contact);
        var key = WOUND.id.withSuffix("/" + FateActors.identity(body));
        if (!WOUND.ready(actor, key) || WOUNDS.stream().anyMatch(w -> w.actor == actor && w.key.equals(key))) return;
        double trigger = separation(actor, body) + fate.effect("spear_wound_range");
        WOUNDS.add(new Wound(actor, contact, FateActors.level(actor), trigger * trigger,
                FateActors.now(actor) + (long) fate.effect("spear_wound_ticks"), key, fate));
    }

    private static double separation(LivingEntity actor, LivingEntity body) {
        return Math.sqrt(body.getBoundingBox().distanceToSqr(actor.position()));
    }

    private record Wound(LivingEntity actor, Entity contact, ServerLevel level, double triggerSquared,
                         long until, net.minecraft.resources.ResourceLocation key, FateDefinition fate) {
        boolean expired(long now) {
            if (now >= until || actor.level() != level || !MartialCombat.valid(actor, contact)
                    || WOUND.of(actor).isEmpty()) return true;
            var body = CombatTargets.owner(contact);
            Vec3 center = contact.getBoundingBox().getCenter();
            if (body.getBoundingBox().distanceToSqr(actor.position()) >= triggerSquared) {
                if (MartialCombat.strike(actor, contact, fate.effect("spear_wound_fraction"))) {
                    WOUND.start(actor, key, fate.effect("spear_wound_cooldown"));
                    MartialCombat.particles(actor, ParticleTypes.CRIT, center, 14, .28);
                }
                return true;
            }
            if (now % 4 == 0) {
                Vec3 eye = actor.getEyePosition();
                Vec3 surface = contact.getBoundingBox().clip(eye, center).orElse(center);
                Vec3 facing = eye.subtract(center).normalize();
                Vec3 mark = surface.add(facing.scale(.08));
                Vec3 slash = new Vec3(-facing.z, 1.4, facing.x).scale(.13);
                MartialCombat.trail(actor, SCAR, mark.subtract(slash), mark.add(slash));
                MartialCombat.particles(actor, ParticleTypes.ELECTRIC_SPARK, mark, 2, .04);
            }
            return false;
        }
    }

    public static void dodge(LivingEntity actor, DodgeDirection direction, Vec3 origin, Vec3 travel,
                             double distance, int duration) {
        if ((direction != DodgeDirection.LEFT && direction != DodgeDirection.RIGHT) || distance <= 0
                || !MartialCombat.holding(actor, "spear")) return;
        var fate = LINE.of(actor).orElse(null);
        if (fate == null || !LINE.ready(actor, LINE.id)) return;
        var forward = Vec3.directionFromRotation(0, actor.getYRot());
        var rules = DisciplineRules.get();
        Vec3 shoulder = origin.add(0, actor.getBbHeight() * .55, 0);
        Vec3 tip = shoulder.add(forward.scale((rules.spearMin() + rules.spearMax()) * .5));
        if (!GoldenCoreGeometry.clear(actor, shoulder, tip)) return;
        long now = FateActors.now(actor);
        LINES.add(new Line(actor, origin, tip, travel.multiply(1, 0, 1).normalize(), forward, distance,
                now + duration, now + (long) fate.effect("spear_line_ticks"), fate));
    }

    /** 先求敌人移动线段与防线平面的交点，再检查是否落在已经划出的那一段上。 */
    static boolean crosses(Vec3 before, Vec3 after, Vec3 start, Vec3 normal, Vec3 side,
                           double length, double halfWidth, double halfHeight) {
        double a = before.subtract(start).dot(normal);
        double b = after.subtract(start).dot(normal);
        if (a == 0 || a * b > 0) return false;
        Vec3 offset = before.lerp(after, a / (a - b)).subtract(start);
        double along = offset.dot(side);
        return Math.abs(offset.y) <= halfHeight && along >= -halfWidth && along <= length + halfWidth;
    }

    private static final class Line {
        final LivingEntity actor;
        final ServerLevel level;
        final Vec3 origin, tip, side, forward;
        final double distance;
        final long drawUntil, until;
        final FateDefinition fate;
        final Set<Integer> hit = new HashSet<>();
        final Map<Integer, Vec3> previous = new HashMap<>();
        double length;
        boolean blocked;

        Line(LivingEntity actor, Vec3 origin, Vec3 tip, Vec3 side, Vec3 forward, double distance,
             long drawUntil, long until, FateDefinition fate) {
            this.actor = actor;
            this.level = FateActors.level(actor);
            this.origin = origin;
            this.tip = tip;
            this.side = side;
            this.forward = forward;
            this.distance = distance;
            this.drawUntil = drawUntil;
            this.until = until;
            this.fate = fate;
        }

        boolean expired(long now) {
            if (now >= until || actor.level() != level || !FateActors.valid(actor) || LINE.of(actor).isEmpty()) return true;
            if (!blocked && now <= drawUntil && MartialCombat.holding(actor, "spear")) extend();
            if (length < .01) return blocked || now >= drawUntil;
            Vec3 end = tip.add(side.scale(length));
            if (now % 3 == 0) MartialCombat.trail(actor, ParticleTypes.GLOW, tip, end);
            Map<Integer, Vec3> current = new HashMap<>();
            for (Entity part : level.getEntities(actor, new AABB(tip, end).inflate(4),
                    e -> !hit.contains(CombatTargets.hitId(e)) && MartialCombat.enemy(actor, e))) {
                int id = CombatTargets.hitId(part);
                if (hit.contains(id)) continue;
                Vec3 center = part.getBoundingBox().getCenter();
                Vec3 before = previous.getOrDefault(part.getId(), center.add(part.getPosition(0).subtract(part.position())));
                current.put(part.getId(), center);
                if (!crosses(before, center, tip, forward, side, length, part.getBbWidth() * .5, part.getBbHeight() * .5))
                    continue;
                double along = Math.clamp(center.subtract(tip).dot(side), 0, length);
                Vec3 point = tip.add(side.scale(along));
                if (!GoldenCoreGeometry.clear(actor, tip, point) || !GoldenCoreGeometry.clear(actor, point, center)
                        || !MartialCombat.strike(actor, part, fate.effect("spear_line_multiplier"))) continue;
                hit.add(id);
                var target = (LivingEntity) CombatTargets.owner(part);
                MartialCombat.trail(actor, ParticleTypes.ELECTRIC_SPARK, point, center);
                if (MartialCombat.boss(target)) CombatReactionService.parry(target, actor, MartialRules.get().lineBossPoise());
                else {
                    double push = MartialCombat.displacement(actor, target, fate.effect("spear_line_push_range"));
                    Vec3 away = forward.scale(Math.signum(before.subtract(tip).dot(forward)));
                    if (push > 0) MartialCombat.move(target, away.scale(push));
                }
                if (hit.size() >= fate.effect("spear_line_targets")) return true;
            }
            previous.clear();
            previous.putAll(current);
            return false;
        }

        private void extend() {
            double traveled = Math.min(distance, actor.position().subtract(origin).dot(side));
            if (traveled <= Math.max(.01, length)) return;
            Vec3 end = tip.add(side.scale(traveled));
            var block = GoldenCoreGeometry.clip(actor, tip, end);
            blocked = block == null || block.getType() == HitResult.Type.BLOCK;
            if (block == null) return;
            double next = blocked ? Math.max(0, tip.distanceTo(block.getLocation()) - .01) : traveled;
            if (next <= Math.max(.01, length)) return;
            if (length == 0) LINE.start(actor, LINE.id, fate.effect("spear_line_cooldown"));
            length = next;
        }
    }

    static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        WOUNDS.removeIf(w -> w.expired(now));
        LINES.removeIf(line -> line.expired(now));
    }

    static void clear() {
        WOUNDS.clear();
        LINES.clear();
    }
}
