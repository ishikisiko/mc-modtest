package com.example.yuanxian.sim.runtime.life;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.ManorContent;
import com.example.yuanxian.sim.life.LifeRules;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/** Picks short outdoor legs during the resident's allotted leisure time. */
final class NpcHouseholdStroll {
    private static final class StreetMaterials {
        static final Set<Block> PAVING = ManorCatalog.get().materials.stream()
                .filter(material -> material.role().equals("town_paving"))
                .<Block>map(material -> ManorContent.MATERIALS.get(material.id()).get())
                .collect(Collectors.toUnmodifiableSet());
    }

    private final NpcEntity npc;
    private Path leg;
    private BlockPos previousStart;
    private long legDeadline;
    private long nextLegAt;

    NpcHouseholdStroll(NpcEntity npc) {
        this.npc = npc;
    }

    void tick(ServerLevel level, BlockPos anchor, LifeRules lifeRules) {
        NpcLifeNavigation navigation = (NpcLifeNavigation) npc.getNavigation();
        var rules = lifeRules.householdStroll();
        long now = level.getGameTime();
        BlockPos feet = npc.blockPosition();
        if (leg != null) {
            Path active = navigation.getPath();
            if (active != null && !active.isDone() && now < legDeadline
                    && outdoor(level, feet, anchor, rules.radius())
                    && outdoor(level, active.getNextNodePos(), anchor, rules.radius())
                    && (active == leg || validPath(level, active, anchor, rules))) {
                leg = active;
                return;
            }
            navigation.stop();
            clearSearch(navigation);
            nextLegAt = now + pause(rules);
        }
        if (now < nextLegAt || !npc.onGround()) return;

        // Vanilla's bounded cache extends eight blocks past the requested search distance.
        int search = rules.maxLeg() * 2;
        if (!WorldSimAvatars.loadedArea(level, new AABB(feet).inflate(search + 8))
                || !outdoor(level, feet, anchor, rules.radius())
                || !outdoor(level, anchor, anchor, rules.radius())) {
            nextLegAt = now + pause(rules);
            return;
        }
        var paving = level.getBlockState(anchor.below()).getBlock();
        navigation.setStreetSearchRange(search);
        navigation.resetMaxVisitedNodesMultiplier();
        int reach = rules.maxLeg();
        for (int i = 0; i < rules.attempts(); i++) {
            int dx = npc.getRandom().nextIntBetweenInclusive(-reach, reach);
            int dz = npc.getRandom().nextIntBetweenInclusive(-reach, reach);
            int distance = dx * dx + dz * dz;
            if (distance < rules.minLeg() * rules.minLeg() || distance > reach * reach) continue;
            int x = feet.getX() + dx;
            int z = feet.getZ() + dz;
            BlockPos end = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if ((previousStart != null && end.distSqr(previousStart) < rules.minLeg() * rules.minLeg())
                    || !outdoor(level, end, anchor, rules.radius())) continue;
            var ground = level.getBlockState(end.below());
            if ((!ground.is(paving) && !StreetMaterials.PAVING.contains(ground.getBlock()))
                    || !ground.isFaceSturdy(level, end.below(), Direction.UP) || !NpcSpacing.free(npc, end)) continue;
            Path path = navigation.createPath(end, 0);
            if (validPath(level, path, anchor, rules) && navigation.moveTo(path, lifeRules.walkSpeed())) {
                leg = path;
                previousStart = feet;
                legDeadline = now + lifeRules.stuckTicks();
                return;
            }
        }
        navigation.stop();
        clearSearch(navigation);
        nextLegAt = now + pause(rules);
    }

    void reset() {
        if (leg != null) clearSearch((NpcLifeNavigation) npc.getNavigation());
        previousStart = null;
        nextLegAt = 0;
    }

    private void clearSearch(NpcLifeNavigation navigation) {
        leg = null;
        navigation.setStreetSearchRange(0);
    }

    private int pause(LifeRules.HouseholdStroll rules) {
        return npc.getRandom().nextIntBetweenInclusive(rules.minPauseTicks(), rules.maxPauseTicks());
    }

    private static boolean validPath(ServerLevel level, Path path, BlockPos anchor, LifeRules.HouseholdStroll rules) {
        if (path == null || !path.canReach() || path.getNodeCount() < 2
                || path.getNodeCount() > rules.maxLeg() * 2 + 1) return false;
        for (int i = 0; i < path.getNodeCount(); i++) {
            if (!outdoor(level, path.getNode(i).asBlockPos(), anchor, rules.radius())) return false;
        }
        return true;
    }

    private static boolean outdoor(ServerLevel level, BlockPos feet, BlockPos anchor, int radius) {
        return feet.distSqr(anchor) <= radius * radius && !level.isOutsideBuildHeight(feet.above())
                && level.getWorldBorder().isWithinBounds(feet) && level.isPositionEntityTicking(feet)
                && level.canSeeSky(feet) && level.getFluidState(feet.below()).isEmpty()
                && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty();
    }
}
