package com.example.myvillage.wilderness.landmark;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;

/** Runtime receipts are keyed by the deterministic landmark identity. */
final class LandmarkSavedData extends SavedData {
    private final Map<String,Entry> entries=new LinkedHashMap<>();
    record Entry(long day,int exchanges,int beam,String note,long expires) {
        static final Entry EMPTY=new Entry(Long.MIN_VALUE,0,-1,"",0);
    }

    static LandmarkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
            new Factory<>(LandmarkSavedData::new,(tag,lookup)->load(tag)),"yuanxian_wilderness_landmarks");
    }
    private static LandmarkSavedData load(CompoundTag tag) {
        var result=new LandmarkSavedData();
        for(Tag element:tag.getList("sites",Tag.TAG_COMPOUND)) {
            CompoundTag row=(CompoundTag)element;
            result.entries.put(row.getString("id"),new Entry(row.getLong("day"),row.getInt("exchanges"),
                row.getInt("beam"),row.getString("note"),row.getLong("expires")));
        }
        return result;
    }
    Entry get(String id){return entries.getOrDefault(id,Entry.EMPTY);}
    void set(String id,Entry entry){entries.put(id,entry);setDirty();}

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registry){
        var list=new ListTag();
        entries.forEach((id,data)->{
            var row=new CompoundTag();
            row.putString("id",id);row.putLong("day",data.day());row.putInt("exchanges",data.exchanges());
            row.putInt("beam",data.beam());row.putString("note",data.note());row.putLong("expires",data.expires());
            list.add(row);
        });
        tag.put("sites",list);
        return tag;
    }
}
