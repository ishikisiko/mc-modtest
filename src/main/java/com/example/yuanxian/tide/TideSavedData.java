package com.example.yuanxian.tide;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class TideSavedData extends SavedData {
    private static final Gson JSON = new Gson();

    record Enemy(UUID id, String species, int wave, boolean leader, boolean foreign) {}

    static final class Battle {
        UUID id = UUID.randomUUID();
        UUID trialOwner;
        String city;
        long year, warningEnds;
        long gate;
        String outward;
        boolean trial, started;
        int wave = 1;
        int nextWaveDelay;
        int wall, wallMax;
        int leaderTime, exitTime;
        boolean departing;
        int blockedTicks;
        transient TideAssault assault;
        final List<Enemy> enemies = new ArrayList<>();
        final Map<UUID, Integer> results = new LinkedHashMap<>();
        final List<Integer> candidates = new ArrayList<>();
        final Map<Integer, Boolean> guards = new LinkedHashMap<>();
        final List<Integer> finishedGuards = new ArrayList<>();
        final List<UUID> participants = new ArrayList<>();
    }

    long lastYear = -1;
    Battle battle;
    final Map<UUID, String> settlements = new LinkedHashMap<>();
    final Map<String, TideReports.Result> reports = new LinkedHashMap<>();
    final List<CompoundTag> damage = new ArrayList<>();

    static TideSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(TideSavedData::new, TideSavedData::load), "yuanxian_beast_tide");
    }

    private static TideSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TideSavedData data = new TideSavedData();
        if (tag.contains("year")) data.lastYear = tag.getLong("year");
        if (tag.contains("battle")) data.battle = JSON.fromJson(tag.getString("battle"), Battle.class);
        var reports = tag.getCompound("reports");
        for (String city : reports.getAllKeys()) {
            data.reports.put(city, JSON.fromJson(reports.getString(city), TideReports.Result.class));
        }
        CompoundTag homes = tag.getCompound("settlements");
        for (String key : homes.getAllKeys()) data.settlements.put(UUID.fromString(key), homes.getString(key));
        for (Tag snapshot : tag.getList("damage", Tag.TAG_COMPOUND)) data.damage.add((CompoundTag) snapshot);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("year", lastYear);
        if (battle != null) tag.putString("battle", JSON.toJson(battle));
        var records = new CompoundTag();
        reports.forEach((city, result) -> records.putString(city, JSON.toJson(result)));
        tag.put("reports", records);
        CompoundTag homes = new CompoundTag();
        settlements.forEach((uuid, city) -> homes.putString(uuid.toString(), city));
        tag.put("settlements", homes);
        ListTag snapshots = new ListTag();
        snapshots.addAll(damage);
        tag.put("damage", snapshots);
        return tag;
    }
}
