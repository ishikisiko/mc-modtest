package com.example.yuanxian.client.combat;

import net.minecraft.util.Mth;

/** 一名敌人的头顶条。时间按秒推进，血量每刻更新，韧性由服务器回执更新。 */
final class EnemyBar {
    enum Phase { HIT, BROKEN, GUARD }
    /** 停手后血条、韧性条各自保留多久。 */
    private static final float HEALTH_SECONDS = 6, POISE_SECONDS = 2;

    final boolean boss;
    float health, healthTrail, healthAlpha;
    float poise, poiseTrail, poiseAlpha;
    float grow = 1, clink, sight = 1;
    boolean slow, visible = true, near = true;
    Phase phase = Phase.HIT;
    float time;
    /** 裁剪空间坐标，w 不大于 0 时在镜头后面。 */
    float x, y, w;
    double distance;
    private float lost, sinceHit = 9, struck, dead, stun, guard, slowFor;

    EnemyBar(float health, boolean boss) {
        this.health = healthTrail = health;
        this.boss = boss;
    }

    void health(float value) {
        if (value < health - 1.0E-5F) {
            struck = 0;
            if (phase == Phase.GUARD) clink = 1;
        }
        health = value;
    }

    /** 削韧没有增加说明对方处于霸体，条闪一下白。 */
    void poise(float value, float stunSeconds, float guardSeconds, boolean slowMove) {
        struck = 0;
        if (guardSeconds > 0) {
            phase = Phase.BROKEN;
            time = 0;
            stun = stunSeconds;
            guard = guardSeconds;
            lost = poise = poiseTrail = slowFor = 0;
            return;
        }
        phase = Phase.HIT;
        if (value <= lost + 1.0E-4F) clink = 1;
        lost = value;
        sinceHit = 0;
        slowFor = slowMove ? 1 : 0;
    }

    float remaining() { return stun <= 0 ? 0 : 1 - Mth.clamp(time / stun, 0, 1); }
    float guardProgress() { return guard <= 0 ? 1 : Mth.clamp(time / guard, 0, 1); }

    void advance(float dt, boolean alive, boolean slowMove, double slowFactor) {
        time += dt;
        sinceHit += dt;
        struck += dt;
        slowFor -= dt;
        clink = Math.max(0, clink - dt * 5);
        if (!alive) dead += dt;
        if (phase == Phase.BROKEN && time >= stun) {
            phase = Phase.GUARD;
            time = 0;
        } else if (phase == Phase.GUARD && time >= guard) {
            phase = Phase.HIT;
            sinceHit = 9;
        }
        if (sinceHit >= POISE_SECONDS) lost = 0;
        slow = alive && phase == Phase.HIT && (slowMove || slowFor > 0);
        grow = Mth.lerp(1 - (float) Math.exp(-dt * 16), grow, slow ? (float) slowFactor : 1);
        poise = Mth.clamp(lost / grow, 0, 1);
        if (poiseTrail > poise) poiseTrail = Math.max(poise, poiseTrail - dt * 4);
        else if (sinceHit > .1F) poiseTrail = Math.min(poise, poiseTrail + dt * 3.2F);
        if (health >= healthTrail) healthTrail = health;
        else if (struck >= .25F || !alive) healthTrail = Math.max(health, healthTrail - dt * .55F);
        boolean poiseShown = alive && (phase != Phase.HIT || sinceHit < POISE_SECONDS + .05F || poiseTrail > 0
                || slow && struck < HEALTH_SECONDS);
        poiseAlpha = fade(poiseAlpha, poiseShown, dt);
        healthAlpha = fade(healthAlpha, struck < HEALTH_SECONDS && dead < .45F, dt);
        sight = fade(sight, visible, dt);
    }

    boolean done() { return dead > 1 || struck >= HEALTH_SECONDS && poiseAlpha <= 0 && healthAlpha <= 0; }

    private static float fade(float alpha, boolean shown, float dt) {
        return Mth.clamp(alpha + (shown ? dt / .1F : -dt / .35F), 0, 1);
    }
}
