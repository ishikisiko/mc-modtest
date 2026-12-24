package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;

import java.util.List;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.SplittableRandom;

/** Each copy has its own placement, encounter ledger and shared chest layout. */
public final class DungeonLayout {
    public enum Approach { LAND, SHORE, WATER }

    public record RoomPlan(List<DungeonRules.Room> open, List<DungeonRules.Wing> closed) {}

    /** 一座古陵只抽一次。向外扩展时只从已有入口的支室中挑选，区块生成顺序不影响结果。 */
    static RoomPlan planRooms(DungeonRules.Form form, long seed, String siteId) {
        var expansion = form.expansion();
        if (expansion == null) return new RoomPlan(form.rooms(), List.of());
        var random = new SplittableRandom(WildernessRules.mix(seed ^ WildernessRules.mix(siteId.hashCode())
                ^ WildernessRules.mix(form.layout().hashCode())));
        int target = random.nextInt(expansion.minimum(), expansion.maximum() + 1);
        var closed = new ArrayList<>(expansion.wings());
        var opened = new HashSet<String>();
        while (form.rooms().size() - closed.size() < target) {
            var doors = closed.stream().filter(w -> w.parent().isEmpty() || opened.contains(w.parent())).toList();
            var chosen = doors.get(random.nextInt(doors.size()));
            opened.add(chosen.room());
            closed.remove(chosen);
        }
        var blocked = new HashSet<String>();
        for (var wing : closed) blocked.add(wing.room());
        var open = form.rooms().stream().filter(room -> !blocked.contains(room.id())).toList();
        return new RoomPlan(open, List.copyOf(closed));
    }

    public record Site(String id, String region, int group, DungeonRules.Form form, BlockPos origin,
                       Rotation rotation, int radius, int minimumY, Approach approach, List<String> objectives,
                       RoomPlan chambers) {
        public List<DungeonRules.Room> rooms() { return chambers.open(); }
        public String title() {
            String label = form.title() + (group == 1 ? "（甲）" : "（乙）");
            return form.lampGuard() == null ? label : label + " · " + form.layoutName();
        }
        public Map<Integer,String> sharedChests() { return form.sharedChests().get(group - 1); }
        public ResourceLocation sharedTable(BlockPos pos) {
            String role = sharedChests().get(form.number(local(pos)));
            return role == null ? null : ResourceLocation.fromNamespaceAndPath("yuanxian","chests/dungeons/" + region + "/" + role);
        }

        public BlockPos block(BlockPos local) { return origin.offset(local.rotate(rotation)); }
        public BlockPos local(BlockPos world) {
            Rotation inverse = switch (rotation) {
                case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
                case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
                default -> rotation;
            };
            return world.subtract(origin).rotate(inverse);
        }
        public BlockPos entrance() { return block(form.entry()); }
        public int maximumY() { return origin.getY() + form.size().get(1) - 1; }
        public boolean contains(int x, int y, int z) {
            return Math.abs(x-origin.getX()) <= radius && Math.abs(z-origin.getZ()) <= radius
                    && y >= minimumY && y <= maximumY();
        }
        public boolean intersects(int x0, int y0, int z0, int x1, int y1, int z1) {
            return origin.getX()-radius <= x1 && origin.getX()+radius >= x0
                    && origin.getZ()-radius <= z1 && origin.getZ()+radius >= z0
                    && minimumY <= y1 && maximumY() >= y0;
        }
        public boolean hasLamp(String room) { return form.lampGuard() != null && objectives.contains(room); }
    }

    private final DungeonRules rules;
    private final List<Site> sites;
    private final Long2ObjectOpenHashMap<Site> chunks = new Long2ObjectOpenHashMap<>();

    DungeonLayout(DungeonRules rules, List<Site> sites) {
        this.rules = rules;
        this.sites = List.copyOf(sites);
        for (Site site : sites) {
            int x = site.origin().getX(), z = site.origin().getZ(), r = site.radius();
            for (int cx = (x-r)>>4; cx <= (x+r)>>4; cx++)
                for (int cz = (z-r)>>4; cz <= (z+r)>>4; cz++)
                    if (chunks.put(ChunkPos.asLong(cx,cz),site) != null)
                        throw new IllegalArgumentException("古迹预留区冲突 " + site.id());
        }
    }

    public static DungeonLayout empty() { return new DungeonLayout(null,List.of()); }
    public DungeonRules rules() { return rules; }
    public List<Site> sites() { return sites; }
    public Site chunk(ChunkPos pos) { return chunks.get(pos.toLong()); }
    public Site at(BlockPos pos) {
        Site site = chunks.get(ChunkPos.asLong(pos));
        return site != null && site.contains(pos.getX(),pos.getY(),pos.getZ()) ? site : null;
    }
    public boolean reserved(BlockPos pos) { return at(pos) != null; }
    public boolean intersects(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (Site site : sites) if (site.intersects(x0,y0,z0,x1,y1,z1)) return true;
        return false;
    }

    static List<String> objectives(DungeonRules.Form form, long seed, String siteId) {
        if (form.lampGuard() == null) return form.objectives();
        var random = new SplittableRandom(WildernessRules.mix(seed ^ WildernessRules.mix(siteId.hashCode())));
        var rooms = form.objectives();
        int side = rooms.size() / 2;
        return List.of(rooms.get(random.nextInt(side)),rooms.get(side + random.nextInt(side)));
    }

    /** 乙陵不能复用甲陵的守灯房。先保留抽到的房间，必须换房时尽量保留原路线的长度。 */
    static List<String> pairedObjectives(List<String> first, DungeonRules.Form form, List<String> drawn) {
        var rooms = form.objectives();
        int side = rooms.size() / 2;
        int target = form.routes().get(rooms.indexOf(drawn.getFirst()) * side + rooms.indexOf(drawn.getLast()) - side);
        int bestChanges = Integer.MAX_VALUE;
        int bestDistance = Integer.MAX_VALUE;
        List<String> best = null;
        for (int w = 0; w < side; w++) {
            String west = rooms.get(w);
            if (first.contains(west)) continue;
            for (int e = 0; e < side; e++) {
                String east = rooms.get(side + e);
                if (first.contains(east)) continue;
                int changes = (west.equals(drawn.getFirst()) ? 0 : 1) + (east.equals(drawn.getLast()) ? 0 : 1);
                int distance = Math.abs(form.routes().get(w * side + e) - target);
                if (changes < bestChanges || changes == bestChanges && distance < bestDistance) {
                    best = List.of(west, east);
                    bestChanges = changes;
                    bestDistance = distance;
                }
            }
        }
        if (best == null) throw new IllegalStateException("古陵守灯房无法配对 " + form.layout());
        return best;
    }

    public JsonObject manifest(WorldPlan world, boolean enabled) {
        var result = new JsonObject();
        result.addProperty("seed",Long.toString(world.seed()));
        result.addProperty("plan_sha256",world.fingerprint());
        result.addProperty("core_radius",world.rules().coreRadius);
        result.addProperty("structures_enabled",enabled);
        var rows = new JsonArray();
        if (enabled) for (Site site : sites) {
            var row = new JsonObject();
            row.addProperty("id",site.id());
            row.addProperty("region",site.region());
            row.addProperty("region_name",world.rules().profile(site.region()).name());
            row.addProperty("structure",site.form().id());
            row.addProperty("layout",site.form().layout());
            row.addProperty("layout_name",site.form().layoutName());
            row.addProperty("room_count", site.rooms().size());
            if (site.form().expansion() != null) {
                row.addProperty("original_rooms", site.form().expansion().original());
                row.add("rooms", WorldPlanRules.JSON.toJsonTree(site.rooms().stream().map(DungeonRules.Room::id).toList()));
            }
            row.addProperty("group",site.group());
            row.addProperty("name",site.title());
            row.addProperty("shared_chests",site.sharedChests().size());
            row.addProperty("personal_chests",site.form().chests().size()-site.sharedChests().size());
            row.addProperty("rotation",site.rotation().name());
            row.addProperty("radius",site.radius());
            row.addProperty("approach",site.approach().name());
            row.add("entrance",coordinates(site.entrance()));
            row.add("origin",coordinates(site.origin()));
            row.add("objectives",WorldPlanRules.JSON.toJsonTree(site.objectives()));
            rows.add(row);
        }
        result.add("sites",rows);
        return result;
    }

    private static JsonArray coordinates(BlockPos point) {
        var xyz = new JsonArray();
        xyz.add(point.getX());
        xyz.add(point.getY());
        xyz.add(point.getZ());
        return xyz;
    }
}
