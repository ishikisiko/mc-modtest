package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.elemental.ElementalActions;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.combat.session.GoldenCoreGeometry;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 每个境界的剑形各有一条真实飞行轨迹。只有刺出和回旋时的扫掠段能伤人。 */
final class SwordBlade {
    private enum Motion { FOLLOW, FLANK, WINDUP, THRUST, SWEEP, REPELLED }

    final SwordSpirit spirit;
    private final ServerPlayer owner;
    private final FateReworkRules.Sword rules;
    private final int form;
    private final boolean echo;
    private final double speed;
    private final Set<Integer> touched = new HashSet<>();
    private Motion motion = Motion.FOLLOW;
    private Vec3 center, direction, end, origin;
    private long until, nextStrike;
    private int blockedTicks, swingTicks;
    private double angle;
    private boolean sweeping, catching;

    SwordBlade(SwordSpirit spirit, int form) {
        this.spirit = spirit;
        this.owner = spirit.owner;
        this.rules = spirit.rules;
        this.form = form;
        this.echo = form != spirit.form;
        this.speed = FateReworkRules.get().stages().get(form).speed();
        this.center = home();
        this.direction = rest();
        this.nextStrike = spirit.now() + (echo ? (form + 1L) * rules.interceptTicks() : 0);
    }

    Vec3 center() { return center; }
    boolean canCast() { return motion == Motion.FOLLOW; }
    boolean fighting() { return motion != Motion.FOLLOW || center.distanceToSqr(home()) > rules.flank() * rules.flank(); }

    SwordSpiritNetwork.Blade snapshot() {
        return new SwordSpiritNetwork.Blade(form, center, CombatAim.yaw(direction, owner.getYRot()), CombatAim.pitch(direction),
                motion == Motion.THRUST || motion == Motion.SWEEP || motion == Motion.REPELLED);
    }

    private Vec3 home() {
        double phase = echo ? form * Math.PI / 2 + spirit.now() * .045 : 0;
        Vec3 side = Vec3.directionFromRotation(0, owner.getYRot() + 90 + (float) Math.toDegrees(phase));
        double distance = echo ? rules.flank() : rules.side();
        var point = owner.position().add(side.scale(distance)).add(0,
                Math.min(owner.getBbHeight(), rules.height()) + .075 * Math.sin(spirit.now() * .095 + form), 0);
        var eye = owner.getEyePosition();
        var block = GoldenCoreGeometry.clip(owner, eye, point);
        if (block == null) return eye;
        return block.getType() == HitResult.Type.MISS ? point : eye.lerp(block.getLocation(), .75);
    }

    private Vec3 rest() { return Vec3.directionFromRotation(-73, owner.getYRot()); }

    void reset() {
        if (motion != Motion.REPELLED) motion = Motion.FOLLOW;
        touched.clear();
        catching = sweeping = false;
    }

    void castAt(Vec3 focus, Vec3 facing) {
        center = focus;
        turn(facing);
    }

    private void turn(Vec3 toward) {
        direction = CombatAim.turn(direction, toward, rules.turnDegrees());
    }

    private void glide(Vec3 destination, Vec3 facing) {
        Vec3 delta = destination.subtract(center);
        Vec3 next = delta.length() <= speed ? destination : center.add(delta.normalize().scale(speed));
        turn(facing);
        if (CombatTargetLock.clear(owner, center, next)) {
            center = next;
            blockedTicks = 0;
        } else if (++blockedTicks >= rules.obscuredTicks()) {
            // 主人穿门、瞬移或离开加载范围时，只在肩边重聚，不扫过中间的墙。
            center = home();
            blockedTicks = 0;
            reset();
        }
    }

    private void follow() {
        var seat = home();
        var delta = seat.subtract(center);
        glide(seat, delta.lengthSqr() > speed * speed ? delta : rest());
    }

    void tick(LivingEntity enemy, boolean defend) {
        if (center.distanceToSqr(owner.position()) > Math.pow(spirit.stage.reach() + rules.overshoot() + speed, 2)) {
            reset();
            center = home();
        }
        switch (motion) {
            case REPELLED -> {
                if (spirit.now() < until) {
                    glide(end, direction.reverse());
                    return;
                }
                resetAfterFlight();
            }
            case THRUST -> { thrust(); return; }
            case SWEEP -> { sweep(); return; }
            default -> { }
        }
        if (motion == Motion.WINDUP) {
            if (spirit.now() >= until) launch();
            else turn(end.subtract(center));
            return;
        }
        if (motion == Motion.FLANK) {
            if (enemy != null && spirit.now() < until && center.distanceToSqr(end) > speed * speed) {
                glide(end, end.subtract(center));
                return;
            }
            begin(enemy, false);
            return;
        }
        if (enemy == null || spirit.now() < nextStrike || !echo && !spirit.strikeReady()) {
            follow();
            return;
        }
        if (defend && owner.distanceToSqr(center) > rules.flank() * rules.flank()) {
            follow();
            return;
        }
        var part = spirit.aim(enemy, center);
        if (part == null || !spirit.mayStrike(part, center)) {
            follow();
            return;
        }
        if (!echo && form >= 1 && (defend || !spirit.directed() && spirit.crowded())
                && enemy.distanceToSqr(owner) <= rules.sweepRadius() * rules.sweepRadius()) {
            if (center.distanceToSqr(owner.getBoundingBox().getCenter()) > rules.sweepRadius() * rules.sweepRadius()) {
                follow();
                return;
            }
            sweeping = true;
        } else if (form >= 1 && !defend && flank(enemy, part)) return;
        begin(enemy, defend || form >= 1 && SwordSpirit.casting(enemy));
    }

    /** 从敌人侧面绕到盾后，或赶到被击飞目标的外侧往回斩。绕路两段都要通。 */
    private boolean flank(LivingEntity enemy, Entity part) {
        Vec3 toEnemy = enemy.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
        boolean airborne = !enemy.onGround() && enemy.getDeltaMovement().dot(toEnemy) > rules.chaseSpeed();
        boolean guarding = CombatGuardService.held(enemy) || enemy.isBlocking();
        if (!airborne && !guarding) return false;
        Vec3 forward = airborne ? toEnemy.reverse() : Vec3.directionFromRotation(0, enemy.getYRot());
        Vec3 contact = CombatTargetLock.point(part);
        if (center.subtract(contact).dot(forward) < 0) {
            catching = airborne;
            return false;
        }
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        for (int sign : new int[]{1, -1}) {
            Vec3 around = contact.add(side.scale(sign * rules.flank())).subtract(forward.scale(rules.flank()));
            if (airborne) around = around.add(enemy.getDeltaMovement().scale(rules.interceptTicks()));
            if (!CombatTargetLock.clear(owner, center, around) || !CombatTargetLock.clear(owner, around, contact)) continue;
            motion = Motion.FLANK;
            catching = airborne;
            end = around;
            until = spirit.now() + (long) Math.ceil(center.distanceTo(end) / speed) + rules.interceptTicks();
            return true;
        }
        return false;
    }

    private void begin(LivingEntity enemy, boolean fast) {
        var part = enemy == null ? null : spirit.aim(enemy, center);
        if (part == null || !spirit.mayStrike(part, center) || !echo && !spirit.spendStrike()) {
            reset();
            follow();
            return;
        }
        origin = center;
        Vec3 point = CombatTargetLock.point(part);
        Vec3 aim = point.subtract(origin).normalize();
        if (aim.lengthSqr() < .5) aim = direction;
        end = point.add(aim.scale(rules.overshoot()));
        int windup = fast || catching ? rules.interceptTicks() : rules.windupTicks();
        until = spirit.now() + windup;
        nextStrike = spirit.now() + spirit.stage.interval();
        motion = Motion.WINDUP;
        touched.clear();
        turn(aim);
        MartialCombat.particles(owner, ParticleTypes.END_ROD, center, 3, .07);
    }

    private void launch() {
        spirit.level.playSound(null, net.minecraft.core.BlockPos.containing(center),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, echo ? .2f : .45f, 1.3f);
        if (sweeping) {
            Vec3 radial = center.subtract(owner.position());
            angle = Math.atan2(radial.z, radial.x);
            origin = owner.getBoundingBox().getCenter();
            swingTicks = Math.max(rules.sweepTicks(), (int) Math.ceil(Math.TAU * rules.sweepRadius() / speed));
            until = spirit.now() + swingTicks;
            motion = Motion.SWEEP;
            sweep();
        } else {
            motion = Motion.THRUST;
            thrust();
        }
    }

    private void thrust() {
        Vec3 delta = end.subtract(center);
        var step = delta.length() <= speed ? delta : delta.normalize().scale(speed);
        turn(step);
        if (!cut(center.add(step)) || center.distanceToSqr(end) < 1e-6) resetAfterFlight();
    }

    private void sweep() {
        double phase = angle + Math.TAU * (1 - (until - spirit.now() - 1.0) / swingTicks);
        Vec3 radial = new Vec3(Math.cos(phase), 0, Math.sin(phase));
        double radius = rules.sweepRadius() - rules.hitRadius();
        Vec3 destination = origin.add(radial.scale(radius));
        turn(new Vec3(-radial.z, 0, radial.x));
        if (!cut(destination) || spirit.now() + 1 >= until) resetAfterFlight();
    }

    private boolean cut(Vec3 to) {
        var radius = rules.hitRadius();
        var result = CombatWaveResolver.resolve(owner, null, center, to, new Vec3(radius, radius, radius), 12);
        var from = center;
        center = result.position();
        if (!contact(result, from)) return false;
        if (sweeping) {
            var inner = CombatWaveResolver.resolve(owner, null, origin, center, new Vec3(radius, radius, radius), 12);
            if (!contact(inner, origin)) return false;
        }
        if (result.blocked()) {
            center = from.lerp(center, .92);
            MartialCombat.particles(owner, ParticleTypes.CRIT, center, 4, .1);
            return false;
        }
        return true;
    }

    private boolean contact(CombatWaveResolver.Resolution path, Vec3 from) {
        for (var contact : path.contacts()) {
            var part = contact.target();
            if (!spirit.mayStrike(part, from) || !touched.add(CombatTargets.hitId(part))) continue;
            var source = new CombatImpact.SpiritSword(owner, origin, null);
            double multiplier = spirit.stage.strike() * (echo ? rules.echoDamage() : 1);
            boolean dealt = spirit.hit(part, source, multiplier);
            if (!spirit.valid()) return false;
            if (source.deflected()) {
                motion = Motion.REPELLED;
                center = contact.position();
                end = center.subtract(direction.scale(rules.flank()));
                until = spirit.now() + rules.deflectTicks();
                MartialCombat.particles(owner, ParticleTypes.CRIT, center, 10, .18);
                spirit.level.playSound(null, part.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, .6f, 1.4f);
                return false;
            }
            if (dealt && part instanceof LivingEntity target && (sweeping || catching) && !MartialCombat.boss(target)) {
                Vec3 away = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
                double push = sweeping ? rules.sweepPush() : rules.returnPush();
                Vec3 force = sweeping ? away : away.reverse();
                if (target.onGround()) GoldenCoreGeometry.step(target, force, MartialCombat.displacement(owner, target, push));
                else ElementalActions.push(owner, target, target.position().subtract(force), push);
            }
        }
        return true;
    }

    private void resetAfterFlight() {
        if (motion == Motion.REPELLED && spirit.now() < until) return;
        motion = Motion.FOLLOW;
        reset();
    }
}
