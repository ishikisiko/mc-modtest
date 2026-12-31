package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.FoxPose;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.FoxArt.clamp;
import static com.example.yuanxian.client.entity.beast.FoxArt.smooth;

/** 九尾凝火、真身及幻身吐息、立体红莲共用的客户端火焰几何。 */
final class FoxFireEffects {
    private static final double TAU = Math.PI * 2.0;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final int[] PETAL_COUNTS = {9, 9, 7};
    private static final double[] PETAL_RADII = {7.85, 5.9, 3.65};
    private static final double[] PETAL_HEIGHTS = {3.6, 4.6, 5.3};
    private static final double[] PETAL_WIDTHS = {1.87, 1.75, 1.4};
    private static final double[] PETAL_STOPS = {0, .13, .38, .72, 1};
    private static final int[] PETAL_COLORS = {0xFFF3C7, 0xFFB482, 0xFA334D, 0xA90A36, 0xFF6767};
    private static final double[] HEAT_STOPS = {0, .37, .76, 1};
    private static final int[] OUTER_COLORS = {0xFFB279, 0xFF4B42, 0xD20F35, 0xBB0928};
    private static final int[] COOL_COLORS = {0xEF3342, 0xFF4B42, 0xD20F35, 0xBB0928};
    private static final int[] CORE_COLORS = {0xFFF5D2, 0xFFE8B6, 0xFF684E, 0xF01B37};
    private static final int[] WARM_COLORS = {0xFFD09A, 0xFF9D68, 0xFF684E, 0xF01B37};
    private static final int[] FLOW_COLORS = {0xFE233C, 0xFF673D, 0xFFAC64, 0xFFF2BF};
    private static final double[] FLOW_WIDTHS = {2.28, 1.4, .76, .34};
    private static final double[] FLOW_ALPHA = {.43, .69, .84, .96};

    private FoxFireEffects() {}

    static void draw(FoxScene scene, FoxArt art) {
        double clock = (scene.boss().tickCount + scene.partial()) / 20.0;
        for (FoxScene.Flame flame : scene.flames()) {
            drawFoxFire(art, flame, clock);
        }
        FoxFrame.Beam breath = scene.breath();
        if (breath != null && breath.power() > .001) {
            drawBreath(art, breath, clock);
        }
        if ("lotus".equals(scene.move())) {
            drawLotus(scene, art, scene.t());
        }
        for (FoxFrame.Impact impact : scene.impacts()) {
            switch (impact.type()) {
                case "spark" -> sparkImpact(art, impact.at(), impact.age(), clock);
                case "shatter" -> shatter(art, impact.at(), impact.age());
                default -> { }
            }
        }
    }

    private static void drawFoxFire(FoxArt art, FoxScene.Flame flame, double clock) {
        double alpha = clamp(flame.power());
        if (alpha < .005) return;
        double growth = Math.sqrt(alpha);
        double phase = clock + flame.index();
        Vec3 at = flame.at();
        List<Vec3> trail = flame.trail();
        Vec3 trailing = UP;
        if (trail.size() > 1) {
            Vec3 previous = trail.get(trail.size() - 2);
            if (previous.distanceToSqr(at) > .0001) trailing = previous.subtract(at).normalize();
            hotTrail(art, trail, phase, alpha, .2 * growth);
            for (int i = 0; i < 3; i++) {
                int index = Math.max(0, trail.size() - 2 - i * Math.max(1, trail.size() / 7));
                Vec3 p = trail.get(index);
                Vec3 direction = index > 0 ? trail.get(index - 1).subtract(p) : trailing;
                tongue(art, p, direction, .6 + .18 * i, (.18 - .03 * i) * growth,
                        phase + i, alpha * (1 - .22 * i), .65);
            }
        }
        art.glow(at, 1.57 * growth, 0xFF313F, .28 * alpha);
        flameBulb(art, at, .51 * growth, phase, alpha, trailing);
        Vec3 bend = safeDirection(trailing.scale(.9).add(UP.scale(.7)));
        tongue(art, at.add(.1, 0, .1), bend, 1.2 * growth, .24 * growth, phase, .85 * alpha, .9);
        tongue(art, at.add(-.1, .03, -.1), bend.add(-.15, -.2, -.13), .78 * growth,
                .2 * growth, phase + 2, .8 * alpha, .6);
    }

    /** 以真实曲线样本建立有体积的渐细热尾；不把轨迹重新拉直。 */
    private static void hotTrail(FoxArt art, List<Vec3> trail, double time, double alpha, double width) {
        if (trail.size() < 2 || alpha < .005) return;
        int sections = Math.min(24, trail.size() - 1);
        for (int section = 0; section < sections; section++) {
            double u = section / (double) sections;
            double v = (section + 1) / (double) sections;
            Vec3 a = sample(trail, u);
            Vec3 b = sample(trail, v);
            Vec3 direction = b.subtract(a);
            if (direction.lengthSqr() < 1.0e-8) continue;
            Basis basis = basis(direction);
            double wa = width * Math.pow(u, .8) * (.85 + .22 * Math.sin(section * 1.8 - time * 13));
            double wb = width * Math.pow(v, .8) * (.85 + .22 * Math.sin((section + 1) * 1.8 - time * 13));
            int ca = mixColor(0xC01135, 0xFFE3A7, u * u);
            int cb = mixColor(0xC01135, 0xFFE3A7, v * v);
            tubeSection(art, a, b, basis, wa, wb, ca, cb, alpha * u, alpha * v, 4, .85);
            tubeSection(art, a, b, basis, wa * .35, wb * .35, 0xFF8355, 0xFFF1C7,
                    alpha * u * .75, alpha * v * .9, 4, .85);
        }
    }

    private static void drawBreath(FoxArt art, FoxFrame.Beam beam, double time) {
        Vec3 delta = beam.to().subtract(beam.from());
        double distance = delta.length();
        double alpha = clamp(beam.power());
        if (distance < .02 || alpha < .005) return;
        Basis frame = basis(delta);
        Vec3 axis = delta.scale(1 / distance);
        double spreadAtEnd = Math.min(3.4, distance * .1215);
        // 延续预览的 112 团卷焰；世界三维截面随实际嘴部与碰撞终点旋转。
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) fireCore(art, beam.from(), delta, frame, time, alpha, spreadAtEnd);
            for (int i = 0; i < 112; i++) {
                if ((i % 4 == 0) != (pass == 1)) continue;
                double u = fract(i * .61803398875 + time * .86);
                double phase = i * 2.399 + u * 2.7 + time * .47;
                double spread = (.13 + spreadAtEnd * u) * (.28 + .72 * ((i * 13 % 19) / 18.0));
                Vec3 p = beam.from().add(delta.scale(u)).add(frame.up.scale(Math.cos(phase) * spread))
                        .add(frame.side.scale(Math.sin(phase) * spread));
                double width = (.17 + .78 * u) * (.67 + .33 * Math.sin(i * 3.1 + time * 5));
                double length = Math.min(2.7 + 3.4 * u + .87 * Math.sin(i * 1.8 + time * 3), distance * (1 - u));
                double heat = i % 5 == 0 || spread < .7 ? 1 : i % 3 == 0 ? .65 : .28;
                Vec3 direction = axis.add(frame.up.scale(noise(i, time) * .36))
                        .add(frame.side.scale(noise(i + 7, time) * .29));
                double opacity = pass == 0 ? .58 + .25 * heat : .4 + .2 * heat;
                tongue(art, p, direction, length, width, time + i * .67, alpha * opacity, heat);
            }
        }
        for (int i = 0; i < 12; i++) {
            double u = i / 12.0;
            art.glow(beam.from().add(delta.scale(u)), .9 + u * 3.6, 0xFF3D24,
                    alpha * (.045 + .012 * Math.sin(21 * u - 8 * time)));
        }
        for (int i = 0; i < 38; i++) {
            double u = fract(i * .618 + time * .88);
            double angle = i * 2.4;
            double radius = (.3 + u * spreadAtEnd * 1.24) * (.6 + .5 * Math.sin(i * .86));
            Vec3 p = beam.from().add(delta.scale(u)).add(frame.up.scale(Math.cos(angle) * radius))
                    .add(frame.side.scale(Math.sin(angle) * radius));
            Vec3 q = p.subtract(axis.scale(.22 + .62 * u)).add(frame.up.scale(.07 * Math.sin(angle)));
            art.line(p, q, i % 3 == 0 ? 0xFFF1CD : 0xFFB765, .027, alpha * Math.sin(Math.PI * u));
        }
        Vec3 hit = beam.to().subtract(axis.scale(.45));
        for (int i = 0; i < 10; i++) {
            double angle = i * 2.4;
            double radius = .35 + 1.4 * ((i * 7 % 11) / 10.0);
            Vec3 p = hit.add(frame.up.scale(Math.cos(angle) * radius)).add(frame.side.scale(Math.sin(angle) * radius));
            Vec3 direction = axis.scale(-.5 + .35 * Math.sin(angle)).add(UP.scale(.6 + Math.cos(angle) * .65))
                    .add(frame.side.scale(Math.sin(angle) * .6));
            tongue(art, p, direction, 1.6 + .8 * noise(i, time), .5 + .23 * Math.sin(i + time * 5),
                    time + i, alpha * .86, i % 3 == 0 ? 1 : .65);
        }
        flameBulb(art, beam.from(), .62, time, alpha, axis);
        art.glow(beam.from(), 1.1, 0xFF593B, alpha * .3);
        embers(art, hit, time, 18, alpha, 2.5);
    }

    /** 四层连续热流均为闭合三维截面，白热芯沿喷流弯曲。 */
    private static void fireCore(FoxArt art, Vec3 from, Vec3 delta, Basis frame, double time,
                                 double alpha, double spreadAtEnd) {
        double reach = spreadAtEnd / 3.4;
        for (int layer = 0; layer < FLOW_WIDTHS.length; layer++) {
            Vec3 previous = from;
            double previousWidth = FLOW_WIDTHS[layer] * .053;
            for (int i = 1; i <= 56; i++) {
                double u = i / 56.0;
                double phase = i * .68 - 14 * time + layer * .52;
                Vec3 center = from.add(delta.scale(u))
                        .add(frame.up.scale((.04 + u * .45) * Math.sin(phase * .62) + .46 * u * u))
                        .add(frame.side.scale(.37 * u * Math.cos(phase * .73 + 1.2)));
                double taper = Math.pow(1 - smooth(u, .77 + .041 * (3 - layer), 1), .7);
                double width = FLOW_WIDTHS[layer] * (.053 + reach * u)
                        * (.94 + .15 * Math.sin(phase) + .23 * Math.sin(phase * 1.89 + layer)) * taper;
                tubeSection(art, previous, center, frame, previousWidth, width, FLOW_COLORS[layer],
                        FLOW_COLORS[layer], alpha * FLOW_ALPHA[layer], alpha * FLOW_ALPHA[layer], 6, .87);
                previous = center;
                previousWidth = width;
            }
        }
    }

    private static void drawLotus(FoxScene scene, FoxArt art, double time) {
        Vec3 center = scene.aim();
        double scale = Math.max(.01, scene.lotusRadius() / 8.07);
        FoxPose body = scene.body();
        if (time > .85 && time < 2.13) {
            double progress = smooth(time, .85, 1.65);
            double alpha = window(time, .85, 1.05, 1.75, 2.13);
            Vec3 from = body.near();
            Vec3 end = center.add(0, .3 * scale, 0);
            Vec3 first = from.add(body.forward().scale(4)).add(0, 3, 0);
            Vec3 second = end.subtract(body.forward().scale(4)).add(0, 1, 0);
            List<Vec3> ignition = new ArrayList<>(17);
            for (int i = 0; i <= 16; i++) ignition.add(cubic(from, first, second, end, progress * i / 16.0));
            hotTrail(art, ignition, time, alpha, .055);
        }
        double bloom = smooth(time, 1.6, 2.8);
        double fade = window(time, 1.6, 1.95, 7.25, 7.6);
        if (fade < .005) return;
        art.glow(center.add(0, scale, 0), 12 * scale, 0xF11F43,
                (.18 + .02 * Math.sin(time * 4)) * fade);
        List<Petal> petals = new ArrayList<>(25);
        for (int layer = 0; layer < 3; layer++) {
            for (int index = 0; index < PETAL_COUNTS[layer]; index++) {
                Vec3 mid = petalPoint(center, layer, index, .57, 0, bloom, time, scale);
                petals.add(new Petal(layer, index, mid.dot(art.view())));
            }
        }
        petals.sort(Comparator.comparingDouble(Petal::depth).reversed());
        for (Petal petal : petals) drawPetal(art, center, petal.layer(), petal.index(), bloom, time, fade, scale);
        for (int i = 0; i < 9; i++) lotusPlume(art, center, i, bloom, time, fade, scale);
        double pulse = .85 + .1 * Math.sin(time * 8);
        flameBulb(art, center.add(0, 5.8 * scale, 0), 1.25 * pulse * scale, time, fade, UP.scale(1.7));
        flameBulb(art, center.add(1.35 * scale, 4.9 * scale, .4 * scale), .8 * pulse * scale,
                time + 2, fade * .9, new Vec3(.2, 1.4, 0));
        flameBulb(art, center.add(-1.3 * scale, 5.1 * scale, -.4 * scale), .72 * pulse * scale,
                time + 4, fade * .9, new Vec3(-.3, 1.5, 0));
        for (int i = 0; i < 18; i++) {
            int layer = i % 2;
            int index = i / 2;
            Vec3 p = petalPoint(center, layer, index, .94, 0, bloom, time, scale);
            Vec3 q = p.add(.2 * Math.sin(i) * scale, (.55 + .22 * noise(i, time)) * scale, .2 * Math.cos(i) * scale);
            art.line(p, q, i % 3 == 0 ? 0xFFE3B0 : 0xFF6C62, .027 * scale, fade * .8);
            if (i % 2 == 0) tongue(art, p, new Vec3(.1 * Math.sin(i), 1, .1 * Math.cos(i)),
                    (.8 + .4 * noise(i, time)) * scale, .15 * scale, time + i, fade * .65, .65);
        }
        embers(art, center.add(0, 2 * scale, 0), time, 67, fade, 6.3 * scale);
        for (int i = 0; i < 9; i++) {
            double angle = i * TAU / 9;
            List<Vec3> underside = new ArrayList<>(14);
            for (int j = 0; j <= 13; j++) {
                double u = j / 13.0;
                underside.add(center.add(Math.cos(angle + u * .9) * u * 4 * scale,
                        (-u * 1.7 + .12 * Math.sin(u * 5 + time * 2)) * scale,
                        Math.sin(angle + u * .9) * u * 4 * scale));
            }
            art.line(underside, 0xDB244C, .035 * scale, fade * .6, .025 * scale);
        }
    }

    /** 25 片花瓣各有 18×4 双曲面网格、背面和闭合侧缘，任意视角都有真实厚度。 */
    private static void drawPetal(FoxArt art, Vec3 center, int layer, int index,
                                  double bloom, double time, double fade, double scale) {
        double thickness = .045 * scale;
        for (int row = 0; row < 18; row++) {
            double u = row / 18.0;
            double nextU = (row + 1) / 18.0;
            int start = petalColor(layer, u);
            int end = petalColor(layer, nextU);
            for (int column = 0; column < 4; column++) {
                double v = column / 2.0 - 1;
                double nextV = (column + 1) / 2.0 - 1;
                Vec3 a = petalPoint(center, layer, index, u, v, bloom, time, scale);
                Vec3 b = petalPoint(center, layer, index, u, nextV, bloom, time, scale);
                Vec3 c = petalPoint(center, layer, index, nextU, nextV, bloom, time, scale);
                Vec3 d = petalPoint(center, layer, index, nextU, v, bloom, time, scale);
                art.gradient(a, b, c, d, start, end, fade * .91, fade * .91);
                art.gradient(b.add(0, -thickness, 0), a.add(0, -thickness, 0),
                        d.add(0, -thickness, 0), c.add(0, -thickness, 0),
                        shade(start, .64), shade(end, .7), fade * .87, fade * .87);
                if (column == 0) art.gradient(a, a.add(0, -thickness, 0),
                        d.add(0, -thickness, 0), d, 0xFF5261, 0xFF9677, fade, fade);
                if (column == 3) art.gradient(b.add(0, -thickness, 0), b, c,
                        c.add(0, -thickness, 0), 0xFF5261, 0xFF9677, fade, fade);
            }
        }
        List<Vec3> vein = new ArrayList<>(19);
        for (int i = 0; i <= 18; i++) vein.add(petalPoint(center, layer, index, i / 18.0, 0, bloom, time, scale).add(0, .012 * scale, 0));
        art.line(vein, 0xFFBB8D, .026 * scale, fade * .86, .012 * scale);
        List<Vec3> undersideVein = new ArrayList<>(vein.size());
        for (Vec3 point : vein) undersideVein.add(point.add(0, -thickness - .025 * scale, 0));
        art.line(undersideVein, 0xFF6C62, .018 * scale, fade * .42, .008 * scale);
        for (int branch = -1; branch <= 1; branch += 2) {
            if (layer == 0 && branch == 1) continue;
            List<Vec3> line = new ArrayList<>(13);
            for (int i = 0; i <= 12; i++) {
                double u = .18 + i / 12.0 * .75;
                double v = branch * .48 * Math.sin((u - .18) / .75 * Math.PI);
                line.add(petalPoint(center, layer, index, u, v, bloom, time, scale).add(0, .015 * scale, 0));
            }
            art.line(line, 0xFF9677, .013 * scale, fade * .63, 0);
        }
        List<Vec3> lip = new ArrayList<>(8);
        for (int i = 11; i <= 18; i++) lip.add(petalPoint(center, layer, index, i / 18.0, -1, bloom, time, scale));
        art.line(lip, 0xFFCFAD, .035 * scale, fade * .88, .015 * scale);
    }

    private static Vec3 petalPoint(Vec3 center, int layer, int index, double u, double v,
                                    double bloom, double time, double scale) {
        double angle = index * TAU / PETAL_COUNTS[layer] + layer * .36;
        double radius = .22 + u * (.32 + (PETAL_RADII[layer] - .32) * bloom);
        double curve = PETAL_HEIGHTS[layer] * Math.pow(u, 1.25) + 1.5 * Math.sin(Math.PI * u) - .35 * Math.pow(u, 4);
        double y = (1 - bloom) * u * 7.5 + bloom * curve + layer * .24
                + .04 * Math.sin(time * 3.2 + index * 2 + u * 5) * bloom;
        double width = PETAL_WIDTHS[layer] * Math.pow(Math.max(0, Math.sin(Math.PI * u)), .74) * (.2 + .8 * bloom) * v;
        return center.add((Math.cos(angle) * radius - Math.sin(angle) * width) * scale,
                (y - .24 * v * v * Math.sin(Math.PI * u)) * scale,
                (Math.sin(angle) * radius + Math.cos(angle) * width) * scale);
    }

    private static void lotusPlume(FoxArt art, Vec3 center, int index, double bloom,
                                   double time, double fade, double scale) {
        double angle = index * TAU / 9;
        double height = (6.4 + 1.6 * Math.sin(index * 2.1 + .4)) * bloom;
        Vec3 previous = null;
        double previousWidth = 0;
        Basis frame = basis(UP);
        for (int i = 0; i <= 22; i++) {
            double u = i / 22.0;
            double spin = angle + u * 2.4 - time * .8;
            double drift = .35 + 1.65 * u + .2 * Math.sin(u * 8 - time * 3 + index);
            Vec3 p = center.add(Math.cos(spin) * drift * scale, (2.15 + u * height) * scale,
                    Math.sin(spin) * drift * scale);
            double width = (.35 + .5 * Math.sin(Math.PI * u)) * Math.pow(1 - u, .62) * scale;
            if (previous != null) {
                double previousU = (i - 1) / 22.0;
                tubeSection(art, previous, p, frame, previousWidth, width,
                        mixColor(0xFFF5D0, 0xFF3751, previousU), mixColor(0xFFF5D0, 0xFF3751, u),
                        fade * .8 * (1 - smooth(previousU, .85, 1)), fade * .8 * (1 - smooth(u, .85, 1)), 5, .75);
                if (i < 15) tubeSection(art, previous, p, frame, previousWidth * .27, width * .27,
                        0xFFEBBC, 0xFFEBBC, fade * .72 * (1 - previousU), fade * .72 * (1 - u), 4, .75);
            }
            previous = p;
            previousWidth = width;
        }
    }

    /** 独立弯曲的火舌具有封闭截面与内部白热芯，不依赖玩家相机朝向。 */
    private static void tongue(FoxArt art, Vec3 at, Vec3 direction, double length, double width,
                               double time, double alpha, double heat) {
        if (alpha < .005 || length < .025 || width < .004) return;
        Vec3 axis = safeDirection(direction);
        Basis frame = basis(axis);
        tongueLayer(art, at, axis, frame, length, width, time, alpha, heat > .7 ? OUTER_COLORS : COOL_COLORS, false);
        if (heat > .35) tongueLayer(art, at, axis, frame, length, width * (.32 + .15 * heat),
                time, alpha * .92, heat > .7 ? CORE_COLORS : WARM_COLORS, true);
    }

    private static void tongueLayer(FoxArt art, Vec3 at, Vec3 axis, Basis frame, double length,
                                    double width, double time, double alpha, int[] colors, boolean core) {
        Vec3 previous = at;
        double previousWidth = 0;
        for (int i = 1; i <= 13; i++) {
            double u = i / 13.0;
            double previousU = (i - 1) / 13.0;
            double bend = Math.sin(Math.PI * u) * width;
            Vec3 p = at.add(axis.scale(length * u)).add(frame.up.scale(bend * Math.sin(time * 2.8 + u * 4)))
                    .add(frame.side.scale(bend * Math.cos(time * 2.1 + u * 5) * .7));
            double edge = core ? 1 : .84 + .24 * Math.sin(u * 18 + time * 3.1);
            double radius = width * Math.pow(Math.max(0, Math.sin(Math.PI * u)), .66) * (1 - .32 * u) * edge;
            tubeSection(art, previous, p, frame, previousWidth, radius,
                    colorAt(previousU, HEAT_STOPS, colors), colorAt(u, HEAT_STOPS, colors),
                    alpha * (1 - smooth(previousU, .76, 1)), alpha * (1 - smooth(u, .76, 1)), 4, .78);
            previous = p;
            previousWidth = radius;
        }
    }

    private static void flameBulb(FoxArt art, Vec3 at, double size, double time, double alpha, Vec3 direction) {
        if (size < .005 || alpha < .005) return;
        art.glow(at, size * 1.6, 0xFF2C42, alpha * .43);
        sphere(art, at, size * .52, 0xFF573E, alpha * .8);
        sphere(art, at, size * .26, 0xFFF8DF, alpha);
        tongue(art, at.subtract(UP.scale(size * .15)), direction, size * 1.9 * Math.max(.25, direction.length()),
                size * .6, time, alpha, 1);
    }

    private static void sphere(FoxArt art, Vec3 center, double radius, int color, double alpha) {
        for (int row = 0; row < 6; row++) {
            double latitude = -Math.PI / 2 + row * Math.PI / 6;
            double nextLatitude = -Math.PI / 2 + (row + 1) * Math.PI / 6;
            for (int column = 0; column < 8; column++) {
                double angle = column * TAU / 8;
                double nextAngle = (column + 1) * TAU / 8;
                art.quad(spherePoint(center, radius, latitude, angle), spherePoint(center, radius, latitude, nextAngle),
                        spherePoint(center, radius, nextLatitude, nextAngle), spherePoint(center, radius, nextLatitude, angle), color, alpha);
            }
        }
    }

    private static Vec3 spherePoint(Vec3 center, double radius, double latitude, double angle) {
        return center.add(Math.cos(latitude) * Math.cos(angle) * radius, Math.sin(latitude) * radius,
                Math.cos(latitude) * Math.sin(angle) * radius);
    }

    private static void tubeSection(FoxArt art, Vec3 from, Vec3 to, Basis frame, double fromWidth,
                                     double toWidth, int fromColor, int toColor, double fromAlpha,
                                     double toAlpha, int sides, double flatten) {
        if (Math.max(fromAlpha, toAlpha) < .003) return;
        for (int i = 0; i < sides; i++) {
            double angle = i * TAU / sides;
            double next = (i + 1) * TAU / sides;
            Vec3 a = ringPoint(from, frame, fromWidth, angle, flatten);
            Vec3 b = ringPoint(from, frame, fromWidth, next, flatten);
            Vec3 c = ringPoint(to, frame, toWidth, next, flatten);
            Vec3 d = ringPoint(to, frame, toWidth, angle, flatten);
            art.gradient(a, b, c, d, fromColor, toColor, fromAlpha, toAlpha);
        }
    }

    private static Vec3 ringPoint(Vec3 center, Basis frame, double radius, double angle, double flatten) {
        return center.add(frame.side.scale(Math.cos(angle) * radius))
                .add(frame.up.scale(Math.sin(angle) * radius * flatten));
    }

    private static void embers(FoxArt art, Vec3 center, double time, int count, double alpha, double extent) {
        for (int i = 0; i < count; i++) {
            double u = fract(time * .58 + i * .618);
            double angle = i * 2.4;
            Vec3 p = center.add(Math.cos(angle) * (u + .2) * extent, u * extent * 2,
                    Math.sin(angle) * (u + .2) * extent);
            Vec3 q = p.add(.04 * Math.sin(angle), .13 + .17 * u, .04 * Math.cos(angle));
            art.line(p, q, i % 3 == 0 ? 0xFFE7BC : 0xFF693C, .018 + (1 - u) * .02, alpha * (1 - u) * .8);
        }
    }

    private static void sparkImpact(FoxArt art, Vec3 at, double age, double time) {
        if (age < 0 || age > .65) return;
        double fade = 1 - smooth(age, .08, .65);
        flameBulb(art, at, .8 + age * 1.1, time, fade, UP);
        for (int i = 0; i < 9; i++) {
            double angle = i * TAU / 9;
            Vec3 direction = new Vec3(Math.cos(angle), .6 + .4 * Math.sin(i * 2), Math.sin(angle));
            Vec3 p = at.add(direction.scale(age * 3.7));
            tongue(art, p, direction, .35 + age * .8, .16 * fade, time + i, fade, i % 3 == 0 ? 1 : .65);
        }
        embers(art, at, age, 18, fade, 1.6);
    }

    private static void shatter(FoxArt art, Vec3 at, double age) {
        if (age < 0 || age > .65) return;
        double progress = age / .65;
        art.flash(at, progress, 2.4, 0xAEEBFC);
        for (int i = 0; i < 13; i++) {
            double angle = i * 2.399;
            Vec3 direction = new Vec3(Math.cos(angle), .35 + .55 * Math.sin(i * 1.8), Math.sin(angle));
            Vec3 p = at.add(direction.scale(age * 4.2));
            art.line(p, p.add(direction.scale(.22 + .25 * (1 - progress))), i % 4 == 0 ? 0xFFF4C7 : 0xFF6C52,
                    .025 * (1 - progress), 1 - progress);
        }
    }

    private static Basis basis(Vec3 direction) {
        Vec3 axis = safeDirection(direction);
        Vec3 reference = Math.abs(axis.y) > .94 ? EAST : UP;
        Vec3 side = axis.cross(reference).normalize();
        return new Basis(side, side.cross(axis).normalize());
    }

    private static Vec3 safeDirection(Vec3 direction) {
        return direction.lengthSqr() < 1.0e-10 ? UP : direction.normalize();
    }

    private static Vec3 sample(List<Vec3> points, double u) {
        double position = clamp(u) * (points.size() - 1);
        int index = Math.min(points.size() - 2, (int) position);
        return points.get(index).lerp(points.get(index + 1), position - index);
    }

    private static Vec3 cubic(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u) {
        double v = 1 - u;
        return a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
    }

    private static int petalColor(int layer, double u) {
        int color = colorAt(u, PETAL_STOPS, PETAL_COLORS);
        return layer > 0 && u > .38 && u < .9 ? mixColor(color, 0xE72D51, .14) : color;
    }

    private static int colorAt(double u, double[] stops, int[] colors) {
        for (int i = 1; i < stops.length; i++) {
            if (u <= stops[i]) return mixColor(colors[i - 1], colors[i], clamp((u - stops[i - 1]) / (stops[i] - stops[i - 1])));
        }
        return colors[colors.length - 1];
    }

    private static int mixColor(int first, int second, double fraction) {
        double u = clamp(fraction);
        int red = (int) Math.round((first >> 16 & 255) * (1 - u) + (second >> 16 & 255) * u);
        int green = (int) Math.round((first >> 8 & 255) * (1 - u) + (second >> 8 & 255) * u);
        int blue = (int) Math.round((first & 255) * (1 - u) + (second & 255) * u);
        return red << 16 | green << 8 | blue;
    }

    private static int shade(int color, double factor) {
        return mixColor(0, color, factor);
    }

    private static double noise(int index, double time) {
        return Math.sin(index * 17.73 + time * 3.7) * .55 + Math.sin(index * 7.11 - time * 5.2) * .45;
    }

    private static double fract(double value) {
        return value - Math.floor(value);
    }

    private static double window(double time, double a, double b, double c, double d) {
        return smooth(time, a, b) * (1 - smooth(time, c, d));
    }

    private record Basis(Vec3 side, Vec3 up) {}
    private record Petal(int layer, int index, double depth) {}
}
