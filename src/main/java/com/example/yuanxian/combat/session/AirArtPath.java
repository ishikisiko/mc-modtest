package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.combat.runtime.AirStride;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargetingRules;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 有位移的绝技在空中沿瞄准轴前进。横移仍用原动作的左右分量，后撤仍是负向。 */
final class AirArtPath {
    private static final AirMovementRules.Aim RULES = AirMovementRules.get().aim();

    private final ServerPlayer player;
    private final RealmArtTimeline art;
    private final Vec3 look;
    private final int freeze;
    private final int contact;
    private final boolean slam, thrust, stationary;
    private final Vec3 aimedSurface;
    private Vec3 direction, landing;
    private double yaw;
    private boolean stopped;
    private boolean moving;
    private int begin = -1;

    AirArtPath(ServerPlayer player, RealmArtTimeline art, Vec3 look, Vec3 surface) {
        this.player = player;
        this.art = art;
        this.look = look;
        aimedSurface = surface;
        contact = art.firstStrike();
        freeze = Math.max(0, contact - (art.realm() >= 2 ? CombatTargetingRules.telegraphTicks() : 2));
        String name = art.id().getPath();
        slam = name.equals("tayun_zhuiyue") || name.equals("qiyun_luozhen");
        thrust = name.equals("yiqiang_pingguan") || name.equals("pocheng_yiqiang");
        stationary = name.equals("jinshen_tayunguan") || name.equals("daoyue_zhenjiuzhou");
        direction = look;
        yaw = player.getYRot();
    }

    boolean moving() { return moving; }
    boolean stopped() { return stopped; }
    boolean stationary() { return stationary; }
    boolean slam() { return slam; }
    Vec3 landing() { return landing; }
    Vec3 direction() { return direction; }
    double yaw() { return yaw; }

    void advance(int frame, Entity target, Vec3 delta) {
        moving = false;
        if (stationary || stopped) return;
        if (frame <= freeze || frame == 0) {
            direction = target == null ? look
                    : CombatTargetLock.point(target).subtract(CombatTargetLock.point(player)).normalize();
            yaw = CombatAim.yaw(direction, (float) yaw);
            if (slam) landing = landing(target);
        }
        if (ControlService.isRooted(player) || player.isPassenger()) {
            stopped = true;
            return;
        }
        if (slam) {
            descend(frame);
            return;
        }
        if (delta.horizontalDistanceSqr() < 1e-8) return;
        Vec3 side = Vec3.directionFromRotation(0, (float) yaw - 90);
        Vec3 step = direction.scale(delta.z).add(side.scale(delta.x));
        if (thrust && target != null) {
            Vec3 remaining = CombatTargetLock.point(target).subtract(CombatTargetLock.point(player));
            double room = remaining.dot(direction) - Math.max(RULES.spearStop(), target.getBbWidth() * .5 + player.getBbWidth());
            if (room <= 0) {
                stopped = true;
                return;
            }
            if (step.length() > room) step = step.normalize().scale(room);
        }
        move(step);
    }

    private Vec3 landing(Entity target) {
        Vec3 goal = target == null ? aimedSurface : target.position();
        if (goal != null) {
            Vec3 forward = Vec3.directionFromRotation(0, (float) yaw);
            double back = target == null ? 0 : Math.min(1.5, goal.subtract(player.position()).horizontalDistance());
            Vec3 point = goal.subtract(forward.scale(back));
            Vec3 floor = GoldenCoreGeometry.ground(player, point);
            return floor == null ? point : floor;
        }
        Vec3 from = player.position();
        var hit = GoldenCoreGeometry.clip(player, from, from.add(0, -RULES.landingDepth(), 0));
        return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP
                ? hit.getLocation() : from.add(0, -Math.min(RULES.landingDepth(), 10), 0);
    }

    private void descend(int frame) {
        if (frame > contact) return;
        moving = true;
        Vec3 remaining = landing.subtract(player.position());
        if (begin < 0 || frame < begin) {
            int duration = (int) Math.ceil(remaining.length() / RULES.landingSpeed());
            begin = Math.clamp(contact - duration, Math.min(8, contact - 1), contact - 4);
        }
        if (frame < begin) return;
        move(remaining.scale(1.0 / Math.max(1, contact - frame + 1)));
        if (stopped || frame == contact) landing = player.position();
    }

    private void move(Vec3 step) {
        moving = true;
        double distance = step.length();
        if (distance < 1e-5) return;
        var axis = step.normalize();
        double safe = AirStride.safeDistance(player, axis, distance);
        Vec3 from = player.position();
        if (safe > 0) {
            player.fallDistance = 0;
            player.setDeltaMovement(Vec3.ZERO);
            player.move(MoverType.SELF, axis.scale(safe));
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        }
        if (player.position().subtract(from).distanceToSqr(step) > 1e-5) stopped = true;
    }
}
