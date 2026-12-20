package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.sect.SectLiftPlatform;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.roads.WorldRoadPlanner.Exit;
import java.util.*;
import net.minecraft.core.Direction;

/** 门外专用的换高区。相邻官道共用相同的门槛、阶楼和接头。 */
record RoadApproach(List<Point> path, List<Cell> anchors, List<RoadTower> towers) {
    static RoadApproach plan(WorldPlan world, RoadRules rules, Exit exit, int width,
                             boolean commonLevel, boolean followTerrain) {
        var frame = exit.frame();
        int radius = width / 2;
        int margin = frame.escapeDistance() - 2 * rules.gridStep;
        if (rules.ports.containsKey(exit.region())) margin -= radius;
        int gate = threshold(exit);
        var anchors = new ArrayList<Cell>();
        for (int along = 0; along < width; along++) {
            var p = frame.outside(along);
            for (int side = -radius; side <= radius; side++)
                anchors.add(new Cell(p.x() + frame.tx() * side, p.z() + frame.tz() * side, gate, false));
        }
        int y = Math.floorDiv(gate + 1, 2);
        int[] heights = new int[margin];
        int target = y;
        int largestDeficit = rules.maxEarthwork * 2;
        for (int d = 0; d < margin; d++) {
            var p = frame.outside(d);
            heights[d] = Math.max(world.rules().seaLevel + 1, world.surfaceY(p.x(), p.z()));
            int deficit = Math.abs(2 * heights[d] - gate) - Math.max(0, d - width + 1);
            if (deficit > largestDeficit) {
                largestDeficit = deficit;
                target = heights[d];
            }
        }
        // 地块极近而门高悬殊时，所有专用段可以在各自的缓冲区内降到同一干燥基准面。
        if (commonLevel) target = world.rules().seaLevel + 1;
        var towers = flights(exit, rules, width, heights, y, target, commonLevel);
        if (followTerrain && rules.ports.containsKey(exit.region()) && towers.size() > 1)
            towers = terrace(world, rules, exit, towers);
        var path = new ArrayList<Point>();
        var start = frame.outside(radius);
        for (var tower : towers) {
            tower.landings(anchors::add);
            path.addAll(RoadGeometry.densify(List.of(start, tower.entry())));
            start = tower.exit();
        }
        path.addAll(RoadGeometry.densify(List.of(start, RoadSurvey.hub(exit))));
        return new RoadApproach(List.copyOf(path), List.copyOf(anchors), List.copyOf(towers));
    }

    private static int threshold(Exit exit) {
        var f = exit.frame();
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        for (var c : exit.existing()) {
            if ((c.x() - f.edgeX()) * f.dx() + (c.z() - f.edgeZ()) * f.dz() != -1) continue;
            low = Math.max(low, c.feet2() - 1);
            high = Math.min(high, c.feet2() + 1);
        }
        if (low > high || low == Integer.MIN_VALUE) throw new IllegalArgumentException("门外地坪不能接上只读断面：" + exit.region());
        return Math.clamp(exit.feet2(), low, high);
    }

    private static List<RoadTower> flights(Exit gate, RoadRules rules, int width, int[] heights, int y, int target,
                                           boolean commonLevel) {
        var design = rules.engineering;
        int run = design.flightRun();
        int levels = Math.abs(target - y) / run;
        if (levels == 0) return List.of();
        int sign = Integer.signum(target - y);
        var frame = gate.frame();
        var direction = Direction.fromDelta(frame.dx(), 0, frame.dz());
        int spacing = 3 * width + 3; // 两个外墙之间至少一个全宽平台
        int first = 2 * width + 2;
        int last = heights.length - first - 1;
        if (commonLevel) last = Math.min(last, heights.length - 2 * run - width - 2);
        int count = Math.min(1 + (last - first) / spacing, Math.ceilDiv(levels * run, design.towerRise()));
        if (count <= 0) throw new IllegalArgumentException("门前没有阶楼落脚地：" + gate.region());
        var result = new ArrayList<RoadTower>();
        int original = y;
        for (int i = 0; i < count; i++) {
            int next = original + sign * (int)Math.round((i + 1) * (double)levels / count) * run;
            int limit = last - spacing * (count - 1 - i);
            int center = first;
            // 贴着崖面放楼，让低门尽量露在坡外，高门贴近上岸点。
            int best = Integer.MAX_VALUE;
            for (int d = first; d <= limit; d++) {
                int cost = Math.abs(heights[d - width - 2] - y) + Math.abs(heights[d + width + 2] - next)
                        + Math.max(0, heights[d - sign * (width + 2)] - Math.min(y, next));
                if (cost < best) {
                    best = cost;
                    center = d;
                }
            }
            var origin = frame.outside(center - width);
            int rise = Math.abs(next - y);
            result.add(new RoadTower(origin.x(), origin.z(), direction, width, run, y, next,
                    rise >= design.liftMinRise() && rise <= SectLiftPlatform.MAX_RISE));
            y = next;
            first = center + spacing;
        }
        return result;
    }

    /** 两楼紧挨时比较两侧山肩。横移后在两段等高的门槛之间铺栈道，整个接坡仍在门外专用带内。 */
    private static List<RoadTower> terrace(WorldPlan world, RoadRules rules, Exit gate, List<RoadTower> spine) {
        var result = new ArrayList<RoadTower>();
        result.add(spine.getFirst());
        for (int i = 1; i < spine.size(); i++) {
            var previous = result.getLast();
            var original = spine.get(i);
            var best = original;
            double cost = terraceCost(world, rules, previous, original);
            for (int step : rules.engineering.contourOffsets()) for (int sign : new int[]{1, -1}) {
                int offset = step * sign;
                if (offset + original.back() > rules.gateApproachHalfWidth
                        || offset + original.front() - 5 < -rules.gateApproachHalfWidth) continue;
                var p = original.at(0, offset);
                var alternate = new RoadTower(p.x(), p.z(), original.along(), original.width(), original.run(),
                        original.entryY(), original.exitY(), original.lift());
                double candidate = terraceCost(world, rules, previous, alternate);
                if (candidate < cost && gate.frame().permits(p.x(), p.z(), rules.gateApproachHalfWidth)) {
                    best = alternate;
                    cost = candidate;
                }
            }
            result.add(best);
        }
        return List.copyOf(result);
    }

    private static double terraceCost(WorldPlan world, RoadRules rules, RoadTower previous, RoadTower candidate) {
        int gap = previous.u(candidate.x(), candidate.z()) - previous.right() - 2;
        int lateral = Math.abs(previous.v(candidate.x(), candidate.z()));
        double cost = rules.cost.orthogonal() * StrictMath.hypot(gap, lateral);
        // 高墙间距不足两倍路宽时，优先错开两个临空转台，为出楼转向和采光留出空间。
        if (gap < 2 * candidate.width() && lateral < candidate.back() - candidate.front())
            cost += rules.cost.elevation() * Math.min(previous.highY() - previous.lowY(), candidate.highY() - candidate.lowY());
        for (int v : new int[]{0, candidate.radius() + candidate.run()}) {
            var foot = candidate.at(-2, v);
            var top = candidate.at(candidate.right() + 1, v);
            cost += rules.cost.elevation() * (Math.abs(world.surfaceY(foot.x(), foot.z()) - candidate.entryY())
                    + Math.abs(world.surfaceY(top.x(), top.z()) - candidate.exitY()));
        }
        return cost;
    }
}
