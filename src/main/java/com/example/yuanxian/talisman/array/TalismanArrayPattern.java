package com.example.yuanxian.talisman.array;

import com.example.yuanxian.talisman.array.TalismanArrayLayout.Cell;
import com.example.yuanxian.machine.ChamberBlock;
import com.example.yuanxian.talisman.array.TalismanArrayLayout.Part;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TalismanArrayPattern {
    private TalismanArrayPattern() {}

    public static int inspect(Level level, BlockPos root, Direction front, Map<BlockPos, BlockState> projected) {
        for (int tier = TalismanArrayLayout.TIERS; tier > 0; tier--) {
            if (matches(level, root, front, tier, projected)) return tier;
        }
        return 0;
    }

    private static boolean matches(Level level, BlockPos root, Direction front, int tier, Map<BlockPos, BlockState> projected) {
        for (Cell cell : TalismanArrayLayout.form(tier).cells()) {
            BlockPos at = TalismanArrayLayout.world(root, front, cell.local());
            if (!level.hasChunkAt(at)) return false;
            BlockState state = projected.get(at);
            if (state == null) state = level.getBlockState(at);
            if (state.is(TalismanArrayContent.part(cell.part()))) {
                if (cell.part() == Part.CORE && state.getValue(TalismanArrayBlock.FACING) != front) return false;
            } else if (!matchesPort(state, cell.outward(front))) return false;
        }
        return true;
    }

    public static boolean matchesPort(BlockState state, Direction outward) {
        return outward != null && ((state.getBlock() instanceof ChamberBlock
                && state.getValue(ChamberBlock.FACING) == outward)
                || (state.is(TalismanArrayContent.part(Part.PORT))
                && state.getValue(TalismanArrayBlock.FACING) == outward));
    }

    private static boolean matchesCell(TalismanArrayEntity core, BlockPos pos, Part part, boolean fresh) {
        int tier = fresh ? core.currentTier() : core.tier();
        if (tier == 0 || core.isRemoved()) return false;
        var local = TalismanArrayLayout.local(core.getBlockPos(), core.front(), pos);
        var cell = TalismanArrayLayout.form(tier).indexed().get(local);
        if (cell == null) return false;
        if (part != Part.PORT) return cell.part() == part;
        return matchesPort(core.getLevel().getBlockState(pos), cell.outward(core.front()));
    }

    /** Only live loaded cores can own a physical port. Ambiguous ports cannot transfer. */
    public static TalismanArrayEntity lineOwner(Level level, BlockPos pos, Part part) {
        return visitNearby(level, pos, owner -> matchesCell(owner, pos, part, true));
    }

    static TalismanArrayEntity portOwner(Level level, BlockPos pos) {
        if (level.isClientSide() || !level.hasChunkAt(pos)) return null;
        var owners = new java.util.ArrayList<TalismanArrayEntity>(2);
        visitNearby(level, pos, core -> {
            if (matchesCell(core, pos, Part.PORT, true)) owners.add(core);
            return owners.size() > 1;
        });
        return owners.size() == 1 ? owners.getFirst() : null;
    }

    static void componentChanged(Level level, BlockPos pos) {
        if (level.isClientSide()) return;
        visitNearby(level, pos, core -> {
            core.invalidateStructure();
            return false;
        });
    }

    private static TalismanArrayEntity visitNearby(Level level, BlockPos pos, Predicate<TalismanArrayEntity> visitor) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            if (!(level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
            for (var entity : chunk.getBlockEntities().values()) {
                if (entity instanceof TalismanArrayEntity core
                        && Math.abs(core.getBlockPos().getY() - pos.getY()) <= 4
                        && Math.abs(core.getBlockPos().getX() - pos.getX()) <= 12
                        && Math.abs(core.getBlockPos().getZ() - pos.getZ()) <= 12
                        && visitor.test(core)) return core;
            }
        }
        return null;
    }

    public static boolean occupiedByOther(Level level, BlockPos root, BlockPos pos, Part part) {
        return TalismanArrayLayout.visitOwners(pos, part, (anchor, front, relative) ->
                !root.equals(anchor) && level.hasChunkAt(anchor)
                        && level.getBlockEntity(anchor) instanceof TalismanArrayEntity other
                        && other.front() == front && matchesCell(other, pos, part, true));
    }

    public static boolean presentationOwner(BlockGetter view, BlockPos pos, Part part) {
        return TalismanArrayLayout.visitOwners(pos, part, (anchor, front, relative) ->
                view.getBlockEntity(anchor) instanceof TalismanArrayEntity core
                        && core.front() == front && matchesCell(core, pos, part, false));
    }

    static VoxelShape shape(BlockGetter view, BlockPos pos, Part part) {
        if (part == Part.PORT || part == Part.CORE) return Shapes.block();
        if (view instanceof Level level) {
            var core = visitNearby(level, pos, candidate -> matchesCell(candidate, pos, part, false));
            if (core != null) {
                var relative = TalismanArrayLayout.local(core.getBlockPos(), core.front(), pos);
                return TalismanArrayLayout.form(core.tier()).indexed().get(relative).shapes().get(core.front());
            }
        }
        return Shapes.block();
    }
}
