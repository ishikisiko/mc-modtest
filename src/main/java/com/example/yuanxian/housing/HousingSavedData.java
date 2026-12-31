package com.example.yuanxian.housing;

import com.example.yuanxian.talisman.TravelPoint;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 入岛进度、来处和已付款施工单按玩家保存。兽潮定居城和闪回符各用自己的存档。 */
public final class HousingSavedData extends SavedData {
    static final class Build {
        final String house;
        final int turn, offsetX, offsetZ;
        int cursor;
        String status = "building", error = "";

        Build(String house, int turn, int x, int z) {
            this.house = house;
            this.turn = turn;
            this.offsetX = x;
            this.offsetZ = z;
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("house", house);
            tag.putInt("turn", turn);
            tag.putInt("offset_x", offsetX);
            tag.putInt("offset_z", offsetZ);
            tag.putInt("cursor", cursor);
            tag.putString("status", status);
            tag.putString("error", error);
            return tag;
        }

        static Build read(CompoundTag tag) {
            var info = HousingTemplates.info(tag.getString("house"));
            var build = new Build(info.id(), tag.getInt("turn"), tag.getInt("offset_x"), tag.getInt("offset_z"));
            build.cursor = tag.getInt("cursor");
            build.status = tag.getString("status");
            build.error = tag.getString("error");
            if (!Set.of("building", "built", "blocked").contains(build.status)
                    || !info.role().equals("player") || build.cursor < 0
                    || !IslandPlan.get().fits(info, build.turn, build.offsetX, build.offsetZ)
                    || build.cursor > HousingTemplates.get(build.house).units().size())
                throw new IllegalArgumentException("洞天住宅施工档案无效");
            return build;
        }
    }

    static final class Island {
        final int index;
        int terrainCursor;
        boolean waystonePlaced;
        TravelPoint outside;
        Build build;
        final Set<Long> edits = new HashSet<>();

        Island(int index) { this.index = index; }
        BlockPos origin() { return IslandPlan.get().origin(index); }
        boolean ready() { return terrainCursor == IslandPlan.get().runs().size(); }
    }

    final Map<UUID, Island> islands = new LinkedHashMap<>();
    // 队列本身就是开关状态。重启、上下线和服主调整名额都不会打乱申请顺序。
    private final Set<UUID> runningRequests = new LinkedHashSet<>();
    private int nextIndex;

    public static HousingSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(HousingSavedData::new, HousingSavedData::load), "yuanxian_housing");
    }

    Island reserve(UUID owner) {
        return islands.computeIfAbsent(owner, ignored -> {
            setDirty();
            return new Island(nextIndex++);
        });
    }

    boolean requested(UUID owner) { return runningRequests.contains(owner); }

    void setRunning(UUID owner, boolean enabled) {
        if (enabled && (!islands.containsKey(owner) || !islands.get(owner).ready()))
            throw new IllegalArgumentException("浮岛建成后才能申请离岛运转");
        if (enabled ? runningRequests.add(owner) : runningRequests.remove(owner)) setDirty();
    }

    Set<UUID> selected(int limit) {
        var selected = new LinkedHashSet<UUID>();
        for (var owner : runningRequests) {
            if (selected.size() == limit) break;
            selected.add(owner);
        }
        return selected;
    }

    // 其他玩家可能已经把桥或建筑延伸到了尚未使用的岛位。只跳过尚未动工的空位。
    void skipOccupied(UUID owner) {
        if (islands.get(owner).terrainCursor != 0) throw new IllegalStateException("不能迁移已动工的洞天");
        islands.remove(owner);
        setDirty();
    }

    static HousingSavedData load(CompoundTag root, HolderLookup.Provider registries) {
        if (root.getInt("format") != 2) throw new IllegalArgumentException("洞天档案格式错误");
        var data = new HousingSavedData();
        data.nextIndex = root.getInt("next_index");
        var indices = new HashSet<Integer>();
        var list = root.getList("islands", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var row = list.getCompound(i);
            var owner = row.getUUID("owner");
            var island = new Island(row.getInt("index"));
            island.terrainCursor = row.getInt("terrain_cursor");
            if (island.index < 0 || island.index >= data.nextIndex || !indices.add(island.index)
                    || island.terrainCursor < 0 || island.terrainCursor > IslandPlan.get().runs().size()
                    || data.islands.put(owner, island) != null)
                throw new IllegalArgumentException("重复或越界的洞天档案");
            if (row.contains("outside")) {
                island.outside = TravelPoint.CODEC.parse(NbtOps.INSTANCE, row.get("outside")).getOrThrow();
                if (island.outside.dimension().equals(DongtianTravel.LEVEL.location()))
                    throw new IllegalArgumentException("洞天回程点不能指向洞天");
            }
            if (row.contains("build")) island.build = Build.read(row.getCompound("build"));
            island.waystonePlaced = row.getBoolean("waystone_placed");
            for (long pos : row.getLongArray("edits")) island.edits.add(pos);
            if (!island.ready() && (island.build != null || island.outside != null || island.waystonePlaced))
                throw new IllegalArgumentException("未建成的浮岛已有住宅、石碑或回程点");
        }
        for (var entry : root.getList("running_islands", Tag.TAG_INT_ARRAY)) {
            var owner = NbtUtils.loadUUID(entry);
            var island = data.islands.get(owner);
            if (island == null || !island.ready() || !data.runningRequests.add(owner))
                throw new IllegalArgumentException("离岛运转队列中有重复或未建成的浮岛");
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        root.putInt("format", 2);
        root.putInt("next_index", nextIndex);
        var list = new ListTag();
        islands.forEach((owner, island) -> {
            var row = new CompoundTag();
            row.putUUID("owner", owner);
            row.putInt("index", island.index);
            row.putInt("terrain_cursor", island.terrainCursor);
            if (island.outside != null)
                row.put("outside", TravelPoint.CODEC.encodeStart(NbtOps.INSTANCE, island.outside).getOrThrow());
            if (island.build != null) row.put("build", island.build.save());
            if (island.waystonePlaced) row.putBoolean("waystone_placed", true);
            row.putLongArray("edits", island.edits.stream().mapToLong(Long::longValue).sorted().toArray());
            list.add(row);
        });
        root.put("islands", list);
        var requests = new ListTag();
        runningRequests.forEach(owner -> requests.add(NbtUtils.createUUID(owner)));
        root.put("running_islands", requests);
        return root;
    }
}
