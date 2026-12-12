package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.BeastMoveDefinition;
import com.example.yuanxian.entity.beast.HumanBossEntity;
import com.example.yuanxian.entity.beast.HumanBossMotion;
import com.example.yuanxian.entity.beast.HumanBossRules;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.ArtVoxels.*;
import static com.example.yuanxian.entity.beast.HumanBossMotion.*;

/** Cosmetic edges use the same launch points, world-space tracks, stopped lanes and time as damage. */
final class HumanBossEffects {
    private final HumanBossEntity entity;
    private final BeastMoveDefinition move;
    private final HumanBossRules.Art art;
    private final HumanBossMotion pose;
    private final ArtVoxels mesh;
    private final double tick;
    private final Vec3 feet;

    HumanBossEffects(HumanBossEntity entity, BeastMoveDefinition move, ArtVoxels mesh, Vec3 feet, double tick, float bodyYaw) {
        this.entity = entity;
        this.move = move;
        this.mesh = mesh;
        this.feet = feet;
        this.tick = tick;
        this.art = entity.art(move);
        this.pose = tick < move.turnLockTick() ? lock(feet, bodyYaw) : entity.motion();
    }

    void draw(Function<String, Vec3> socket) {
        switch (art.kind()) {
            case LINGERING_CUT -> lingeringCut(socket.apply("blade_tip"));
            case RETURNING_WIND -> {
                if (tick < b(0)) mesh.glint(socket.apply("blade_tip"), .09 * fraction(0, b(0), tick), ICE);
                sweep(0);
                sweep(1);
            }
            case SWALLOW_RETURN -> crescent(socket.apply("blade_tip"));
            case STAR_SWORDS -> stars(socket.apply("grip_l"));
            case TRIPLE_BREAK -> combo(socket.apply("grip_l"), socket.apply("grip_r"));
            case SHOULDER_RUSH -> rush();
            case BRONZE_WAVE -> wave();
            case SKY_PUNCH -> uppercut(socket.apply("grip_r"));
            case FIRE_LOTUS -> lotus(socket.apply("grip_r"));
            case TWIN_FLAMES -> wisps(socket.apply("grip_l"), socket.apply("grip_r"));
            case JADE_MIST -> mist(socket.apply("grip_r"));
            case RESTORE_PILL -> pill(socket.apply("grip_r"), socket.apply("head"));
        }
    }

    private int b(int i) { return art.beat(i); }
    private double fade(int end, double tail) { return 1 - smooth(end, end + tail, tick); }
    private boolean flying(int lane) {
        return !entity.stopped(lane) && tick >= launch(art, lane) && tick <= end(art, lane);
    }

    private void lingeringCut(Vec3 tip) {
        if (tick < b(1)) {
            mesh.glint(tip, .1 * smooth(0, b(0), tick), ICE);
            return;
        }
        if (tick > b(4) + 4) return;
        List<Vec3> path = tick < b(2) ? List.of(pose.origin(), feet) : pose.path();
        if (path.size() < 2) return;
        double flash = smooth(b(3) - 1, b(3) + 1, tick) * fade(b(4), 4);
        double alpha = fade(b(4), 4);
        double width = (.055 + .105 * flash) * alpha;
        for (int j = 1; j < path.size(); j++) {
            Vec3 from = center(path.get(j - 1), move);
            Vec3 to = center(path.get(j), move);
            mesh.edge(from, to, width, ICE);
            if (flash > 0) {
                double h = (double) j / (path.size() - 1);
                mesh.edge(from.add(0, (h - .5) * .49 * flash, 0),
                        to.add(0, (h - .5) * .58 * flash, 0), width * .6, ICE);
                mesh.cube(to.add(0, Math.sin(j * 17) * flash * .51, 0), .054 * flash, ICE.core(), alpha);
            }
        }
        var start = center(path.getFirst(), move);
        var end = center(path.getLast(), move);
        if (tick < b(2)) {
            for (int i = 0; i < 5; i++) {
                Vec3 to = feet.add(0, .52 + i * .21, 0).add(pose.side().scale(Math.sin(i * 4) * .35));
                mesh.beam(to.subtract(pose.forward().scale(Math.min(start.distanceTo(end), .46 + i * .19))),
                        to, .033, ICE.mid(), .85);
            }
        } else if (tick < b(3)) {
            mesh.glint(end.lerp(start, fraction(b(2), b(3), tick)), .09, ICE);
        } else {
            var at = start.lerp(end, .4);
            Vec3 ray = pose.forward().add(0, 1.8, 0).scale(.38 * flash);
            mesh.edge(at.subtract(ray), at.add(ray), .095 * flash, ICE);
            mesh.burst(at, (tick - b(3)) / 7, .96, ICE);
        }
    }

    private void sweep(int stage) {
        int start = b(2 * stage), end = b(2 * stage + 1);
        if (tick <= start || tick >= end + 5) return;
        double low = Math.max(start, tick - 5);
        double high = Math.min(end, tick);
        Vec3 previous = null;
        for (int i = 0; i <= 24; i++) {
            double time = low + (high - low) * i / 24;
            double pct = fraction(start, end, time);
            Vec3 dir = BeastGeometry.forward(pose.bladeYaw(art, stage, time));
            double elevation = stage == 0 ? 1.34 - .4 * pct : .85 + .65 * pct;
            Vec3 next = feet.add(0, elevation, 0).add(dir.scale(move.hit().far()));
            if (previous != null) mesh.edge(previous, next,
                    .195 * fade(end, 5) * Math.sin(Math.PI * (i - .5) / 24), ICE);
            previous = next;
        }
    }

    private void crescent(Vec3 tip) {
        if (tick < b(1)) {
            mesh.glint(tip, .088 * smooth(0, b(0), tick), ICE);
        } else if (flying(0) && !pose.flights().isEmpty()) {
            Vec3 at = pose.projectile(move, art, 0, tick);
            Vec3 along = pose.flights().getFirst().direction();
            Vec3 lean = UP.add(pose.side().scale(.63)).normalize();
            Vec3 base = at.subtract(along.scale(1.16));
            mesh.arc(base, along, lean, 1.18, -1.12, 2.24, .24, ICE);
            mesh.arc(base, along, lean, .97, -1.06, 2.12, .057, ICE);
            for (int i = 0; i < 6; i++) {
                Vec3 p = radial(base, along, lean, .99, -.87 + i * .34);
                mesh.beam(p.subtract(along.scale(.3 + .08 * i)), p, .035, ICE.mid(), .8);
            }
        }
    }

    private void stars(Vec3 hand) {
        if (tick > b(0) && tick < b(3) + 4) mesh.glint(hand, .09, ICE);
        for (int i = 0; i < 3; i++) {
            int fire = launch(art, i);
            if (tick >= end(art, i) || entity.stopped(i)) continue;
            double size = smooth(b(0) - 8 + i * 2, b(0) + i * 2, tick);
            if (size < .01) continue;
            Vec3 at = pose.star(i).add(0, -.58 * (1 - size), 0);
            Vec3 dir = UP.lerp(pose.forward(), smooth(b(0) - 6, fire, tick)).normalize();
            if (tick >= fire && i < pose.flights().size()) {
                dir = pose.flights().get(i).direction();
                at = pose.projectile(move, art, i, tick);
                mesh.beam(at.subtract(dir.scale(1.53)), at, .055, ICE.mid(), .62);
            }
            Vec3 guard = at.subtract(dir.scale(.3 * size));
            Vec3 cross = dir.cross(pose.side()).normalize().scale(.16 * size);
            mesh.edge(guard, at.add(dir.scale(.56 * size)), .1 * size, ICE);
            mesh.beam(guard.subtract(cross), guard.add(cross), .066 * size, COPPER.core(), 1);
            mesh.beam(at.subtract(dir.scale(.55 * size)), guard, .053 * size, ICE.deep(), 1);
            mesh.burst(pose.star(i), (tick - fire) / 5, .42, ICE);
        }
    }

    private void combo(Vec3 left, Vec3 right) {
        if (Math.abs(tick - b(1)) < 3) {
            mesh.edge(left.subtract(pose.forward().scale(.53)), left.add(pose.forward().scale(.2)), .1, COPPER);
            mesh.burst(left, (tick - b(1)) / 3, .46, COPPER);
        }
        if (Math.abs(tick - b(2)) < 4) {
            double arc = Math.toRadians(HumanBossRules.get().combo().elbowArc());
            mesh.arc(center(feet, move), pose.forward(), pose.side(), HumanBossRules.get().combo().elbowReach(),
                    -arc / 2, arc * fraction(b(2) - 3, b(2) + 3, tick), .13, COPPER);
        }
        if (tick >= b(3) - 5 && tick < b(4)) {
            double press = smooth(b(2), b(4), tick);
            mesh.arc(right, UP, pose.side(), .46 - .26 * press, tick * .2, 5, .065, COPPER);
            mesh.glint(right, .13 * press, COPPER);
        }
        if (!flying(0) || pose.flights().isEmpty()) return;
        Vec3 at = pose.projectile(move, art, 0, tick);
        double rotation = progress(art, 0, tick) * 3.2;
        mesh.glint(at, .21, COPPER);
        for (int i = 0; i < 3; i++) {
            double angle = TURN * i / 3 + rotation;
            mesh.arc(at, UP, pose.side(), .5, angle, 1.85, .12, COPPER);
            Vec3 previous = at.add(pose.forward().scale(.23));
            for (int j = 1; j <= 12; j++) {
                double t = j / 12.;
                Vec3 point = radial(at, UP, pose.side(), .47 * Math.sin(Math.PI * t),
                        angle + t * 1.95).subtract(pose.forward().scale(t * 1.38));
                mesh.edge(previous, point, .11 * (1 - t), COPPER);
                previous = point;
            }
        }
    }

    private void rush() {
        if (tick < b(1) || tick > b(2) + 3) return;
        Vec3 chest = center(feet, move);
        double power = fade(b(2), 3);
        for (int side : new int[]{-1, 1}) {
            Vec3 rim = chest.add(pose.side().scale(side * .28));
            mesh.arc(rim, pose.forward(), UP, .75, -1.22, 2.44, .112 * power, COPPER);
        }
        for (int i = 0; i < 9; i++) {
            Vec3 p = feet.add(0, .28 + i * .155, 0).add(pose.side().scale((i % 2 == 0 ? 1 : -1) * .32));
            mesh.beam(p.subtract(pose.forward().scale((1.14 + Math.sin(i * 2.6) * .38) * power)),
                    p, .048, i % 3 == 0 ? COPPER.core() : COPPER.mid(), .87 * power);
        }
        mesh.burst(chest, (tick - b(2)) / 4, .82, COPPER);
    }

    private void wave() {
        Vec3 at = center(pose.origin(), move);
        if (tick < b(1)) {
            mesh.glint(at.add(pose.forward().scale(.51)), .16 * smooth(0, b(0), tick), COPPER);
            return;
        }
        double radius = waveRadius(move, art, tick);
        double strength = fade(b(2), 4);
        if (strength <= 0) return;
        mesh.arc(at, X, Z, radius, 0, TURN, strength * .115, COPPER);
        for (int i : new int[]{-1, 1})
            mesh.arc(at.add(0, .19 * i, 0), X, Z, radius - .15, i * tick * .15, TURN * .85, .06 * strength, COPPER);
        mesh.burst(at, (tick - b(1)) / 9, .85, COPPER);
    }

    private void uppercut(Vec3 hand) {
        if (tick < b(1)) {
            mesh.glint(hand, .15 * smooth(0, b(0), tick), COPPER);
            return;
        }
        if (!flying(0) || pose.flights().isEmpty()) return;
        Vec3 at = pose.projectile(move, art, 0, tick);
        Vec3 axis = pose.flights().getFirst().direction();
        Vec3 side = pose.side();
        Vec3 normal = side.cross(axis).normalize();
        Vec3 wrist = at.subtract(axis.scale(.4));
        mesh.arc(wrist, normal, side, .37, 0, TURN, .095, COPPER);
        mesh.beam(wrist, at, .44, COPPER.deep(), 1);
        for (int i = 0; i < 4; i++) {
            Vec3 knuckle = at.add(side.scale((i - 1.5) * .16)).add(axis.scale(.18 - Math.abs(i - 1.5) * .044));
            mesh.beam(knuckle.subtract(normal.scale(.17)), knuckle.add(normal.scale(.21)), .15, COPPER.mid(), 1);
            mesh.cube(knuckle.add(normal.scale(.2)), .14, COPPER.core(), 1);
        }
        mesh.beam(at.subtract(normal.scale(.17)), at.add(side.scale(.27)).subtract(normal.scale(.15)), .19, COPPER.mid(), 1);
        for (int i = 0; i < 7; i++) {
            Vec3 p = radial(wrist, normal, side, .21, TURN * i / 7);
            mesh.beam(p, p.subtract(axis.scale(.51 + .32 * Math.sin(i * 3.67))), .047, COPPER.mid(), .85);
        }
    }

    private void lotus(Vec3 hand) {
        if (tick < b(1)) {
            mesh.glint(hand.add(0, .2, 0), .21, FIRE);
            return;
        }
        if (tick < b(3) && !entity.stopped(0)) {
            Vec3 seed = pose.lotusSeed(move, art, tick);
            mesh.glint(seed, HumanBossRules.get().lotus().seedRadius() * 1.45, FIRE);
            if (tick < b(2)) mesh.edge(seed, pose.lotusSeed(move, art, tick - 3), .078, FIRE);
            else {
                mesh.arc(seed, X, Z, .42, tick, TURN, .065, FIRE);
                mesh.arc(seed, UP, pose.side(), .33, tick * .3, TURN, .041, COPPER);
            }
        }
        if (tick < b(2) || tick > b(4)) return;
        Vec3 center = pose.lotusCenter(move);
        var lotus = HumanBossRules.get().lotus();
        double scale = smooth(b(2), b(3), tick);
        double open = smooth(b(3) - 1, b(3) + 5, tick);
        for (int i = 0; i < lotus.petals(); i++) {
            if (entity.stopped(i)) continue;
            Vec3 dir = BeastGeometry.forward(pose.yaw() + 360f * i / lotus.petals());
            Vec3 axis = dir.lerp(UP, .59 * (1 - open)).normalize();
            Vec3 at = pose.petal(move, art, i, tick);
            // Broad base, a luminous ridge and a turned-up point preserve the six distinct petals.
            for (int k = 0; k < 8; k++) {
                double u = (k + .5) / 8;
                double width = (.043 + .3 * Math.sin(Math.PI * u)) * scale;
                Vec3 p = at.add(axis.scale((u - .28) * .72 * scale)).add(0, .18 * u * u, 0);
                Vec3 side = dir.cross(UP).scale(width / 2);
                mesh.beam(p.subtract(side), p.add(side), .113 * scale, FIRE.mid(), .98);
                mesh.cube(p.add(0, .059, 0), .1 * scale, FIRE.core(), 1);
            }
            mesh.beam(at, at.subtract(dir.scale(.54 * open)), .058, COPPER.mid(), .76);
        }
        if (!entity.stopped(0)) mesh.burst(center, (tick - b(3)) / 9, .95, FIRE);
    }

    private void wisps(Vec3 left, Vec3 right) {
        for (int i = 0; i < 2; i++) {
            if (entity.stopped(i) || tick > b(3)) continue;
            var flame = pose.wisp(move, art, i, tick);
            var start = (i == 0 ? left : right).add(0, .16, 0);
            Vec3 at = start.lerp(flame, smooth(b(0), b(1), tick));
            mesh.glint(at, .242 * smooth(0, b(0), tick), FIRE);
            for (int j = 1; j <= 9 && tick > b(1) + (j - 1) * .6; j++) {
                var back = pose.wisp(move, art, i, tick - j * .6);
                mesh.edge(back, at, .15 * (1 - j / 10.), FIRE);
                at = back;
            }
        }
    }

    private void mist(Vec3 hand) {
        if (tick < b(1)) {
            mesh.glint(hand, .19 * smooth(0, b(0), tick), JADE);
            return;
        }
        if (tick > b(3)) return;
        Vec3 previous = null;
        for (int i = 0; i < pose.lanes(art.kind()); i++) {
            if (entity.stopped(i)) {
                previous = null;
                continue;
            }
            Vec3 center = pose.mist(move, art, i, tick);
            double height = .109 * Math.sin(i * 1.41 + tick * .25);
            Vec3 at = center.add(0, height, 0);
            mesh.cube(at, .24 + .076 * Math.sin(i * 1.7 + tick * .29), JADE.mid(), .32);
            Vec3 crest = at.add(0, .155, 0);
            if (previous != null) mesh.beam(crest, previous, .056, JADE.core(), .66);
            previous = crest;
            for (int j = 0; j < 5; j++) {
                double age = (tick * .068 + i * .37 + j * .2) % 1;
                Vec3 p = center.subtract(pose.forward().scale(age * .83))
                        .add(0, Math.sin(i * 2.71 + j) * age * .73 + .23, 0);
                mesh.cube(p, .21 * (1 - age), j % 2 == 0 ? JADE.core() : JADE.mid(), .46 * (1 - age));
            }
        }
    }

    private void pill(Vec3 hand, Vec3 neck) {
        if (tick >= b(0) && tick < b(1) + 2) {
            double swallow = smooth(b(1) - 2, b(1) + 2, tick);
            Vec3 at = hand.add(0, .1, 0).lerp(neck.add(0, .12, 0), swallow);
            mesh.glint(at, .137 * (1 - swallow), COPPER);
            mesh.arc(at, X, Z, .128, tick, TURN, .025 * (1 - swallow), COPPER);
        }
        if (tick < b(1) || tick >= b(3) + 7) return;
        double power = smooth(b(1), b(2), tick) * fade(b(3), 7);
        for (int i = 0; i < 24; i++) {
            double y = (i / 24. + tick * .034) % 1;
            Vec3 p = radial(feet.add(0, .25 + y * 1.78, 0), X, Z,
                    .42 + .17 * Math.sin(Math.PI * y), i * 2.4 + tick * .21);
            mesh.cube(p, .089 * power, i % 4 == 0 ? COPPER.core() : JADE.mid(), power);
        }
        for (int i = 0; i < 2; i++) {
            Vec3 last = null;
            for (int j = 0; j <= 20; j++) {
                double u = j / 20.;
                Vec3 p = radial(feet.add(0, .32 + u * .49 + fraction(b(1), b(3) + 7, tick), 0),
                        X, Z, .65, 3.9 * u + .26 * tick + i * Math.PI);
                if (last != null) mesh.edge(last, p, .052 * power * Math.sin(Math.PI * u), JADE);
                last = p;
            }
        }
        mesh.burst(feet.add(0, 1.23, 0), (tick - b(2)) / 9, .93, JADE);
    }
}
