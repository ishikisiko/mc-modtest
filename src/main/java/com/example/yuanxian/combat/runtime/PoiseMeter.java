package com.example.yuanxian.combat.runtime;

/** 记累计削韧，慢招的临时加成不回填普通韧性。免削期从失衡结束时起算。 */
final class PoiseMeter {
    private double lost;
    private long recoverAt;
    private long protectedUntil;

    boolean hit(long now, double points, double capacity, int stun, PoiseRules rules) {
        if (now < protectedUntil) return false;
        if (now >= recoverAt) lost = 0;
        recoverAt = now + rules.recoveryTicks();
        if (!(points > 0)) return false;
        lost += points;
        if (lost + 1.0E-6 < capacity) return false;
        lost = 0;
        protectedUntil = now + stun + rules.graceTicks();
        return true;
    }

    double lost() { return lost; }

    boolean guarded(long now) { return now < protectedUntil; }

    boolean idle(long now) {
        return now >= protectedUntil && now >= recoverAt;
    }
}
