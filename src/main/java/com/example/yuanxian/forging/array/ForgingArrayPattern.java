package com.example.yuanxian.forging.array;

import com.example.yuanxian.forging.array.ForgingArrayRules.Cell;
import com.example.yuanxian.forging.array.ForgingArrayRules.Role;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.golem.GolemSocket;
import com.example.yuanxian.machine.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Reads only loaded blocks. The first incomplete ring leaves every valid inner tier usable. */
public final class ForgingArrayPattern {
    public record Check(Tier tier, int mismatchIndex, int mismatchCount) {
        public boolean formed() { return tier != Tier.NONE; }
    }
    public record Part(Role role, Direction facing, boolean socket, boolean chamber) {
        public Part(Role role, Direction facing) { this(role, facing, false, false); }
        public Part(Role role, Direction facing, boolean socket) { this(role, facing, socket, false); }
    }

    public interface View {
        boolean loaded(BlockPos pos);
        Part part(BlockPos pos);
    }

    @FunctionalInterface
    public interface OwnerCheck {
        boolean test(BlockPos origin, Direction facing, Tier minimum);
    }

    private record Offset(BlockPos local, Direction facing, Tier minimum) { }
    private static final Part AIR = new Part(Role.AIR, Direction.NORTH);
    private static final Map<Role, Part> FIXED_PARTS = fixedParts();

    private ForgingArrayPattern() { }

    private static Map<Role, Part> fixedParts() {
        var parts = new EnumMap<Role, Part>(Role.class);
        for (var role : Role.values()) parts.put(role, new Part(role, Direction.NORTH));
        return parts;
    }

    private static View view(Level level) {
        return view(level, Map.of());
    }

    private static View view(Level level, Map<BlockPos, BlockState> proposed) {
        return new View() {
            @Override public boolean loaded(BlockPos pos) { return level.hasChunkAt(pos); }
            @Override public Part part(BlockPos pos) {
                var state = proposed.get(pos);
                if (state == null) state = level.getBlockState(pos);
                if (state.getBlock() instanceof ChamberBlock)
                    return new Part(Role.FOUNDATION, state.getValue(ChamberBlock.FACING), false, true);
                if (state.getBlock() instanceof GolemSocket)
                    return new Part(Role.FOUNDATION, state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), true);
                if (state.isAir()) return AIR;
                if (!(state.getBlock() instanceof ForgingArrayBlock block)) return null;
                return block.role() == Role.CONTROLLER
                        ? new Part(Role.CONTROLLER, state.getValue(ForgingArrayBlock.FACING))
                        : FIXED_PARTS.get(block.role());
            }
        };
    }

    private static class Candidates {
        static final Map<Role, List<Offset>> BY_ROLE = build();

        private static Map<Role, List<Offset>> build() {
            var result = new EnumMap<Role, List<Offset>>(Role.class);
            for (var role : Role.values()) result.put(role, new ArrayList<>());
            for (var tier : Tier.FORMED) {
                for (var entry : ForgingArrayRules.get().layout(tier).additions()) {
                    var cell = entry.cell();
                    if (cell.role() == Role.AIR) continue;
                    for (var facing : Direction.Plane.HORIZONTAL) {
                        result.get(cell.role()).add(new Offset(worldPos(BlockPos.ZERO, facing, cell), facing, tier));
                    }
                }
            }
            result.replaceAll((role, offsets) -> List.copyOf(offsets));
            return Map.copyOf(result);
        }
    }

    public static BlockPos worldPos(BlockPos origin, Direction facing, Cell cell) {
        return origin.relative(facing.getClockWise(), cell.x()).above(cell.y())
                .relative(facing.getOpposite(), cell.z());
    }

    private static ChamberHost.Seat chamberSeat(BlockPos pos, Direction facing, Cell cell, int radius) {
        if (cell.y() != -1 || cell.role() != Role.FOUNDATION) return null;
        Direction side = cell.x() == radius ? facing.getClockWise()
                : cell.x() == -radius ? facing.getCounterClockWise() : null;
        int depth = cell.z() - ForgingArrayRules.CENTER_Z;
        Direction line = depth == radius ? facing.getOpposite() : depth == -radius ? facing : null;
        return side == null && line == null ? null : side == null ? new ChamberHost.Seat(pos, line)
                : new ChamberHost.Seat(pos, side, line);
    }

    public static List<ChamberHost.Seat> chamberSeats(BlockPos origin, Direction facing, Tier tier) {
        if (tier == Tier.NONE) return List.of();
        var layout = ForgingArrayRules.get().layout(tier);
        var seats = new ArrayList<ChamberHost.Seat>(8 * layout.radius());
        for (var cell : layout.cells()) {
            if (cell.y() != -1) break;
            var seat = chamberSeat(worldPos(origin, facing, cell), facing, cell, layout.radius());
            if (seat != null) seats.add(seat);
        }
        return List.copyOf(seats);
    }

    private static boolean matches(View level, BlockPos origin, Direction facing, Cell cell, int radius) {
        var pos = worldPos(origin, facing, cell);
        if (!level.loaded(pos)) return false;
        var state = level.part(pos);
        if (state != null && state.chamber()) {
            var seat = chamberSeat(pos, facing, cell, radius);
            return seat != null && seat.faces(state.facing());
        }
        return state != null && state.role() == cell.role()
                && (!state.socket() || GolemSocket.cell(cell.x(), cell.y(), cell.z()) && state.facing() == facing)
                && (cell.role() != Role.CONTROLLER || state.facing() == facing);
    }

    public static Check check(Level level, BlockPos origin, Direction facing) {
        return check(view(level), origin, facing);
    }

    public static Check check(View level, BlockPos origin, Direction facing) {
        Tier built = Tier.NONE;
        int first = -1;
        int missing = 0;
        for (var tier : Tier.FORMED) {
            var layout = ForgingArrayRules.get().layout(tier);
            for (var entry : layout.additions()) {
                if (!matches(level, origin, facing, entry.cell(), layout.radius())) {
                    if (first < 0) first = entry.index();
                    missing++;
                }
            }
            if (missing == 0 && built != Tier.NONE) {
                first = interiorChamber(level, origin, facing, layout);
                if (first >= 0) missing = 1;
            }
            if (missing != 0) break;
            built = tier;
        }
        if (built != Tier.NONE) {
            Tier owned = exclusiveTier(level, origin, facing, built);
            if (owned != built) return new Check(owned, -1, 1);
        }
        return new Check(built, first, missing);
    }

    private static Tier rawTier(View level, BlockPos origin, Direction facing, Tier cap) {
        Tier built = Tier.NONE;
        for (var tier : Tier.FORMED) {
            if (!cap.atLeast(tier)) break;
            var layout = ForgingArrayRules.get().layout(tier);
            for (var entry : layout.additions()) {
                if (!matches(level, origin, facing, entry.cell(), layout.radius())) return built;
            }
            if (built != Tier.NONE && interiorChamber(level, origin, facing, layout) >= 0) return built;
            built = tier;
        }
        return built;
    }

    private static int interiorChamber(View level, BlockPos origin, Direction facing, ForgingArrayRules.Layout layout) {
        for (int i = 0; i < layout.cells().size(); i++) {
            var cell = layout.cells().get(i);
            if (cell.y() != -1) break;
            var pos = worldPos(origin, facing, cell);
            var part = level.loaded(pos) ? level.part(pos) : null;
            if (part != null && part.chamber() && chamberSeat(pos, facing, cell, layout.radius()) == null) return i;
        }
        return -1;
    }

    private static BlockPos center(BlockPos root, Direction facing) {
        return root.relative(facing.getOpposite(), ForgingArrayRules.CENTER_Z);
    }

    private static Tier lesser(Tier a, Tier b) { return a.atLeast(b) ? b : a; }

    private static boolean overlaps(BlockPos a, Tier aTier, BlockPos b, Tier bTier) {
        var rules = ForgingArrayRules.get();
        int sum = rules.layout(aTier).radius() + rules.layout(bTier).radius();
        return Math.abs(a.getX() - b.getX()) <= sum && Math.abs(a.getZ() - b.getZ()) <= sum;
    }

    private static Tier exclusiveTier(View level, BlockPos origin, Direction facing, Tier built) {
        var rules = ForgingArrayRules.get();
        var ownCenter = center(origin, facing);
        int reach = rules.layout(built).radius() * 2 + ForgingArrayRules.CENTER_Z;
        Tier owned = built;
        // Every footprint has a solid floor enclosed by its checked volume. Two complete
        // arrays sharing a part must lie at the same height, or the higher floor breaks the lower blueprint.
        for (var pos : BlockPos.betweenClosed(ownCenter.offset(-reach, 0, -reach), ownCenter.offset(reach, 0, reach))) {
            if (pos.equals(origin) || !level.loaded(pos)) continue;
            var neighbor = level.part(pos);
            if (neighbor == null || neighbor.role() != Role.CONTROLLER) continue;
            var otherCenter = center(pos, neighbor.facing());
            if (!overlaps(ownCenter, owned, otherCenter, owned)) continue;
            var other = rawTier(level, pos, neighbor.facing(), owned);
            if (other == Tier.NONE) continue;
            // A conflicting expanded ring never takes a neighbor's otherwise valid base.
            while (overlaps(ownCenter, owned, otherCenter, lesser(owned, other))) {
                owned = owned.lower();
                if (owned == Tier.NONE) return owned;
            }
        }
        return owned;
    }

    public static Tier projectedTier(Level level, BlockPos origin, Direction facing, Map<BlockPos, BlockState> proposed) {
        return check(view(level, proposed), origin, facing).tier();
    }

    public static boolean hasPresentationOwner(BlockPos part, Role role, OwnerCheck syncedController) {
        for (var offset : Candidates.BY_ROLE.get(role)) {
            if (syncedController.test(part.subtract(offset.local()), offset.facing(), offset.minimum())) return true;
        }
        return false;
    }

    public static ForgingArrayBlockEntity controller(Level level, BlockPos port) {
        if (!level.hasChunkAt(port)) return null;
        if (!(level.getBlockState(port).getBlock() instanceof ForgingArrayBlock block)) return null;
        return findOwner(level, port, block.role(), true);
    }

    static ForgingArrayBlockEntity findOwner(BlockGetter level, BlockPos part, Role role, boolean validate) {
        ForgingArrayBlockEntity found = null;
        for (var offset : Candidates.BY_ROLE.get(role)) {
            var origin = part.subtract(offset.local());
            if (level instanceof Level world && !world.hasChunkAt(origin)) continue;
            if (!(level.getBlockEntity(origin) instanceof ForgingArrayBlockEntity root) || root.isRemoved()
                    || root.getBlockState().getValue(ForgingArrayBlock.FACING) != offset.facing()) continue;
            var tier = validate ? root.freshCheck().tier() : root.tier();
            if (!tier.atLeast(offset.minimum())) continue;
            if (!validate) return root;
            if (found != null && found != root) return null;
            found = root;
        }
        return found;
    }
}
