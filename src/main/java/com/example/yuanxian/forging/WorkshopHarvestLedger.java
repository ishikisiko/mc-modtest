package com.example.yuanxian.forging;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Dimension-local provenance. No eviction: replacing a block or restarting cannot mint experience. */
public final class WorkshopHarvestLedger extends SavedData {
    private final LongOpenHashSet worked=new LongOpenHashSet();
    private final LongOpenHashSet placedLogs=new LongOpenHashSet();
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<java.util.UUID> placedWork
            = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    public WorkshopHarvestLedger(){}
    static WorkshopHarvestLedger load(CompoundTag tag,HolderLookup.Provider registries){
        var data=new WorkshopHarvestLedger();data.worked.addAll(new LongOpenHashSet(tag.getLongArray("worked")));
        data.placedLogs.addAll(new LongOpenHashSet(tag.getLongArray("placed_logs")));
        var work = tag.getList("placed_work", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < work.size(); i++) {
            var record = work.getCompound(i);
            if (record.hasUUID("owner")) data.placedWork.put(record.getLong("pos"), record.getUUID("owner"));
        }
        return data;
    }
    public static WorkshopHarvestLedger get(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(new Factory<>(WorkshopHarvestLedger::new,WorkshopHarvestLedger::load),"yuanxian_workshop_harvest");
    }
    public boolean claim(BlockPos pos){if(!worked.add(pos.asLong()))return false;setDirty();return true;}
    boolean playerPlacedLog(BlockPos pos){return placedLogs.contains(pos.asLong());}
    void markPlacedLog(BlockPos pos){if(placedLogs.add(pos.asLong()))setDirty();}
    void forgetPlacedLog(BlockPos pos){if(placedLogs.remove(pos.asLong()))setDirty();}
    boolean playerPlacedWork(BlockPos pos, java.util.UUID player) { return player.equals(placedWork.get(pos.asLong())); }
    void markPlacedWork(BlockPos pos, java.util.UUID player) {
        if (!player.equals(placedWork.put(pos.asLong(), player))) setDirty();
    }
    void forgetPlacedWork(BlockPos pos) { if (placedWork.remove(pos.asLong()) != null) setDirty(); }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        tag.putLongArray("worked",worked.toLongArray());
        tag.putLongArray("placed_logs",placedLogs.toLongArray());
        var work = new net.minecraft.nbt.ListTag();
        placedWork.long2ObjectEntrySet().stream().sorted(java.util.Comparator.comparingLong(e -> e.getLongKey())).forEach(entry -> {
            var value = new CompoundTag();
            value.putLong("pos", entry.getLongKey());
            value.putUUID("owner", entry.getValue());
            work.add(value);
        });
        tag.put("placed_work", work);
        return tag;
    }
}
