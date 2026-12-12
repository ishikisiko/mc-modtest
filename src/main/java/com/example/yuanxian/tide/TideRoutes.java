package com.example.yuanxian.tide;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Door-relative road cross-sections. Never search vertically for a different surface. */
final class TideRoutes {
    record Path(List<Vec3> points, AABB stand, int lane) {}
    private record Node(int d, int side) {}

    private final TideRules.Approach rules = TideRules.get().approach();
    private final Direction out, across;
    private final int[] grade;
    private final int shoulder;
    private final List<BlockPos> ordinary, leaders;
    final BlockPos gate;
    final Vec3 aim;
    final AABB target;

    TideRoutes(CapitalCity city, TideRules.Front front, BlockPos gate, Direction out) {
        this.gate = gate;
        this.out = out;
        across = out.getClockWise();
        aim = Vec3.atBottomCenterOf(gate);
        target = new AABB(gate).expandTowards(0, 2, 0);
        var entry = city.entrance();
        int exit = (entry.x() - gate.getX()) * out.getStepX() + (entry.z() - gate.getZ()) * out.getStepZ();
        if (exit <= 0 || !gate.relative(out, exit).equals(new BlockPos(entry.x(), entry.y(), entry.z()))
                || front.normal().stream().anyMatch(b -> b.from() <= exit))
            throw new IllegalStateException("兽潮出生区必须在主陆门外：" + front.gate());
        grade = new int[TideRules.get().spawnDistance() + 1];
        for (int d = 0; d < grade.length; d++) {
            var p = gate.relative(out, d);
            // The public road continues at the boundary grade where the authored tile ends.
            grade[d] = city.surface(p.getX(), p.getZ());
        }
        ordinary = TideRules.Front.cells(front.normal()).stream().map(this::position).toList();
        leaders = TideRules.Front.cells(front.leader()).stream().map(this::position).toList();
        shoulder = front.normal().stream().mapToInt(b -> Math.max(b.maxSide(), -b.minSide())).max().orElseThrow();
    }

    List<BlockPos> starts(boolean leader) { return leader ? leaders : ordinary; }

    private BlockPos position(TideRules.Cell cell) {
        return gate.relative(out, cell.distance()).relative(across, cell.side()).atY(grade[cell.distance()]);
    }

    private Vec3 point(double d, int s, int y) {
        return new Vec3(aim.x + out.getStepX() * d + across.getStepX() * s, y,
                aim.z + out.getStepZ() * d + across.getStepZ() * s);
    }

    double depth(Vec3 feet) {
        return (feet.x - aim.x) * out.getStepX() + (feet.z - aim.z) * out.getStepZ();
    }

    int side(Vec3 feet) {
        return (int)Math.round((feet.x - aim.x) * across.getStepX() + (feet.z - aim.z) * across.getStepZ());
    }

    Vec3 rejoin(Vec3 feet) {
        int d = Math.clamp(Math.round(depth(feet)), rules.musterDistance(), grade.length - 1);
        return point(d, 0, grade[d]);
    }

    static boolean floor(ServerLevel level, BlockPos at) {
        return level.isPositionEntityTicking(at) && level.getFluidState(at).isEmpty()
                && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    static boolean loaded(ServerLevel level, AABB area) {
        for (int x = ((int)Math.floor(area.minX)) >> 4; x <= ((int)Math.floor(area.maxX)) >> 4; x++) {
            for (int z = ((int)Math.floor(area.minZ)) >> 4; z <= ((int)Math.floor(area.maxZ)) >> 4; z++) {
                if (!level.isPositionEntityTicking(new BlockPos(x << 4, (int)area.minY, z << 4))) return false;
            }
        }
        return true;
    }

    static double elevation(BeastEntity beast) {
        return beast.getMoveControl() instanceof FlyingMoveControl ? TideRules.get().approach().flightHeight() : 0;
    }

    private static AABB body(BeastEntity beast, Vec3 feet) {
        return beast.getBoundingBox().move(feet.subtract(beast.position()));
    }

    private static boolean clear(ServerLevel level, BeastEntity beast, AABB box) {
        return loaded(level, box) && !level.getBlockCollisions(beast, box).iterator().hasNext()
                && !level.containsAnyLiquid(box);
    }

    /** Step edges span the take-off and landing. A wide body cannot stand on the low lip itself. */
    static boolean passage(ServerLevel level, BeastEntity beast, Vec3 from, Vec3 to) {
        double rise = to.y - from.y;
        if (rise > 1 || rise < -1 || !floor(level, BlockPos.containing(to))) return false;
        AABB start = body(beast, from).expandTowards(0, elevation(beast), 0);
        if (rise > 0 && !clear(level, beast, start.expandTowards(0, rise, 0))) return false;
        var sweep = start.move(0, Math.max(0, rise), 0).expandTowards(to.x - from.x, rise > 0 ? .5 : 0, to.z - from.z);
        return clear(level, beast, sweep) && (rise >= 0 || clear(level, beast, body(beast, to)));
    }

    static boolean sight(ServerLevel level, BeastEntity beast, Vec3 eye, BlockPos gate) {
        var hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(gate),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, beast));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().closerThan(gate, 1.5);
    }

    /** Check the body, eligible attack and line of sight together, not the navigation node alone. */
    private Path finish(ServerLevel level, BeastEntity beast, Vec3 from, int lane, Predicate<AABB> vacant) {
        double minimum = .5 + beast.getBbWidth() * .5 + rules.margin();
        for (var move : beast.definition().moves()) {
            double low = Math.max(minimum, Math.max(move.useRange().minimum(), move.hit().near() - .5) + rules.margin());
            double high = Math.min(move.useRange().maximum(), move.hit().far() + .5) - rules.margin();
            if (low > high) continue;
            double radius = Math.clamp(rules.standOff(), low, high);
            double forward = Math.max(minimum, Math.sqrt(Math.max(0, radius * radius - lane * lane)));
            Vec3 feet = point(forward, lane, gate.getY());
            Vec3 contact = feet.add(0, elevation(beast), 0);
            AABB stand = body(beast, contact);
            if (!vacant.test(stand) || !beast.siegeReaches(move, contact, aim, target)
                    || !passage(level, beast, from, feet)
                    || !sight(level, beast, contact.add(0, beast.getEyeHeight(), 0), gate)) continue;
            return new Path(new ArrayList<>(List.of(feet)), stand, lane);
        }
        return null;
    }

    private Vec3 center(Node n) { return point(n.d, n.side, grade[n.d]); }

    private int[] lanes(int preferred) {
        int radius = rules.laneRadius();
        int[] order = new int[2 * radius + 1];
        order[0] = preferred;
        int i = 1;
        for (int step = 1; i < order.length; step++) {
            if (preferred - step >= -radius) order[i++] = preferred - step;
            if (preferred + step <= radius) order[i++] = preferred + step;
        }
        return order;
    }

    /** Bounded search on the road, not on roofs or the surrounding terrain. */
    Path find(ServerLevel level, BeastEntity beast, int preferred, Predicate<AABB> vacant) {
        Vec3 feet = beast.position();
        int radius = rules.laneRadius(), join = rules.musterDistance();
        int d = (int)Math.round(depth(feet)), s = side(feet);
        if (d >= grade.length || Math.abs(s) > Math.max(shoulder, radius) || d < 0) return null;
        int[] lanes = lanes(preferred);
        if (d <= join) {
            for (int lane : lanes) {
                Path result = finish(level, beast, feet, lane, vacant);
                if (result != null) return result;
            }
            return null;
        }

        var start = new Node(d, s);
        var queue = new ArrayDeque<Node>();
        var previous = new HashMap<Node, Node>();
        previous.put(start, null);
        queue.add(start);
        while (!queue.isEmpty()) {
            var here = queue.remove();
            Vec3 pos = here.equals(start) ? feet : center(here);
            if (here.d == join) {
                for (int lane : lanes) {
                    Path result = finish(level, beast, pos, lane, vacant);
                    if (result == null) continue;
                    // Walk back from the gate, compressing only straight, level runs.
                    Node last = here;
                    result.points.add(pos);
                    for (Node n = here; previous.get(n) != null; ) {
                        Node parent = previous.get(n);
                        if (parent.side != last.side || grade[parent.d] != grade[last.d]
                                || parent.d - last.d > rules.segmentLength()) {
                            if (!n.equals(last)) result.points.add(center(n));
                            last = parent;
                            if (!parent.equals(start)) result.points.add(center(parent));
                        }
                        n = parent;
                    }
                    Collections.reverse(result.points);
                    return result;
                }
                continue;
            }
            int toward = Integer.compare(preferred, here.side);
            int next = here.d - 1;
            if (next > join && grade[next - 1] > grade[next]) next--;
            int step = toward == 0 ? 1 : toward;
            for (Node n : List.of(new Node(next, here.side),
                    new Node(here.d, here.side + step), new Node(here.d, here.side - step))) {
                if (previous.containsKey(n)) continue;
                if (Math.abs(n.side) > radius && (n.d != d || Math.abs(n.side) >= Math.abs(here.side))) continue;
                if (!passage(level, beast, pos, center(n))) continue;
                previous.put(n, here);
                queue.add(n);
            }
        }
        return null;
    }
}
