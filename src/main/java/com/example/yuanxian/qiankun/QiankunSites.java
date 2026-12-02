package com.example.yuanxian.qiankun;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-owned claims survive unloaded chunks and stop adjacent arrays borrowing the same blocks. */
public final class QiankunSites extends SavedData {
    private static final Factory<QiankunSites> FACTORY = new Factory<>(QiankunSites::new, QiankunSites::load);
    private final Map<BlockPos, Site> sites = new HashMap<>();

    public static QiankunSites get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "yuanxian_qiankun");
    }

    public long shape(QiankunCoreEntity core) {
        var site = sites.get(core.getBlockPos());
        return site != null && site.id.equals(core.identity()) ? site.shape : QiankunShape.CORE;
    }

    public void commit(QiankunCoreEntity core, QiankunLayout layout, long shape) {
        if (!QiankunShape.valid(shape) || (shape & shape(core)) != shape(core))
            throw new IllegalArgumentException("无效的乾坤阵扩建布局");
        if (shape != QiankunShape.CORE) {
            sites.put(layout.root(), new Site(core.identity(), layout, shape));
            setDirty();
        }
    }

    public Set<BlockPos> overlaps(QiankunLayout layout, Collection<Cell> candidates) {
        var positions = new HashSet<BlockPos>();
        for (var cell : candidates) positions.add(cell.pos());
        var conflicts = new HashSet<BlockPos>();
        for (var site : sites.values()) {
            var pos = site.layout.root();
            if (pos.equals(layout.root()) || !near(layout.root(), pos)) continue;
            for (var cell : site.layout.cells(site.shape))
                if (positions.contains(cell.pos())) conflicts.add(cell.pos());
        }
        return conflicts;
    }

    void forget(ServerLevel level, BlockPos pos, UUID id) {
        var site = sites.get(pos);
        if (site == null || !site.id.equals(id)) return;
        sites.remove(pos);
        setDirty();
        for (var cell : site.layout.cells(site.shape)) {
            if (cell.pos().equals(pos) || !level.hasChunkAt(cell.pos())) continue;
            var state = level.getBlockState(cell.pos());
            if (state.hasProperty(QiankunPartBlock.FORM) && cell.matches(state))
                level.setBlock(cell.pos(), state.setValue(QiankunPartBlock.FORM, 0), Block.UPDATE_CLIENTS);
        }
    }

    void damage(ServerLevel level, BlockPos part) {
        for (var site : sites.values()) {
            var pos = site.layout.root();
            if (!near(pos, part) || !level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.hasProperty(QiankunCoreBlock.FORMED) || !state.getValue(QiankunCoreBlock.FORMED)) continue;
            if (site.layout.cells(site.shape).stream().anyMatch(cell -> cell.pos().equals(part)))
                level.setBlock(pos, state.setValue(QiankunCoreBlock.FORMED, false), Block.UPDATE_CLIENTS);
        }
    }

    private static boolean near(BlockPos a, BlockPos b) {
        return Math.abs(a.getY() - b.getY()) < QiankunLayout.HEIGHT
                && Math.abs(a.getX() - b.getX()) <= 2 * QiankunLayout.REACH
                && Math.abs(a.getZ() - b.getZ()) <= 2 * QiankunLayout.REACH;
    }

    private static QiankunSites load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new QiankunSites();
        var list = tag.getList("sites", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var value = list.getCompound(i);
            long shape = value.getLong("shape");
            if (!value.hasUUID("id") || !QiankunShape.valid(shape) || shape == QiankunShape.CORE) continue;
            var root = BlockPos.of(value.getLong("root"));
            var layout = new QiankunLayout(root, Direction.from2DDataValue(value.getByte("front")));
            result.sites.put(root, new Site(value.getUUID("id"), layout, shape));
        }
        return result;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var site : sites.values()) {
            var value = new CompoundTag();
            value.putUUID("id", site.id);
            value.putLong("root", site.layout.root().asLong());
            value.putByte("front", (byte)site.layout.front().get2DDataValue());
            value.putLong("shape", site.shape);
            list.add(value);
        }
        tag.put("sites", list);
        return tag;
    }

    private record Site(UUID id, QiankunLayout layout, long shape) { }
}
