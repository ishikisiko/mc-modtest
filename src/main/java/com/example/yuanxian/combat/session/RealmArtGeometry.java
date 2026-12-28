package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline.Footprint;
import com.example.yuanxian.combat.art.RealmArtTimeline.Form;
import com.example.yuanxian.combat.art.RealmArtTimeline.Phase;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatAim;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class RealmArtGeometry {
    private RealmArtGeometry() {}

    record Plane(Vec3 origin, double yaw, double pitch) {
        Plane(Vec3 origin, double yaw) { this(origin, yaw, 0); }

        /** 绕胸口俯仰，避免正下方出招时整条判定向身后平移。 */
        static Plane aimed(Vec3 feet, double yaw, double pitch) {
            var rotation = new Plane(Vec3.ZERO, yaw, pitch);
            Vec3 chest = new Vec3(0, 1.05, 0);
            return new Plane(feet.add(chest).subtract(rotation.world(chest)), yaw, pitch);
        }

        static Plane placed(Vec3 point, Vec3 local, double yaw) {
            return new Plane(point.subtract(new Plane(Vec3.ZERO, yaw).world(local)), yaw);
        }

        Vec3 world(Vec3 local) {
            Vec3 tilted = CombatAim.tilt(local, pitch);
            double radians = Math.toRadians(yaw);
            return origin.add(tilted.x * Math.cos(radians) - tilted.z * Math.sin(radians), tilted.y,
                    tilted.x * Math.sin(radians) + tilted.z * Math.cos(radians));
        }

        Vec3 local(Vec3 world) {
            Vec3 delta = world.subtract(origin);
            double radians = Math.toRadians(yaw);
            return CombatAim.tilt(new Vec3(delta.x * Math.cos(radians) + delta.z * Math.sin(radians), delta.y,
                    delta.z * Math.cos(radians) - delta.x * Math.sin(radians)), -pitch);
        }

        AABB bounds(AABB box, boolean toWorld) {
            AABB bounds = null;
            for (double x : new double[]{box.minX, box.maxX})
                for (double y : new double[]{box.minY, box.maxY})
                    for (double z : new double[]{box.minZ, box.maxZ}) {
                        Vec3 corner = new Vec3(x, y, z);
                        Vec3 at = toWorld ? world(corner) : local(corner);
                        var point = new AABB(at, at);
                        bounds = bounds == null ? point : bounds.minmax(point);
                    }
            return bounds;
        }
    }

    record Area(Plane plane, List<Footprint> parts, List<Footprint> gaps, double lower, double upper) {
        AABB bounds() {
            AABB result = null;
            for (var part : parts) {
                Vec3 center = part.center();
                double r = part.radius() + .15;
                var bounds = new AABB(center.x - r, center.y + lower, center.z - r,
                        center.x + r, center.y + upper, center.z + r);
                result = result == null ? bounds : result.minmax(bounds);
            }
            return result == null ? new AABB(plane.origin(), plane.origin()) : plane.bounds(result, true);
        }

        Footprint contact(Entity entity) {
            return contact(entity.getBoundingBox());
        }

        Footprint contact(AABB box) {
            AABB localBox = plane.pitch() == 0 ? box.move(plane.origin().scale(-1)) : plane.bounds(box, false);
            if (localBox.minY > upper || localBox.maxY < lower) return null;
            double padding = Math.min(2, (box.getXsize() + box.getZsize()) * .25);
            Vec3 local = plane.local(box.getCenter());
            if (gaps.stream().anyMatch(g -> g.contains(local, 0))) return null;
            for (var part : parts) if (part.contains(local, padding)) return part;
            return null;
        }

        boolean includes(Vec3 world) {
            Vec3 local = plane.local(world);
            return local.y >= lower && local.y <= upper && parts.stream().anyMatch(p -> p.contains(local, 0));
        }
    }

    static Area at(Plane plane, Phase phase, List<Footprint> parts, List<Footprint> gaps, double lower, double upper) {
        return new Area(plane, parts.isEmpty() ? List.of(phase.area()) : parts, gaps, lower, upper);
    }

    static Footprint strip(Vec3 a, Vec3 b, double width) {
        return new Footprint(Form.LINE, a.x, a.z, b.subtract(a).horizontalDistance(), width,
                Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z)));
    }

    static double smooth(double value) {
        double x = Math.clamp(value, 0, 1);
        return x * x * (3 - 2 * x);
    }

    static boolean clear(LivingEntity caster, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) <= 1e-6) return true;
        return GoldenCoreGeometry.clear(caster, from, to);
    }

    /** A single contiguous layer of natural rock, up to two blocks along the attack ray. */
    static boolean throughOrdinaryStone(LivingEntity caster, Vec3 from, Vec3 to) {
        var hit = GoldenCoreGeometry.clip(caster, from, to);
        if (hit == null) return false;
        if (hit.getType() == HitResult.Type.MISS) return true;
        var world = CombatCaster.level(caster);
        Vec3 direction = to.subtract(from).normalize();
        boolean inside = false;
        for (double d = .02; d <= 2.05; d += .123) {
            Vec3 pos = hit.getLocation().add(direction.scale(d));
            if (pos.subtract(to).dot(direction) >= 0 || !world.hasChunkAt(BlockPos.containing(pos))) return false;
            BlockPos block = BlockPos.containing(pos);
            var state = world.getBlockState(block);
            if (!state.getCollisionShape(world, block).isEmpty()) {
                if (!state.is(BlockTags.BASE_STONE_OVERWORLD) || state.hasBlockEntity()) return false;
                inside = true;
            } else if (inside) {
                return clear(caster, pos, to);
            }
        }
        return false;
    }
}
