package com.example.yuanxian.sim.runtime.avatar;

import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sect.SectRoutes;
import com.example.yuanxian.sim.runtime.life.NpcSpacing;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * 宗门弟子的起居：白天在比试台、书阁、丹房和庭院之间走动，到了就在附近找空位踱步，夜里回住处。
 * 执事只在山门附近巡走，有人靠近便回岗位。只负责走路，不改命簿，也不加载区块。
 */
final class SectRoutineGoal extends Goal {
    private static final int THINK_TICKS = 5;
    /** 每段寻路的长度。太长会超出原版寻路的节点预算。 */
    private static final int LEG = 8;
    private static final int REJOIN_RANGE = 28;
    /** 弟子离去处还有这么多格就算到了，各自去找空位。 */
    private static final int ARRIVE = 3;
    private static final int SIDESTEP_TICKS = 60;
    private static final double GREET_RANGE = 6;
    private static final int NEAR_PLAYER = 48;
    private static final double WALK = 0.65, RETURN = 0.85;

    private final NpcEntity npc;
    private final int sectId;
    private final SectRoutes routes;
    private final BlockPos base;
    /** 执事的岗位；普通弟子为 null。 */
    private final BlockPos post;
    private BlockPos home;
    private String kind;
    private List<BlockPos> route = List.of();
    private int step, legStep;
    private double pace = WALK;
    private int failures;
    private boolean strolling;
    private long nextThink, restUntil, dwellUntil, legDeadline, nextSidestep;

    SectRoutineGoal(NpcEntity npc, int sectId, SectRoutes routes, BlockPos base, BlockPos home, String kind, boolean steward) {
        this.npc = npc;
        this.sectId = sectId;
        this.routes = routes;
        this.base = base;
        this.home = home;
        this.kind = kind;
        this.post = steward ? home : null;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        return !npc.combatEngaged() && npc.getTarget() == null && !npc.conversationPaused()
                && NpcCombatRuntime.canAct(npc) && !WorldSimAvatars.seatedForTournament(npc);
    }

    @Override public boolean canContinueToUse() { return canUse(); }

    @Override public void start() {
        long now = npc.level().getGameTime();
        nextThink = 0;
        route = List.of();
        strolling = false;
        failures = 0;
        restUntil = now + pause();
        if (dwellUntil == 0) dwellUntil = now + dwell();
    }

    @Override public void stop() {
        npc.getNavigation().stop();
        npc.headFor(null);
        route = List.of();
        strolling = false;
    }

    @Override public void tick() {
        ServerLevel level = (ServerLevel) npc.level();
        long now = level.getGameTime();
        if (now < nextThink) return;
        nextThink = now + THINK_TICKS;
        if (!route.isEmpty()) {
            follow(level, now);
            return;
        }
        // 打斗或被推开后先回原处，再继续踱步。
        if (npc.blockPosition().distSqr(home) > square(radius(kind) + 3)) {
            if (now >= restUntil) travel(home, RETURN, now);
            return;
        }
        if (post != null) {
            var guest = level.getNearestPlayer(npc, GREET_RANGE);
            if (guest != null) {
                strolling = false;
                restUntil = now + pause();
                Path path = npc.getNavigation().getPath();
                if (near(post, 1.2)) npc.getNavigation().stop();
                else if (npc.getNavigation().isDone() || path == null || !path.getTarget().equals(post)) walk(level, post, now);
                return;
            }
        } else if (now >= dwellUntil) {
            dwellUntil = now + dwell();
            choose(level, sectId, npc, routes, base, home, npc.getRandom()::nextInt).ifPresent(stop -> {
                BlockPos cell = stop.cell().offset(base);
                if (cell.equals(home)) return;
                home = cell;
                kind = stop.kind();
                travel(home, WALK, now);
            });
            if (!route.isEmpty()) return;
        }
        stroll(level, now);
    }

    // ------------------------------------------------------------------ where to go

    interface Dice { int next(int bound); }

    /** 只在正在运算的区块里挑去处，靠近玩家的更容易选中，人多的地方少去。夜里能回住处就回住处。 */
    static java.util.Optional<SectRoutes.Stop> choose(ServerLevel level, int sectId, @Nullable NpcEntity self, SectRoutes routes,
                                                      BlockPos base, @Nullable BlockPos current, Dice dice) {
        boolean night = level.isNight();
        boolean court = WorldSimAvatars.tournamentAt(sectId);
        List<SectRoutes.Stop> open = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        for (var stop : routes.stops()) {
            BlockPos cell = stop.cell().offset(base);
            if (court && stop.kind().equals("arena") || !level.isPositionEntityTicking(cell) || !clear(level, cell)) continue;
            int weight = weight(stop.kind(), night);
            if (cell.equals(current)) weight = night ? weight * 4 : 0;
            if (level.hasNearbyAlivePlayer(cell.getX(), cell.getY(), cell.getZ(), NEAR_PLAYER)) weight *= 3;
            weight = weight * 12 / (1 + WorldSimAvatars.visitors(sectId, self, cell, radius(stop.kind()) + 2));
            open.add(stop);
            weights.add(weight);
        }
        int index = pick(weights, dice);
        return index < 0 ? java.util.Optional.empty() : java.util.Optional.of(open.get(index));
    }

    static int weight(String kind, boolean night) {
        return switch (kind) {
            case "quarters" -> night ? 20 : 1;
            case "arena" -> night ? 1 : 4;
            case "scripture" -> night ? 2 : 3;
            case "alchemy" -> night ? 1 : 3;
            case "court" -> night ? 1 : 2;
            default -> 1;
        };
    }

    static int pick(List<Integer> weights, Dice dice) {
        int total = weights.stream().mapToInt(Integer::intValue).sum();
        if (total <= 0) return -1;
        int roll = dice.next(total);
        for (int i = 0; i < weights.size(); i++) {
            roll -= weights.get(i);
            if (roll < 0) return i;
        }
        throw new IllegalStateException("去处权重越界");
    }

    static int radius(String kind) {
        return switch (kind) {
            case "gate", "arena", "court" -> 7;
            default -> 4;
        };
    }

    // ------------------------------------------------------------------ walking the network

    private void travel(BlockPos to, double speed, long now) {
        BlockPos from = routes.nearest(npc.blockPosition().subtract(base), REJOIN_RANGE).orElse(null);
        BlockPos end = routes.nearest(to.subtract(base), REJOIN_RANGE).orElse(null);
        if (from == null || end == null) {
            settle(now);
            return;
        }
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos cell : routes.between(from, end)) cells.add(cell.offset(base));
        if (!cells.getLast().equals(to)) cells.add(to);
        route = cells;
        step = 0;
        legStep = -1;
        failures = 0;
        legDeadline = 0;
        strolling = false;
        pace = speed;
        npc.headFor(to);
    }

    private void follow(ServerLevel level, long now) {
        // 抄了近路或被挤到前面时，从走到的那一格继续。
        for (int i = Math.min(route.size() - 1, step + LEG); i >= step; i--) {
            if (near(route.get(i), 1.6)) {
                step = i;
                break;
            }
        }
        if (step >= route.size() - 1 - (post == null ? ARRIVE : 0) && near(route.get(step), 1.6)) {
            route = List.of();
            npc.getNavigation().stop();
            npc.headFor(null);
            dwellUntil = now + dwell();
            if (post != null) {
                restUntil = now + pause();
            } else {
                restUntil = now;
                stroll(level, now);
            }
            return;
        }
        if (!npc.getNavigation().isDone() && now < legDeadline) return;
        if (!npc.onGround() && !npc.isInWater()) return;
        // 上一段走完却没有前进，说明有东西挡着。
        failures = step == legStep ? failures + 1 : 0;
        legStep = step;
        if (failures >= 4) {
            settle(now);
            return;
        }
        int nearest = near(route.get(step), 1.6) ? step + 1 : step;
        for (int ahead = Math.min(route.size() - 1, step + LEG); ahead >= nearest; ahead -= 3) {
            BlockPos cell = route.get(ahead);
            if (!level.isPositionEntityTicking(cell)) continue;
            // 这一段不停在别人身上；没有更近的选择时照常走。
            if (ahead - 3 >= nearest && !NpcSpacing.free(npc, cell)) continue;
            Path path = npc.getNavigation().createPath(cell, 0);
            if (path != null && path.canReach() && npc.getNavigation().moveTo(path, pace)) {
                legDeadline = now + 160;
                return;
            }
        }
        nextThink = now + 40;
    }

    /** 路不通就地歇下，过一阵再挑别的去处。执事仍以岗位为准，下次再试。 */
    private void settle(long now) {
        route = List.of();
        failures = 0;
        npc.getNavigation().stop();
        npc.headFor(null);
        restUntil = now + 200;
        if (post == null) {
            home = npc.blockPosition();
            kind = "court";
            dwellUntil = now + 400;
        }
    }

    // ------------------------------------------------------------------ pottering about

    private void stroll(ServerLevel level, long now) {
        if (strolling) {
            if (!npc.getNavigation().isDone() && now < legDeadline) return;
            npc.getNavigation().stop();
            npc.headFor(null);
            strolling = false;
            restUntil = now + pause();
            return;
        }
        if (!npc.onGround()) return;
        if (now < restUntil) {
            // 歇着时和人挤在一起，不等歇完就挪开。
            if (now < nextSidestep || !NpcSpacing.crowded(npc)) return;
            nextSidestep = now + SIDESTEP_TICKS;
        }
        int radius = radius(kind);
        var random = npc.getRandom();
        for (int i = 0; i < 16; i++) {
            BlockPos to = home.offset(random.nextIntBetweenInclusive(-radius, radius), 0,
                    random.nextIntBetweenInclusive(-radius, radius));
            if (to.distSqr(npc.blockPosition()) < 6 || to.distSqr(home) > radius * radius) continue;
            for (int dy : new int[]{0, 1, -1}) {
                if (clear(level, to.above(dy)) && NpcSpacing.free(npc, to.above(dy)) && walk(level, to.above(dy), now)) return;
            }
        }
        restUntil = now + pause();
        // 这里已经站满，早些换个去处。
        if (post == null && NpcSpacing.crowded(npc)) dwellUntil = Math.min(dwellUntil, now + SIDESTEP_TICKS);
    }

    private boolean walk(ServerLevel level, BlockPos to, long now) {
        if (!level.isPositionEntityTicking(to)) return false;
        Path path = npc.getNavigation().createPath(to, 0);
        if (path == null || !path.canReach()) return false;
        double limit = square(radius(kind) + 2);
        for (int i = 0; i < path.getNodeCount(); i++) {
            BlockPos node = path.getNode(i).asBlockPos();
            if (node.distSqr(home) > limit || Math.abs(node.getY() - home.getY()) > 2) return false;
        }
        if (!npc.getNavigation().moveTo(path, WALK)) return false;
        strolling = true;
        npc.headFor(to);
        legDeadline = now + 240;
        return true;
    }

    static boolean clear(ServerLevel level, BlockPos feet) {
        return level.isLoaded(feet) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty();
    }

    private boolean near(BlockPos cell, double reach) {
        Vec3 at = Vec3.atBottomCenterOf(cell);
        return Math.abs(npc.getY() - at.y) < 1.6 && square(npc.getX() - at.x) + square(npc.getZ() - at.z) <= reach * reach;
    }

    private int pause() { return npc.getRandom().nextIntBetweenInclusive(40, 140); }
    private int dwell() { return npc.getRandom().nextIntBetweenInclusive(700, 1800); }
    private static double square(double v) { return v * v; }
}
