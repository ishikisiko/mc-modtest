package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Cell;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import java.util.*;
import com.example.yuanxian.golem.GolemSocket;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Formation uses loaded blocks only. An expansion cannot claim another complete furnace's parts. */
public final class AlchemyArrayPattern {
    private static final Check COMPLETE = new Check(true, -1, 0);
    private static final Check SHARED_PART = new Check(false, -1, 1);
    public record Check(boolean formed, int mismatchIndex, int mismatchCount) { }
    public record Assembly(Tier tier, Check bronze, Check returnFlame, Check condensing) {
        /** For a requested tier, report the first layer that prevents it from forming. */
        public Check check(Tier target) {
            if (!bronze.formed() || target == Tier.BRONZE) return bronze;
            if (!returnFlame.formed() || target == Tier.RETURN_FLAME) return returnFlame;
            return condensing;
        }
    }
    public record Part(Role role, Direction facing, boolean socket) {
        public Part(Role role, Direction facing) { this(role, facing, false); }
    }
    public record Port(AlchemyArrayBlockEntity controller, Cell cell, Tier tier) { }
    public interface View { boolean loaded(BlockPos pos); Part part(BlockPos pos); }
    @FunctionalInterface
    public interface PresentationOwner { boolean test(BlockPos origin, Direction facing, Tier required); }

    private AlchemyArrayPattern() { }

    private static View view(Level level) {
        return view(level, Map.of());
    }

    private static View view(Level level, Map<BlockPos, BlockState> proposed) {
        return new View() {
            public boolean loaded(BlockPos pos) { return level.hasChunkAt(pos); }
            public Part part(BlockPos pos) {
                var state = proposed.get(pos);
                if (state == null) state = level.getBlockState(pos);
                if (state.getBlock() instanceof GolemSocket)
                    return new Part(Role.CASING, state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), true);
                if (state.isAir()) return new Part(Role.AIR, Direction.NORTH);
                return state.getBlock() instanceof AlchemyArrayBlock b
                        ? new Part(b.role(), state.getValue(AlchemyArrayBlock.FACING)) : null;
            }
        };
    }

    private static final class Candidates {
        static final Map<Direction, List<BlockPos>> BASE_OFFSETS = build(Tier.BRONZE);
        static final Map<Direction, List<BlockPos>> EXPANDED_OFFSETS = build(Tier.CONDENSING);

        private static Map<Direction, List<BlockPos>> build(Tier tier) {
            Map<Direction, List<BlockPos>> result = new EnumMap<>(Direction.class);
            var cells = AlchemyArrayRules.get().cells(tier);
            for (Direction own : Direction.Plane.HORIZONTAL) {
                Set<BlockPos> offsets = new HashSet<>();
                for (var a : cells) for (Direction other : Direction.Plane.HORIZONTAL) for (var b : cells)
                    if (a.role() != Role.AIR && a.role() == b.role())
                        offsets.add(worldPos(BlockPos.ZERO, own, a).subtract(worldPos(BlockPos.ZERO, other, b)));
                offsets.remove(BlockPos.ZERO);
                result.put(own, List.copyOf(offsets));
            }
            return Map.copyOf(result);
        }
    }

    public static BlockPos worldPos(BlockPos origin, Direction facing, Cell cell) {
        return origin.relative(facing.getClockWise(), cell.x()).above(cell.y())
                .relative(facing.getOpposite(), cell.z());
    }

    public static Direction outward(Direction facing, Role role) {
        return switch (role) {
            case INPUT -> facing.getCounterClockWise();
            case OUTPUT -> facing.getClockWise();
            case FUEL -> facing.getOpposite();
            default -> facing;
        };
    }

    public static Direction outward(Direction facing, Cell cell) {
        if (cell.role() != Role.RETORT && cell.role() != Role.SORTING_TRAY) return outward(facing, cell.role());
        return cell.x() > 0 ? facing.getClockWise() : facing.getCounterClockWise();
    }

    public static Check raw(View view, BlockPos origin, Direction facing) {
        return raw(view, origin, facing, Tier.BRONZE);
    }

    private static Check raw(View view, BlockPos origin, Direction facing, Tier tier) {
        int first = -1, count = 0;
        var rules = AlchemyArrayRules.get();
        var cells = rules.additions(tier);
        int offset = rules.cells(tier).size() - cells.size();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var pos = worldPos(origin, facing, cell);
            Part state = view.loaded(pos) ? view.part(pos) : null;
            boolean valid = state != null && state.role() == cell.role()
                    && (!state.socket() || GolemSocket.cell(cell.x(), cell.y(), cell.z()) && state.facing() == facing);
            if (valid && (cell.role().port() || cell.role() == Role.CONTROLLER))
                valid = state.facing() == outward(facing, cell);
            if (!valid) {
                if (first < 0) first = offset + i;
                count++;
            }
        }
        return count == 0 ? COMPLETE : new Check(false, first, count);
    }

    public static Check check(Level level, BlockPos origin, Direction facing) {
        return inspect(level, origin, facing).bronze();
    }

    public static Check check(View view, BlockPos origin, Direction facing) {
        return inspect(view, origin, facing).bronze();
    }

    public static Assembly inspect(Level level, BlockPos origin, Direction facing) {
        return inspect(view(level), origin, facing);
    }

    public static Assembly inspect(View view, BlockPos origin, Direction facing) {
        Check bronze = raw(view, origin, facing, Tier.BRONZE);
        if (!bronze.formed()) return new Assembly(Tier.NONE, bronze, bronze, bronze);
        Check flame = raw(view, origin, facing, Tier.RETURN_FLAME);
        Check dew = flame.formed() ? raw(view, origin, facing, Tier.CONDENSING) : flame;
        Tier built = !flame.formed() ? Tier.BRONZE : dew.formed() ? Tier.CONDENSING : Tier.RETURN_FLAME;

        var rules = AlchemyArrayRules.get();
        Map<BlockPos, Tier> occupied = null;
        var offsets = built == Tier.BRONZE ? Candidates.BASE_OFFSETS : Candidates.EXPANDED_OFFSETS;
        for (BlockPos offset : offsets.get(facing)) {
            BlockPos other = origin.offset(offset);
            Part state = view.loaded(other) ? view.part(other) : null;
            if (state == null || state.role() != Role.CONTROLLER) continue;
            Direction direction = state.facing();
            if (!raw(view, other, direction, Tier.BRONZE).formed()) continue;
            if (occupied == null) {
                occupied = new HashMap<>();
                for (var cell : rules.cells(built)) if (cell.role() != Role.AIR)
                    occupied.put(worldPos(origin, facing, cell), rules.tier(cell));
            }
            Tier otherTier = Tier.BRONZE;
            if (built.supports(Tier.RETURN_FLAME) && raw(view, other, direction, Tier.RETURN_FLAME).formed()) {
                otherTier = raw(view, other, direction, Tier.CONDENSING).formed() ? Tier.CONDENSING : Tier.RETURN_FLAME;
            }
            for (var cell : rules.cells(otherTier)) {
                var ownTier = occupied.get(worldPos(other, direction, cell));
                if (cell.role() == Role.AIR || ownTier == null) continue;
                if (ownTier == Tier.BRONZE) {
                    if (rules.tier(cell) == Tier.BRONZE)
                        return new Assembly(Tier.NONE, SHARED_PART, SHARED_PART, SHARED_PART);
                    continue; // A finished base is allowed to keep its own blocks.
                }
                if (ownTier == Tier.RETURN_FLAME) flame = SHARED_PART;
                if (ownTier == Tier.CONDENSING) dew = SHARED_PART;
            }
        }
        Tier formed = !flame.formed() ? Tier.BRONZE : dew.formed() ? Tier.CONDENSING : Tier.RETURN_FLAME;
        return new Assembly(formed, bronze, flame, dew);
    }

    public static Tier projectedTier(Level level, BlockPos origin, Direction facing, Map<BlockPos, BlockState> proposed) {
        return inspect(view(level, proposed), origin, facing).tier();
    }

    public static boolean hasPresentationOwner(BlockPos part, Role role, PresentationOwner synced) {
        if (role == Role.AIR) return false;
        var rules = AlchemyArrayRules.get();
        for (Direction facing : Direction.Plane.HORIZONTAL) for (var cell : rules.allCells()) {
            if (cell.role() != role) continue;
            BlockPos origin = part.subtract(worldPos(BlockPos.ZERO, facing, cell));
            if (synced.test(origin, facing, rules.tier(cell))) return true;
        }
        return false;
    }

    public static AlchemyArrayBlockEntity controller(Level level, BlockPos port) {
        Port bound = port(level, port);
        return bound == null ? null : bound.controller();
    }

    public static Port port(Level level, BlockPos port) {
        if (!level.hasChunkAt(port)) return null;
        var state = level.getBlockState(port);
        if (!(state.getBlock() instanceof AlchemyArrayBlock block) || !block.role().port()) return null;
        var rules = AlchemyArrayRules.get();
        Port found = null;
        for (Direction facing : Direction.Plane.HORIZONTAL) for (var cell : rules.allCells()) {
            if (cell.role() != block.role() || state.getValue(AlchemyArrayBlock.FACING) != outward(facing, cell)) continue;
            BlockPos origin = port.subtract(worldPos(BlockPos.ZERO, facing, cell));
            if (!level.hasChunkAt(origin)) continue;
            if (level.getBlockEntity(origin) instanceof AlchemyArrayBlockEntity array
                    && array.getBlockState().getValue(AlchemyArrayBlock.FACING) == facing) {
                Tier tier = inspect(level, origin, facing).tier();
                if (!tier.supports(rules.tier(cell))) continue;
                if (found != null) return null;
                found = new Port(array, cell, tier);
            }
        }
        return found;
    }

    public static void invalidatePorts(Level level, BlockPos origin, Direction facing) {
        for (var cell : AlchemyArrayRules.get().allCells()) if (cell.role().port()) {
            BlockPos port = worldPos(origin, facing, cell);
            if (level.hasChunkAt(port)) level.invalidateCapabilities(port);
        }
    }
}
