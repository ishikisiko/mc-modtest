package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.wilderness.arena.ArenaRules;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The preset stores the digest of both the authored encounters and their geometry. */
public final class DungeonRules {
    static final String ROOT = "/data/yuanxian/dungeon/";
    public record Placement(int setsPerRegion, int skirt, int buffer, int preferredDistance, int minimumDistance,
                            int samples, int grid, int maximumRelief, int preferredRelief,
                            int entranceRelief, int foundation) {}
    public record Pagoda(int period, List<Integer> cast, int dash, int dashPeriod, int dashWarning, double dashSpeed,
                         int returnDelay, int pause, double reach,
                         double arc, double width, double echoRadius) {}
    public record Tomb(int period, int warning, int charge, double chargeSpeed, double chargeReach,
                       int shiftTicks, double shiftDistance, double lineWidth,
                       int stun, double shockRadius, double guardRatio) {}
    public record Fort(List<Integer> calls, int guard, int period, int strikeDelay, int strikes,
                       int shiftTicks, double shiftDistance,
                       double reach, double arc, double guardRatio) {}
    public record Combat(int warning, int wavePause, int retreat, int spawnDistance, int roomLimit,
                         int siteLimit, int activeRooms, int partyLimit, int partyTimeout, int inviteTicks, double inviteRange,
                         int leash, int hintInterval, double attackFactor,
                         List<Double> healthByParty, double eliteHealth, double bossHealth,
                         int commonDropPercent, int eliteDropPercent, int skillWarning,
                         Pagoda pagoda, Tomb tomb, Fort fort) {}
    public enum Rank { REGULAR, ELITE, BOSS }
    public record Guard(String type, Rank rank) {
        public static Guard parse(String token) {
            Rank rank = switch (token.charAt(0)) {
                case '@' -> Rank.BOSS;
                case '+' -> Rank.ELITE;
                default -> Rank.REGULAR;
            };
            String type = rank == Rank.REGULAR ? token : token.substring(1);
            if (!type.matches("[a-z0-9_]+")) throw new IllegalArgumentException("无效的守卫类型 " + token);
            return new Guard(type, rank);
        }
    }
    public record Room(String id, String name, List<Integer> bounds, int band, List<List<Guard>> waves,
                       List<Integer> boxes, String activation, String reserve, String clue,
                       BlockPos marker, List<BlockPos> stands, int rune, List<Integer> relic) {
        public Room {
            boxes = boxes == null ? List.of() : List.copyOf(boxes);
            waves = waves.stream().map(List::copyOf).toList();
            bounds = List.copyOf(bounds);
            stands = List.copyOf(stands);
            relic = relic == null ? List.of() : List.copyOf(relic);
            if (bounds.size() != 6 || activation != null && (!Set.of("touch","throne").contains(activation) || relic.size() != 6)
                    || band < 0 || band > 2 || waves.isEmpty() || stands.isEmpty()
                    || waves.size() > 8 || stands.size() > 32 || !id.matches("[a-z0-9_]+"))
                throw new IllegalArgumentException("古迹战区无效 " + name);
        }
        public boolean contains(BlockPos p, int margin) {
            // Keep the chase on this floor even when the horizontal leash extends past a doorway.
            int vertical = Math.min(1,margin);
            return p.getX() >= bounds.get(0) - margin && p.getX() <= bounds.get(3) + margin
                    && p.getY() >= bounds.get(1) - vertical && p.getY() <= bounds.get(4) + vertical
                    && p.getZ() >= bounds.get(2) - margin && p.getZ() <= bounds.get(5) + margin;
        }
        public boolean boss() { return id.equals("boss"); }
        public boolean automatic(BlockPos p) {
            if (!contains(p, 0)) return false;
            if (activation == null) return true;
            return activation.equals("throne") && atRelic(p);
        }

        double relicDistanceSquared(BlockPos p) {
            double dx = p.getX() - (relic.get(0)+relic.get(3))*.5;
            double dz = p.getZ() - (relic.get(2)+relic.get(5))*.5;
            return dx*dx + dz*dz;
        }

        public boolean atRelic(BlockPos p) {
            return !relic.isEmpty() && p.getX() >= relic.get(0) && p.getX() <= relic.get(3)
                    && p.getY() >= relic.get(1) && p.getY() <= relic.get(4)
                    && p.getZ() >= relic.get(2) && p.getZ() <= relic.get(5);
        }
    }
    public record Chest(String name, String tier, BlockPos pos, int face) {}
    public record FlagCell(BlockPos pos, int raised, int lowered) {}
    /** 一间支室及其入口所占的局部空间。parent 为空时直接与大厅相通。 */
    public record Wing(String room, String parent, List<Integer> seal) {
        public Wing {
            seal = List.copyOf(seal);
            if (seal.size() != 6 || parent == null) throw new IllegalArgumentException("古陵支室缺少边界或上游入口");
            for (int i = 0; i < 3; i++) if (seal.get(i) > seal.get(i + 3))
                throw new IllegalArgumentException("古陵支室边界颠倒 " + room);
        }
    }
    public record Expansion(int original, int minimum, int maximum, List<Wing> wings) {
        public Expansion { wings = List.copyOf(wings); }

        void check(Form form) {
            var seen = new HashSet<String>();
            if (original < 1 || minimum < form.rooms().size() - wings.size()
                    || minimum > maximum || maximum > form.rooms().size())
                throw new IllegalArgumentException("古陵开室数量无效 " + form.layout());
            for (Wing wing : wings) {
                if (!wing.parent().isEmpty() && !seen.contains(wing.parent()) || !seen.add(wing.room()))
                    throw new IllegalArgumentException("古陵支室入口无效 " + wing.room());
                var room = form.room(wing.room());
                var area = wing.seal();
                if (!room.boxes().isEmpty() || room.boss() || form.objectives().contains(room.id())
                        || area.get(0) < form.origin().get(0) || area.get(2) < form.origin().get(1) || area.get(1) < 0
                        || area.get(3) >= form.origin().get(0) + form.size().get(0)
                        || area.get(5) >= form.origin().get(1) + form.size().get(2) || area.get(4) >= form.size().get(1))
                    throw new IllegalArgumentException("古陵支室越界或包含必经目标 " + room.id());
            }
        }
    }
    public record Form(String id, String layout, String layoutName, String title, String boss, int routeCount,
                       List<String> objectives, List<Integer> routes, List<String> secret,
                       List<Integer> red, List<Integer> study, List<Map<Integer,String>> sharedChests,
                       List<String> supplies, List<String> drops,
                       Guard lampGuard, Map<String,List<BlockPos>> signals, Map<String,List<FlagCell>> standards,
                       List<Room> rooms, BlockPos entry, List<Chest> chests,
                       List<Integer> size, List<Integer> origin, List<String> palette,
                       String columnsSha256, int blockCount, Expansion expansion) {
        public Form {
            objectives = List.copyOf(objectives);
            routes = List.copyOf(routes);
            secret = List.copyOf(secret);
            red = List.copyOf(red);
            study = List.copyOf(study);
            sharedChests = sharedChests.stream().map(Map::copyOf).toList();
            supplies = List.copyOf(supplies);
            drops = List.copyOf(drops);
            rooms = List.copyOf(rooms);
            signals = signals.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                    Map.Entry::getKey, entryPair -> List.copyOf(entryPair.getValue())));
            standards = standards.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                    Map.Entry::getKey, pair -> List.copyOf(pair.getValue())));
            chests = List.copyOf(chests);
            size = List.copyOf(size);
            origin = List.copyOf(origin);
            palette = List.copyOf(palette);
        }
        private String volumeKey() { return id + "/" + layout; }

        public Room room(String key) {
            return rooms.stream().filter(r -> r.id().equals(key)).findFirst().orElseThrow();
        }
        public Chest chest(int number) { return chests.get(number - 1); }
        public int number(BlockPos local) {
            for (int i = 0; i < chests.size(); i++) if (chests.get(i).pos().equals(local)) return i + 1;
            return 0;
        }
        public int radius() {
            return Math.max(Math.max(-origin.get(0), origin.get(0) + size.get(0) - 1),
                    Math.max(-origin.get(1), origin.get(1) + size.get(2) - 1));
        }
        private void check(Combat combat, int setsPerRegion) {
            if (!layout.matches("[a-z0-9_]+") || layoutName.isBlank())
                throw new IllegalArgumentException("古迹布局名称无效 " + id);
            if (lampGuard != null) {
                if (expansion == null) throw new IllegalArgumentException("古陵未配置深层墓室");
                expansion.check(this);
                int side = objectives.size()/2;
                if (side < 2 || objectives.size() != side*2 || new HashSet<>(objectives).size() != objectives.size()
                        || routes.size() != side*side || routes.stream().anyMatch(length -> length <= 0)
                        || !signals.keySet().containsAll(objectives))
                    throw new IllegalArgumentException("古陵守灯路线无效 " + layout);
            }
            if (size.size() != 3 || origin.size() != 2 || size.stream().anyMatch(n -> n < 1 || n > 192)
                    || palette.isEmpty() || !palette.getFirst().equals("minecraft:air") || palette.size() > 65535
                    || chests.size() != 17 || supplies.size() != 6 || drops.size() != 2
                    || !new HashSet<>(red).equals(Set.of(15,16,17)) || new HashSet<>(study).size() != 3
                    || sharedChests.size() != setsPerRegion
                    || study.stream().anyMatch(n -> n < 9 || n > 14))
                throw new IllegalArgumentException("古迹模板或箱位清单无效 " + id);
            for (var shared : sharedChests) {
                if (shared.keySet().stream().anyMatch(n -> n < 1 || n > 14 || study.contains(n))
                        || shared.values().stream().anyMatch(role -> !role.matches("[a-z0-9_]+")))
                    throw new IllegalArgumentException("古迹共享箱不能占用寻卷匣或赤匣 " + id);
            }
            if (!standards.keySet().equals(rooms.stream().filter(r -> r.reserve() != null)
                    .map(Room::id).collect(Collectors.toSet()))) throw new IllegalArgumentException("哨旗与援兵不匹配");
            for (var changes : standards.values()) {
                if (changes.isEmpty() || changes.stream().anyMatch(c -> c.raised() <= 0 || c.raised() >= palette.size()
                        || c.lowered() < 0 || c.lowered() >= palette.size() || c.raised() == c.lowered()))
                    throw new IllegalArgumentException("哨旗构件索引无效");
            }
            Set<String> keys = new HashSet<>();
            Set<Integer> jade = new HashSet<>();
            for (Room room : rooms) {
                if (!keys.add(room.id()) || !room.contains(room.marker().above(), 0)
                        || room.stands().stream().anyMatch(p -> !room.contains(p, 0))
                        || room.waves().stream().anyMatch(w -> w.isEmpty() || w.size() > combat.roomLimit()))
                    throw new IllegalArgumentException("守卫落点或名册无效 " + room.name());
                for (int n : room.boxes()) if (n > 8 && !jade.add(n))
                    throw new IllegalArgumentException("青玉匣重复分配 " + n);
            }
            if (routeCount < 1 || routeCount > objectives.size() || !keys.contains("boss") || !keys.containsAll(objectives) || !keys.containsAll(secret)
                    || !jade.equals(Set.of(9,10,11,12,13,14))
                    || rooms.stream().anyMatch(r -> r.reserve() != null && !keys.contains(r.reserve())))
                throw new IllegalArgumentException("古迹战果条件缺失 " + id);
        }
    }
    private record TombLayout(String layout, String layoutName, List<String> objectives, List<Integer> routes,
                              List<Room> rooms, Map<String,List<BlockPos>> signals, List<Chest> chests,
                              String columnsSha256, int blockCount, Expansion expansion) {
        Form apply(Form base) {
            return new Form(base.id(), layout, layoutName, base.title(), base.boss(), base.routeCount(), objectives,
                    routes, base.secret(), base.red(), base.study(), base.sharedChests(), base.supplies(), base.drops(),
                    base.lampGuard(), signals, base.standards(), rooms, base.entry(), chests, base.size(), base.origin(),
                    base.palette(), columnsSha256, blockCount, expansion);
        }
    }
    private record Catalog(int schema, Placement placement, Combat combat, List<Form> forms,
                           List<TombLayout> tombLayouts, String componentsSha256, String bossGroundsSha256) {}
    private static final class Holder { private static final DungeonRules BUNDLED = new DungeonRules(); }

    private final String hash;
    private final ArenaRules arenas;
    private final Placement placement;
    private final Combat combat;
    private final List<Form> forms;
    private final Map<String, DungeonVolume> volumes;
    private final List<Form> tombs;

    public static DungeonRules read(JsonObject reference) {
        DungeonRules rules = Holder.BUNDLED;
        if (!rules.hash.equals(reference.get("sha256").getAsString()))
            throw new IllegalArgumentException("古迹规则与世界预设摘要不符");
        return rules;
    }

    private DungeonRules() {
        String raw = text("sites.json", 4 << 20);
        hash = WorldPlanRules.sha256(raw);
        JsonDeserializer<BlockPos> positions = (element, type, context) -> {
            var a = element.getAsJsonArray();
            if (a.size() != 3) throw new IllegalArgumentException("无效的古迹坐标");
            return new BlockPos(a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt());
        };
        JsonDeserializer<Guard> guards = (element, type, context) -> Guard.parse(element.getAsString());
        Catalog catalog = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                .registerTypeAdapter(BlockPos.class, positions).registerTypeAdapter(Guard.class, guards)
                .create().fromJson(raw, Catalog.class);
        arenas = ArenaRules.load(catalog.bossGroundsSha256());
        placement = catalog.placement();
        combat = catalog.combat();
        var pagoda = combat.pagoda();
        var tomb = combat.tomb();
        var fort = combat.fort();
        if (pagoda.dashWarning() < 1 || pagoda.dashWarning() >= pagoda.dashPeriod() / 2
                || pagoda.dashWarning() + 2 * pagoda.dash() + pagoda.pause() >= pagoda.dashPeriod()
                || tomb.shiftTicks() <= 0 || tomb.shiftTicks() + tomb.warning() + tomb.charge() + tomb.stun() >= tomb.period()
                || !(tomb.lineWidth() > 0 && tomb.shiftDistance() > 0) || fort.shiftTicks() <= 0
                || fort.shiftTicks() + fort.guard() + fort.strikes() * fort.strikeDelay() >= fort.period()
                || !(fort.shiftDistance() > 0))
            throw new IllegalArgumentException("古迹首领的换位与原招时钟冲突");
        forms = List.copyOf(catalog.forms());
        if (catalog.schema() != 3 || !catalog.componentsSha256().equals(ArchitectureCatalog.get().family("dungeon").get("source_sha256").getAsString())
                || !forms.stream().map(Form::id).toList().equals(List.of("pagoda","tomb","fort"))
                || placement.setsPerRegion() != 2 || placement.preferredDistance() < placement.minimumDistance()
                || placement.skirt() < 1 || placement.skirt() > 64 || placement.grid() < 16
                || placement.minimumDistance() <= 2 * (placement.skirt() + 96 + placement.buffer())
                || placement.samples() < 1 || placement.foundation() < 1 || combat.activeRooms() < 1
                || combat.partyLimit() != combat.healthByParty().size() || combat.fort().calls().size() != 3
                || combat.pagoda().cast().size() != 3 || combat.roomLimit() > combat.siteLimit())
            throw new IllegalArgumentException("古迹生成或战斗配置无效");
        forms.forEach(form -> form.check(combat,placement.setsPerRegion()));
        var loaded = new HashMap<String, DungeonVolume>();
        for (var form : forms) loaded.put(form.volumeKey(), DungeonVolume.read(form, placement.skirt()));
        var base = forms.stream().filter(form -> form.id().equals("tomb")).findFirst().orElseThrow();
        var layouts = new ArrayList<Form>();
        layouts.add(base);
        for (var variant : catalog.tombLayouts()) {
            var form = variant.apply(base);
            form.check(combat, placement.setsPerRegion());
            if (loaded.containsKey(form.volumeKey()) || !Set.copyOf(form.objectives()).equals(Set.copyOf(base.objectives())))
                throw new IllegalArgumentException("古陵布局重复或守灯房不齐 " + form.layout());
            loaded.put(form.volumeKey(), loaded.get(base.volumeKey()).overlay(form, placement.skirt()));
            layouts.add(form);
        }
        if (layouts.size() < placement.setsPerRegion()) throw new IllegalArgumentException("同州缺少不同的古陵布局");
        tombs = List.copyOf(layouts);
        volumes = Map.copyOf(loaded);
    }

    private static String text(String name, int limit) {
        try (InputStream in = BuiltinResources.open(ROOT + name)) {
            if (in == null) throw new IOException("缺少 " + name);
            byte[] bytes = in.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException("超过大小限制 " + name);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("无法读取古迹资源 " + name, error);
        }
    }

    public ArenaRules arenas() { return arenas; }
    public List<Form> forms() { return forms; }
    public Placement placement() { return placement; }
    public Combat combat() { return combat; }
    List<Form> tombs() { return tombs; }
    DungeonVolume volume(Form form) { return volumes.get(form.volumeKey()); }
}
