package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlock;
import com.example.yuanxian.alchemy.array.AlchemyArrayContent;
import com.example.yuanxian.alchemy.array.AlchemyArrayPattern;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import com.example.yuanxian.forging.array.ForgingArrayBlock;
import com.example.yuanxian.forging.array.ForgingArrayContent;
import com.example.yuanxian.forging.array.ForgingArrayPattern;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.talisman.array.TalismanArrayBlock;
import com.example.yuanxian.talisman.array.TalismanArrayContent;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayPattern;
import com.example.yuanxian.machine.ChamberBlock;
import com.example.yuanxian.machine.ChamberEntity;
import com.example.yuanxian.machine.ChamberHost;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;
import java.util.Map;

public record ArrayBlueprint(Family family, BlockPos root, Direction front) {
    public static final int MAX_TIER = 3;

    public enum Family {
        ALCHEMY, FORGING, TALISMAN;

        public static Family fromController(BlockState state) {
            if (state.getBlock() instanceof AlchemyArrayBlock block && block.role() == AlchemyArrayRules.Role.CONTROLLER)
                return ALCHEMY;
            if (state.getBlock() instanceof ForgingArrayBlock block && block.role() == ForgingArrayRules.Role.CONTROLLER)
                return FORGING;
            if (state.getBlock() instanceof TalismanArrayBlock block && block.role() == TalismanArrayLayout.Part.CORE)
                return TALISMAN;
            return null;
        }
    }

    public enum Mark {
        INSTALLED, OPEN, BLOCKED, UNAVAILABLE;

        private static final Mark[] VALUES = values();

        static Mark decode(int bits) { return VALUES[bits]; }
    }

    public record Cell(BlockPos pos, BlockState state, boolean oriented, Direction optionalSocket,
                       Direction materialFace, boolean alchemyCover, ChamberHost.Seat chamberSeat) {
        public Cell(BlockPos pos, BlockState state, boolean oriented) { this(pos, state, oriented, null, null, false, null); }
        public Cell(BlockPos pos, BlockState state, boolean oriented, Direction optionalSocket) {
            this(pos, state, oriented, optionalSocket, null, false, null);
        }
        public boolean air() { return state.isAir(); }
        public Item item() { return state.getBlock().asItem(); }

        public boolean matches(BlockState actual) {
            if (air()) return actual.isAir();
            if (actual.getBlock() instanceof ChamberBlock)
                return chamberSeat != null && chamberSeat.faces(actual.getValue(ChamberBlock.FACING));
            if (alchemyCover && actual.is(AlchemyArrayContent.PARTS.get(AlchemyArrayRules.Role.CASING).get())) return true;
            if (TalismanArrayPattern.matchesPort(actual, materialFace)) return true;
            if (optionalSocket != null && com.example.yuanxian.golem.GolemSocket.matches(actual, optionalSocket)) return true;
            return actual.is(state.getBlock()) && (!oriented
                    || actual.getValue(BlockStateProperties.HORIZONTAL_FACING)
                    == state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
    }

    public List<Cell> cells(int tier) {
        var sockets = new java.util.HashMap<BlockPos, ChamberHost.Seat>();
        switch (family) {
            case ALCHEMY -> AlchemyArrayPattern.chamberSeats(root, front, AlchemyArrayRules.Tier.values()[tier])
                    .forEach(seat -> sockets.put(seat.pos(), seat));
            case FORGING -> ForgingArrayPattern.chamberSeats(root, front, ForgingArrayRules.Tier.byIndex(tier))
                    .forEach(seat -> sockets.put(seat.pos(), seat));
            case TALISMAN -> TalismanArrayLayout.form(tier).sockets().forEach(cell -> {
                var pos = TalismanArrayLayout.world(root, front, cell.local());
                sockets.put(pos, new ChamberHost.Seat(pos, cell.outward(front)));
            });
        }
        return switch (family) {
            case ALCHEMY -> AlchemyArrayRules.get().cells(AlchemyArrayRules.Tier.values()[tier]).stream().map(cell -> {
                var pos = AlchemyArrayPattern.worldPos(root, front, cell);
                var role = cell.role();
                if (role == AlchemyArrayRules.Role.AIR) return new Cell(pos, Blocks.AIR.defaultBlockState(), false);
                var block = AlchemyArrayContent.PARTS.get(role).get();
                return new Cell(pos, block.defaultBlockState().setValue(AlchemyArrayBlock.FACING,
                        AlchemyArrayPattern.outward(front, cell)), cell.oriented(),
                        com.example.yuanxian.golem.GolemSocket.cell(cell.x(), cell.y(), cell.z()) ? front : null,
                        null, cell.modular(), sockets.get(pos));
            }).toList();
            case FORGING -> ForgingArrayRules.get().layout(ForgingArrayRules.Tier.byIndex(tier)).cells().stream().map(cell -> {
                var pos = ForgingArrayPattern.worldPos(root, front, cell);
                var role = cell.role();
                if (role == ForgingArrayRules.Role.AIR) return new Cell(pos, Blocks.AIR.defaultBlockState(), false);
                var block = ForgingArrayContent.PARTS.get(role).get();
                return new Cell(pos, block.defaultBlockState().setValue(ForgingArrayBlock.FACING, front),
                        role == ForgingArrayRules.Role.CONTROLLER,
                        com.example.yuanxian.golem.GolemSocket.cell(cell.x(), cell.y(), cell.z()) ? front : null,
                        null, false, sockets.get(pos));
            }).toList();
            case TALISMAN -> TalismanArrayLayout.form(tier).cells().stream().map(cell -> {
                var pos = TalismanArrayLayout.world(root, front, cell.local());
                var state = TalismanArrayContent.part(cell.part()).defaultBlockState();
                boolean oriented = cell.part() == TalismanArrayLayout.Part.CORE;
                return new Cell(pos, oriented ? state.setValue(TalismanArrayBlock.FACING, front) : state,
                        oriented, null, cell.outward(front), false, sockets.get(pos));
            }).toList();
        };
    }

    public BlockPos center(int tier) {
        if (family == Family.TALISMAN)
            return TalismanArrayLayout.world(root, front, BlockPos.ZERO);
        return root.relative(front.getOpposite(), family == Family.ALCHEMY ? radius(tier) : ForgingArrayRules.CENTER_Z);
    }

    public int radius(int tier) {
        if (family == Family.TALISMAN) return TalismanArrayLayout.form(tier).width() / 2;
        return family == Family.ALCHEMY ? AlchemyArrayRules.get().radius(AlchemyArrayRules.Tier.values()[tier]) : ForgingArrayRules.get().layout(ForgingArrayRules.Tier.byIndex(tier)).radius();
    }

    public int depth(int tier) {
        return family == Family.TALISMAN ? TalismanArrayLayout.form(tier).depth() : radius(tier) * 2 + 1;
    }

    public Component tierName(int tier) {
        if (tier == 0) return Component.translatable("screen.yuanxian.array_terminal.unformed");
        if (family == Family.TALISMAN)
            return Component.literal(switch (tier) {
                case 1 -> "拓符阵";
                case 2 -> "拓符阵·并行";
                default -> "拓符阵·分流";
            });
        if (family == Family.FORGING) return ForgingArrayRules.Tier.byIndex(tier).label();
        return Component.translatable("screen.yuanxian.array_terminal.alchemy." + tier);
    }

    int formed(Level level) {
        return switch (family) {
            case TALISMAN -> TalismanArrayPattern.inspect(level, root, front, Map.of());
            case ALCHEMY -> AlchemyArrayPattern.inspect(level, root, front).tier().ordinal();
            case FORGING -> ForgingArrayPattern.check(level, root, front).tier().ordinal();
        };
    }

    int projected(Level level, Map<BlockPos, BlockState> additions) {
        return switch (family) {
            case TALISMAN -> TalismanArrayPattern.inspect(level, root, front, additions);
            case ALCHEMY -> AlchemyArrayPattern.projectedTier(level, root, front, additions).ordinal();
            case FORGING -> ForgingArrayPattern.projectedTier(level, root, front, additions).ordinal();
        };
    }

    boolean usedByAnotherArray(Level level, Cell cell, Map<BlockPos, Integer> neighbors) {
        if (level.getBlockEntity(cell.pos()) instanceof ChamberEntity chamber) {
            var owner = chamber.owner();
            return owner instanceof net.minecraft.world.level.block.entity.BlockEntity entity
                    && !root.equals(entity.getBlockPos());
        }
        // Call only on a matching, pre-existing part. Reuse the same ownership candidates as rendering.
        return switch (family) {
            case TALISMAN -> TalismanArrayPattern.occupiedByOther(level, root, cell.pos(),
                    ((TalismanArrayBlock) level.getBlockState(cell.pos()).getBlock()).role());
            case ALCHEMY -> level.getBlockState(cell.pos()).getBlock() instanceof AlchemyArrayBlock part
                    && AlchemyArrayPattern.hasPresentationOwner(cell.pos(), part.role(),
                            (pos, direction, tier) -> ownedTier(level, pos, direction, neighbors) == tier.ordinal());
            case FORGING -> ForgingArrayPattern.hasPresentationOwner(cell.pos(),
                    ((ForgingArrayBlock) cell.state().getBlock()).role(),
                    (pos, direction, minimum) -> ownedTier(level, pos, direction, neighbors) >= minimum.ordinal());
        };
    }

    private int ownedTier(Level level, BlockPos pos, Direction direction, Map<BlockPos, Integer> neighbors) {
        if (pos.equals(root) || !level.hasChunkAt(pos)) return 0;
        var state = level.getBlockState(pos);
        if (Family.fromController(state) != family || state.getValue(BlockStateProperties.HORIZONTAL_FACING) != direction)
            return 0;
        return neighbors.computeIfAbsent(pos, other -> new ArrayBlueprint(family, other, direction).formed(level));
    }
}
