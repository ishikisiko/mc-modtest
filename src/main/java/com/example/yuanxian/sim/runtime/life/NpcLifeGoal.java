package com.example.yuanxian.sim.runtime.life;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.life.LifeEngine;
import com.example.yuanxian.sim.life.LifePlace;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.sim.life.LifeRules;
import com.example.yuanxian.sim.life.LifeSite;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import java.util.EnumSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Executes one ledger resident's movement. It never awards work, changes identity, creates an
 * entity, loads a chunk, or decides a new activity. Epoch and revision checks belong to WorldSim.
 */
public final class NpcLifeGoal extends Goal {
    /** Vanilla coordinate/block navigation allocates FOLLOW_RANGE + 8 before pathfinding. */
    private static final int VANILLA_PATH_PADDING = 8;

    private final NpcEntity npc;
    private final long epoch;
    private final NpcHouseholdStroll stroll;
    private final NpcPostPacing pacing;
    private final double nativeFollowRange;
    private long revision = Long.MIN_VALUE;
    private long failedRevision = Long.MIN_VALUE;
    private long movingTicks;
    private long stillTicks;
    private long untilRepath;
    private Vec3 lastProgress;
    private BlockPos routeEntry;
    private final Set<BlockPos> visitedEntries = new HashSet<>();
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(NpcLifeGoal.class);

    public NpcLifeGoal(NpcEntity npc, long epoch) {
        this.npc = npc;
        this.epoch = epoch;
        this.stroll = new NpcHouseholdStroll(npc);
        this.pacing = new NpcPostPacing(npc);
        this.nativeFollowRange = npc.getAttributeValue(Attributes.FOLLOW_RANGE);
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (npc.combatEngaged()) return false;
        if (!(npc.level() instanceof ServerLevel) || npc.isRemoved() || !npc.isAlive()
                || !WorldSimAvatars.isManagedLife(npc, epoch)) {
            return false;
        }
        return WorldSimRuntime.sim().flatMap(sim -> sim.life(npc.ledgerPersonId()))
                .filter(life -> life.embodied() && life.epoch() == epoch).isPresent();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        untilRepath = 0;
    }

    @Override
    public void stop() {
        npc.getNavigation().stop();
        stroll.reset();
        pacing.reset();
    }

    /**
     * Rechecks only a current job immediately before the ledger settles time. This also covers a
     * newly projected worker that has not received an entity tick yet; it never advances movement
     * timers or begins a path a second time.
     */
    public void validateWorkplaceBeforeSettlement() {
        if (!canUse()) return;
        boolean working = WorldSimRuntime.sim().flatMap(sim -> sim.life(npc.ledgerPersonId()))
                .filter(life -> "working".equals(life.phase())).isPresent();
        if (working) tick();
    }

    @Override
    public void tick() {
        if (npc.combatEngaged()) return;
        WorldSim sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null || !(npc.level() instanceof ServerLevel level)) {
            stop();
            return;
        }
        LifeResidentView life = sim.life(npc.ledgerPersonId()).orElse(null);
        if (life == null || !life.embodied() || life.epoch() != epoch
                || !WorldSimAvatars.isManagedLife(npc, epoch)) {
            stop();
            return;
        }
        if (revision != life.revision()) {
            revision = life.revision();
            movingTicks = 0;
            stillTicks = 0;
            untilRepath = 0;
            lastProgress = npc.position();
            routeEntry = null;
            visitedEntries.clear();
            stop();
        }
        if (sim.scheduler().paused() || life.pauseTicks() > 0 || npc.conversationPaused() || failedRevision == revision) {
            stop();
            untilRepath = 0;
            return;
        }

        var site = sim.lifeSite(life.siteId()).orElse(null);
        if ("waiting".equals(life.phase())) {
            var street = site == null ? null : site.place(life.workId()).orElse(null);
            if (street != null && LifeEngine.isStrolling(life) && sim.commerceDaytime()) {
                stroll.tick(level, new BlockPos(street.x(), street.y(), street.z()), sim.lifeRules());
            } else {
                stop();
            }
            untilRepath = 0;
            return;
        }
        LifePlace target = site == null ? null : site.place(life.targetId()).orElse(null);
        if (target == null || !site.dimension().equals(level.dimension().location().toString())) {
            fail(sim, level, life, "stale_target");
            return;
        }
        LifeRules rules = sim.lifeRules();
        var availability = NpcLifeSites.availability(level, target);
        if (sim.setLifePlaceAvailability(life.siteId(), target.id(), availability.id())) {
            dirty(level);
        }
        if ("unloaded".equals(availability.id())) {
            stop();
            untilRepath = 0;
            if ("working".equals(life.phase())) {
                // An embodied job cannot keep earning while its workplace cannot be checked.
                // Ordinary distance withdrawal preserves progress through releaseLife instead.
                fail(sim, level, life, "target_unloaded");
                return;
            }
            if (++movingTicks >= rules.pathTimeoutTicks()) {
                fail(sim, level, life, "target_unloaded");
            }
            return;
        }
        if (!"available".equals(availability.id())) {
            String cause = !target.block().isEmpty()
                    && level.getChunkSource().getChunkNow(Math.floorDiv(target.blockX(), 16),
                            Math.floorDiv(target.blockZ(), 16)) != null
                    && !target.block().equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(
                            new BlockPos(target.blockX(), target.blockY(), target.blockZ())).getBlock()).toString())
                    ? "facility_missing" : "target_blocked";
            fail(sim, level, life, cause);
            return;
        }

        if (NpcPostPacing.applies(life)
                && pacing.tick(level, new BlockPos(target.x(), target.y(), target.z()), rules.walkSpeed())) return;
        double distance = npc.distanceToSqr(target.x() + .5, target.y(), target.z() + .5);
        double arrival = rules.arrivalDistance();
        // The ledger checkpoints whole feet blocks. Enter that block before committing arrival,
        // so a later projection at its center cannot restart in an adjacent, out-of-range cell.
        if (distance <= arrival * arrival && npc.blockPosition().equals(new BlockPos(target.x(), target.y(), target.z()))) {
            stop();
            if ("moving".equals(life.phase())) {
                boolean changed = WorldSimAvatars.checkpointLifeAtSafeFeet(sim, npc, epoch);
                changed |= sim.arriveLife(life.personId(), epoch, revision);
                if (changed) dirty(level);
            }
            return;
        }
        if ("working".equals(life.phase())) {
            // Work never continues after a body is moved away from its actual workplace.
            fail(sim, level, life, "target_blocked");
            return;
        }
        if (!"moving".equals(life.phase())) {
            stop();
            return;
        }
        if (distance > rules.maxPathDistance() * rules.maxPathDistance()) {
            fail(sim, level, life, "too_far");
            return;
        }
        if (++movingTicks >= rules.pathTimeoutTicks()) {
            fail(sim, level, life, "path_timeout");
            return;
        }

        // Guard the whole actual vanilla navigation cache, not the configured maximum trip length.
        // A shrinking loaded area triggers a smaller local route instead of requiring far chunks.
        if (!loadedPathArea(level, npc.getAttributeValue(Attributes.FOLLOW_RANGE))) {
            stop();
            untilRepath = 0;
        }
        double progressDistance = Math.min(arrival, npc.getBbWidth());
        if (lastProgress == null || npc.position().distanceToSqr(lastProgress)
                >= progressDistance * progressDistance) {
            stillTicks = 0;
            lastProgress = npc.position();
        } else if (++stillTicks >= rules.stuckTicks()) {
            fail(sim, level, life, "stuck");
            return;
        }
        if (--untilRepath <= 0) {
            untilRepath = rules.pathRetryTicks();
            if (!fitPathRange(level, rules)) {
                stop();
                return;
            }
            // The four-argument overload uses block accuracy 1 and may finish at an adjacent
            // block. A LifePlace is a feet position: only a path to its own block can arrive.
            if (!moveAlongLoadedRoute(level, site, target, rules)) {
                // Failed path creation is not a successful arrival; bounded retries precede failure.
                if (stillTicks + rules.pathRetryTicks() >= rules.stuckTicks()) {
                    fail(sim, level, life, "path_unavailable");
                }
            }
        }
    }

    /**
     * A partial vanilla path minimizes straight-line distance, which can strand a resident at an
     * upstairs wall: reaching the stairs first means walking away from the final target. Try the
     * site's authored entry stations as reachable intermediate destinations. These are movement
     * waypoints only; only the original target's exact arrival check above may start paid work.
     * All searches use the same already-checked loaded cache and bounded node budget.
     */
    private boolean moveAlongLoadedRoute(ServerLevel level, LifeSite site, LifePlace target, LifeRules rules) {
        if (routeEntry != null && npc.blockPosition().equals(routeEntry)
                && npc.position().distanceToSqr(Vec3.atBottomCenterOf(routeEntry))
                    <= rules.arrivalDistance() * rules.arrivalDistance()) {
            visitedEntries.add(routeEntry);
            routeEntry = null;
        }
        BlockPos destination = new BlockPos(target.x(), target.y(), target.z());
        BlockPos requested = routeEntry == null ? destination : routeEntry;
        Path active = npc.getNavigation().getPath();
        if (active != null && !active.isDone() && active.canReach() && requested.equals(active.getTarget())
                && stillTicks < rules.pathRetryTicks()) {
            // Restarting a complete path every retry period loses its next-node index. At a stair
            // lip vanilla can choose a different start cell and repeatedly send the body back up.
            // Native navigation still reacts to changed blocks and detects a stopped route.
            return true;
        }
        if (routeEntry != null) {
            // Do not keep a cached partial path to an intermediate point after a door/route changes.
            npc.getNavigation().stop();
            Path entryPath = npc.getNavigation().createPath(routeEntry, 0);
            if (entryPath != null && entryPath.canReach())
                return npc.getNavigation().moveTo(entryPath, rules.walkSpeed());
            visitedEntries.add(routeEntry);
            routeEntry = null;
        }
        // A same-target unfinished path is cached by vanilla, including a dead-end partial path.
        npc.getNavigation().stop();
        Path direct = npc.getNavigation().createPath(destination, 0);
        if (direct != null && direct.canReach()) return npc.getNavigation().moveTo(direct, rules.walkSpeed());

        var entries = site.places().stream().filter(p -> p.kind().equals("entry"))
                .filter(p -> NpcLifeSites.availability(level, p) == NpcLifeSites.Availability.AVAILABLE)
                .map(p -> new BlockPos(p.x(), p.y(), p.z()))
                .filter(p -> !p.equals(destination) && !p.equals(npc.blockPosition()) && !visitedEntries.contains(p))
                .filter(p -> npc.position().distanceTo(Vec3.atBottomCenterOf(p)) <= rules.maxPathDistance())
                .sorted(Comparator.comparingDouble((BlockPos p) ->
                        npc.position().distanceTo(Vec3.atBottomCenterOf(p)) + Math.sqrt(p.distSqr(destination)))
                        .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ))
                .toList();
        for (BlockPos entry : entries) {
            Path path = npc.getNavigation().createPath(entry, 0);
            if (path != null && path.canReach()) {
                routeEntry = entry;
                return npc.getNavigation().moveTo(path, rules.walkSpeed());
            }
        }
        // A partial route is useful only if it has actual nodes beyond the present feet. Never
        // repeatedly steer at the same dead-end node while reporting that a path was accepted.
        return direct != null && direct.getNodeCount() > 1
                && !direct.getEndNode().asBlockPos().equals(npc.blockPosition())
                && npc.getNavigation().moveTo(direct, rules.walkSpeed());
    }

    private void fail(WorldSim sim, ServerLevel level, LifeResidentView life, String reason) {
        var path = npc.getNavigation().getPath();
        LOGGER.info("NPC_LIFE_PATH person={} reason={} at={} target={} entry={} reachable={} next={} end={}",
                life.personId(), reason, npc.position(), life.targetId(), routeEntry,
                path != null && path.canReach(), path == null || path.isDone() ? null : path.getNextNodePos(),
                path == null ? null : path.getEndNode());
        stop();
        if (failedRevision == life.revision()) return;
        failedRevision = life.revision();
        boolean changed = WorldSimAvatars.checkpointLifeAtSafeFeet(sim, npc, epoch);
        changed |= sim.failLife(life.personId(), epoch, life.revision(), reason);
        if (changed) dirty(level);
    }

    /**
     * Search the configured bounded range, reducing it until the cache is fully loaded.
     * A nearby point across a wall or on another floor can require a long route: straight-line
     * target distance must not shrink vanilla's total walked-distance / visited-node budgets.
     * Vanilla may return a partial path for a distant target; later searches continue it, while only
     * the distance check against the real LifePlace can commit arrival.
     */
    private boolean fitPathRange(ServerLevel level, LifeRules rules) {
        double minimum = Math.min(nativeFollowRange, rules.maxPathDistance());
        double wanted = rules.maxPathDistance();
        for (double range = wanted; ; range = Math.max(minimum, range - 16)) {
            if (loadedPathArea(level, range)) {
                var follow = npc.getAttribute(Attributes.FOLLOW_RANGE);
                if (follow != null) follow.setBaseValue(range);
                // PathFinder's initial node budget was fixed when navigation was constructed.
                // Scale that bounded budget with the loaded range used for this local search.
                npc.getNavigation().setMaxVisitedNodesMultiplier((float) Math.max(1.0,
                        range / Math.max(1.0, nativeFollowRange)));
                return true;
            }
            if (range <= minimum) return false;
        }
    }

    private boolean loadedPathArea(ServerLevel level, double followRange) {
        double reach = followRange + VANILLA_PATH_PADDING;
        return WorldSimAvatars.loadedArea(level, new AABB(npc.getX() - reach, npc.getY(), npc.getZ() - reach,
                npc.getX() + reach, npc.getY() + npc.getBbHeight(), npc.getZ() + reach));
    }

    private static void dirty(ServerLevel level) {
        WorldSimSavedData.get(level.getServer().overworld()).setDirty();
    }

    /** Bounded, read-only developer evidence; does not change a path, position or ledger activity. */
    public com.google.gson.JsonObject navigationSnapshot() {
        var out = new com.google.gson.JsonObject();
        out.addProperty("person", npc.ledgerPersonId());out.addProperty("epoch", epoch);
        out.addProperty("revision", revision);out.addProperty("moving_ticks", movingTicks);
        out.addProperty("still_ticks", stillTicks);out.addProperty("native_range", nativeFollowRange);
        out.addProperty("search_range", npc.getAttributeValue(Attributes.FOLLOW_RANGE));
        out.addProperty("position", npc.position().toString());out.addProperty("on_ground", npc.onGround());
        out.addProperty("horizontal_collision", npc.horizontalCollision);
        var path = npc.getNavigation().getPath();
        out.addProperty("route_entry", routeEntry == null ? "" : routeEntry.toShortString());
        if (path != null) {
            out.addProperty("can_reach", path.canReach());out.addProperty("next_index", path.getNextNodeIndex());
            out.addProperty("node_count", path.getNodeCount());out.addProperty("target", path.getTarget().toShortString());
            var nodes = new com.google.gson.JsonArray();
            for (int i = Math.max(0, path.getNextNodeIndex() - 1); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 12); i++) {
                var n = path.getNode(i);var point = new com.google.gson.JsonObject();
                point.addProperty("index", i);point.addProperty("x", n.x);point.addProperty("y", n.y);point.addProperty("z", n.z);
                nodes.add(point);
            }
            out.add("nodes", nodes);
        }
        return out;
    }
}
