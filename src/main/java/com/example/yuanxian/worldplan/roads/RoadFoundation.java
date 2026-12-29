package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.example.yuanxian.worldplan.roads.RoadSurvey.Link;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;

/** 一套已确定可施工的通行面。未通过校验的换线和路口装饰不会修改它。 */
record RoadFoundation(List<RoadPlan> routes, List<RoadPlan> founding, List<Cell> fixed,
                      List<RoadTower> towers, Map<String, List<RoadTower>> foundingTowers) {
    static final class Unavailable extends IllegalStateException {
        Unavailable(String reason) { super(reason); }
    }
    static RoadFoundation fit(WorldPlan world, RoadRules rules, RoadSurvey survey, List<Link> links,
                              boolean datum, boolean followTerrain) {
        var approaches = new LinkedHashMap<String, RoadApproach>();
        var anchors = new HashMap<Long, Cell>();
        var towers = new ArrayList<RoadTower>();
        var later = new HashMap<String, List<RoadTower>>();
        var occupied = new LongOpenHashSet();
        for (var link : links) {
            var onRoute = new ArrayList<>(link.towers());
            for (var tower : link.towers()) {
                tower.landings(c -> anchors.put(c.key(), c));
                tower.columns(c -> occupied.add(c.key()));
            }
            for (var exit : link.arrival() == null ? List.of(link.departure()) : List.of(link.departure(), link.arrival())) {
                if (approaches.containsKey(exit.region())) continue;
                var approach = RoadApproach.plan(world, rules, exit, link.width(), datum, followTerrain);
                approaches.put(exit.region(), approach);
                onRoute.addAll(approach.towers());
                for (var c : approach.anchors()) anchors.put(c.key(), c);
                for (var tower : approach.towers()) tower.columns(c -> {
                    if (!occupied.add(c.key()) || !WorldRoadPlanner.columnAllowed(world, rules,
                            exit.region(), link.arrival() == null ? link.to() : exit.region(), c.x(), c.z()))
                        throw new Unavailable("阶楼施工范围没有完整预留：" + exit.region() + " " + c);
                });
            }
            if (link.reserved()) later.put(link.from(), List.copyOf(onRoute));
            else towers.addAll(onRoute);
        }
        var drafts = survey.map(links, link -> draft(world, rules, link, approaches, occupied));
        reserveBudget(drafts, occupied, rules, followTerrain);
        var active = new ArrayList<RoadPlan>();
        var deferred = new ArrayList<RoadPlan>();
        for (int i = 0; i < links.size(); i++) (links.get(i).reserved() ? deferred : active).add(drafts.get(i));
        // 预留段经过同一处时必须同时满足两侧坡度，先在全幅并集上解出可共用的标高。
        // 每条线的终点仍然独立落在主干上；拆分施工列时绝不把未建支路算入开档路面。
        var surface = new RoadGrade(carriage(drafts).values(), anchors).solve();
        // 斜切要求整排同高。坡度逐格解出，45° 直段再按横排找平一次，岔口和门槛附近的排保持原样。
        for (var plan : drafts)
            RoadDiagonals.fitSlopes(surface, plan.centerline(), plan.width(), anchors, rules,
                    (x, z) -> Math.max(world.rules().seaLevel + 1, world.surfaceY(x, z)));
        var built = active.stream().map(plan -> fitted(plan, surface)).toList();
        var provisions = deferred.stream().map(plan -> fitted(plan, surface)).toList();
        var fixed = new LinkedHashMap<>(anchors);
        for (var plan : provisions) for (var c : plan.cells()) if (!c.existing()) fixed.put(c.key(), c);
        for (var tower : towers) tower.validate(rules, (x, z) -> surface.get(Cell.key(x, z)));
        for (var group : later.values()) for (var tower : group)
            tower.validate(rules, (x, z) -> surface.get(Cell.key(x, z)));
        return new RoadFoundation(built, provisions, List.copyOf(fixed.values()), List.copyOf(towers), Map.copyOf(later));
    }

    /** 在选择改线前给完整通行面、转台、井道及两侧石缘留出容量。额外整坡不能占用这份额度。 */
    private static void reserveBudget(List<RoadPlan> drafts, LongOpenHashSet structures, RoadRules rules,
                                      boolean optimize) {
        var chunks = new LongOpenHashSet();
        var columns = new LongOpenHashSet(structures);
        for (long key : structures) chunks.add(new Cell((int)(key >> 32), (int)key, 0, false).chunk());
        int collar = rules.style.curbWidth() + (optimize ? rules.style.gradeWidth() : 0);
        for (var road : drafts) {
            var routeChunks = new LongOpenHashSet();
            for (var c : road.cells()) {
                if (c.existing()) continue;
                routeChunks.add(c.chunk());
                columns.add(c.key());
            }
            if (routeChunks.size() > rules.maxChunks || road.cells().size() > rules.maxColumns)
                throw new Unavailable("单段路幅超过道路容量：" + road.from() + "—" + road.to());
            int radius = road.width() / 2 + collar;
            for (var p : road.centerline()) {
                for (int x = p.x() - radius; x <= p.x() + radius; x++)
                    for (int z = p.z() - radius; z <= p.z() + radius; z++)
                        columns.add(Cell.key(x, z));
                for (int x = (p.x() - radius) >> 4; x <= (p.x() + radius) >> 4; x++)
                    for (int z = (p.z() - radius) >> 4; z <= (p.z() + radius) >> 4; z++)
                        chunks.add((x & 0xffffffffL) | ((long)z << 32));
            }
            if (columns.size() > rules.maxNetworkColumns || chunks.size() > rules.maxNetworkChunks)
                throw new Unavailable("完整道路与构件超出预留容量：" + columns.size() + " 列，" + chunks.size() + " 区块");
        }
    }

    static Map<Long, Cell> carriage(List<RoadPlan> routes) {
        var body = new LinkedHashMap<Long, Cell>();
        for (var route : routes) for (var c : route.cells())
            if (!c.existing() && c.band() < 2) body.putIfAbsent(c.key(), c);
        return body;
    }

    private static RoadPlan fitted(RoadPlan plan, Map<Long, Cell> grade) {
        var cells = plan.cells().stream().map(c -> c.existing() ? c : grade.get(c.key())).toList();
        return new RoadPlan(plan.from(), plan.to(), plan.worldHash(), plan.rulesHash(), plan.width(),
                plan.gateWidths(), plan.obstacles(), plan.centerline(), cells);
    }

    private static RoadPlan draft(WorldPlan world, RoadRules rules, Link link, Map<String, RoadApproach> approaches,
                                  LongOpenHashSet occupied) {
        var line = new ArrayList<>(approaches.get(link.from()).path());
        line.removeLast();
        line.addAll(link.path());
        if (link.arrival() != null) {
            line.removeLast();
            line.addAll(approaches.get(link.to()).path().reversed());
        }
        int radius = link.width() / 2;
        int[] height = new int[line.size()];
        for (int i = 0; i < height.length; i++) {
            var p = line.get(i);
            height[i] = Math.max(world.rules().seaLevel + 1, world.surfaceY(p.x(), p.z())) * 2
                    + rules.style.carriageLift2();
        }
        var body = new LinkedHashMap<Long, Cell>();
        for (int i = 0; i < height.length; i++) {
            var point = line.get(i);
            int sum = 0, count = 0;
            for (int j = Math.max(0, i - rules.smoothRadius); j <= Math.min(height.length - 1, i + rules.smoothRadius); j++) {
                sum += height[j];
                count++;
            }
            int feet = Math.round(sum / (float)count);
            for (int x = point.x() - radius; x <= point.x() + radius; x++)
                for (int z = point.z() - radius; z <= point.z() + radius; z++) {
                    long key = Cell.key(x, z);
                    if (body.containsKey(key)) continue;
                    if (occupied.contains(key) || !WorldRoadPlanner.columnAllowed(world, rules, link.from(), link.to(), x, z))
                        throw new Unavailable("预留路幅遇到保护列：" + link.from() + " " + x + "," + z);
                    body.put(key, new Cell(x, z, feet, false));
                }
        }
        var cells = new ArrayList<>(body.values());
        cells.addAll(link.departure().existing());
        if (link.arrival() != null) cells.addAll(link.arrival().existing());
        int entry = link.arrival() == null ? link.width() : rules.ports.get(link.from()).gateWidth();
        int exit = link.arrival() == null ? rules.width : rules.ports.get(link.to()).gateWidth();
        return new RoadPlan(link.from(), link.to(), world.fingerprint(), rules.fingerprint, link.width(),
                Map.of(link.from(), entry, link.to(), exit), List.of(), line, cells);
    }
}
