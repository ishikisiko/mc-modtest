package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.HitboxDefinition;
import com.example.yuanxian.combat.definition.HitboxSample;
import java.util.ArrayList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 普攻的外放沿原来的剑路、枪线或拳路向外延伸，和兵器本体共用命中记录。 */
public final class BasicCombatGeometry {
    private BasicCombatGeometry() {}

    public static HitboxDefinition extend(AttackMoveDefinition move, HitboxDefinition core, double reach, double innerReach) {
        double scale = reach / innerReach;
        var samples = core.samples().stream().map(sample -> {
            double x = sample.endX() * scale;
            double z = sample.endZ() * scale;
            double inner = Math.min(1, innerReach / Math.max(0.01, Math.hypot(x, z)));
            return new HitboxSample(sample.actionTick(), x * inner, sample.endY(), z * inner,
                    x, sample.endY(), z, sample.horizontalRadius(), sample.verticalRadius());
        }).filter(sample -> Math.hypot(sample.endX() - sample.startX(), sample.endZ() - sample.startZ()) > 0.02).toList();
        return samples.isEmpty() ? core : new HitboxDefinition(move.hitbox().shapeFamily(), samples,
                core.horizontalTolerance(), core.verticalTolerance());
    }

    public static HitboxDefinition scale(HitboxDefinition hitbox, double scale) {
        if (scale == 1) return hitbox;
        var samples = hitbox.samples().stream().map(sample -> scale(sample, scale)).toList();
        return new HitboxDefinition(hitbox.shapeFamily(), samples, hitbox.horizontalTolerance(), hitbox.verticalTolerance());
    }

    public static HitboxSample scale(HitboxSample sample, double scale) {
        return new HitboxSample(sample.actionTick(), sample.startX() * scale, sample.startY(), sample.startZ() * scale,
                sample.endX() * scale, sample.endY(), sample.endZ() * scale,
                sample.horizontalRadius() * Math.min(scale, 1.0), sample.verticalRadius());
    }

    public static HitboxDefinition retreat(AttackMoveDefinition move, BasicCombat.Retreat retreat) {
        var samples = new ArrayList<HitboxSample>();
        int ticks = move.activeEndTick() - move.activeStartTick();
        for (int frame = move.activeStartTick(); frame <= move.activeEndTick(); frame++) {
            double center = ticks == 0 ? 0 : (2.0 * (frame - move.activeStartTick()) / ticks - 1) * retreat.halfAngle() * .65;
            for (int ray = -1; ray <= 1; ray++) {
                double angle = Math.toRadians(center + ray * retreat.halfAngle() * .35);
                samples.add(new HitboxSample(frame, 0, 1.05, .30,
                        Math.sin(angle) * retreat.reach(), 1.05, Math.cos(angle) * retreat.reach(), .30, .46));
            }
        }
        return new HitboxDefinition(move.hitbox().shapeFamily(), samples,
                move.hitbox().horizontalTolerance(), move.hitbox().verticalTolerance());
    }

    public static void show(LivingEntity actor, CombatHitResolver.Resolution resolution, BasicCombat.Tier tier, boolean retreat) {
        var level = (ServerLevel) actor.level();
        Vector3f color = retreat ? new Vector3f(.71f, .95f, 1f) : switch (tier) {
            case BASIC -> new Vector3f(.79f, .89f, .95f);
            case GOLDEN -> new Vector3f(1f, .68f, .28f);
            case IMMORTAL -> new Vector3f(.60f, .72f, 1f);
            case TRANSFORMATION -> new Vector3f(.90f, .73f, 1f);
        };
        var edge = new DustParticleOptions(color, .85f);
        var tip = new DustParticleOptions(new Vector3f(1f, .96f, .86f), 1.1f);
        for (var sample : resolution.samples()) {
            Vec3 from = sample.start();
            Vec3 to = sample.end();
            if (!CombatTargetLock.clear(actor, actor.getEyePosition(), from)) continue;
            int points = Math.clamp((int) Math.ceil(from.distanceTo(to)), 2, 8);
            for (int i = 0; i <= points; i++) {
                Vec3 point = from.lerp(to, (double) i / points);
                if (!CombatTargetLock.clear(actor, from, point)) break;
                level.sendParticles(i == points ? tip : edge, point.x, point.y, point.z, 1, .03, .03, .03, 0);
            }
        }
    }
}
