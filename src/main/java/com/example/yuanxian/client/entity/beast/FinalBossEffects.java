package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastMoveDefinition;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.SkyBattleRules;
import com.example.yuanxian.entity.beast.SkyBattleRules.Action;
import com.example.yuanxian.entity.beast.SkyBattleRules.Beat;
import com.example.yuanxian.entity.beast.SkyFlight;
import com.example.yuanxian.entity.beast.YanDengzhenEntity;
import com.example.yuanxian.entity.beast.ZhuJiuyinEntity;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.entity.beast.ArtVoxels.*;
import static com.example.yuanxian.entity.beast.HumanBossMotion.fraction;
import static com.example.yuanxian.entity.beast.HumanBossMotion.smooth;

/** 轮廓仅在起手时显色，发招后的刃线、波前、峰高和射线终点沿用服务器的时空坐标。 */
final class FinalBossEffects {
    private static final Tint WARNING = new Tint(0x952e21, 0xee543d, 0xff9971);
    private static final SkyBattleRules RULES = SkyBattleRules.get();

    private FinalBossEffects() {}

    static void draw(FinalBossEntity boss, float partial, ArtVoxels mesh) {
        if (boss instanceof ZhuJiuyinEntity dragon) peaks(dragon, mesh, partial);
        var move = boss.shownMove().orElse(null);
        if (move == null || boss.flight() == SkyFlight.EMPTY) return;
        var action = RULES.action(move);
        double tick = boss.shownMoveTime(partial);
        if (boss instanceof YanDengzhenEntity yan) {
            drawYan(yan, move, action, tick, partial, mesh);
        } else if (boss instanceof ZhuJiuyinEntity dragon) {
            drawDragon(dragon, move, action, tick, partial, mesh);
        }
    }

    private static void drawYan(YanDengzhenEntity yan, BeastMoveDefinition move, Action action,
                                double tick, float partial, ArtVoxels mesh) {
        var flight = yan.flight();
        double radius = move.hit().halfWidth();
        for (int i = 0; i < action.beats().size(); i++) {
            Beat beat = action.beats().get(i);
            if (tick < beat.warn() || tick > beat.end() + 11) continue;
            switch (move.animation()) {
                case "chase", "fall" -> {
                    boolean fall = move.animation().equals("fall");
                    var from = flight.position(action, beat.start()).add(0, 1.45, 0);
                    var to = fall ? flight.point(i).add(0, .12, 0) : flight.position(action, beat.end()).add(0, 1.45, 0);
                    lane(from, to, radius, beat, tick, mesh);
                    if (fall && tick < beat.end())
                        mesh.arc(to, X, Z, move.hit().far(), 0, TURN, .2, WARNING);
                    if (beat.active(tick)) mesh.edge(from.lerp(to, Math.max(0, beat.progress(tick) - .4)),
                            yan.getPosition(partial).add(0, 1.4, 0), .8, JADE);
                    impact(mesh, to, beat.end(), tick, fall ? move.hit().far() : 4, JADE);
                }
                case "rain" -> {
                    if (!yan.dropPresent(i)) continue;
                    Vec3 target = flight.point(i).add(0, .12, 0);
                    lane(target.add(0, RULES.stones().dropHeight(), 0), target, radius, beat, tick, mesh);
                    impact(mesh, target, beat.end(), tick, radius, COPPER);
                }
                case "cleave" -> blade(yan, i, beat, tick, move.hit().far(), partial, mesh);
                case "level" -> {
                    Vec3 center = yan.ringCenter(action);
                    var normal = yan.ringNormal(i);
                    var u = normal.cross(Z).normalize();
                    var v = u.cross(normal);
                    if (tick < beat.start()) {
                        mesh.arc(center, u, v, move.hit().far(), 0, TURN, .15, WARNING);
                        for (int s = 0; s < 8; s++) {
                            mesh.beam(radial(center, u, v, 3, s * TURN / 8),
                                    radial(center, u, v, move.hit().far(), s * TURN / 8), .08, WARNING.mid(), .65);
                        }
                    } else if (beat.active(tick)) {
                        mesh.arc(center, u, v, move.hit().far() * beat.progress(tick), 0, TURN, 1, JADE);
                        mesh.arc(center, u, v, move.hit().far() * beat.progress(tick - 1), 0, TURN, .43, ICE);
                    }
                }
            }
        }
    }

    private static void blade(YanDengzhenEntity yan, int stage, Beat beat, double tick, double reach,
                              float partial, ArtVoxels mesh) {
        Vec3 start = yan.getPosition(partial).add(0, 2, 0);
        if (tick < beat.start()) {
            var previous = yan.blade(start, stage, 0, reach);
            for (int j = 1; j <= 24; j++) {
                var next = yan.blade(start, stage, j / 24.0, reach);
                mesh.beam(previous, next, .22, WARNING.core(), .85);
                if (j % 6 == 0) mesh.beam(start, next, .13, WARNING.mid(), .72);
                previous = next;
            }
            Vec3 tip = yan.blade(start, stage, 0, reach * smooth(beat.warn(), beat.start(), tick));
            mesh.edge(start, tip, .68, JADE);
        } else if (tick < beat.end() + 3) {
            double fade = 1 - smooth(beat.end(), beat.end() + 3, tick);
            Vec3 tip = yan.blade(start, stage, beat.progress(tick), reach);
            mesh.edge(start, tip, 1.6 * fade, JADE);
            for (int j = 1; j <= 8; j++) {
                var next = yan.blade(start, stage, beat.progress(tick - j * .38), reach);
                mesh.beam(tip, next, .8 - j * .08, JADE.mid(), fade * .7);
                mesh.beam(start, next, .88, JADE.mid(), fade * .11);
                tip = next;
            }
        }
    }

    private static void drawDragon(ZhuJiuyinEntity dragon, BeastMoveDefinition move, Action action,
                                   double tick, float partial, ArtVoxels mesh) {
        var flight = dragon.flight();
        Beat beat = action.first();
        switch (move.animation()) {
            case "see", "summer" -> {
                boolean eye = move.animation().equals("see");
                Vec3 from = dragon.rayStart(eye, partial);
                Vec3 end = dragon.rayEnd(eye, partial);
                Tint tint = eye ? COPPER : FIRE;
                if (tick >= beat.warn() && tick < beat.start()) {
                    mesh.glint(from, fraction(beat.warn(), beat.start(), tick), tint);
                    mesh.beam(from, end, .14, WARNING.mid(), .82);
                }
                if (!beat.active(tick)) return;
                mesh.edge(from, end, eye ? 1.14 : 2, tint);
                if (eye) mesh.burst(end, tick % 8 / 8, 4, tint);
                else breath(mesh, from, end, tick, FIRE);
            }
            case "shut" -> {
                if (tick < beat.start()) {
                    ghosts(flight, tick, beat, mesh);
                    Vec3 from = flight.position(action, beat.start()).add(0, 2, 0);
                    Vec3 to = flight.point(0).add(0, 1, 0);
                    lane(from, to.add(to.subtract(from)), move.hit().halfWidth(), beat, tick, mesh);
                } else if (beat.active(tick)) {
                    mesh.glint(dragon.rayStart(false, partial), .85, ICE);
                }
            }
            case "winter" -> {
                for (int i = 0; i < action.beats().size(); i++) {
                    Beat rise = action.beats().get(i);
                    if (tick < rise.warn() || tick > rise.end()) continue;
                    Vec3 mark = flight.point(i).add(0, .2, 0);
                    if (tick < rise.start()) {
                        mesh.arc(mark, X, Z, move.hit().halfWidth(), 0, TURN, .22, WARNING);
                        breath(mesh, dragon.rayStart(false, partial), mark, tick, ICE);
                    } else mesh.burst(mark, rise.progress(tick), move.hit().halfWidth() * 1.5, ICE);
                }
            }
            case "coil" -> {
                Vec3 center = flight.focus().add(0, 1, 0);
                double radius = move.hit().halfWidth();
                double half = move.hit().far() * .5;
                if (tick >= beat.warn() && tick < beat.end()) {
                    mesh.arc(center.add(0, -half, 0), X, Z, radius, 0, TURN, .27, WARNING);
                    mesh.arc(center.add(0, half, 0), X, Z, radius, 0, TURN, .27, WARNING);
                    for (int i = 0; i < 8; i++) {
                        var side = radial(center, X, Z, radius, i * TURN / 8);
                        mesh.beam(side.add(0, -half, 0), side.add(0, half, 0), .11, WARNING.mid(), .63);
                    }
                }
                if (beat.active(tick)) {
                    var bell = dragon.bell(partial, dragon.grip(tick));
                    mesh.edge(bell, dragon.rayStart(false, partial), .55, COPPER);
                }
                impact(mesh, center, beat.end(), tick, radius, COPPER);
            }
        }
    }

    private static void ghosts(SkyFlight flight, double tick, Beat beat, ArtVoxels mesh) {
        double t = tick / 20;
        for (int side : new int[]{-1, 1}) {
            double a = .62 * t - .97 + side * .93;
            double r = RULES.dragon().ghostRadius();
            Vec3 head = flight.offset(Math.sin(a) * r, 7 + Math.sin(t + side) * 2, Math.cos(a) * r);
            double k = side < 0 ? smooth(beat.warn() * .65, beat.warn() * .84, tick) : 0;
            head = head.lerp(flight.focus().add(0, 1, 0), k);
            double fade = smooth(0, 20, tick) * (1 - smooth(.86, 1, k));
            for (var lamp : RULES.lamps()) {
                var at = head.add(SkyBattleRules.vector(lamp).yRot((float) a));
                mesh.glint(at, .54 * fade, ICE);
            }
        }
    }

    private static void peaks(ZhuJiuyinEntity dragon, ArtVoxels mesh, float partial) {
        double now = dragon.level().getGameTime() + partial;
        for (var peak : dragon.peaks()) {
            double height = peak.extent(now);
            for (int i = 0; i < 11; i++) {
                double k = i / 11.0;
                Vec3 from = peak.base().add(Math.sin(i * 4) * .23, height * k, Math.cos(i * 3) * .24);
                double width = peak.radius() * (1.52 - k * 1.36);
                mesh.beam(from, from.add(0, height / 10.8, 0), width, i % 3 == 0 ? 0x67b4dc : 0x90d4df, .84);
                mesh.beam(from.add(width * .5, 0, 0), from.add(width * .5, height / 11, 0),
                        .24, ICE.core(), .6);
            }
        }
    }

    private static void breath(ArtVoxels mesh, Vec3 from, Vec3 to, double tick, Tint tint) {
        for (int i = 0; i < 44; i++) {
            double t = (tick * .083 + i * .236) % 1;
            double r = (1 + Math.sin(i * 9) * .5) * t * 2;
            Vec3 p = from.lerp(to, 1 - (1 - t) * (1 - t));
            p = p.add(Math.sin(i) * r, Math.cos(i * 4) * r, Math.cos(i) * r);
            mesh.cube(p, .2 + t * 1.2, i % 3 == 0 ? tint.core() : tint.mid(), .68 * (1 - t));
        }
    }

    private static void lane(Vec3 from, Vec3 to, double radius, Beat beat, double tick, ArtVoxels mesh) {
        if (tick >= beat.start()) return;
        Vec3 d = to.subtract(from).normalize();
        Vec3 u = d.cross(Math.abs(d.y) > .98 ? Z : UP).normalize();
        Vec3 v = u.cross(d);
        double progress = fraction(beat.warn(), beat.start(), tick);
        for (int i = 0; i < 4; i++) {
            var offset = radial(Vec3.ZERO, u, v, radius, i * Math.PI / 2);
            mesh.beam(from.add(offset), to.add(offset), .12, WARNING.mid(), .86);
        }
        mesh.arc(from.lerp(to, progress), u, v, radius, 0, TURN, .14, WARNING);
    }

    private static void impact(ArtVoxels mesh, Vec3 point, double time, double tick, double radius, Tint tint) {
        double t = (tick - time) / 11;
        if (t < 0 || t >= 1) return;
        mesh.arc(point, X, Z, radius * Math.sqrt(t), 0, TURN, .6 * (1 - t), tint);
        mesh.burst(point, t, radius, tint);
    }
}
