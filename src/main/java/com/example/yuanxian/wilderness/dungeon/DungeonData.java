package com.example.yuanxian.wilderness.dungeon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Only live encounters and earned qualifications are stored. Inventories stay in PersonalTreasureChest. */
final class DungeonData extends SavedData {
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private final Map<String,DungeonProgress> sites = new HashMap<>();
    final DungeonParties parties = new DungeonParties();
    final DungeonSkills skills = new DungeonSkills();

    static DungeonData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(DungeonData::new,(tag,registries) -> load(tag)),"yuanxian_dungeons");
    }

    DungeonProgress find(String id) { return sites.get(id); }
    DungeonProgress visit(String id) {
        return sites.computeIfAbsent(id,ignored -> new DungeonProgress());
    }

    static DungeonData load(CompoundTag tag) {
        var data = new DungeonData();
        var records = tag.getCompound("Sites");
        for (String key : records.getAllKeys()) {
            String raw = new String(records.getByteArray(key),StandardCharsets.UTF_8);
            var progress = JSON.fromJson(raw,DungeonProgress.class);
            if (progress == null) throw new IllegalArgumentException("古迹记录损坏 " + key);
            data.sites.put(key,progress);
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        // A busy server can exceed the NBT string size limit. Split by site, write UTF-8 bytes.
        var records = new CompoundTag();
        sites.forEach((id,progress) -> records.putByteArray(id,JSON.toJson(progress).getBytes(StandardCharsets.UTF_8)));
        tag.put("Sites",records);
        return tag;
    }
}
