package com.example.yuanxian.combat.runtime;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Minecraft yaw/pitch and a bounded turn on a unit sphere. */
public final class CombatAim {
    private CombatAim() {}

    public static float yaw(Vec3 direction, float fallback) {
        return direction.horizontalDistanceSqr() < 1e-8 ? fallback
                : (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    public static float pitch(Vec3 direction) {
        return (float) -Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()));
    }

    public static Vec3 turn(Vec3 from, Vec3 toward, double degrees) {
        Vec3 next = toward.normalize();
        if (next.lengthSqr() < .5 || degrees <= 0) return from;
        double angle = Math.acos(Mth.clamp(from.dot(next), -1, 1));
        double step = Math.toRadians(degrees);
        if (angle <= step) return next;
        Vec3 tangent = next.subtract(from.scale(from.dot(next))).normalize();
        if (tangent.lengthSqr() < .5) {
            Vec3 axis = Math.abs(from.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            tangent = axis.cross(from).normalize();
        }
        return from.scale(Math.cos(step)).add(tangent.scale(Math.sin(step))).normalize();
    }

    /** Roll-free authored coordinates: positive Z forward and positive Y up. */
    public static Vec3 tilt(Vec3 local, double pitch) {
        double radians = Math.toRadians(pitch);
        double sin = Math.sin(radians), cos = Math.cos(radians);
        return new Vec3(local.x, local.y * cos - local.z * sin, local.y * sin + local.z * cos);
    }
}
