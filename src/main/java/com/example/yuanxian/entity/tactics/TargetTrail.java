package com.example.yuanxian.entity.tactics;

import com.example.yuanxian.combat.runtime.CombatReactionService;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** A short visible history. Never sample a hidden target's current coordinates to steer. */
public final class TargetTrail {
    private record Sample(long time, Vec3 pos) {}
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private UUID targetId;
    private Vec3 lastSeen;
    private long seenAt;
    private long elevatedAt = -1;
    private boolean withdrawing;
    private boolean approaching;
    private boolean recentlyClose;
    private int circling;
    private double lateral;

    public void clear() {
        targetId = null;
        lastSeen = null;
        elevatedAt = -1;
        resetMotion();
    }

    private void resetMotion() {
        samples.clear();
        withdrawing = false;
        approaching = false;
        recentlyClose = false;
        circling = 0;
        lateral = 0;
    }

    public boolean observe(Mob actor, LivingEntity target, double minHeight) {
        var rules = TacticalRules.get();
        if (target == null || !target.isAlive() || target.level() != actor.level()) {
            clear();
            return false;
        }
        if (!target.getUUID().equals(targetId)) {
            clear();
            targetId = target.getUUID();
        }
        long now = actor.level().getGameTime();
        if (!actor.getSensing().hasLineOfSight(target)) {
            if (now - seenAt > rules.airMemory()) elevatedAt = -1;
            resetMotion();
            return false;
        }
        Vec3 pos = target.position();
        if (lastSeen != null && (now - seenAt > rules.airMemory()
                || pos.distanceToSqr(lastSeen) > rules.maxSample() * rules.maxSample())) {
            resetMotion();
            elevatedAt = -1;
        }
        if (pos.y - actor.getY() < minHeight) elevatedAt = -1;
        else if (elevatedAt < 0) elevatedAt = now;
        lastSeen = pos;
        seenAt = now;
        if (target.hurtTime > 0 || CombatReactionService.isStaggered(target)) {
            resetMotion();
            return true;
        }
        if (!samples.isEmpty() && now - samples.getLast().time() < rules.sampleTicks()) return true;
        if (!samples.isEmpty() && (now - samples.getLast().time() > rules.sampleTicks()
                || pos.distanceToSqr(samples.getLast().pos()) > rules.maxSample() * rules.maxSample())) resetMotion();
        samples.addLast(new Sample(now, pos));
        while (now - samples.getFirst().time() > rules.historyTicks()) samples.removeFirst();
        Vec3 before = null;
        Vec3 previous = null;
        Vec3 side = null;
        recentlyClose = false;
        boolean consistent = true;
        int sign = 0;
        for (Sample sample : samples) {
            if (sample.pos().subtract(actor.position()).horizontalDistance() <= rules.close()) recentlyClose = true;
            if (now - sample.time() > rules.motionTicks()) continue;
            if (before == null) {
                if (now - sample.time() < rules.motionTicks()) return true;
                before = sample.pos();
                side = Footwork.left(Footwork.direction(actor.position(), before));
            } else {
                double delta = sample.pos().subtract(previous).dot(side);
                if (sign != 0 && delta * sign < 0) consistent = false;
                if (delta != 0) sign = delta > 0 ? 1 : -1;
            }
            previous = sample.pos();
        }
        if (before == null) return true;
        Vec3 from = before.subtract(actor.position());
        double distanceChange = pos.subtract(actor.position()).horizontalDistance() - from.horizontalDistance();
        lateral = pos.subtract(before).dot(side);
        double outward = pos.subtract(before).dot(Footwork.direction(actor.position(), before));
        boolean level = Math.abs(before.y - pos.y) <= rules.radialTolerance();
        withdrawing = level && outward >= rules.withdraw();
        approaching = level && outward <= -rules.withdraw();
        circling = consistent && Math.abs(lateral) >= rules.flank()
                && Math.abs(distanceChange) <= rules.radialTolerance() ? sign : 0;
        return true;
    }

    public Vec3 lastSeen() { return lastSeen; }
    public long age(long now) { return lastSeen == null ? Long.MAX_VALUE : now - seenAt; }
    public int elevatedTicks() { return elevatedAt < 0 ? 0 : (int) (seenAt - elevatedAt); }
    public boolean withdrawing() { return withdrawing; }
    public boolean approaching() { return approaching; }
    public boolean recentlyClose() { return recentlyClose; }
    public int circling() { return circling; }
    public double lateral() { return lateral; }
}
