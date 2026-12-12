package com.example.yuanxian.tide;

import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.capital.CapitalGameBundle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Transient steering for one battle. On load, recover the route from each live entity's feet. */
final class TideAssault {
    private final TideRules.Approach rules = TideRules.get().approach();
    private final TideRoutes road;
    private final Map<UUID, March> marches = new HashMap<>();
    private final AABB field;
    final BlockPos controller;
    private int cursor;

    TideAssault(CapitalCity city, CapitalGameBundle.Gate gate, TideRules.Front front,
                BlockPos center, Direction outward) {
        var winch = gate.controller();
        controller = new BlockPos(city.x() + winch.x(), city.originY() + winch.y(), city.z() + winch.z());
        road = new TideRoutes(city, front, center, outward);
        AABB bounds = new AABB(center).minmax(new AABB(controller));
        for (var point : road.starts(false)) bounds = bounds.minmax(new AABB(point));
        field = bounds.inflate(rules.laneRadius(), 0, rules.laneRadius());
    }

    boolean loaded(ServerLevel level) {
        return TideRoutes.loaded(level, field);
    }

    int nextPending(int size) {
        return Math.floorMod(cursor++, size);
    }

    private int firstLane(UUID id) {
        return Math.floorMod(id.getLeastSignificantBits(), 2 * rules.laneRadius() + 1) - rules.laneRadius();
    }

    BlockPos place(ServerLevel level, BeastEntity beast, TideSavedData.Enemy slot, Random random) {
        var cells = road.starts(slot.leader());
        int first = random.nextInt(cells.size());
        for (int i = 0; i < cells.size(); i++) {
            var at = cells.get((first + i) % cells.size());
            if (!TideRoutes.floor(level, at)) continue;
            beast.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, beast.getYRot(), 0);
            AABB occupied = beast.getBoundingBox().inflate(.25);
            // Loose drops from the previous wave cannot consume the few broad leader pads.
            if (!TideRoutes.loaded(level, occupied) || !level.noCollision(beast)
                    || !level.getEntitiesOfClass(LivingEntity.class, occupied,
                            other -> other.isAlive() && !other.isSpectator()).isEmpty()) continue;
            var march = new March(firstLane(slot.id()));
            march.path = road.find(level, beast, march.lane, box -> true);
            if (march.path != null) {
                marches.put(slot.id(), march);
                return at;
            }
        }
        return null;
    }

    void release(UUID id) {
        marches.remove(id);
    }

    void hit(UUID id) {
        var march = marches.get(id);
        if (march != null) {
            march.awaitingImpact = false;
            march.stuck = 0;
        }
    }

    private boolean available(March self, AABB box) {
        for (var other : marches.values()) {
            if (other != self && other.reserved != null && other.reserved.intersects(box)) return false;
        }
        return true;
    }

    /** Called only with watchers and ticking chunks. A pending slot counts even before the first spawn. */
    boolean advance(ServerLevel level, TideSavedData.Battle battle, List<BeastEntity> mobs,
                    boolean allPresent, boolean pending) {
        boolean progress = false;
        boolean paused = !allPresent || (!pending && mobs.isEmpty());
        for (var beast : mobs) {
            if (beast.getAttribute(Attributes.MAX_HEALTH).hasModifier(TideEnemies.HEALTH)) {
                paused = true;
                if (battle.departing) {
                    release(beast.getUUID());
                    continue;
                }
            }
            if (beast.getTarget() != null) {
                release(beast.getUUID());
                paused = true;
                continue;
            }
            if (beast.isMoveRunning() || CombatReactionService.isStaggered(beast)) {
                paused = true;
                continue;
            }
            var march = marches.computeIfAbsent(beast.getUUID(), id -> new March(firstLane(id)));
            if (march.step(level, beast)) progress = true;
            if (march.cooling) paused = true;
        }
        if (progress) battle.blockedTicks = 0;
        else if (!paused) battle.blockedTicks++;
        return !paused && battle.blockedTicks >= rules.blockedTicks();
    }

    private final class March {
        private TideRoutes.Path path;
        private int lane, index, stuck;
        private AABB reserved;
        private boolean awaitingImpact, realign, cooling;
        private double closest = Double.POSITIVE_INFINITY;

        March(int lane) { this.lane = lane; }

        void resetPath() {
            path = null;
            reserved = null;
            index = 0;
        }

        private void changeLane() {
            int old = path == null ? lane : path.lane();
            lane = old == rules.laneRadius() ? -rules.laneRadius() : old + 1;
            resetPath();
            stuck = 0;
        }

        boolean step(ServerLevel level, BeastEntity beast) {
            Vec3 feet = beast.position();
            double distance = feet.distanceTo(road.aim);
            double elevation = TideRoutes.elevation(beast);
            cooling = false;
            // Finishing a swing is not proof of contact. Only the impact callback clears this flag.
            if (awaitingImpact) {
                awaitingImpact = false;
                realign = true;
                changeLane();
            }
            boolean advanced = distance <= closest - rules.progress();
            if (advanced) {
                closest = distance;
                stuck = 0;
            }
            boolean pulse = level.getGameTime() % 10 == 0;
            boolean near = road.depth(feet) <= rules.musterDistance();
            if (realign && reserved != null && feet.distanceTo(reserved.getBottomCenter()) <= rules.waypointTolerance())
                realign = false;
            if (near && !realign && (beast.onGround() || elevation > 0)
                    && TideRoutes.sight(level, beast, beast.getEyePosition(), road.gate)
                    && beast.definition().moves().stream().anyMatch(move -> beast.siegeReaches(move, feet, road.aim, road.target))) {
                beast.getNavigation().stop();
                awaitingImpact = beast.tryStartSiegeMove(road.aim, road.target);
                cooling = !awaitingImpact;
                return advanced;
            }

            if (!near || reserved != null || path == null) {
                if (++stuck == rules.repathTicks()) resetPath();
                if (stuck >= rules.changeLaneTicks()) changeLane();
            }
            if (path == null) {
                if (!pulse) return advanced;
                path = road.find(level, beast, lane, box -> true);
                index = 0;
                if (path == null) {
                    // Retaliation can pull an attacker off the road. Hand the trip back to its native AI.
                    var join = road.rejoin(feet);
                    if (Math.abs(road.side(feet)) > rules.laneRadius() || feet.distanceTo(join) > rules.segmentLength()) {
                        beast.getNavigation().moveTo(join.x, join.y, join.z, rules.speed());
                    }
                    return advanced;
                }
            }

            if (reserved == null && road.depth(feet) <= rules.musterDistance() + rules.segmentLength()) {
                if (available(this, path.stand())) {
                    reserved = path.stand();
                } else if (pulse) {
                    var other = road.find(level, beast, lane, box -> available(this, box));
                    if (other != null) {
                        path = other;
                        index = 0;
                        reserved = path.stand();
                    }
                }
                if (near && reserved == null) {
                    beast.getNavigation().stop();
                    return advanced;
                }
            }

            beast.getNavigation().stop();
            Vec3 next = path.points().get(index);
            if (feet.distanceTo(next.add(0, elevation, 0)) <= rules.waypointTolerance()
                    && index + 1 < path.points().size()) {
                next = path.points().get(++index);
            }
            if (pulse && beast.onGround() && !TideRoutes.passage(level, beast, feet, next)) {
                resetPath();
                return advanced;
            }
            double dy = next.y - feet.y;
            if (elevation == 0 && dy > beast.maxUpStep() && beast.onGround() && beast.horizontalCollision)
                beast.getJumpControl().jump();
            double speed = Math.min(rules.speed(), feet.distanceTo(next.add(0, elevation, 0)));
            beast.getMoveControl().setWantedPosition(next.x, next.y + elevation, next.z, speed);
            return advanced;
        }
    }
}
