package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 碑的宽面朝着官道的两个方向。以道路穿过实际州界的位置为准，沿路寻找可步行到达的平地。 */
final class BorderStele {
    record Approach(LandmarkLayout.RoadPoint road, Rotation rotation, String inscription, double distance) {}

    private BorderStele() {}

    static List<Approach> approaches(WorldPlan world, RoadLayout roads, LandmarkRules rules, LandmarkRules.Border border) {
        var route = roads.routes().stream().filter(r -> r.sectSite.isEmpty()
                && (r.from.equals(border.from()) && r.to.equals(border.to())
                || r.from.equals(border.to()) && r.to.equals(border.from()))).findFirst().orElse(null);
        if (route == null || world.borders().stream().anyMatch(b -> b.gate()
                && (b.a().equals(route.from) && b.b().equals(route.to) || b.a().equals(route.to) && b.b().equals(route.from))))
            return List.of();
        var path = route.points();
        double[] stations = new double[path.size()];
        double crossing = -1;
        String before = world.profileAt(path.getFirst().x(), path.getFirst().z());
        for (int i = 1; i < path.size(); i++) {
            var p = path.get(i);
            stations[i] = stations[i - 1] + roads.walkingDistance(path.get(i - 1), p);
            String after = world.profileAt(p.x(), p.z());
            if (before.equals(route.from) && after.equals(route.to)) crossing = stations[i];
            before = after;
        }
        if (crossing < 0) return List.of();
        int span = rules.terrain("border_heading_span");
        var result = new ArrayList<Approach>();
        for (int i = 0; i < path.size(); i++) {
            double distance = Math.abs(stations[i] - crossing);
            if (distance > rules.terrain("border_search_distance")) continue;
            var p = path.get(i);
            if (roads.at(p.x(), p.z()) == null || roads.towerAt(p.x(), p.z()) != null) continue;
            var a = path.get(Math.max(0, i - span));
            var b = path.get(Math.min(path.size() - 1, i + span));
            int dx = b.x() - a.x(), dz = b.z() - a.z();
            if (dx == 0 && dz == 0) continue;
            var road = new LandmarkLayout.RoadPoint(route.id(), p.x(), p.z(), stations[i], route.from, route.to);
            Rotation along = heading(dx, dz);
            result.add(new Approach(road, along, route.from + ":" + route.to, distance));
            result.add(new Approach(road, along.getRotated(Rotation.CLOCKWISE_180), route.to + ":" + route.from, distance));
        }
        result.sort(Comparator.comparingDouble(Approach::distance));
        return result;
    }

    /** 未旋转的碑朝西刻前方州名，来路沿本地 +X。换到道路另一侧时，建筑和两面碑文一同调转。 */
    static Rotation heading(int dx, int dz) {
        if (Math.abs(dx) >= Math.abs(dz)) return dx > 0 ? Rotation.NONE : Rotation.CLOCKWISE_180;
        return dz > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
    }
}
