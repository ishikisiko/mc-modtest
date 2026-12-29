package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.combat.runtime.StaggerResistant;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.combat.session.GoldenCoreGeometry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import static com.example.yuanxian.cultivation.fate.MartialFate.COURAGE;
import static com.example.yuanxian.cultivation.fate.MartialFate.STRENGTH;

public final class FistFates {
    private record Pair(LivingEntity fighter, LivingEntity enemy) {}
    private record Opening(Entity contact, long at) {}
    private static final Map<Pair, Opening> OPENINGS = new HashMap<>();
    private static final Map<LivingEntity, Flight> FLIGHTS = new HashMap<>();

    private FistFates() {}

    /** 返回 true 时整段轰飞接管收尾的击退，命中顿帧仍走原逻辑。 */
    public static boolean basicHit(LivingEntity actor, Entity contact, CombatSession session, DamageSource source) {
        if (session.isExternal() || !session.hasActiveAction() || !MartialCombat.valid(actor, contact)) return false;
        var target = (LivingEntity) CombatTargets.owner(contact);
        if (COURAGE.of(actor).isPresent() && COURAGE.ready(actor, COURAGE.id))
            OPENINGS.put(new Pair(actor, target), new Opening(contact, FateActors.now(actor)));
        if (!session.isFinisher()) return false;
        var fate = STRENGTH.of(actor).orElse(null);
        if (fate == null || !STRENGTH.ready(actor, STRENGTH.id)) return false;
        if (MartialCombat.boss(target)) {
            STRENGTH.start(actor, STRENGTH.id, fate.effect("fist_launch_cooldown"));
            MartialCombat.strike(actor, contact, fate.effect("fist_boss_fraction"));
            return true;
        }
        double distance = MartialCombat.displacement(actor, target, fate.effect("fist_launch_range"));
        if (distance <= 0 || ControlService.isPoised(target)) return false;
        STRENGTH.start(actor, STRENGTH.id, fate.effect("fist_launch_cooldown"));
        FLIGHTS.put(target, new Flight(actor, target, source, Vec3.directionFromRotation(0, session.facingYaw()), distance, fate));
        return true;
    }

    static boolean inWindow(long hit, long now, int ticks) {
        return now >= hit && now - hit <= ticks;
    }

    /** 护身服务已经验证来袭方向、近战来源和当前防御状态。 */
    public static boolean counter(LivingIncomingDamageEvent event, LivingEntity enemy, DoubleSupplier cap) {
        var actor = event.getEntity();
        if (OPENINGS.isEmpty()) return false;
        var opening = OPENINGS.get(new Pair(actor, enemy));
        if (opening == null || !MartialCombat.holding(actor, "fist") || !MartialCombat.valid(actor, opening.contact)) return false;
        var fate = COURAGE.of(actor).orElse(null);
        if (fate == null || !inWindow(opening.at, FateActors.now(actor), (int) fate.effect("fist_parry_ticks"))
                || !COURAGE.ready(actor, COURAGE.id)) return false;
        float prevented = Math.min(event.getAmount(), (float) cap.getAsDouble());
        if (prevented <= 0) return false;
        COURAGE.start(actor, COURAGE.id, fate.effect("fist_parry_cooldown"));
        OPENINGS.keySet().removeIf(pair -> pair.fighter == actor);
        if (prevented >= event.getAmount()) event.setCanceled(true);
        else event.setAmount(event.getAmount() - prevented);
        MartialCombat.strike(actor, opening.contact, fate.effect("fist_parry_limit"), prevented);
        MartialCombat.particles(actor, ParticleTypes.ENCHANTED_HIT, actor.getEyePosition().add(actor.getLookAngle()), 14, .25);
        return true;
    }

    private static final class Flight {
        final LivingEntity actor, body;
        final ServerLevel level;
        final DamageSource source;
        final Vec3 direction;
        final double distance;
        final FateDefinition fate;
        final Set<Integer> hit = new HashSet<>();
        double traveled;
        boolean crashed;

        Flight(LivingEntity actor, LivingEntity body, DamageSource source, Vec3 direction, double distance, FateDefinition fate) {
            this.actor = actor;
            this.body = body;
            this.level = FateActors.level(actor);
            this.source = source;
            this.direction = direction;
            this.distance = distance;
            this.fate = fate;
        }

        boolean finished() {
            if (actor.level() != level || !MartialCombat.valid(actor, body) || STRENGTH.of(actor).isEmpty()
                    || body.isPassenger() || body.isVehicle() || CombatDodgeService.isDodging(body)
                    || ControlService.isRooted(body) || ControlService.isPoised(body)
                    || StaggerResistant.resists(body) || CombatReactionService.isControlImmune(body)) return true;
            if (CombatReactionService.isFrozen(body)) return false;
            if (traveled == 0) HeavyHandRuntime.launched(body, direction, source);
            var rules = MartialRules.get();
            double step = Math.min(distance - traveled, rules.launchSpeed());
            double height = arc(traveled + step, distance) - arc(traveled, distance);
            Vec3 request = direction.scale(step).add(0, height * rules.launchLift(), 0);
            AABB initial = body.getBoundingBox();
            body.setDeltaMovement(Vec3.ZERO);
            Vec3 actual = MartialCombat.move(body, request);
            MartialCombat.particles(actor, ParticleTypes.POOF, body.getBoundingBox().getCenter(), 3, .16);
            boolean wall = actual.dot(direction) < step - .001;
            if (actual.horizontalDistanceSqr() > 1e-6) collide(initial, actual);
            if (wall && body.horizontalCollision) crash();
            traveled += step;
            return wall || traveled >= distance - 1e-6 || !body.isAlive();
        }

        /** 按本帧真实移动的包围盒扫掠，并按遇到的先后结算。墙后的目标不会进入扫掠范围。 */
        void collide(AABB initial, Vec3 delta) {
            if (hit.size() >= fate.effect("fist_crash_targets")) return;
            Vec3 from = initial.getCenter(), to = from.add(delta);
            Vec3 half = new Vec3(initial.getXsize(), initial.getYsize(), initial.getZsize()).scale(.5);
            var contacts = new ArrayList<CombatWaveResolver.Contact>();
            for (Entity part : level.getEntities(body, initial.expandTowards(delta), e -> MartialCombat.enemy(actor, e))) {
                if (hit.contains(CombatTargets.hitId(part)) || CombatTargets.owner(part) == body) continue;
                CombatWaveResolver.contact(from, to, half, part.getBoundingBox()).ifPresent(t ->
                        contacts.add(new CombatWaveResolver.Contact(part, t, from.lerp(to, t))));
            }
            contacts.sort(Comparator.comparingDouble(CombatWaveResolver.Contact::fraction));
            for (var contact : contacts) {
                var part = contact.target();
                int id = CombatTargets.hitId(part);
                if (hit.contains(id) || !GoldenCoreGeometry.clear(actor, contact.position(), part.getBoundingBox().getCenter())
                        || !MartialCombat.strike(actor, part, fate.effect("fist_crash_fraction"))) continue;
                hit.add(id);
                crash();
                if (hit.size() >= fate.effect("fist_crash_targets") || !body.isAlive()) break;
            }
        }

        void crash() {
            if (crashed) return;
            crashed = true;
            MartialCombat.strike(actor, body, fate.effect("fist_crash_fraction"));
            MartialCombat.particles(actor, ParticleTypes.CRIT, body.getBoundingBox().getCenter(), 15, .35);
        }
    }

    static double arc(double traveled, double distance) {
        double progress = traveled / distance;
        return 4 * progress * (1 - progress);
    }

    static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        OPENINGS.entrySet().removeIf(entry -> {
            var actor = entry.getKey().fighter;
            return !FateActors.valid(actor) || !MartialCombat.holding(actor, "fist")
                    || COURAGE.of(actor).filter(fate -> inWindow(entry.getValue().at, now,
                            (int) fate.effect("fist_parry_ticks"))).isEmpty();
        });
        for (var flight : List.copyOf(FLIGHTS.values()))
            if (flight.finished()) FLIGHTS.remove(flight.body, flight);
    }

    static void clear() {
        OPENINGS.clear();
        FLIGHTS.clear();
    }
}
