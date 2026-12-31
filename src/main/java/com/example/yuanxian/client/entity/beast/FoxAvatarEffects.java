package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.FoxPose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.FoxArt.clamp;
import static com.example.yuanxian.client.entity.beast.FoxArt.smooth;

/** 天狐法相的世界空间法轮、九尾朱火、神爪与离火光柱。 */
final class FoxAvatarEffects {
    private static final int WHITE = 0xfff4e9;
    private static final int RED = 0xdf243b;
    private static final int GOLD = 0xffcb72;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double TURN = Math.PI * 2;

    private FoxAvatarEffects() {}

    static void draw(FoxScene scene, FoxArt art) {
        FoxPose avatar = scene.avatar();
        if (avatar != null && avatar.alpha() > .001) {
            double alpha = clamp(avatar.alpha());
            double time = avatar.time();
            double flowTime = (scene.boss().tickCount + scene.partial()) / 20.0;
            mandala(art, avatar, flowTime, alpha);
            aura(art, avatar, flowTime, alpha);
            switch (avatar.clip()) {
                case "descent" -> descent(art, avatar, time, alpha);
                case "palm" -> palmWindup(scene, art, avatar, time, alpha);
                case "skyTails" -> tailSweep(scene, art, time, alpha);
                case "ray" -> rayCharge(art, avatar, time, alpha);
                default -> { }
            }
        }
        if ("descent".equals(scene.move())) caster(scene, art);
        FoxFrame.Beam beam = scene.ray();
        if (beam != null && beam.power() > .001) ray(scene, art, beam);
        for (FoxFrame.Impact impact : scene.impacts()) {
            switch (impact.type()) {
                case "palm" -> palmImpact(scene, art, impact);
                case "tail" -> tailImpact(art, impact);
                case "relay" -> relay(scene, art, impact);
                default -> { }
            }
        }
    }

    private static void mandala(FoxArt art, FoxPose pose, double time, double alpha) {
        Vec3 center = pose.point(1, 2.72, -1.41);
        Vec3 horizontal = pose.forward().scale(-1);
        art.glow(center, 28, 0xedaa8d, .116 * alpha);
        for (int band = 0; band < 3; band++) {
            double radius = 19.5 + band * 1.15;
            List<Vec3> arc = new ArrayList<>(57);
            for (int step = 0; step <= 56; step++) {
                double angle = -.18 * Math.PI + step / 56.0 * 1.36 * Math.PI;
                arc.add(planePoint(center, horizontal, UP, radius, angle));
            }
            art.line(arc, band == 1 ? GOLD : WHITE, band == 1 ? .133 : .072,
                    (.29 + .064 * band) * alpha, .12);
        }
        for (int glyph = 0; glyph < 12; glyph++) {
            double angle = -.13 * Math.PI + glyph / 11.0 * 1.26 * Math.PI;
            List<Vec3> stroke = new ArrayList<>(8);
            for (int step = 0; step <= 7; step++) {
                double u = step / 7.0;
                stroke.add(planePoint(center, horizontal, UP,
                        20.5 + .4 * Math.sin(u * Math.PI), angle + u * .055));
            }
            art.line(stroke, RED, .18, .53 * alpha, .12);
            art.line(planePoint(center, horizontal, UP, 18.8, angle),
                    planePoint(center, horizontal, UP, 20.1, angle + .012), GOLD, .075, .48 * alpha);
            art.glow(planePoint(center, horizontal, UP, 20.5, angle + .029), .85,
                    0xff9b68, (.26 + .13 * Math.sin(glyph * 2.39 + time * 1.6)) * alpha);
        }
        for (int side = -1; side <= 1; side += 2) {
            double[][] ears = {{side * 9, 14}, {side * 12, 23}, {side * 3.5, 18.4}, {side * 6.8, 15.8}};
            List<Vec3> outer = new ArrayList<>(4);
            List<Vec3> inner = new ArrayList<>(3);
            for (int point = 0; point < ears.length; point++) {
                outer.add(center.add(horizontal.scale(ears[point][0])).add(0, ears[point][1], 0));
                if (point < 3) {
                    inner.add(center.add(horizontal.scale(ears[point][0] * .88))
                            .add(0, ears[point][1] - .7, 0));
                }
            }
            art.line(outer, WHITE, .083, .38 * alpha, .1);
            art.line(inner, RED, .12, .45 * alpha, .1);
        }
        art.glow(planePoint(center, horizontal, UP, 20.8, cycle(time * .14) * Math.PI),
                .48, GOLD, .16 * alpha);
    }

    private static void aura(FoxArt art, FoxPose pose, double time, double alpha) {
        for (int tail = 0; tail < 9; tail++) tailFire(art, pose, tail, time, alpha);
        for (int eye = 0; eye < 2; eye++) {
            Vec3 pupil = pose.eye(eye).subtract(art.view().scale(.43));
            art.glow(pupil, 1.42, 0xff9413, .83 * alpha);
            art.glow(pupil, .47, WHITE, .94 * alpha);
        }
        for (int tail = 0; tail < 9; tail += 2) {
            List<Vec3> flow = new ArrayList<>(12);
            for (int step = 5; step <= 16; step++) flow.add(pose.tail(tail, step / 16.0).add(0, -.12, 0));
            art.line(flow, WHITE, .09, .25 * alpha, .12);
        }
    }

    private static void tailFire(FoxArt art, FoxPose pose, int index, double time, double alpha) {
        Vec3 tip = pose.tip(index);
        Vec3 base = pose.tail(index, .91);
        Vec3 axis = direction(tip.subtract(base), UP);
        Vec3 rise = direction(axis.scale(.65).add(0, .82, 0), UP);
        Vec3 across = perpendicular(rise);
        Vec3 depth = rise.cross(across).normalize();
        art.glow(base.lerp(tip, .7), 2.9, RED, .31 * alpha);
        art.glow(tip, 1.48, 0xff6954, .52 * alpha);
        for (int fork = 0; fork < 3; fork++) {
            double seed = index * 1.79 + fork * 2.1;
            Vec3 widthAxis = across.scale(Math.cos(seed)).add(depth.scale(Math.sin(seed)));
            Vec3 root = base.lerp(tip, .42 + .24 * fork);
            double extent = 3.3 + .9 * Math.sin(time * 4.5 + seed) + .45 * fork;
            Vec3 lastLeft = null;
            Vec3 lastRight = null;
            List<Vec3> spine = new ArrayList<>(8);
            for (int step = 0; step <= 7; step++) {
                double u = step / 7.0;
                double wave = Math.sin(u * 7 - time * 5.5 + seed) * (.2 + .6 * u);
                Vec3 point = root.add(rise.scale(u * extent))
                        .add(widthAxis.scale(wave + (fork - 1) * u * .95));
                double width = .47 * Math.sin(Math.PI * Math.pow(u, .72)) * (1 - .3 * fork);
                Vec3 left = point.add(widthAxis.scale(width));
                Vec3 right = point.subtract(widthAxis.scale(width));
                if (lastLeft != null) {
                    art.gradient(lastLeft, lastRight, right, left, fork == 1 ? 0xf54740 : RED,
                            0xff7659, .59 * alpha * (1 - .35 * u), .40 * alpha * (1 - u));
                }
                spine.add(point);
                lastLeft = left;
                lastRight = right;
            }
            art.line(spine, fork == 1 ? 0xffad86 : 0xff463c, .095, .66 * alpha, .12);
        }
        for (int spark = 0; spark < 3; spark++) {
            double u = cycle(time * .65 + index * .173 + spark * .337);
            Vec3 at = tip.add(rise.scale(1.8 + 5 * u))
                    .add(across.scale(Math.sin(index + spark * 2 + u * 5) * (1 + u)));
            art.line(at, at.add(rise.scale(.28 + .25 * u)), spark == 0 ? GOLD : RED,
                    .065, (1 - u) * .7 * alpha);
        }
    }

    private static void descent(FoxArt art, FoxPose pose, double time, double alpha) {
        Vec3 origin = pose.feet();
        double summon = smooth(time, 1, 2.4) * (1 - smooth(time, 3.8, 5.79)) * alpha;
        double radius = 27 * smooth(time, 1.06, 3.28);
        art.ring(origin.add(0, .08, 0), radius, GOLD, .14, summon * .62, .38);
        art.ring(origin.add(0, .11, 0), radius * .955, RED, .23, summon * .64, .55);
        for (int tail = 0; tail < 9; tail++) {
            double angle = tail * TURN / 9 + .31 * time;
            List<Vec3> arc = new ArrayList<>(19);
            for (int step = 0; step <= 18; step++) {
                double u = step / 18.0;
                double spin = angle + u * .51;
                double r = radius * (.72 + .26 * Math.sin(u * Math.PI));
                arc.add(origin.add(Math.cos(spin) * r,
                        .09 + u * u * (9 + 2 * Math.sin(time * 2 + tail)), Math.sin(spin) * r));
            }
            art.glow(arc.getFirst(), 3.25, 0xff9775, summon * .71);
            art.line(arc, tail % 2 == 0 ? WHITE : GOLD, .123, summon * .62, .28);
        }
        double motes = alpha * (1 - smooth(time, 5.3, 7));
        for (int mote = 0; mote < 30; mote++) {
            double phase = cycle(time * .28 + mote * .617);
            double angle = mote * 2.399 + time * .19;
            double r = 21 * (.4 + .6 * cycle(mote * .381));
            Vec3 at = origin.add(Math.cos(angle) * r, phase * 17, Math.sin(angle) * r);
            art.line(at, at.add(.12 * Math.sin(angle), .42 + phase * .7, .12 * Math.cos(angle)),
                    mote % 4 == 0 ? RED : WHITE, .07, motes * (1 - phase) * .5);
        }
    }

    private static void caster(FoxScene scene, FoxArt art) {
        FoxPose body = scene.body();
        double time = scene.t();
        double charge = smooth(time, .2, 1.5) * (1 - smooth(time, 4.5, 5.6));
        smallFlame(art, body.far(), body.side(), .42, time, charge);
        art.glow(body.chest(), 1.1, RED, .2 * charge);
        FoxPose avatar = scene.avatar();
        if (avatar == null || time <= 1 || time >= 4.3) return;
        for (int strand = 0; strand < 7; strand++) {
            double u = cycle(time * .38 + strand / 7.0);
            Vec3 at = body.far().lerp(avatar.chest(), u).add(0, 7 * Math.sin(u * Math.PI), 0)
                    .add(body.side().scale(2 * Math.sin(strand * 2.4 + u * 6)));
            art.line(at, at.add(0, .8, 0).add(body.side().scale(-.25)), WHITE, .09, .52 * charge);
        }
    }

    private static void palmWindup(FoxScene scene, FoxArt art, FoxPose pose, double time, double alpha) {
        double windup = smooth(time, .78, 2.39) * (1 - smooth(time, 2.75, 3.06)) * alpha;
        Vec3 center = scene.palm();
        double radius = scene.palmRadius();
        art.ring(center, radius, 0xff7473, .12, .62 * windup, .32);
        art.ring(center, radius * (1 - smooth(time, 1.2, 2.83)),
                0xffc697, .086, .63 * windup, .15);
        if (time <= 1.1 || time >= 2.81) return;
        Vec3 foot = pose.near();
        for (int streak = 0; streak < 5; streak++) {
            Vec3 lateral = pose.side().scale(streak - 2);
            Vec3 from = foot.add(lateral).add(0, .1, 0);
            Vec3 to = foot.add(lateral).add(0, 3 + streak * .6, 0).add(pose.forward().scale(.6));
            art.line(from, to, WHITE, .12, .4 * smooth(time, 2.25, 2.8) * alpha);
        }
        smallFlame(art, foot, pose.side(), 1.7, time, .7 * smooth(time, 1, 2.2) * alpha);
    }

    private static void tailSweep(FoxScene scene, FoxArt art, double time, double alpha) {
        if (time <= 1.85 || time >= 4.7) return;
        FoxPose[] history = new FoxPose[14];
        for (int sample = 0; sample < history.length; sample++) {
            double ago = Math.min((history.length - 1 - sample) * .048, Math.max(0, time - 1.8));
            history[sample] = scene.pastAvatar(ago);
        }
        for (int tail = 0; tail < 9; tail++) {
            double power = smooth(time, 1.87 + .035 * tail, 2.42 + .035 * tail)
                    * (1 - smooth(time, 3.53, 4.28)) * alpha;
            List<Vec3> edge = new ArrayList<>(history.length);
            List<Vec3> outer = new ArrayList<>(history.length);
            Vec3 lastEdge = null;
            Vec3 lastInner = null;
            Vec3 lastOuter = null;
            for (int sample = 0; sample < history.length; sample++) {
                FoxPose pose = history[sample];
                Vec3 point = pose.tail(tail, .96);
                Vec3 inside = pose.tail(tail, .73);
                Vec3 rim = pose.tail(tail, .88);
                double weight = sample / (double) (history.length - 1);
                if (lastEdge != null) {
                    art.quad(lastEdge, point, inside, lastInner, 0xff3f55, .35 * power * weight);
                    art.quad(lastEdge, point, rim, lastOuter, 0xffe1be, .26 * power * weight);
                    art.line(List.of(lastEdge, point), 0xff524a, .12 + .48 * weight,
                            .81 * power * weight, .52);
                }
                edge.add(point);
                outer.add(rim);
                lastEdge = point;
                lastInner = inside;
                lastOuter = rim;
            }
            art.line(edge, WHITE, .118, .78 * power, .15);
            art.line(outer, RED, .145, .62 * power, .18);
        }
    }

    private static void rayCharge(FoxArt art, FoxPose pose, double time, double alpha) {
        double charge = smooth(time, .5, 2) * (1 - smooth(time, 2.35, 2.7)) * alpha;
        if (charge < .001) return;
        Vec3 mouth = pose.mouth();
        Vec3 across = direction(pose.side(), new Vec3(0, 0, 1));
        Vec3 forward = direction(pose.forward(), new Vec3(-1, 0, 0));
        art.glow(mouth, 2.6 * charge, RED, .45 * charge);
        art.glow(mouth, 1.3 * charge, WHITE, .8 * charge);
        for (int stream = 0; stream < 12; stream++) {
            double q = cycle(stream / 12.0 + time * .7);
            double angle = stream * 2.399 + time;
            double radius = (1 - q) * 6 + .5;
            Vec3 at = mouth.add(across.scale(Math.cos(angle) * radius))
                    .add(0, Math.sin(angle) * radius, 0)
                    .add(forward.scale(Math.cos(angle * 1.7) * radius));
            art.line(at, at.lerp(mouth, .25), stream % 3 == 0 ? RED : WHITE, .13, charge * q);
        }
    }

    private static void ray(FoxScene scene, FoxArt art, FoxFrame.Beam beam) {
        Vec3 delta = beam.to().subtract(beam.from());
        double length = delta.length();
        if (length < .001) return;
        Vec3 axis = delta.scale(1 / length);
        Vec3 side = perpendicular(axis);
        Vec3 up = side.cross(axis).normalize();
        double power = clamp(beam.power());
        double radius = scene.rayRadius();
        double time = (scene.boss().tickCount + scene.partial()) / 20.0;
        tube(art, beam.from(), axis, side, up, length, radius, time, RED, power * .18, 10);
        tube(art, beam.from(), axis, side, up, length, radius * .73, time, 0xff8969, power * .36, 8);
        tube(art, beam.from(), axis, side, up, length, radius * .47, time, WHITE, power * .89, 8);
        art.line(beam.from(), beam.to(), 0xffffff, radius * .34, .92 * power);
        for (int sample = 0; sample <= 12; sample++) {
            double q = sample / 12.0;
            art.glow(beam.from().lerp(beam.to(), q), radius * (2.28 + .86 * q),
                    0xff4529, (.19 + .032 * Math.cos(sample * 1.2 - time * 8)) * power);
        }
        for (int strand = 0; strand < 3; strand++) {
            List<Vec3> outer = new ArrayList<>(31);
            List<Vec3> marrow = new ArrayList<>(31);
            for (int step = 0; step <= 30; step++) {
                double q = step / 30.0;
                Vec3 center = beam.from().lerp(beam.to(), q);
                double angle = strand * TURN / 3 + q * TURN * 1.38 - time * 2.7 + .2 * Math.sin(q * 14 - time * 7)
                        + .13 * Math.sin(q * 31 + time * 3);
                double r = radius * (.951 + .087 * Math.sin(q * 28 - time * 11 + strand));
                outer.add(planePoint(center, up, side, r, angle));
                double innerAngle = strand * 2.1 + .4 * Math.sin(q * 21 - time * 11);
                marrow.add(planePoint(center, up, side, radius * .32, innerAngle));
            }
            art.line(outer, strand == 1 ? 0xff9b75 : RED,
                    radius * (strand == 1 ? .097 : .08), .8 * power, .15);
            art.line(marrow, strand == 1 ? 0xffffff : 0xffbba4,
                    radius * (strand == 1 ? .074 : .1), .72 * power, .12);
        }
        for (int tongue = 0; tongue < 18; tongue++) {
            double q = cycle(tongue / 18.0 + time * .37);
            if (q > .93) continue;
            double angle = tongue * 2.399 + .2 * Math.sin(time * 3 + tongue);
            Vec3 radial = up.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
            Vec3 root = beam.from().lerp(beam.to(), q).add(radial.scale(radius * .8));
            double available = length * (1 - q);
            Vec3 crest = root.add(axis.scale(Math.min(1.4, available)))
                    .add(radial.scale(radius * (.23 + .2 * Math.sin(time * 7 + tongue))));
            Vec3 tip = root.add(axis.scale(Math.min(3.2 + 1.5 * Math.sin(tongue + time * 4), available)))
                    .add(radial.scale(radius * .103));
            art.quad(root, crest, tip, root.add(axis.scale(Math.min(2, available))),
                    tongue % 3 == 0 ? 0xff8b65 : RED, .36 * power);
            art.line(List.of(root, crest, tip), tongue % 4 == 0 ? WHITE : 0xff5b47,
                    .1, .62 * power, .1);
        }
        for (int spark = 0; spark < 14; spark++) {
            double q = cycle(spark / 14.0 + time * 1.7);
            double angle = spark * 2.399;
            Vec3 rim = up.scale(Math.cos(angle) * radius * 1.086)
                    .add(side.scale(Math.sin(angle) * radius * 1.086));
            Vec3 at = beam.from().lerp(beam.to(), q).add(rim);
            art.line(at, at.add(axis.scale(Math.min(2.2, length * (1 - q)))),
                    spark % 3 == 0 ? RED : WHITE, .1, .65 * power);
        }
        art.glow(beam.from(), radius * 1.2, WHITE, .5 * power);
        beamCrown(art, beam.to(), axis, side, up, time, radius, power);
    }

    private static void tube(FoxArt art, Vec3 origin, Vec3 axis, Vec3 side, Vec3 up,
                             double length, double radius, double time, int color, double alpha, int sides) {
        // 分段八至十棱柱保留空间厚度，轮廓起伏沿光柱向前传播。
        int sections = 18;
        for (int section = 0; section < sections; section++) {
            double q0 = section / (double) sections;
            double q1 = (section + 1) / (double) sections;
            Vec3 from = origin.add(axis.scale(q0 * length));
            Vec3 to = origin.add(axis.scale(q1 * length));
            for (int face = 0; face < sides; face++) {
                double a0 = face * TURN / sides;
                double a1 = (face + 1) * TURN / sides;
                double r00 = radius * (1 + .035 * Math.sin(q0 * 31 - time * 9 + 3 * a0));
                double r01 = radius * (1 + .035 * Math.sin(q0 * 31 - time * 9 + 3 * a1));
                double r10 = radius * (1 + .035 * Math.sin(q1 * 31 - time * 9 + 3 * a0));
                double r11 = radius * (1 + .035 * Math.sin(q1 * 31 - time * 9 + 3 * a1));
                art.quad(planePoint(from, up, side, r00, a0), planePoint(from, up, side, r01, a1),
                        planePoint(to, up, side, r11, a1), planePoint(to, up, side, r10, a0),
                        color, alpha * (.85 + .15 * Math.cos(a0)));
            }
        }
        Vec3 end = origin.add(axis.scale(length));
        for (int face = 0; face < sides; face++) {
            double a0 = face * TURN / sides;
            double a1 = (face + 1) * TURN / sides;
            art.tri(end, planePoint(end, up, side, radius, a0),
                    planePoint(end, up, side, radius, a1), color, alpha * .75);
            art.tri(origin, planePoint(origin, up, side, radius, a1),
                    planePoint(origin, up, side, radius, a0), color, alpha * .55);
        }
    }

    private static void beamCrown(FoxArt art, Vec3 at, Vec3 axis, Vec3 side, Vec3 up,
                                  double time, double radius, double power) {
        art.glow(at, radius * 2.41, RED, .56 * power);
        art.glow(at, radius * .83, WHITE, .44 * power);
        // 火冠围绕真实柱端展开；柱端在空中时同样成立，不伪造地面落点。
        for (int spark = 0; spark < 20; spark++) {
            double q = cycle(time * 1.3 + spark * .139);
            double angle = spark * 2.399;
            Vec3 radial = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 point = at.add(radial.scale(q * radius * 2.57))
                    .subtract(axis.scale(Math.sin(q * Math.PI) * radius * (.86 + spark % 4 * .285)));
            Vec3 previous = point.subtract(radial.scale(.7)).add(axis.scale(.6 - q * 1.8));
            art.line(previous, point, spark % 3 == 0 ? WHITE : RED,
                    spark % 4 == 0 ? .25 : .13, (1 - q) * power);
            if (spark % 4 == 0) {
                Vec3 width = radial.scale(.25);
                Vec3 tip = axis.scale(-.5);
                art.tri(point.subtract(width), point.add(width), point.add(tip),
                        0xffb58b, .55 * (1 - q) * power);
            }
        }
    }

    private static void palmImpact(FoxScene scene, FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        if (age < 0 || age > 1.3) return;
        double u = age / 1.3;
        double radius = scene.palmRadius();
        Vec3 at = impact.at();
        Vec3 normal = direction(impact.normal(), UP);
        Vec3 side = perpendicular(normal);
        Vec3 across = normal.cross(side).normalize();
        art.flash(at.add(normal.scale(.37)), age / .52, radius * .74, 0xffb078);
        circle(art, at.add(normal.scale(.05)), side, across,
                radius * (.14 + .86 * smooth(age, 0, .46)), RED, .33, (1 - u) * .72, .85);
        circle(art, at.add(normal.scale(.16)), side, across,
                radius * (.2 + u * 1.5), WHITE, .18 * (1 - u), .8 * (1 - u), .35);
        if (impact.normal().y > .7) {
            art.pool(at.add(normal.scale(.025)), radius * 1.7, 0xff612f, (1 - u) * .46);
            palmCracks(art, at, side, across, normal, age, u, radius);
            for (int dust = 0; dust < 22; dust++) {
                double angle = dust * 2.399;
                double reach = (1 + (5 + dust % 5 * 1.4) * Math.sqrt(u)) * radius / 10;
                double height = Math.sin(Math.PI * u) * (1.5 + dust % 4 * .7);
                Vec3 point = planePoint(at, side, across, reach, angle).add(normal.scale(height));
                art.glow(point, (1 + u * 2.5) * 1.4, 0xb69b9f, .105 * (1 - u));
            }
        }
        if (u < .42) art.glow(at.add(normal.scale(.7)), radius * .45, RED, .35 * (1 - u / .42));
        for (int shard = 0; shard < 16; shard++) {
            double angle = shard * Math.PI / 8 + .1;
            Vec3 radial = side.scale(Math.cos(angle)).add(across.scale(Math.sin(angle)));
            Vec3 point = at.add(radial.scale(radius * (u * 1.5 + .2)))
                    .add(normal.scale(Math.sin(Math.PI * u) * (1 + shard % 4 * .75)));
            art.line(point, point.add(radial.scale(.9 + 2 * u)), shard % 3 == 0 ? RED : WHITE,
                    .13, (1 - u) * .75);
        }
    }

    private static void palmCracks(FoxArt art, Vec3 at, Vec3 side, Vec3 across, Vec3 normal,
                                    double age, double u, double radius) {
        for (int shard = 0; shard < 24; shard++) {
            double angle = shard * 2.399;
            double reach = radius * (.62 + .36 * Math.sin(shard * 5.74));
            List<Vec3> crack = new ArrayList<>(6);
            crack.add(at.add(normal.scale(.03)));
            for (int step = 1; step < 6; step++) {
                double direction = angle + .078 * Math.sin(step * 7 + shard * 3.7);
                crack.add(planePoint(at.add(normal.scale(.03)), side, across, reach * step / 5, direction));
            }
            art.line(crack, 0x140f19, .19, .9 * (1 - u), 0);
            art.line(crack, 0xffac77, .082, (1 - u) * (1 - u) * .72, .08);
            double jump = clamp(age / (.51 + .42 * (shard % 5) * .24));
            double distance = reach * (.5 + .8 * jump);
            double height = Math.sin(jump * Math.PI) * (1.28 + .67 * (shard % 7));
            Vec3 rock = planePoint(at, side, across, distance, angle).add(normal.scale(height));
            double width = .16 + .094 * (shard % 4);
            Vec3 a = rock.subtract(side.scale(width));
            Vec3 b = rock.add(normal.scale(width * 1.57)).subtract(across.scale(width));
            Vec3 c = rock.add(side.scale(width)).add(normal.scale(width)).add(across.scale(.2));
            Vec3 d = rock.add(side.scale(.05)).subtract(normal.scale(width)).add(across.scale(width));
            art.tri(a, b, c, shard % 4 == 0 ? 0xd6a899 : 0xaaa3a8, (1 - jump) * .98);
            art.tri(a, c, d, 0x746b79, (1 - jump) * .98);
            art.line(List.of(a, b, c), 0xfff2dc, width * .32, (1 - jump) * .97, .06);
        }
    }

    private static void tailImpact(FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        if (age < 0 || age > 1.3) return;
        double fade = 1 - smooth(age, .2, .9);
        art.flash(impact.at(), age / .61, 6.59, 0xff8365);
        art.glow(impact.at(), 3.46, 0x9ce8ff, .38 * fade);
        for (int slash = 0; slash < 7; slash++) {
            double angle = slash * 2.399;
            Vec3 direction = new Vec3(Math.cos(angle), .3 * Math.sin(angle * 1.7), Math.sin(angle));
            Vec3 at = impact.at().add(direction.scale(1 + age * 9));
            art.line(at, at.add(direction.scale(2.5)), slash % 2 == 0 ? RED : WHITE, .12, .72 * fade);
        }
    }

    private static void relay(FoxScene scene, FoxArt art, FoxFrame.Impact impact) {
        double age = impact.age();
        if (age < 0 || age > .8) return;
        Vec3 from = impact.at();
        Vec3 to = scene.body().chest();
        double power = 1 - smooth(age, .15, .8);
        double arch = Math.min(3, from.distanceTo(to) * .16);
        List<Vec3> thread = new ArrayList<>(23);
        for (int step = 0; step <= 22; step++) {
            double u = step / 22.0;
            Vec3 point = from.lerp(to, u).add(0, arch * Math.sin(Math.PI * u), 0);
            thread.add(point);
            if (step % 4 == 0) art.glow(point, .64, 0xff4841, power * .6);
        }
        art.flash(from, age / .48, 2.85, 0xb8edff);
        art.glow(from, 1.88, GOLD, power * .8);
        art.glow(to, 2.93, RED, power * .8);
        art.line(thread, RED, .2, .72 * power, .45);
        art.line(thread, WHITE, .067, .69 * power, .09);
        double pulse = clamp(age / .35);
        art.glow(from.lerp(to, pulse).add(0, arch * Math.sin(Math.PI * pulse), 0),
                1.1, WHITE, .42 * power);
    }

    private static void smallFlame(FoxArt art, Vec3 at, Vec3 widthAxis, double radius,
                                    double time, double alpha) {
        if (alpha < .001) return;
        Vec3 side = direction(widthAxis, new Vec3(1, 0, 0));
        art.glow(at, radius * 1.3, RED, .24 * alpha);
        for (int tongue = 0; tongue < 3; tongue++) {
            List<Vec3> path = new ArrayList<>(6);
            path.add(at);
            for (int step = 1; step < 6; step++) {
                double u = step / 5.0;
                double sway = radius * .29 * Math.sin(tongue * 2.1 + u * 5 - time * 7) * u;
                path.add(at.add(side.scale(sway))
                        .add(0, radius * u * (1.8 + .3 * Math.sin(tongue * 2.1 + time * 4)), 0));
            }
            art.line(path, tongue == 0 ? WHITE : RED, radius * (tongue == 0 ? .12 : .17),
                    alpha * .8, radius * .12);
        }
    }

    private static void circle(FoxArt art, Vec3 center, Vec3 side, Vec3 across,
                               double radius, int color, double width, double alpha, double glow) {
        List<Vec3> circle = new ArrayList<>(49);
        for (int point = 0; point <= 48; point++) {
            circle.add(planePoint(center, side, across, radius, point * TURN / 48));
        }
        art.line(circle, color, width, alpha, glow);
    }

    private static Vec3 planePoint(Vec3 center, Vec3 side, Vec3 across, double radius, double angle) {
        return center.add(side.scale(Math.cos(angle) * radius)).add(across.scale(Math.sin(angle) * radius));
    }

    private static Vec3 perpendicular(Vec3 axis) {
        Vec3 reference = Math.abs(axis.y) < .94 ? UP : new Vec3(0, 0, 1);
        return axis.cross(reference).normalize();
    }

    private static Vec3 direction(Vec3 vector, Vec3 fallback) {
        return vector.lengthSqr() > .000001 ? vector.normalize() : fallback;
    }

    private static double cycle(double value) {
        return value - Math.floor(value);
    }
}
