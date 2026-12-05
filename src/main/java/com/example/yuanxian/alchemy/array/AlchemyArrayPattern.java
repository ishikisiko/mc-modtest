package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Cell;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.golem.GolemSocket;
import com.example.yuanxian.machine.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Formation uses loaded blocks and exclusively owns the parts of its selected tier. */
public final class AlchemyArrayPattern {
    private static final Check SHARED_PART = new Check(false, -1, 1, 0);

    public record Check(boolean formed, int mismatchIndex, int mismatchCount, int fittedBays) {
        public Check(boolean formed, int mismatchIndex, int mismatchCount) { this(formed, mismatchIndex, mismatchCount, 0); }
    }
    public record Assembly(Tier tier, Check bronze, Check returnFlame, Check condensing) {
        public Check check(Tier target) {
            return switch (target) {
                case NONE, BRONZE -> bronze;
                case RETURN_FLAME -> returnFlame;
                case CONDENSING -> condensing;
            };
        }
        public int fittedBays() { return tier == Tier.NONE ? 0 : check(tier).fittedBays(); }
    }
    public record Part(Role role, Direction facing, boolean socket, boolean chamber) {
        public Part(Role role, Direction facing) { this(role, facing, false, false); }
        public Part(Role role, Direction facing, boolean socket) { this(role, facing, socket, false); }
    }
    public record Port(AlchemyArrayBlockEntity controller, Cell cell, Tier tier) { }
    public interface View {
        boolean loaded(BlockPos pos);
        Part part(BlockPos pos);
        Iterable<BlockPos> controllers(BlockPos min, BlockPos max);
    }
    @FunctionalInterface
    public interface PresentationOwner { boolean test(BlockPos origin, Direction facing, Tier tier); }

    private record PartOffset(BlockPos offset, Direction facing, Tier tier, Cell cell) { }

    private static final class Offsets {
        static final Map<Role, List<PartOffset>> BY_ROLE = build();
        static final int REACH = AlchemyArrayRules.get().radius(Tier.CONDENSING) * 4;
        static final int HEIGHT = AlchemyArrayRules.get().height(Tier.CONDENSING) + 1;

        private static Map<Role, List<PartOffset>> build() {
            var result = new EnumMap<Role, List<PartOffset>>(Role.class);
            for (Tier tier : AlchemyArrayRules.FORMATIONS) for (var cell : AlchemyArrayRules.get().cells(tier)) {
                if (cell.role() == Role.AIR) continue;
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    var offset = new PartOffset(worldPos(BlockPos.ZERO, facing, cell), facing, tier, cell);
                    result.computeIfAbsent(cell.role(), ignored -> new ArrayList<>()).add(offset);
                    if (cell.modular()) result.computeIfAbsent(Role.CASING, ignored -> new ArrayList<>()).add(offset);
                }
            }
            result.replaceAll((role, offsets) -> List.copyOf(offsets));
            return Map.copyOf(result);
        }
    }

    private AlchemyArrayPattern() { }

    private static View view(Level level, Map<BlockPos, BlockState> proposed) {
        return new View() {
            public boolean loaded(BlockPos pos) { return level.hasChunkAt(pos); }

            public Part part(BlockPos pos) {
                var state = proposed.get(pos);
                if (state == null) state = level.getBlockState(pos);
                if (state.getBlock() instanceof ChamberBlock)
                    return new Part(Role.CASING, state.getValue(ChamberBlock.FACING), false, true);
                if (state.getBlock() instanceof GolemSocket)
                    return new Part(Role.CASING, state.getValue(AlchemyArrayBlock.FACING), true);
                if (state.isAir()) return new Part(Role.AIR, Direction.NORTH);
                return state.getBlock() instanceof AlchemyArrayBlock b
                        ? new Part(b.role(), state.getValue(AlchemyArrayBlock.FACING)) : null;
            }

            public Iterable<BlockPos> controllers(BlockPos min, BlockPos max) {
                var result = new ArrayList<BlockPos>();
                for (int x = SectionPos.blockToSectionCoord(min.getX()); x <= SectionPos.blockToSectionCoord(max.getX()); x++) {
                    for (int z = SectionPos.blockToSectionCoord(min.getZ()); z <= SectionPos.blockToSectionCoord(max.getZ()); z++) {
                        if (!(level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk))
                            continue;
                        chunk.getBlockEntities().forEach((pos, entity) -> {
                            if (entity instanceof AlchemyArrayBlockEntity
                                    && pos.getX() >= min.getX() && pos.getX() <= max.getX()
                                    && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                                    && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ()) result.add(pos);
                        });
                    }
                }
                return result;
            }
        };
    }

    public static BlockPos worldPos(BlockPos origin, Direction facing, Cell cell) {
        return origin.relative(facing.getClockWise(), cell.x()).above(cell.y())
                .relative(facing.getOpposite(), cell.z());
    }

    public static Direction outward(Direction facing, Cell cell) {
        return switch (cell.face()) {
            case FRONT -> facing;
            case BACK -> facing.getOpposite();
            case LEFT -> facing.getClockWise();
            case RIGHT -> facing.getCounterClockWise();
        };
    }

    private static final class SeatGeometry {
        static final Map<Tier, Map<BlockPos, List<Direction>>> BY_TIER = build();

        private static Map<Tier, Map<BlockPos, List<Direction>>> build() {
            var result = new EnumMap<Tier, Map<BlockPos, List<Direction>>>(Tier.class);
            for (Tier tier : AlchemyArrayRules.FORMATIONS) {
                var floor = new LinkedHashMap<BlockPos, Cell>();
                for (var cell : AlchemyArrayRules.get().cells(tier)) {
                    if (cell.y() == 0 && cell.role() != Role.AIR) floor.put(new BlockPos(cell.x(), 0, cell.z()), cell);
                }
                var exposed = new LinkedHashMap<BlockPos, List<Direction>>();
                floor.forEach((pos, cell) -> {
                    if (cell.role() == Role.CONTROLLER) return;
                    var faces = new ArrayList<Direction>(2);
                    for (Direction dir : Direction.Plane.HORIZONTAL)
                        if (!floor.containsKey(pos.relative(dir))) faces.add(dir);
                    if (!faces.isEmpty()) exposed.put(pos, List.copyOf(faces));
                });
                result.put(tier, Collections.unmodifiableMap(exposed));
            }
            return result;
        }
    }

    private static Direction rotateSeat(Direction front, Direction local) {
        return switch (local) {
            case NORTH -> front;
            case SOUTH -> front.getOpposite();
            case EAST -> front.getClockWise();
            case WEST -> front.getCounterClockWise();
            default -> throw new IllegalArgumentException("Vertical chamber face");
        };
    }

    public static List<ChamberHost.Seat> chamberSeats(BlockPos origin, Direction facing, Tier tier) {
        var geometry = SeatGeometry.BY_TIER.get(tier);
        if (geometry == null) return List.of();
        var seats = new ArrayList<ChamberHost.Seat>(geometry.size());
        geometry.forEach((pos, faces) -> seats.add(new ChamberHost.Seat(
                origin.relative(facing.getClockWise(), pos.getX()).relative(facing.getOpposite(), pos.getZ()),
                rotateSeat(facing, faces.getFirst()), faces.size() == 2 ? rotateSeat(facing, faces.getLast()) : null)));
        return List.copyOf(seats);
    }

    public static Check raw(View view, BlockPos origin, Direction facing) {
        return raw(view, origin, facing, Tier.BRONZE);
    }

    private static Check raw(View view, BlockPos origin, Direction facing, Tier tier) {
        int first = -1, count = 0, fitted = 0;
        var cells = AlchemyArrayRules.get().cells(tier);
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var pos = worldPos(origin, facing, cell);
            Part state = view.loaded(pos) ? view.part(pos) : null;
            if (state != null && state.chamber()) {
                var sides = SeatGeometry.BY_TIER.get(tier).get(new BlockPos(cell.x(), cell.y(), cell.z()));
                Direction door = state.facing();
                if (sides != null && sides.stream().anyMatch(dir -> rotateSeat(facing, dir) == door)) continue;
                state = null;
            }
            if (state != null && cell.modular() && state.role() == Role.CASING && !state.socket()) continue;
            boolean valid = state != null && state.role() == cell.role()
                    && (!state.socket() || GolemSocket.cell(cell.x(), cell.y(), cell.z()) && state.facing() == facing)
                    && (!cell.oriented() || state.facing() == outward(facing, cell));
            if (!valid) {
                if (first < 0) first = i;
                count++;
            } else if (cell.modular()) {
                fitted |= 1 << cell.bay();
            }
        }
        return new Check(count == 0, first, count, fitted);
    }

    public static Check check(Level level, BlockPos origin, Direction facing) {
        return check(view(level, Map.of()), origin, facing);
    }

    public static Check check(View view, BlockPos origin, Direction facing) {
        var assembly = inspect(view, origin, facing);
        return assembly.check(assembly.tier());
    }

    public static Assembly inspect(Level level, BlockPos origin, Direction facing) {
        return inspect(view(level, Map.of()), origin, facing);
    }

    public static Assembly inspect(View view, BlockPos origin, Direction facing) {
        Check[] checks = new Check[Tier.values().length];
        Tier formed = Tier.NONE;
        for (Tier tier : AlchemyArrayRules.FORMATIONS) {
            var check = raw(view, origin, facing, tier);
            if (check.formed() && shared(view, origin, facing, tier)) check = SHARED_PART;
            if (check.formed()) formed = tier;
            checks[tier.ordinal()] = check;
        }
        return new Assembly(formed, checks[1], checks[2], checks[3]);
    }

    private static boolean shared(View view, BlockPos origin, Direction facing, Tier tier) {
        var rules = AlchemyArrayRules.get();
        var own = new HashSet<BlockPos>();
        for (var cell : rules.cells(tier)) {
            if (cell.role() != Role.AIR) own.add(worldPos(origin, facing, cell));
        }
        int reach = Offsets.REACH, height = Offsets.HEIGHT;
        for (var other : view.controllers(origin.offset(-reach, -height, -reach), origin.offset(reach, height, reach))) {
            if (other.equals(origin) || !view.loaded(other)) continue;
            var state = view.part(other);
            if (state == null || state.role() != Role.CONTROLLER) continue;
            Direction direction = state.facing();
            for (Tier alternate : AlchemyArrayRules.FORMATIONS) {
                boolean intersects = false;
                for (var cell : rules.cells(alternate)) {
                    if (cell.role() != Role.AIR && own.contains(worldPos(other, direction, cell))) {
                        intersects = true;
                        break;
                    }
                }
                if (intersects && raw(view, other, direction, alternate).formed()) return true;
            }
        }
        return false;
    }

    public static Tier projectedTier(Level level, BlockPos origin, Direction facing, Map<BlockPos, BlockState> proposed) {
        return inspect(view(level, proposed), origin, facing).tier();
    }

    public static boolean hasPresentationOwner(BlockPos part, Role role, PresentationOwner synced) {
        for (var offset : Offsets.BY_ROLE.getOrDefault(role, List.of())) {
            if (synced.test(part.subtract(offset.offset()), offset.facing(), offset.tier())) return true;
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
        Port found = null;
        for (var offset : Offsets.BY_ROLE.get(block.role())) {
            var cell = offset.cell();
            var facing = offset.facing();
            if (state.getValue(AlchemyArrayBlock.FACING) != outward(facing, cell)) continue;
            BlockPos origin = port.subtract(offset.offset());
            if (level.hasChunkAt(origin) && level.getBlockEntity(origin) instanceof AlchemyArrayBlockEntity array
                    && array.getBlockState().getValue(AlchemyArrayBlock.FACING) == facing
                    && inspect(level, origin, facing).tier() == offset.tier()) {
                if (found != null) return null;
                found = new Port(array, cell, offset.tier());
            }
        }
        return found;
    }

    public static void invalidatePorts(Level level, BlockPos origin, Direction facing) {
        for (Tier tier : AlchemyArrayRules.FORMATIONS) for (var cell : AlchemyArrayRules.get().cells(tier)) {
            if (!cell.role().port()) continue;
            BlockPos port = worldPos(origin, facing, cell);
            if (level.hasChunkAt(port)) level.invalidateCapabilities(port);
        }
    }
}
