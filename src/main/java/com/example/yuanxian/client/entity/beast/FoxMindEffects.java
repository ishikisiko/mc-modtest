package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.FoxPose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.FoxArt.clamp;
import static com.example.yuanxian.client.entity.beast.FoxArt.smooth;

/** 摄魂与幻身的三维装饰；目标、挣脱和扑抓命中均取自服务器同步的场景。 */
final class FoxMindEffects {
    private static final double TAU = Math.PI * 2;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int GOLD = 0xffe2ad;
    private static final int PINK = 0xf5b6d0;
    private static final int PALE = 0xfff3ce;

    private FoxMindEffects() {}

    static void draw(FoxScene scene, FoxArt art) {
        FoxPose body = scene.body();
        double time = scene.t();
        boolean gazing = "gaze".equals(scene.move());
        if (gazing) {
            double power = envelope(time, 1.05, 1.7, 5.1, 5.6);
            blossom(art, body.brow(), time, power);
            for (int eye = 0; eye < 2; eye++) {
                art.glow(body.eye(eye).subtract(art.view().scale(.063)), .16, 0xffbd58, power * .75);
            }
            gazeFan(scene, art, body.brow(), time);
        }
        for (FoxFrame.Link link : scene.links()) {
            double broken = clamp(link.broken());
            double power = (1 - broken) * (gazing ? smooth(time, 2.1, 2.65) : 1);
            if (power <= .001) continue;
            var target = scene.boss().level().getEntity(link.id());
            Vec3 head = target == null ? link.head() : target.getEyePosition(scene.partial());
            if (head.distanceToSqr(link.head()) > 36) head = link.head();
            veil(art, body.brow(), head, time, power, broken);
            flower(art, head, time, power, broken);
            soulMark(art, head.add(0, .34, 0), time, power);
            if (broken > 0) release(art, body.brow(), head, time, broken);
        }
        if ("copies".equals(scene.move())) {
            double realMark = envelope(time, .5, 1.1, 11.3, 12);
            art.glow(body.brow(), .16, 0xd52b42, realMark * .45);
            pounceWind(art, body, time);
        }
        illusion(art, body, scene.air(), 0);
        illusion(art, body, scene.flank(), 1);
        for (FoxFrame.Impact impact : scene.impacts()) {
            switch (impact.type()) {
                case "pounce" -> pounceImpact(art, body, impact.at(), impact.age());
                default -> { }
            }
        }
    }

    private static double envelope(double time, double start, double full, double release, double end) {
        return smooth(time, start, full) * (1 - smooth(time, release, end));
    }

    private static void blossom(FoxArt art, Vec3 center, double time, double power) {
        if (power <= .001) return;
        art.glow(center, .34, 0xffc292, .42 * power);
        art.glow(center, .13, PALE, .6 * power);
        for (int petal = 0; petal < 5; petal++) {
            petal(art, center, .065 + power * .075, time * .12 + petal * TAU / 5,
                    0xffd3ce, power * .53);
        }
        for (int mote = 0; mote < 16; mote++) {
            double angle = mote * 2.399 + time * .45;
            double radius = .18 + (mote % 4) * .11;
            Vec3 point = center.add(art.right().scale(Math.cos(angle) * radius))
                    .add(art.up().scale(Math.sin(angle) * radius));
            art.glow(point, .025, 0xffe5aa, power * .62);
        }
    }

    private static void gazeFan(FoxScene scene, FoxArt art, Vec3 origin, double time) {
        double power = envelope(time, 2.12, 2.74, 3.39, 4.17);
        if (power <= .001) return;
        double reach = Math.max(0, scene.gazeRange()) * smooth(time, 2.09, 3.01);
        double halfAngle = scene.gazeHalfAngle();
        if (reach <= .001 || halfAngle <= 0) return;
        Vec3 axis = unit(scene.gazeAxis(), scene.body().forward());
        Vec3 side = unit(axis.cross(UP), scene.body().side());
        Vec3 up = unit(side.cross(axis), UP);

        // 扇面按半径和角度分格，移动镜头时仍有连续的弧面和柔和的外缘。
        for (int band = 0; band < 5; band++) {
            double near = reach * band / 5.0;
            double far = reach * (band + 1) / 5.0;
            for (int sector = 0; sector < 32; sector++) {
                double left = halfAngle * (sector / 16.0 - 1);
                double right = halfAngle * ((sector + 1) / 16.0 - 1);
                art.gradient(fanPoint(origin, axis, side, up, left, near, time),
                        fanPoint(origin, axis, side, up, right, near, time),
                        fanPoint(origin, axis, side, up, right, far, time),
                        fanPoint(origin, axis, side, up, left, far, time),
                        0xfb8abc, 0xffd0bf, power * .039, power * .065);
            }
        }
        art.line(fanArc(origin, axis, side, up, reach, halfAngle, time), GOLD, .054, .75 * power, .18);
        art.line(fanArc(origin, axis, side, up, reach * .96, halfAngle, time),
                0xfbb0ce, .041, .48 * power, .05);
        for (int lobe = 0; lobe < 7; lobe++) {
            double angle = (lobe - 3) * halfAngle / 3.0;
            List<Vec3> points = new ArrayList<>(37);
            for (int sample = 0; sample <= 36; sample++) {
                double u = sample / 36.0;
                double bend = .09 * Math.pow(Math.sin(u * Math.PI), .55);
                points.add(fanPoint(origin, axis, side, up,
                        angle + bend * Math.sin(u * TAU), reach * u, time));
            }
            art.line(points, lobe % 2 == 0 ? 0xffd0bf : 0xfb92c3, .032,
                    power * (lobe == 0 || lobe == 6 ? .63 : .27), .05);
            Vec3 tip = fanPoint(origin, axis, side, up, angle, reach, time);
            art.glow(tip, 1.11, 0xee82ae, power * .36);
            petal(art, tip, .18, time + angle * 7, 0xffeabd, power);
        }
        for (int mote = 0; mote < 56; mote++) {
            double u = fraction(mote * .618 + time * .54);
            double angle = halfAngle * .95 * Math.sin(mote * 2.39);
            Vec3 point = fanPoint(origin, axis, side, up, angle, u * reach, time)
                    .add(up.scale(.24 * Math.sin(mote * 3.8 + time * 3)));
            petal(art, point, .096 + .054 * Math.sin(mote * 1.4),
                    angle + time * 1.6 + mote * 2.3, mote % 4 == 0 ? 0xffeabe : 0xfeb5cf, power * u);
        }
    }

    private static Vec3 fanPoint(Vec3 origin, Vec3 axis, Vec3 side, Vec3 up,
                                 double angle, double radius, double time) {
        return origin.add(axis.scale(radius * Math.cos(angle)))
                .add(side.scale(radius * Math.sin(angle)))
                .add(up.scale(.32 * Math.sin(angle * 4 + time * 2) * Math.min(1, radius)));
    }

    private static List<Vec3> fanArc(Vec3 origin, Vec3 axis, Vec3 side, Vec3 up,
                                      double radius, double halfAngle, double time) {
        List<Vec3> arc = new ArrayList<>(57);
        for (int sample = 0; sample <= 56; sample++) {
            arc.add(fanPoint(origin, axis, side, up, halfAngle * (sample / 28.0 - 1), radius, time));
        }
        return arc;
    }

    private static void veil(FoxArt art, Vec3 from, Vec3 to, double time, double power, double broken) {
        Vec3 axis = unit(to.subtract(from), new Vec3(1, 0, 0));
        Vec3 side = unit(axis.cross(UP), new Vec3(0, 0, 1));
        Vec3 up = unit(side.cross(axis), UP);
        for (int layer = 0; layer < 3; layer++) {
            Vec3 previousTop = null;
            Vec3 previousBottom = null;
            List<Vec3> edge = new ArrayList<>(37);
            for (int sample = 0; sample <= 36; sample++) {
                double u = sample / 36.0;
                double arch = Math.sin(Math.PI * u);
                Vec3 center = from.lerp(to, u)
                        .add(up.scale(arch * ((layer - 1) * .64 + .28 * Math.sin(u * 9 - time * 2.5 + layer))))
                        .add(side.scale(arch * .38 * Math.cos(u * 7 - time * 1.7 + layer * 1.7)))
                        .add(up.scale(broken * Math.sin(u * 19 + time * 6) * arch * 1.25));
                double width = (.05 + .15 * arch) * (.8 + .2 * Math.sin(u * 10 - time * 4 + layer));
                Vec3 top = center.add(up.scale(width));
                Vec3 bottom = center.subtract(up.scale(width));
                if (previousTop != null) {
                    art.quad(previousTop, previousBottom, bottom, top,
                            layer == 1 ? 0xee82c5 : 0xffd1c1, power * .31);
                }
                edge.add(center.add(up.scale(width * .8)).add(side.scale(.02)));
                previousTop = top;
                previousBottom = bottom;
            }
            art.line(edge, layer == 1 ? GOLD : PINK, .038, power * .77, .11);
        }
        for (int mote = 0; mote < 11; mote++) {
            double u = fraction(mote / 11.0 + time * .2);
            double arch = Math.sin(Math.PI * u);
            Vec3 point = from.lerp(to, u)
                    .add(up.scale(.7 * arch * Math.sin(mote * 2.1 - time * 2.2)))
                    .add(side.scale(.45 * arch * Math.cos(mote * 1.7 + time)));
            petal(art, point, .08 + .11 * arch, mote * 2.3 + time * .7, 0xffd6ca, power * .6 * arch);
        }
    }

    private static void flower(FoxArt art, Vec3 head, double time, double power, double broken) {
        Vec3 center = head.add(0, .42, 0);
        double spread = 1 + broken * 1.4;
        Vec3 right = art.right();
        Vec3 up = art.up();
        for (int leaf = 0; leaf < 5; leaf++) {
            double angle = leaf * TAU / 5 + time * .12;
            Vec3 ray = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 point = center.add(ray.scale(.43 * spread));
            petal(art, point, .2, angle, 0xf8b2d3, power * .58);
            art.line(List.of(point, center.add(ray.scale(spread))), 0xffe2b2, .025, power * .7, .06);
        }
        List<Vec3> orbit = new ArrayList<>(49);
        for (int sample = 0; sample <= 48; sample++) {
            double angle = sample / 48.0 * TAU + time * .8;
            double radius = .7 + .08 * Math.cos(angle * 5);
            orbit.add(center.add(right.scale(Math.cos(angle) * radius))
                    .add(up.scale(Math.sin(angle) * radius))
                    .add(art.view().scale(.12 * Math.sin(angle * 2))));
        }
        art.line(orbit, 0xffccdc, .027, power * .72, .08);
        art.glow(center, .8, 0xef9cce, power * .17);
        for (int leaf = 0; leaf < 7; leaf++) {
            double angle = leaf * TAU / 7 + time * 1.3;
            double height = .3 + fraction(leaf / 7.0 + time * .23) * 1.7;
            Vec3 point = head.add(Math.cos(angle) * .72, -1.8 + height, Math.sin(angle) * .72);
            petal(art, point, .15, angle, 0xf8c3d9, power * .78);
        }
    }

    private static void soulMark(FoxArt art, Vec3 center, double time, double power) {
        for (int layer = 0; layer < 3; layer++) {
            double radius = .4 - layer * .08;
            List<Vec3> points = new ArrayList<>(25);
            for (int sample = 0; sample <= 24; sample++) {
                double angle = sample / 24.0 * TAU + time * 1.4 + layer;
                points.add(center.add(Math.cos(angle) * radius,
                        layer * .16 + Math.sin(angle * 2) * .045, Math.sin(angle) * radius));
            }
            art.line(points, layer == 1 ? 0xffe4aa : 0xf7a9cf, .022, power * (.65 - layer * .1), .05);
        }
    }

    private static void release(FoxArt art, Vec3 from, Vec3 head, double time, double broken) {
        double power = (1 - broken) * .8;
        for (int leaf = 0; leaf < 5; leaf++) {
            double angle = leaf * TAU / 5;
            Vec3 point = head.add(art.right().scale(Math.cos(angle) * broken * 2.2))
                    .add(art.up().scale(Math.sin(angle) * broken * 1.7))
                    .add(art.view().scale(Math.sin(angle * 2) * broken));
            petal(art, point, .15, angle + time, 0xffd4de, power);
        }
        for (int mote = 0; mote < 7; mote++) {
            double u = mote / 6.0;
            Vec3 point = from.lerp(head, u).add(0, Math.sin(mote * 2 + time * 5) * broken * .6, 0);
            art.glow(point, .07, 0xffc8de, (1 - broken) * .65);
        }
    }

    private static void illusion(FoxArt art, FoxPose body, FoxPose ghost, int index) {
        if (ghost == null) return;
        double time = ghost.time();
        double alpha = clamp(ghost.alpha());
        art.glow(ghost.brow(), .19, 0xf6b5d5, alpha * .6);
        for (int tail = 0; tail < 9; tail++) {
            art.glow(ghost.tip(tail), .06, 0xffd5e8, alpha * .38);
        }
        double appear = envelope(time, .6, 1.1, 1.9, 2.7);
        if (appear > .001) curl(art, body.brow(), ghost.chest(), time + index, appear * .7);
        double dissolve = smooth(time, 11.45, 12);
        if (dissolve <= 0 || dissolve >= 1) return;
        for (int leaf = 0; leaf < 18; leaf++) {
            double angle = leaf * 2.399 + index;
            Vec3 point = ghost.chest().add(ghost.side().scale(Math.cos(angle) * dissolve * 2))
                    .add(UP.scale(dissolve * 1.7 + Math.sin(angle) * dissolve))
                    .add(ghost.forward().scale(Math.sin(angle) * dissolve));
            petal(art, point, .065, angle + time, 0xf9c5df, (1 - dissolve) * .75);
        }
    }

    private static void curl(FoxArt art, Vec3 from, Vec3 to, double time, double power) {
        Vec3 axis = unit(to.subtract(from), UP);
        Vec3 side = unit(axis.cross(UP), art.right());
        Vec3 up = unit(side.cross(axis), UP);
        List<Vec3> points = new ArrayList<>(35);
        for (int sample = 0; sample <= 34; sample++) {
            double u = sample / 34.0;
            double radius = .28 * Math.sin(Math.PI * u);
            points.add(from.lerp(to, u).add(up.scale(Math.sin(u * TAU * 2 - time * 4) * radius))
                    .add(side.scale(Math.cos(u * TAU * 2 - time * 4) * radius)));
        }
        art.line(points, 0xf7bddb, .032, power, .09);
    }

    private static void pounceWind(FoxArt art, FoxPose body, double time) {
        double power = envelope(time, 5.6, 6.02, 6.5, 6.95);
        if (power <= .001) return;
        art.glow(body.near(), .2, 0xffe3de, power * .8);
        for (int claw = 0; claw < 3; claw++) {
            List<Vec3> points = new ArrayList<>(11);
            for (int sample = 0; sample <= 10; sample++) {
                double u = sample / 10.0;
                points.add(body.near().subtract(body.forward().scale(u * .8))
                        .add(body.side().scale((claw - 1) * .11 + .14 * Math.sin(u * Math.PI)))
                        .add(0, -.24 * u * u, 0));
            }
            art.line(points, 0xffbdcc, .025, power * .7, .06);
        }
    }

    private static void pounceImpact(FoxArt art, FoxPose body, Vec3 at, double age) {
        if (age < 0 || age > .7) return;
        double u = age / .7;
        double power = Math.sin(Math.PI * u);
        Vec3 side = unit(body.side(), art.right());
        Vec3 forward = unit(body.forward(), art.view());
        for (int claw = 0; claw < 3; claw++) {
            List<Vec3> points = new ArrayList<>(23);
            for (int sample = 0; sample <= 22; sample++) {
                double angle = -1.1 + sample / 22.0 * 2.3;
                points.add(at.add(side.scale(Math.cos(angle) * 1.6 - .9 + (claw - 1) * .18))
                        .add(0, (claw - 1) * .25 + Math.sin(angle) * 1.6, 0)
                        .add(forward.scale(.4 * Math.sin(angle))));
            }
            art.line(points, 0xff4263, .08, power, .2);
            art.line(points, 0xfff4e0, .028, power, .04);
        }
        art.glow(at, .55, 0xffc4cd, power * .45);
        art.flash(at, age / .36, .9, 0xffe1d2);
    }

    private static void petal(FoxArt art, Vec3 center, double radius, double angle, int color, double alpha) {
        if (alpha <= .001 || radius <= 0) return;
        Vec3 axis = art.right().scale(Math.cos(angle) * radius)
                .add(art.up().scale(Math.sin(angle) * radius));
        Vec3 width = art.right().scale(-Math.sin(angle) * radius * .26)
                .add(art.up().scale(Math.cos(angle) * radius * .26));
        art.quad(center, center.add(axis).add(width), center.add(axis.scale(1.7)),
                center.add(axis).subtract(width), color, alpha);
    }

    private static double fraction(double value) {
        return value - Math.floor(value);
    }

    private static Vec3 unit(Vec3 value, Vec3 fallback) {
        return value.lengthSqr() > 1.0e-8 ? value.normalize() : fallback.normalize();
    }
}
