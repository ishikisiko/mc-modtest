package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.wilderness.arena.ArenaLayout.Site;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 每处只有一场挑战。每位玩家最近获奖的修仙月同时标记其是否已首胜。 */
final class ArenaLedger extends SavedData {
    enum Phase { IDLE, INTRO, FIGHT, RESTORE }
    enum Reward { FIRST, MONTHLY, NONE }

    static final class Round {
        final String key;
        Phase phase = Phase.IDLE;
        UUID primary;
        UUID corpse;
        UUID dose;
        boolean declined;
        BlockPos lastPosition;
        long since, lastPresent;
        final Set<UUID> players = new LinkedHashSet<>();
        final Map<UUID,String> contributors = new HashMap<>();
        final Map<UUID,Long> victories = new HashMap<>();
        final BitSet placed = new BitSet();
        final Map<UUID,Long> hints = new HashMap<>();
        long missingSince = -1;
        int previousCue = -1;

        Round(String key) { this.key = key; }

        boolean owns(UUID actor) { return actor.equals(primary) || actor.equals(corpse); }
        boolean active() { return phase == Phase.FIGHT || phase == Phase.INTRO; }
        boolean restored() { return placed.isEmpty(); }

        Reward claim(UUID player, long month) {
            if (!players.contains(player) || !contributors.containsKey(player)) return Reward.NONE;
            Long last = victories.get(player);
            if (last != null && last >= month) return Reward.NONE;
            victories.put(player, month);
            return last == null ? Reward.FIRST : Reward.MONTHLY;
        }

        void save(CompoundTag tag) {
            tag.putString("Phase",phase.name());
            if (primary != null) tag.putUUID("Primary",primary);
            if (corpse != null) tag.putUUID("Corpse",corpse);
            if (dose != null) tag.putUUID("Dose",dose);
            tag.putBoolean("Declined",declined);
            if (lastPosition != null) tag.putLong("LastPosition",lastPosition.asLong());
            tag.putLong("Since",since);
            tag.putLong("LastPresent",lastPresent);
            tag.putLongArray("Placed",placed.toLongArray());
            saveMembers(tag,"Players",players);
            var weapons = new CompoundTag();
            contributors.forEach((id, family) -> weapons.putString(id.toString(), family));
            tag.put("Contributors", weapons);
            var months = new CompoundTag();
            victories.forEach((id, month) -> months.putLong(id.toString(), month));
            tag.put("Victories", months);
        }

        void load(CompoundTag tag) {
            phase = Phase.valueOf(tag.getString("Phase"));
            if (tag.hasUUID("Primary")) primary = tag.getUUID("Primary");
            if (tag.hasUUID("Corpse")) corpse = tag.getUUID("Corpse");
            if (tag.hasUUID("Dose")) dose = tag.getUUID("Dose");
            declined = tag.getBoolean("Declined");
            if (tag.contains("LastPosition")) lastPosition = BlockPos.of(tag.getLong("LastPosition"));
            since = tag.getLong("Since");
            lastPresent = tag.getLong("LastPresent");
            placed.or(BitSet.valueOf(tag.getLongArray("Placed")));
            readMembers(tag,"Players",players);
            var weapons = tag.getCompound("Contributors");
            for (String id : weapons.getAllKeys()) contributors.put(UUID.fromString(id), weapons.getString(id));
            var months = tag.getCompound("Victories");
            for (String id : months.getAllKeys()) victories.put(UUID.fromString(id), months.getLong(id));
        }

        private static void saveMembers(CompoundTag tag,String name,Set<UUID> ids) {
            var list = new ListTag();
            for (UUID id : ids) list.add(NbtUtils.createUUID(id));
            tag.put(name,list);
        }

        private static void readMembers(CompoundTag tag,String name,Set<UUID> ids) {
            for (Tag member : tag.getList(name,Tag.TAG_INT_ARRAY)) ids.add(NbtUtils.loadUUID(member));
        }
    }

    private final Map<String,Round> sites = new HashMap<>();

    static ArenaLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(ArenaLedger::new,ArenaLedger::load),"yuanxian_map_bosses");
    }

    Round round(Site site) { return sites.computeIfAbsent(site.id(),Round::new); }
    Round find(String id) { return sites.get(id); }

    private static ArenaLedger load(CompoundTag tag,HolderLookup.Provider lookup) {
        var ledger = new ArenaLedger();
        for (String id : tag.getAllKeys()) {
            var round = new Round(id);
            round.load(tag.getCompound(id));
            ledger.sites.put(id,round);
        }
        return ledger;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        sites.forEach((id,round) -> {
            var state = new CompoundTag();
            round.save(state);
            tag.put(id,state);
        });
        return tag;
    }
}
