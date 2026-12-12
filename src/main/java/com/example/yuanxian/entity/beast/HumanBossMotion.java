package com.example.yuanxian.entity.beast;

import com.example.yuanxian.entity.beast.HumanBossRules.Art;
import com.example.yuanxian.entity.beast.HumanBossRules.Kind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Frozen world-space marks for one cast. The server sends a new snapshot only on lock, a new
 * launch, or completion of the dash. Both hit tests and the client sample the same curves.
 */
public record HumanBossMotion(Vec3 origin, float yaw, List<Vec3> path, List<Flight> flights) {
    public record Flight(Vec3 from, Vec3 direction) {
        public Vec3 at(double distance) { return from.add(direction.scale(distance)); }
    }

    public HumanBossMotion {
        path = List.copyOf(path);
        flights = List.copyOf(flights);
    }

    public static HumanBossMotion lock(Vec3 feet, float yaw) {
        return new HumanBossMotion(feet, yaw, List.of(), List.of());
    }

    public HumanBossMotion withPath(List<Vec3> points) {
        return new HumanBossMotion(origin, yaw, points, flights);
    }

    public HumanBossMotion fire(Vec3 from, Vec3 direction) {
        var next = new ArrayList<>(flights);
        next.add(new Flight(from, direction));
        return new HumanBossMotion(origin, yaw, path, next);
    }

    public Vec3 forward() { return BeastGeometry.forward(yaw); }
    public Vec3 side() { return BeastGeometry.forward(yaw + 90); }

    public static double fraction(double start, double end, double time) {
        return Math.clamp((time - start) / (end - start), 0, 1);
    }

    public static double smooth(double start, double end, double time) {
        double t = fraction(start, end, time);
        return t * t * (3 - 2 * t);
    }

    public static double height(BeastMoveDefinition move) {
        return (move.hit().low() + move.hit().high()) * .5;
    }

    public static Vec3 center(Vec3 feet, BeastMoveDefinition move) {
        return feet.add(0, height(move), 0);
    }

    public Vec3 release(BeastMoveDefinition move, Art art) {
        return center(origin, move).add(forward().scale(art.offset()));
    }

    public Vec3 star(int lane) {
        var stars = HumanBossRules.get().stars();
        double y = lane == 1 ? stars.centerHeight() : stars.wingHeight();
        return origin.add(0, y, 0).subtract(forward().scale(stars.behind())).add(side().scale(stars.spread() * (lane - 1)));
    }

    public static int launch(Art art, int lane) {
        return switch (art.kind()) {
            case STAR_SWORDS -> art.beat(1 + lane);
            case TRIPLE_BREAK -> art.beat(4);
            case FIRE_LOTUS -> art.beat(3);
            default -> art.beat(1);
        };
    }

    public static int end(Art art, int lane) {
        return switch (art.kind()) {
            case STAR_SWORDS -> launch(art, lane) + HumanBossRules.get().stars().flightTicks();
            case TRIPLE_BREAK, FIRE_LOTUS, TWIN_FLAMES, JADE_MIST -> art.beats().getLast();
            default -> art.beat(2);
        };
    }

    public static double progress(Art art, int lane, double tick) {
        return fraction(launch(art, lane), end(art, lane), tick);
    }

    public Vec3 projectile(BeastMoveDefinition move, Art art, int lane, double tick) {
        return flights.get(lane).at(move.hit().far() * progress(art, lane, tick));
    }

    /** Two sweeps share a pivot. The second starts where the first blade stopped. */
    public float bladeYaw(Art art, int stage, double tick) {
        double span = HumanBossRules.get().sweep().degrees();
        double sweep = stage == 0 ? span * smooth(art.beat(0), art.beat(1), tick)
                : span + 360 * smooth(art.beat(2), art.beat(3), tick);
        return (float) (yaw + span / 2 - sweep);
    }

    public static double waveRadius(BeastMoveDefinition move, Art art, double tick) {
        return art.offset() + (move.hit().far() - art.offset()) * progress(art, 0, tick);
    }

    /** Only the passing rim hurts, including boxes intersected between two server ticks. */
    public static boolean waveIntersects(Vec3 center, double inner, double outer, double thickness, AABB box) {
        if (box.maxY < center.y - thickness || box.minY > center.y + thickness) return false;
        double nearX = Math.clamp(center.x, box.minX, box.maxX) - center.x;
        double nearZ = Math.clamp(center.z, box.minZ, box.maxZ) - center.z;
        double farX = Math.max(Math.abs(box.minX - center.x), Math.abs(box.maxX - center.x));
        double farZ = Math.max(Math.abs(box.minZ - center.z), Math.abs(box.maxZ - center.z));
        return Math.hypot(nearX, nearZ) <= outer + thickness && Math.hypot(farX, farZ) >= inner - thickness;
    }

    public Vec3 lotusSeed(BeastMoveDefinition move, Art art, double tick) {
        return release(move, art).lerp(lotusCenter(move), fraction(art.beat(1), art.beat(2), tick));
    }

    public Vec3 lotusCenter(BeastMoveDefinition move) {
        return center(origin, move).add(forward().scale(move.hit().far()));
    }

    public Vec3 petal(BeastMoveDefinition move, Art art, int lane, double tick) {
        var lotus = HumanBossRules.get().lotus();
        var direction = BeastGeometry.forward(yaw + 360f * lane / lotus.petals());
        return lotusCenter(move).add(direction.scale(lotus.bloomRange() * progress(art, lane, tick)));
    }

    public Vec3 wisp(BeastMoveDefinition move, Art art, int lane, double tick) {
        var rules = HumanBossRules.get().wisps();
        double round = tick <= art.beat(2) ? fraction(art.beat(1), art.beat(2), tick)
                : 1 + fraction(art.beat(2), art.beat(3), tick);
        double r = rules.startRadius() + (move.hit().far() - rules.startRadius()) * smooth(0, 1, round);
        Vec3 dir = BeastGeometry.forward((float) (yaw + (lane == 0 ? -90 : 90) + round * 360));
        double rise = (lane == 0 ? -1 : 1) * rules.bob() * Math.sin(round * 2 * Math.PI);
        return center(origin, move).add(dir.scale(r)).add(0, rise, 0);
    }

    public Vec3 mist(BeastMoveDefinition move, Art art, int lane, double tick) {
        var mist = HumanBossRules.get().mist();
        double across = 2.0 * lane / (mist.strips() - 1) - 1;
        double opened = smooth(art.beat(1), art.beat(2), tick);
        double width = mist.startWidth() + (mist.width() - mist.startWidth()) * opened;
        double advance = move.hit().far() * progress(art, lane, tick) - mist.curvature() * across * across;
        return release(move, art).add(forward().scale(advance)).add(side().scale(width * .5 * across));
    }

    /** Position of a particular independently obstructible part of a moving effect. */
    public Vec3 point(BeastMoveDefinition move, Art art, int lane, double tick) {
        return switch (art.kind()) {
            case FIRE_LOTUS -> petal(move, art, lane, tick);
            case TWIN_FLAMES -> wisp(move, art, lane, tick);
            case JADE_MIST -> mist(move, art, lane, tick);
            default -> projectile(move, art, lane, tick);
        };
    }

    public int lanes(Kind kind) {
        return switch (kind) {
            case FIRE_LOTUS -> HumanBossRules.get().lotus().petals();
            case TWIN_FLAMES -> 2;
            case JADE_MIST -> HumanBossRules.get().mist().strips();
            default -> flights.size();
        };
    }

    public CompoundTag encode() {
        var tag = vector(origin);
        tag.putFloat("yaw", yaw);
        var track = new ListTag();
        for (Vec3 point : path) track.add(vector(point));
        tag.put("path", track);
        var rays = new ListTag();
        for (Flight flight : flights) {
            var ray = vector(flight.from);
            ray.put("direction", vector(flight.direction));
            rays.add(ray);
        }
        tag.put("flights", rays);
        return tag;
    }

    public static HumanBossMotion decode(CompoundTag tag) {
        var track = new ArrayList<Vec3>();
        for (var entry : tag.getList("path", Tag.TAG_COMPOUND)) track.add(vector((CompoundTag) entry));
        var rays = new ArrayList<Flight>();
        for (var entry : tag.getList("flights", Tag.TAG_COMPOUND)) {
            var ray = (CompoundTag) entry;
            rays.add(new Flight(vector(ray), vector(ray.getCompound("direction"))));
        }
        return new HumanBossMotion(vector(tag), tag.getFloat("yaw"), track, rays);
    }

    private static CompoundTag vector(Vec3 vec) {
        var tag = new CompoundTag();
        tag.putDouble("x", vec.x);
        tag.putDouble("y", vec.y);
        tag.putDouble("z", vec.z);
        return tag;
    }

    private static Vec3 vector(CompoundTag tag) {
        return new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
    }
}
