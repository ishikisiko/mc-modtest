package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.regiongen.BayTerracesGuard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;

/** Stage vanilla roots, trunk and canopy before any of them can hit a generation reservation. */
public final class WorldPlanTreePlacement {
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();

    private WorldPlanTreePlacement() {}

    public static boolean grow(WorldGenRegion world, BooleanSupplier placeCore) {
        if (!(world.getLevel().getChunkSource().getGenerator() instanceof PlannedChunkGenerator)
                && !BayTerracesGuard.hasReservations(world)) {
            return placeCore.getAsBoolean();
        }
        var previous = ACTIVE.get();
        if (previous != null && previous.world() == world) return placeCore.getAsBoolean();
        var writes = new Batch();
        ACTIVE.set(new Scope(world, writes));
        try {
            if (!placeCore.getAsBoolean()) return false;
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
        return writes.replay(world::ensureCanWrite,
                write -> world.setBlock(write.pos(), write.state(), write.flags(), write.recursion()));
    }

    public static boolean stage(WorldGenRegion world, BlockPos pos, BlockState state, int flags, int recursion) {
        var scope = ACTIVE.get();
        if (scope == null || scope.world() != world) return false;
        scope.writes().add(pos, state, flags, recursion);
        return true;
    }

    public static BlockState stagedState(WorldGenRegion world, BlockPos pos) {
        var scope = ACTIVE.get();
        return scope == null || scope.world() != world ? null : scope.writes().stateAt(pos);
    }

    private record Scope(WorldGenRegion world, Batch writes) {}
    record Write(BlockPos pos, BlockState state, int flags, int recursion) {}

    static final class Batch {
        private final List<Write> writes = new ArrayList<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();

        void add(BlockPos pos, BlockState state, int flags, int recursion) {
            BlockPos at = pos.immutable();
            writes.add(new Write(at, state, flags, recursion));
            states.put(at, state);
        }

        BlockState stateAt(BlockPos pos) { return states.get(pos); }

        boolean replay(Predicate<BlockPos> allowed, Consumer<Write> write) {
            for (var pos : states.keySet()) if (!allowed.test(pos)) return false;
            writes.forEach(write);
            return true;
        }
    }
}
