package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.NascentRules;
import com.example.yuanxian.entity.beast.PeiShoudengEntity;
import com.example.yuanxian.entity.beast.ZhaopoPeacockEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.ArtVoxels.*;

/** 在服务端已经定下来的方向和落点上画预警。 */
final class NascentEffects {
    private static final NascentRules.Plume PLUME = NascentRules.get().plume();
    private static final Tint GOLD = new Tint(0x945123, 0xffc243, 0xfff2b6);
    private NascentEffects() {}

    static void summoner(PeiShoudengEntity pei, float partial, double tick, ArtVoxels mesh) {
        var move = pei.shownMove().orElse(null);
        var king = pei.level().getEntity(pei.kingId());
        if (king != null && king.isAlive() && (pei.linked() || pei.spirit() || move != null && move.animation().equals("bind"))) {
            Vec3 hand = pei.getPosition(partial).add(0, pei.getBbHeight() * .65, 0);
            Vec3 chest = king.getPosition(partial).add(0, king.getBbHeight() * .63, 0);
            double amount = pei.spirit() || pei.linked() ? 1 : Mth.clamp(tick / move.activeTicks().first(), 0, 1);
            var tint = pei.spirit() ? JADE : FIRE;
            Vec3 from = hand;
            for (int i = 1; i <= 16; i++) {
                double t = amount * i / 16;
                Vec3 to = hand.lerp(chest, t).add(0, -.44 * Math.sin(t * Math.PI), 0);
                mesh.edge(from, to, .084, tint);
                if (i % 4 == 0) mesh.cube(to, .10, tint.mid(), 1);
                from = to;
            }
            if (pei.spirit()) mesh.arc(hand, X, Z, .83, 0, TURN, .085, JADE);
        }
        if (move == null || pei.marks().isEmpty()) return;
        var mark = pei.marks().getFirst();
        switch (move.animation()) {
            case "paper" -> {
                for (var seal : pei.marks()) {
                    var center = seal.at().add(0, .09, 0);
                    double age = tick - seal.tick();
                    if (age < 0) {
                        Vec3 slip = center.add(0, .85 - age * .027, 0);
                        mesh.arc(center, X, Z, move.hit().halfWidth(), .04 * tick, TURN, .085, FIRE);
                        mesh.beam(slip.add(0, .35, 0), slip.add(0, -.35, 0), .25, 0xffca62, .95);
                        mesh.cube(slip, .27, FIRE.mid(), 1);
                    } else if (age < 6) {
                        mesh.edge(center, seal.end(), (1 - age / 6) * .48, FIRE);
                        mesh.burst(center, age / 6, move.hit().halfWidth(), COPPER);
                    }
                }
            }
            case "order" -> {
                if (tick > move.activeTicks().last()) return;
                Vec3 axis = mark.end().subtract(mark.at()).normalize();
                Vec3 side = axis.cross(UP);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 offset = side.scale(sign * .9).add(0, .12, 0);
                    mesh.edge(mark.at().add(offset), mark.end().add(offset), .083, FIRE);
                }
                for (double d = 2; d < mark.at().distanceTo(mark.end()); d += 2.5) {
                    Vec3 tip = mark.at().add(axis.scale(d)).add(0, .13, 0);
                    for (int sign = -1; sign <= 1; sign += 2)
                        mesh.beam(tip, tip.add(side.scale(sign * .44)).subtract(axis.scale(.63)), .09, GOLD.core(), .94);
                }
            }
            case "lamp" -> {
                if (pei.marks().size() < 2) {
                    mesh.edge(mark.at(), mark.between(tick / move.turnLockTick()), .09, FIRE);
                    return;
                }
                var ray = pei.marks().getLast();
                double age = tick - ray.tick();
                if (age < 0) {
                    mesh.glint(ray.at(), .32 + .2 * Math.cos(TURN * age / 6), GOLD);
                    mesh.beam(ray.at(), ray.end(), .052, FIRE.mid(), .56);
                } else if (age < 7) {
                    mesh.edge(ray.at(), ray.end(), .38 * (1 - age / 7), FIRE);
                    mesh.burst(ray.at(), age / 7, 1.7, GOLD);
                }
            }
        }
    }

    static void fan(ZhaopoPeacockEntity bird, double tick, ArtVoxels mesh) {
        if (bird.marks().isEmpty()) return;
        var move = bird.shownMove().orElseThrow();
        for (int i = 0; i < bird.marks().size(); i++) {
            var mark = bird.marks().get(i);
            Vec3 at = mark.end().add(0, .09, 0);
            if (tick < mark.tick()) {
                mesh.arc(at, X, Z, move.hit().halfWidth(), tick * .07, TURN, .086, GOLD);
                if (mark.at().y > at.y + 1) {
                    mesh.arc(mark.at(), X, Z, move.hit().halfWidth(), 0, TURN, .08, GOLD);
                    mesh.beam(mark.at(), at, .05, GOLD.mid(), .85);
                }
            } else if (tick < mark.tick() + 5) mesh.burst(at, (tick - mark.tick()) / 5, 1.55, GOLD);
            if (!bird.unique(i)) continue;
            if (PLUME.glowing(i, tick)) {
                double t = (tick - PLUME.glowAt(i)) / PLUME.recallWarning();
                mesh.arc(at, X, Z, 1.05, 0, TURN, .115, GOLD);
                mesh.glint(at.add(0, .2, 0), .34 + .31 * t, GOLD);
                Vec3 home = new Vec3(bird.getX(), at.y, bird.getZ());
                mesh.beam(at, home, .065, GOLD.mid(), .7);
            } else if (tick >= PLUME.pullAt(i) && tick < PLUME.pullAt(i) + PLUME.recallTravel()) {
                Vec3 end = bird.feather(i, tick);
                mesh.edge(end.add(0, .42, 0), end.lerp(at, .48).add(0, .22, 0), .17, GOLD);
            }
        }
        if (tick < PLUME.rainAt() - PLUME.rainWarning() || tick >= PLUME.recallAt()) return;
        Vec3 from = bird.origin();
        var target = bird.marks().getLast().end();
        float yaw = BeastGeometry.yawToward(target.x - from.x, target.z - from.z);
        double reach = move.useRange().maximum();
        boolean warning = tick < PLUME.rainAt();
        double progress = warning ? 0 : (tick - PLUME.rainAt()) % PLUME.rainInterval() / PLUME.rainInterval();
        int count = warning ? 2 : 22;
        for (int i = 0; i <= count; i++) {
            float angle = (float) (yaw + PLUME.angle() * ((double) i / count - .5));
            Vec3 delta = BeastGeometry.forward(angle).scale(reach);
            Vec3 destination = bird.intercept(new Vec3(from.x + delta.x, target.y + 1, from.z + delta.z));
            if (warning) {
                mesh.beam(from, destination, .063, i == 1 ? JADE.mid() : GOLD.mid(), .72);
            } else if (progress < .56) {
                Vec3 tip = from.lerp(destination, Math.min(1, progress * 2));
                mesh.edge(tip, tip.lerp(from, .27), .102, GOLD);
                mesh.beam(tip, tip.add(0, .17, 0), .17, GOLD.core(), .98);
            }
        }
    }
}
