package com.example.yuanxian.entity.tactics;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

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

    /** 名额占满时的等候点：绕向没人的一侧，快碰到已经贴身的同伴就往回绕。绕不过去时返回 null。 */
    public Vec3 waitingPoint(LivingEntity target, double distance) {
        Vec3 out = Footwork.direction(target.position(), actor.position());
        if (out.lengthSqr() < 1e-6) return null;
        Vec3 blocked = null;
        for (int side : new int[]{preferred, -preferred}) {
            // 与 claim 的左右一致：正数是面向目标时的左侧。
            Vec3 spoke = out.yRot((float) Math.toRadians(-side * TacticalRules.get().waitTurn()));
            Vec3 point = Footwork.surface(actor, target.position().add(spoke.scale(distance)), 2, 3);
            if (point == null || !Footwork.fits(actor, point, Footwork.Medium.GROUND)) continue;
            if (crowded(target, out, spoke)) {
                if (blocked == null) blocked = point;
                continue;
            }
            preferred = side;
            return point;
        }
        return blocked;
    }

    /** 朝着贴身的同伴靠过去才算挤，从同伴身后绕出来不算。 */
    private boolean crowded(LivingEntity target, Vec3 from, Vec3 to) {
        Ring ring = RINGS.get(target);
        if (ring == null) return false;
        double limit = Math.cos(Math.toRadians(TacticalRules.get().waitSpread()));
        for (Claim claim : ring.claims) {
            Mob owner = claim.owner().get();
            if (owner == null || owner == actor) continue;
            Vec3 spoke = Footwork.direction(target.position(), owner.position());
            if (to.dot(spoke) > limit && to.dot(spoke) > from.dot(spoke)) return true;
        }
        return false;
    }

    public void lockRush() {
        Ring ring = RINGS.get(current);
        if (ring != null) ring.nextRush = actor.level().getGameTime() + TacticalRules.get().rushGap();
    }
}
