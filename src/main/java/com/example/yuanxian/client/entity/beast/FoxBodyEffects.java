package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.FoxPose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.FoxArt.clamp;
import static com.example.yuanxian.client.entity.beast.FoxArt.smooth;

/** 裂空爪、逐月和擒龙尾。网格始终落在实际招式、尾骨和命中点上。 */
final class FoxBodyEffects {
    private static final double TAU = Math.PI * 2;
    private static final Vec3 WORLD_UP = new Vec3(0, 1, 0);
    private static final Vec3 WORLD_SIDE = new Vec3(0, 0, 1);
    private static final int HISTORY_SAMPLES = 14;
    private static final int BLADE_STEPS = 24;

    private FoxBodyEffects() {}

    static void draw(FoxScene scene, FoxArt art) {
        FoxPose body = scene.body();
        if (body != null) {
            switch (scene.move()) {
                case "claw" -> clawGesture(scene, art, body);
                case "chase" -> chase(scene, art, body);
                case "snare" -> snare(scene, art, body);
                default -> { }
            }
        }
        // 飞出的爪刃和真实命中可以晚于真身的出招阶段结束。
        for (FoxFrame.Blade blade : scene.blades()) {
            if (blade.power() > 0 && blade.radius() > 0) {
                crescent(art, blade, scene.t());
            }
        }
        for (FoxFrame.Impact impact : scene.impacts()) {
            if (impact.age() < 0 || impact.age() > 1.3) {
                continue;
            }
            switch (impact.type()) {
                case "claw" -> clawHit(art, impact);
                case "chase" -> chaseHit(art, impact);
                case "landing" -> landing(art, impact);
                case "snare" -> slam(art, impact);
                case "cut" -> cut(art, impact);
                default -> { }
            }
        }
    }

    private static void clawGesture(FoxScene scene, FoxArt art, FoxPose body) {
        double t = scene.t();
        double charge = pulse(t, .58, .99, 1.22);
        art.glow(body.near(), 1.13, 0xf83d58, charge * .53);
        if (t < .88 || t > 1.35) {
            return;
        }
        List<Vec3> swipe = new ArrayList<>(HISTORY_SAMPLES);
        for (int i = 0; i < HISTORY_SAMPLES; i++) {
            double sampleTime = .82 + clamp((t - .82) / .38) * .38 * i / (HISTORY_SAMPLES - 1);
            swipe.add(scene.pastBody(Math.max(0, t - sampleTime)).near());
        }
        double fade = 1 - smooth(t, 1.17, 1.35);
        tube(art, swipe, .055, 0xf94364, fade * .65, 5, false);
        art.line(swipe, 0xf94364, .11, fade * .82, .22);
        art.line(swipe, 0xfff5ed, .045, fade * .95, 0);
    }

    private static void crescent(FoxArt art, FoxFrame.Blade blade, double t) {
        Basis basis = basis(blade.direction(), WORLD_UP);
        Vec3 center = blade.center();
        double radius = blade.radius();
        double alpha = clamp(blade.power());
        double halfDepth = .045 + radius * .024;
        for (int i = 0; i < BLADE_STEPS; i++) {
            double angleA = -1.42 + 2.84 * i / BLADE_STEPS;
            double angleB = -1.42 + 2.84 * (i + 1) / BLADE_STEPS;
            Vec3 outerA = crescentPoint(center, basis, radius, angleA, 0, 0);
            Vec3 outerB = crescentPoint(center, basis, radius, angleB, 0, 0);
            Vec3 innerA = crescentPoint(center, basis, radius, angleA, .48, 0);
            Vec3 innerB = crescentPoint(center, basis, radius, angleB, .48, 0);
            Vec3 normal = basis.side().scale(halfDepth);
            art.quad(outerA.add(normal), outerB.add(normal), innerB.add(normal), innerA.add(normal),
                0xca2449, alpha * .65);
            art.quad(innerA.subtract(normal), innerB.subtract(normal), outerB.subtract(normal), outerA.subtract(normal),
                0xca2449, alpha * .65);
            art.quad(outerA.subtract(normal), outerB.subtract(normal), outerB.add(normal), outerA.add(normal),
                0xffd1c6, alpha * .8);
            art.quad(innerA.add(normal), innerB.add(normal), innerB.subtract(normal), innerA.subtract(normal),
                0x9c2541, alpha * .55);
            for (int side = -1; side <= 1; side += 2) {
                double depth = side * (halfDepth + .007);
                Vec3 a = crescentPoint(center, basis, radius, angleA, .035, depth);
                Vec3 b = crescentPoint(center, basis, radius, angleB, .035, depth);
                Vec3 c = crescentPoint(center, basis, radius, angleB, .19, depth);
                Vec3 d = crescentPoint(center, basis, radius, angleA, .19, depth);
                if (side > 0) {
                    art.quad(a, b, c, d, 0xfff0e6, alpha * .82);
                } else {
                    art.quad(d, c, b, a, 0xfff0e6, alpha * .82);
                }
            }
        }
        List<Vec3> outer = new ArrayList<>(BLADE_STEPS + 1);
        List<Vec3> core = new ArrayList<>(BLADE_STEPS + 1);
        for (int i = 0; i <= BLADE_STEPS; i++) {
            double angle = -1.42 + 2.84 * i / BLADE_STEPS;
            outer.add(crescentPoint(center, basis, radius, angle, 0, 0));
            core.add(crescentPoint(center, basis, radius, angle, .035, halfDepth + .012));
        }
        art.line(outer, 0xff4b63, .105, alpha * .8, .30);
        art.line(core, 0xfff5e9, .042, alpha, .14);
        for (int j = 0; j < 3; j++) {
            List<Vec3> inner = new ArrayList<>(12);
            for (int k = 0; k < 12; k++) {
                double angle = -1.15 + k * .205;
                inner.add(offset(center, basis, -.35 + radius * (Math.cos(angle) * .71 - j * .14),
                    Math.sin(angle) * radius * (.85 - j * .1), .04 * j));
            }
            art.line(inner, j == 0 ? 0xffe4dc : 0xeb536a, .025, alpha * (.6 - j * .12), 0);
            List<Vec3> trail = new ArrayList<>(13);
            double side = j - 1;
            for (int k = 0; k <= 12; k++) {
                double u = k / 12.0;
                trail.add(offset(center, basis, -.4 - u * (2.3 + j * .6),
                    side * (.55 + .25 * u) + Math.sin(u * Math.PI) * .14 * Math.sin(t * 5 + j),
                    .08 * side + u * .1 * Math.sin(t * 4 + j)));
            }
            art.line(trail, j == 1 ? 0xffece7 : 0xd94361, j == 1 ? .025 : .018,
                alpha * (.42 - j * .06), .035);
        }
    }

    private static Vec3 crescentPoint(Vec3 center, Basis basis, double radius, double angle,
                                     double inset, double depth) {
        double taper = Math.cos(angle / 1.42 * Math.PI * .5);
        return offset(center, basis, radius * (Math.cos(angle) - inset * taper),
            Math.sin(angle) * radius, depth);
    }

    private static void chase(FoxScene scene, FoxArt art, FoxPose body) {
        double t = scene.t();
        double flight = pulse(t, .68, 1.03, 2.8);
        double blaze = smooth(t, .68, 1.08) * (1 - smooth(t, 2.27, 2.7));
        if (flight <= 0) {
            return;
        }
        FoxPose[] history = new FoxPose[HISTORY_SAMPLES];
        List<Vec3> wake = new ArrayList<>(HISTORY_SAMPLES);
        for (int i = 0; i < HISTORY_SAMPLES; i++) {
            double ago = Math.min(Math.max(0, t - .68), .43 * (1 - i / (HISTORY_SAMPLES - 1.0)));
            history[i] = scene.pastBody(ago);
            wake.add(history[i].chest());
        }
        tube(art, wake, .38, 0xfff4ec, flight * .20, 8, true);
        tube(art, wake, .11, 0xfff7f0, flight * .60, 6, true);
        art.line(wake, 0xfff4ec, .76, flight * .23, .78);
        art.line(wake, 0xfff7f0, .22, flight * .76, .25);
        for (int tail = 0; tail < 9; tail++) {
            List<Vec3> path = new ArrayList<>(HISTORY_SAMPLES);
            for (FoxPose past : history) {
                path.add(past.tip(tail));
            }
            int color = tail % 3 == 0 ? 0xff6c80 : 0xfff4ea;
            tube(art, path, .15, color, blaze * .25, 5, true);
            art.line(path, color, .036 + tail % 3 * .013, blaze * .65, .18);
            for (int i = 1; i < HISTORY_SAMPLES; i++) {
                art.line(path.get(i - 1), path.get(i), tail % 3 == 0 ? 0xff4767 : 0xfff7ed,
                    i * .026, blaze * i * .024);
            }
        }
        List<Vec3> main = new ArrayList<>(HISTORY_SAMPLES);
        for (FoxPose past : history) {
            main.add(past.point(0, 2.4, 0));
        }
        art.line(main, 0xffd4d5, .4, flight * .21, .5);
        art.line(main, 0xfff6ed, .1, flight * .7, .22);
        art.glow(body.chest(), 2.03, 0xfff2ed, blaze * .5);
        art.glow(body.tail(6, .51), 2.63, 0xffd9e8, blaze * .45);
        for (int k = 0; k < 3; k++) {
            Vec3 head = body.brow();
            Vec3 tip = body.tail(k * 3, .94);
            Basis frame = basis(tip.subtract(head), WORLD_UP);
            List<Vec3> edge = new ArrayList<>(25);
            for (int j = 0; j <= 24; j++) {
                double u = j / 24.0;
                double radius = Math.pow(Math.sin(u * Math.PI), .8);
                double angle = k * 2.094 + u * 4.6 - t * 9.7;
                edge.add(head.lerp(tip, u).add(frame.up().scale(1.56 * radius * Math.cos(angle)))
                    .add(frame.side().scale(1.51 * radius * Math.sin(angle))));
            }
            int color = k == 1 ? 0xffc4d3 : 0xf5f4fe;
            tube(art, edge, .0225, color, blaze * .45, 4, false);
            art.line(edge, color, .045, blaze * .7, .19);
            art.line(edge.subList(5, 15), 0xfffaf1, .114, blaze * .24, .31);
        }
        List<Vec3> spine = List.of(body.brow(), body.chest(), body.tail(5, .15), body.tail(5, .55));
        tube(art, spine, .24, 0xfff5eb, flight * .12, 8, false);
        art.line(spine, 0xfff5eb, .48, flight * .16, .38);
        art.line(spine, 0xfff9f1, .055, flight * .64, .18);
        for (int i = 0; i < 5; i++) {
            FoxPose past = history[HISTORY_SAMPLES - 2 - i];
            double y = .75 + i * .6;
            art.line(List.of(body.point(.5, y, 1), past.point(2.2, y + .08, 1.05)),
                i % 2 == 0 ? 0xfff5eb : 0xffacb7, .03, flight * .48, .08);
        }
    }

    private static void snare(FoxScene scene, FoxArt art, FoxPose body) {
        double t = scene.t();
        double pull = scene.bound() ? smooth(t, 2.15, 2.7) * (1 - smooth(t, 4.36, 4.81)) : 0;
        if (pull > 0) {
            art.glow(body.tail(5, .88), 1.81, 0xfd4a52, .3 * pull);
            for (int i = 0; i < 8; i++) {
                double f = (i / 8.0 + t * .83) % 1;
                double u = .23 + .67 * f;
                Vec3 at = body.tail(5, u);
                Basis frame = basis(body.tail(5, Math.min(1, u + .015))
                    .subtract(body.tail(5, Math.max(0, u - .015))), WORLD_UP);
                double direction = (f * 3.4 - t) * TAU;
                Vec3 point = at.add(frame.up().scale(.62 * Math.cos(direction)))
                    .add(frame.side().scale(.61 * Math.sin(direction)));
                Vec3 end = point.add(frame.forward().scale(.16))
                    .add(frame.up().scale(.06 * Math.sin(i))).add(frame.side().scale(.06 * Math.cos(i)));
                art.line(List.of(point, end), 0xffb79b, .034, pull * Math.sin(f * Math.PI), .08);
            }
        }
        double reach = pulse(t, 1, 1.55, 2.2);
        if (reach > 0) {
            art.glow(body.tip(5), .26, 0xff536a, reach * .32);
            flecks(art, body.tip(5), .12, 7, .65, 0xffc9c8, reach * .6);
        }
    }

    private static void clawHit(FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        double fade = 1 - smooth(age, .08, .46);
        art.flash(impact.at(), age / .44, 2.9, 0xff8e77);
        art.glow(impact.at(), .7, 0xffc3b6, fade * .5);
        flecks(art, impact.at(), age, 20, 3.8, 0xffccd0, fade);
    }

    private static void chaseHit(FoxArt art, FoxFrame.Impact impact) {
        art.flash(impact.at(), impact.age() / .44, 3.8, 0xffcbab);
        flecks(art, impact.at(), impact.age(), 12, 4.0, 0xfff3e8,
            1 - smooth(impact.age(), .08, .44));
    }

    private static void landing(FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        double alpha = 1 - smooth(age, .12, .85);
        if (alpha <= 0) {
            return;
        }
        Vec3 normal = surfaceNormal(impact.normal());
        Basis frame = basis(normal, WORLD_SIDE);
        surfaceRing(art, impact.at(), normal, .64 + 3.15 * smooth(age, 0, .8), .055,
            0xffe7d7, alpha * .73);
        if (normal.y > .65) {
            art.pool(impact.at().add(normal.scale(.025)), 4.5, 0xfdc6b3, alpha * .37);
        }
        for (int i = 0; i < 14; i++) {
            double angle = i * 2.399;
            Vec3 radial = frame.up().scale(Math.cos(angle)).add(frame.side().scale(Math.sin(angle)));
            double height = Math.max(.07, .45 * Math.sin(Math.min(Math.PI, age * 4))) * (1 + i % 3 * .1);
            Vec3 at = impact.at().add(radial.scale(1 + age * 4)).add(normal.scale(height));
            shard(art, at, radial, normal, .09 + i % 3 * .025, age * 4 + i, 0xc7b9cb, alpha * .48);
        }
    }

    private static void slam(FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        double alpha = 1 - smooth(age, .28, 1.03);
        if (alpha <= 0) {
            return;
        }
        Vec3 at = impact.at();
        art.flash(at, age / .43, 2.35, 0xff9375);
        art.glow(at, 1.4, 0xf0bbc2, (1 - smooth(age, .1, .7)) * .18);
        if (impact.normal().lengthSqr() < 1.0e-8) {
            flecks(art, at, age, 20, 3.2, 0xffc9b0, alpha);
            return;
        }
        Vec3 normal = impact.normal().normalize();
        Basis frame = basis(normal, WORLD_SIDE);
        Vec3 surface = at.add(normal.scale(.035));
        surfaceRing(art, surface, normal, .42 + 3.34 * smooth(age, 0, .73), .052,
            0xffdfcb, alpha * .62);
        if (normal.y > .65) {
            art.pool(surface, 3.4, 0xffb8a2, alpha * .20);
        }
        for (int i = 0; i < 11; i++) {
            double angle = i * 2.399;
            double length = .8 + i % 4 * .45;
            Vec3 radial = frame.up().scale(Math.cos(angle)).add(frame.side().scale(Math.sin(angle)));
            Vec3 end = surface.add(radial.scale(length));
            Vec3 bend = surface.lerp(end, .55).add(frame.side().scale(.06 * Math.sin(i * 3.7)));
            art.line(List.of(surface, bend, end), 0x695d77, .035, alpha * .9, 0);
        }
        for (int i = 0; i < 20; i++) {
            double angle = i * 2.399;
            double speed = 1.8 + i % 5 * .4;
            Vec3 radial = frame.up().scale(Math.cos(angle)).add(frame.side().scale(Math.sin(angle)));
            Vec3 airborne = surface.add(radial.scale(age * speed))
                .add(normal.scale(.3 + (2.7 + i % 3 * .4) * age)).add(0, -4.4 * age * age, 0);
            double clearance = airborne.subtract(surface).dot(normal);
            if (clearance < .03) {
                airborne = airborne.add(normal.scale(.03 - clearance));
            }
            shard(art, airborne, radial, normal, .06 + i % 3 * .045,
                age * (3 + i % 4) + i, i % 2 == 0 ? 0xb7a9bb : 0x91899e, alpha * .86);
        }
    }

    private static void cut(FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        double alpha = 1 - smooth(age, .08, .65);
        art.flash(impact.at(), age / .38, 1.75, 0xffd9b6);
        art.glow(impact.at(), 1.1, 0xff7a8e, alpha * .42);
        flecks(art, impact.at(), age, 16, 3.1, 0xfff0df, alpha * .9);
        for (int i = 0; i < 6 && alpha > 0; i++) {
            double angle = i * TAU / 6;
            Vec3 ray = new Vec3(Math.cos(angle), .4 * Math.sin(angle * 2), Math.sin(angle)).normalize();
            Vec3 from = impact.at().add(ray.scale(.16 + age));
            Vec3 to = impact.at().add(ray.scale(.6 + 3 * age));
            art.line(List.of(from, from.lerp(to, .55).add(0, .12 * Math.sin(i + age * 9), 0), to),
                i % 2 == 0 ? 0xffeee6 : 0xff4767, .035, alpha * .65, .10);
        }
    }

    private static void flecks(FoxArt art, Vec3 origin, double age, int count, double spread,
                               int color, double alpha) {
        if (alpha <= 0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            double speed = .7 + i % 5 * .22;
            Vec3 ray = new Vec3(Math.cos(angle), Math.sin(angle * 1.71) * .65, Math.sin(angle));
            Vec3 point = origin.add(ray.scale(spread * age * speed)).add(0, .3, 0);
            Vec3 end = point.add(.08 * Math.cos(angle), .10 + .07 * (i % 3), .08 * Math.sin(angle));
            art.line(point, end, color, .025, alpha * (.4 + .6 * (i % 4) / 3));
        }
    }

    /** 有截面的封闭管面；光晕仍由细线单独补充，远近观察都保留轮廓。 */
    private static void tube(FoxArt art, List<Vec3> path, double radius, int color, double alpha,
                             int sides, boolean taper) {
        if (alpha <= 0 || path.size() < 2) {
            return;
        }
        Vec3[] previous = null;
        double previousAlpha = 0;
        for (int i = 0; i < path.size(); i++) {
            double u = i / (path.size() - 1.0);
            double width = taper ? radius * (.10 + .90 * Math.sqrt(u)) : radius;
            double opacity = taper ? alpha * (.12 + .88 * u) : alpha;
            Vec3 from = path.get(Math.max(0, i - 1));
            Vec3 to = path.get(Math.min(path.size() - 1, i + 1));
            Basis frame = basis(to.subtract(from), WORLD_UP);
            Vec3[] ring = new Vec3[sides];
            for (int j = 0; j < sides; j++) {
                double angle = j * TAU / sides;
                ring[j] = path.get(i).add(frame.up().scale(width * Math.cos(angle)))
                    .add(frame.side().scale(width * Math.sin(angle)));
            }
            if (previous != null && path.get(i).distanceToSqr(path.get(i - 1)) > 1.0e-10) {
                for (int j = 0; j < sides; j++) {
                    int next = (j + 1) % sides;
                    art.gradient(previous[j], previous[next], ring[next], ring[j],
                        color, color, previousAlpha, opacity);
                }
            }
            if (i == 0 || i == path.size() - 1) {
                for (int j = 0; j < sides; j++) {
                    if (i == 0) {
                        art.tri(path.get(i), ring[(j + 1) % sides], ring[j], color, opacity * .72);
                    } else {
                        art.tri(path.get(i), ring[j], ring[(j + 1) % sides], color, opacity * .72);
                    }
                }
            }
            previous = ring;
            previousAlpha = opacity;
        }
    }

    private static void surfaceRing(FoxArt art, Vec3 center, Vec3 normal, double radius,
                                    double width, int color, double alpha) {
        Basis frame = basis(normal, WORLD_SIDE);
        List<Vec3> path = new ArrayList<>(49);
        for (int i = 0; i <= 48; i++) {
            double angle = i * TAU / 48;
            path.add(center.add(frame.up().scale(radius * Math.cos(angle)))
                .add(frame.side().scale(radius * Math.sin(angle))));
        }
        tube(art, path, width * .5, color, alpha * .65, 4, false);
        art.line(path, color, width, alpha, .115);
    }

    private static void shard(FoxArt art, Vec3 center, Vec3 direction, Vec3 normal, double size,
                              double spin, int color, double alpha) {
        Basis frame = basis(direction, normal);
        Vec3 axis = frame.up().scale(Math.cos(spin)).add(frame.side().scale(Math.sin(spin)));
        Vec3 perpendicular = frame.side().scale(Math.cos(spin)).subtract(frame.up().scale(Math.sin(spin)));
        Vec3 a = center.subtract(frame.forward().scale(size));
        Vec3 b = center.add(frame.forward().scale(size)).add(axis.scale(size * .5));
        Vec3 c = center.add(axis.scale(size * 1.8));
        Vec3 d = center.subtract(axis.scale(size * .3)).add(perpendicular.scale(size * .7));
        art.tri(a, c, b, color, alpha);
        art.tri(b, d, a, color, alpha * .72);
        art.tri(c, d, b, color, alpha * .84);
        art.tri(a, d, c, color, alpha * .62);
    }

    private static Vec3 surfaceNormal(Vec3 normal) {
        return normal.lengthSqr() > 1.0e-8 ? normal.normalize() : WORLD_UP;
    }

    private static Basis basis(Vec3 direction, Vec3 preferredUp) {
        Vec3 forward = direction.lengthSqr() > 1.0e-10 ? direction.normalize() : new Vec3(1, 0, 0);
        Vec3 up = preferredUp.subtract(forward.scale(preferredUp.dot(forward)));
        if (up.lengthSqr() < 1.0e-8) {
            Vec3 fallback = Math.abs(forward.z) < .9 ? WORLD_SIDE : new Vec3(1, 0, 0);
            up = fallback.subtract(forward.scale(fallback.dot(forward)));
        }
        up = up.normalize();
        return new Basis(forward, up, forward.cross(up).normalize());
    }

    private static Vec3 offset(Vec3 center, Basis basis, double forward, double up, double side) {
        return center.add(basis.forward().scale(forward)).add(basis.up().scale(up)).add(basis.side().scale(side));
    }

    private static double pulse(double t, double start, double peak, double end) {
        return smooth(t, start, peak) * (1 - smooth(t, peak, end));
    }

    private record Basis(Vec3 forward, Vec3 up, Vec3 side) {}
}
