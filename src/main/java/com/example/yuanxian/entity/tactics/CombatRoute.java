package com.example.yuanxian.entity.tactics;

import com.example.yuanxian.entity.tactics.Footwork.Medium;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** A checked, finite path; no absolute teleports, target following or world writes while advancing. */
public final class CombatRoute {
    private record Step(Vec3 feet, Medium medium) {}
    private final List<Step> steps = new ArrayList<>();
    private final Mob actor;
    private final Vec3 start;
    private int cursor;
    private boolean rejected;

    public CombatRoute(Mob actor) {
        this.actor = actor;
        start = actor.position();
    }

    public CombatRoute line(Vec3 end, int ticks, Medium medium) {
        return arc(end, ticks, 0, medium);
    }

    public CombatRoute arc(Vec3 end, int ticks, double peak, Medium medium) {
        Vec3 from = end();
        return append(ticks, medium, tick -> {
            double f = (double) tick / ticks;
            return from.lerp(end, f).add(0, 4 * peak * f * (1 - f), 0);
        });
    }

    public CombatRoute append(int ticks, Medium medium, IntFunction<Vec3> coordinates) {
        if (rejected) return this;
        if (ticks <= 0 || ticks > 200) throw new IllegalArgumentException("无效的走位时长");
        Vec3 from = end();
        for (int i = 1; i <= ticks; i++) {
            Vec3 next = coordinates.apply(i);
            if (next == null || !Footwork.clear(actor, from, next, medium)) {
                rejected = true;
                break;
            }
            steps.add(new Step(next, medium));
            from = next;
        }
        return this;
    }

    public boolean valid() {
        if (rejected || steps.isEmpty()) return false;
        if (!Footwork.siege(actor)) return true;
        double limit = TacticalRules.get().maxSiegeStep();
        return steps.stream().allMatch(s -> start.distanceToSqr(s.feet) <= limit * limit);
    }

    public boolean lands(Medium medium) {
        return valid() && Footwork.fits(actor, end(), medium);
    }

    /** Recheck before paying for a route that was chosen several preparation ticks ago. */
    public boolean stillClear() {
        if (!valid() || done()) return false;
        Vec3 point = actor.position();
        for (int i = cursor; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (!Footwork.clear(actor, point, step.feet(), step.medium())) return false;
            point = step.feet();
        }
        return true;
    }

    public Vec3 end() { return steps.isEmpty() ? start : steps.getLast().feet(); }
    public int size() { return steps.size(); }
    public boolean done() { return cursor >= steps.size(); }
    public int cursor() { return cursor; }
    public Vec3 next() { return steps.get(cursor).feet(); }

    public boolean advance() {
        if (rejected || done()) return false;
        Vec3 previous = cursor == 0 ? start : steps.get(cursor - 1).feet();
        if (actor.position().distanceToSqr(previous) > .25) return false;
        Step step = steps.get(cursor);
        if (!Footwork.advance(actor, step.feet(), step.medium())) return false;
        cursor++;
        return true;
    }
}
