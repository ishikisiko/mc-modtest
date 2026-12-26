package com.example.yuanxian.entity.tactics;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Server-thread only. A target owns its lanes, including the gap after the last rush locked. */
public final class ApproachSlots {
    private static final Map<LivingEntity, Ring> RINGS = new WeakHashMap<>();
    private static final class Ring {
        final List<Claim> claims = new ArrayList<>();
        long nextRush;
    }
    private record Claim(WeakReference<Mob> owner, int side, boolean rush, boolean boss, long until) {
        boolean stale(LivingEntity target, long now) {
            Mob mob = owner.get();
            return mob == null || !mob.isAlive() || mob.isRemoved() || mob.isNoAi()
                    || mob.level() != target.level() || mob.getTarget() != target || now >= until;
        }
    }

    private final Mob actor;
    private LivingEntity current;
    private int preferred;
    public ApproachSlots(Mob actor) {
        this.actor = actor;
        preferred = (actor.getId() & 1) == 0 ? 1 : -1;
    }

    public void release() {
        if (current == null) return;
        Ring ring = RINGS.get(current);
        if (ring != null) ring.claims.removeIf(c -> c.owner().get() == actor);
        current = null;
    }

    public int preferred() { return preferred; }

    public boolean hasPartner(LivingEntity target, Predicate<Mob> eligible) {
        Ring ring = RINGS.get(target);
        if (ring == null) return false;
        long now = target.level().getGameTime();
        for (Claim claim : ring.claims) {
            Mob owner = claim.owner().get();
            if (owner != null && owner != actor && !claim.stale(target, now) && eligible.test(owner)) return true;
        }
        return false;
    }

    /** Tests a particular side without stealing an already committed action. Zero allows either side. */
    public boolean claim(LivingEntity target, int side, boolean rush, boolean boss, int duration) {
        if (target != current) release();
        long now = target.level().getGameTime();
        Ring ring = RINGS.computeIfAbsent(target, unused -> new Ring());
        ring.claims.removeIf(c -> c.stale(target, now));
        var rules = TacticalRules.get();
        if (rush && now < ring.nextRush) return false;
        int count = 0;
        int chosen = side == 0 ? preferred : side;
        for (Claim other : ring.claims) {
            if (other.owner().get() == actor) continue;
            if (other.rush() && (rush || other.boss() && !boss)) return false;
            if (!other.boss()) count++;
            if (!boss && other.side() == chosen) {
                if (side != 0) return false;
                chosen = -chosen;
            }
        }
        if (!boss && count >= rules.maxApproach()) return false;
        release();
        preferred = chosen;
        current = target;
        int life = duration <= 0 ? rules.reservationTicks() : duration;
        ring.claims.add(new Claim(new WeakReference<>(actor), chosen, rush, boss, now + life));
        return true;
    }

    public void lockRush() {
        Ring ring = RINGS.get(current);
        if (ring != null) ring.nextRush = actor.level().getGameTime() + TacticalRules.get().rushGap();
    }
}
