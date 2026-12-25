package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.world.level.ChunkPos;
import java.io.*;
import net.minecraft.core.Direction;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.stream.IntStream;

/** Immutable, chunk-owned road columns. The complete layout is saved with the generator. */
public final class RoadLayout {
    public static final int FORMAT=8;
    // 四个方向各有未连接、平接、向上接三种状态，外加整列没有护栏。
    private static final int RAIL_STATES = 1 + 3 * 3 * 3 * 3;
    private static final int FIXTURE_BASE = RoadCut.values().length * RAIL_STATES;
    private static final RoadPlan.Fixture[] FIXTURES = RoadPlan.Fixture.values();
    private static final int RAIL_POST = FIXTURE_BASE + FIXTURES.length - 1;
    private static final Codec<RoadJunctionPlanner.Terrace> TERRACE_CODEC=RecordCodecBuilder.create(i->i.group(
        Codec.INT.fieldOf("min_x").forGetter(RoadJunctionPlanner.Terrace::minX),
        Codec.INT.fieldOf("max_x").forGetter(RoadJunctionPlanner.Terrace::maxX),
        Codec.INT.fieldOf("min_z").forGetter(RoadJunctionPlanner.Terrace::minZ),
        Codec.INT.fieldOf("max_z").forGetter(RoadJunctionPlanner.Terrace::maxZ),
        Codec.INT.fieldOf("corner_cut").forGetter(RoadJunctionPlanner.Terrace::cornerCut),
        Codec.INT.fieldOf("feet2").forGetter(RoadJunctionPlanner.Terrace::feet2)
    ).apply(i,RoadJunctionPlanner.Terrace::new));
    private static final Codec<RoadJunctionPlanner.Connector> CONNECTOR_CODEC=RecordCodecBuilder.create(i->i.group(
        Codec.INT.fieldOf("min_x").forGetter(RoadJunctionPlanner.Connector::minX),
        Codec.INT.fieldOf("max_x").forGetter(RoadJunctionPlanner.Connector::maxX),
        Codec.INT.fieldOf("min_z").forGetter(RoadJunctionPlanner.Connector::minZ),
        Codec.INT.fieldOf("max_z").forGetter(RoadJunctionPlanner.Connector::maxZ),
        Direction.CODEC.fieldOf("uphill").forGetter(RoadJunctionPlanner.Connector::uphill)
    ).apply(i,RoadJunctionPlanner.Connector::new));
    private static final Codec<RoadJunctionPlanner.Hub> HUB_CODEC=RecordCodecBuilder.create(i->i.group(
        Codec.INT.fieldOf("x").forGetter(RoadJunctionPlanner.Hub::x),Codec.INT.fieldOf("z").forGetter(RoadJunctionPlanner.Hub::z),
        Codec.INT.fieldOf("feet2").forGetter(RoadJunctionPlanner.Hub::feet2),Codec.INT.fieldOf("radius").forGetter(RoadJunctionPlanner.Hub::radius),
        Codec.INT.fieldOf("branches").forGetter(RoadJunctionPlanner.Hub::branches),
        TERRACE_CODEC.listOf().fieldOf("terraces").forGetter(RoadJunctionPlanner.Hub::terraces),
        CONNECTOR_CODEC.listOf().fieldOf("connectors").forGetter(RoadJunctionPlanner.Hub::connectors)
    ).apply(i,RoadJunctionPlanner.Hub::new));
    public static final class Slice {
        public static final Codec<Slice> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.LONG.fieldOf("chunk").forGetter(s->s.key),
            Codec.INT_STREAM.fieldOf("columns").forGetter(s->Arrays.stream(s.codes))
        ).apply(i,(key,codes)->new Slice(key,codes.toArray())));
        public final long key;
        private final int[] codes,byLocal=new int[256];
        public Slice(long key,int[] codes){
            if(codes.length==0||codes.length>256)throw new IllegalArgumentException("道路区块列数量不合法");
            this.key=key;this.codes=codes.clone();Arrays.fill(byLocal,-1);
            for (int code : this.codes) {
                int local = code & 255;
                if (byLocal[local] != -1) throw new IllegalArgumentException("道路区块列重复");
                decode(key, code);
                byLocal[local] = code;
            }
        }
        public int size(){return codes.length;}
        public List<RoadPlan.Cell> cells(){return Arrays.stream(codes).mapToObj(c->decode(key,c)).toList();}
        public RoadPlan.Cell at(int x,int z){if((int)key!=Math.floorDiv(x,16)||(int)(key>>>32)!=Math.floorDiv(z,16))return null;int code=byLocal[(x&15)|((z&15)<<4)];return code == -1 ? null : decode(key,code);}
    }
    public static final class Route {
        public static final Codec<Route> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.STRING.fieldOf("from").forGetter(r->r.from),Codec.STRING.fieldOf("to").forGetter(r->r.to),
            Codec.INT.fieldOf("width").forGetter(r->r.width),Codec.STRING.fieldOf("sect_site").forGetter(r->r.sectSite),
            Codec.INT_STREAM.fieldOf("path").forGetter(r->Arrays.stream(r.path))
        ).apply(i,(from,to,width,site,path)->new Route(from,to,width,site,path.toArray())));
        public final String from,to,sectSite;
        public final int width;
        private final int[] path;
        public Route(String from,String to,int[] path){this(from,to,RoadRules.load().width,"",path);}
        public Route(String from,String to,int width,String site,int[] path){if(from.equals(to)||path.length<4||path.length%2!=0||path.length>200_000||width<3||width>9||width%2==0)throw new IllegalArgumentException("道路端点或路径不合法");this.from=from;this.to=to;this.width=width;sectSite=site;this.path=path.clone();}
        public String id(){return RoadNetworkGeometry.id(from,to);}
        public List<RoadAStar.Point> points(){List<RoadAStar.Point> p=new ArrayList<>();for(int j=0;j<path.length;j+=2)p.add(new RoadAStar.Point(path[j],path[j+1]));return List.copyOf(p);}
    }
    /** 创宗接路包括自己的标高和构件，不读取其他创宗位，也不参加开档区块施工。 */
    public record Provision(Route route, List<Slice> slices, List<RoadTower> towers) {
        public Provision {
            slices = List.copyOf(slices);
            towers = List.copyOf(towers);
        }
        static final Codec<Provision> CODEC = RecordCodecBuilder.create(i -> i.group(
                Route.CODEC.fieldOf("route").forGetter(Provision::route),
                Slice.CODEC.listOf().fieldOf("chunks").forGetter(Provision::slices),
                RoadTower.CODEC.listOf().fieldOf("towers").forGetter(Provision::towers)
        ).apply(i, Provision::new));
    }
    private record Stored(int format,String world,String rules,String hash,List<Slice> slices,
                          List<Route> routes,List<RoadJunctionPlanner.Hub> hubs,List<Provision> provisions,
                          List<RoadTower> towers) {
        static final Codec<Stored> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.INT.fieldOf("format").forGetter(Stored::format),Codec.STRING.fieldOf("world_hash").forGetter(Stored::world),
            Codec.STRING.fieldOf("rules_hash").forGetter(Stored::rules),Codec.STRING.fieldOf("layout_hash").forGetter(Stored::hash),
            Slice.CODEC.listOf().fieldOf("chunks").forGetter(Stored::slices),Route.CODEC.listOf().fieldOf("routes").forGetter(Stored::routes),
            HUB_CODEC.listOf().fieldOf("hubs").forGetter(Stored::hubs),
            Provision.CODEC.listOf().fieldOf("founding_routes").forGetter(Stored::provisions),
            RoadTower.CODEC.listOf().fieldOf("towers").forGetter(Stored::towers)
        ).apply(i,Stored::new));
    }
    public static final Codec<RoadLayout> CODEC=Stored.CODEC.comapFlatMap(s->{
        try{if(s.format!=FORMAT)throw new IllegalArgumentException("道路生成格式不匹配");var value=new RoadLayout(s.world,s.rules,s.slices,s.routes,s.hubs,s.provisions,s.towers);if(!value.hash.equals(s.hash))throw new IllegalArgumentException("道路布局摘要不匹配");return DataResult.success(value);}
        catch(IllegalArgumentException e){return DataResult.error(e::getMessage);}
    },v->new Stored(FORMAT,v.worldHash,v.rulesHash,v.hash,v.slices,v.routes,v.hubs,v.provisions,v.towers));
    private final String worldHash,rulesHash,hash;
    private final List<Slice> slices;
    private final List<Route> routes;
    private final List<Route> foundingRoutes;
    private final List<Provision> provisions;
    private final List<RoadTower> towers;
    private final Long2ObjectMap<RoadTower> towerColumns;
    private final Long2ObjectMap<RoadTower> futureTowers = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<List<Slice>> pending;
    private final LongSet supports;
    private final LongSet foundingChunks;
    private final List<RoadJunctionPlanner.Hub> hubs;
    private final Long2ObjectMap<Slice> chunks;
    private final Map<Long, RoadDirections.Guide> guides;
    private final int columns;
    public RoadLayout(String world,String rules,List<Slice> slices,List<Route> routes){
        this(world,rules,slices,routes,List.of());
    }
    public RoadLayout(String world,String rules,List<Slice> slices,List<Route> routes,List<RoadJunctionPlanner.Hub> hubs){
        this(world,rules,slices,routes,hubs,List.of(),List.of());
    }
    private RoadLayout(String world,String rules,List<Slice> slices,List<Route> routes,List<RoadJunctionPlanner.Hub> hubs,
                       List<Provision> provisions,List<RoadTower> towers){
        this.provisions = provisions.stream().sorted(Comparator.comparing(p -> p.route.id())).toList();
        this.foundingRoutes = this.provisions.stream().map(Provision::route).toList();
        this.towers = List.copyOf(towers);
        if(!world.matches("[0-9a-f]{64}")||!rules.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("道路身份摘要不合法");
        var limits=RoadRules.load();if(slices.size()>limits.maxNetworkChunks||routes.size()+foundingRoutes.size()>limits.maxRoutes)throw new IllegalArgumentException("道路缓存超出配置预算");
        var by=new TreeMap<Long,Slice>();int total=0;for(var s:slices){if(by.putIfAbsent(s.key,s)!=null)throw new IllegalArgumentException("道路区块重复");total=Math.addExact(total,s.size());}
        if(total>limits.maxNetworkColumns)throw new IllegalArgumentException("道路列数量超出配置预算");
        var ids=new HashSet<String>();for(var r:routes){
            boolean valid=r.sectSite.isEmpty()?limits.ports.containsKey(r.from)&&limits.ports.containsKey(r.to)&&r.width==limits.width:
                r.from.equals(r.sectSite)&&limits.ports.containsKey(r.to)
                    &&r.width==(r.sectSite.equals(HeavenStair.ID)?limits.width:limits.sectSpurs.width());
            if(!valid||!ids.add(r.id()))throw new IllegalArgumentException("道路路线身份不合法");
        }
        for(var r:foundingRoutes){
            if(r.sectSite.isEmpty()||!r.from.equals(r.sectSite)||!limits.ports.containsKey(r.to)
                    ||r.width!=limits.sectSpurs.width()||!ids.add(r.id()))throw new IllegalArgumentException("创宗候选接路身份不合法");
        }
        if(slices.isEmpty()!=routes.isEmpty())throw new IllegalArgumentException("道路缓存缺少路幅或路线");
        if(hubs.size()>limits.junctions.maxNodes())throw new IllegalArgumentException("道路枢纽超出配置预算");
        var centers = new HashSet<Long>();
        int reach = RoadTerracedHub.maxReservationReach(limits);
        for (var h : hubs) {
            if (!centers.add(RoadPlan.Cell.key(h.x(), h.z())) || h.branches() < 3
                    || h.branches() > 2 * limits.maxRoutes || h.radius() < limits.junctions.minimumRadius()
                    || h.radius() > limits.junctions.crossRadius()
                    || (long)h.x() - h.minX() > reach || (long)h.maxX() - h.x() > reach
                    || (long)h.z() - h.minZ() > reach || (long)h.maxZ() - h.z() > reach
                    || h.minX() == Integer.MIN_VALUE || h.minZ() == Integer.MIN_VALUE
                    || h.maxX() == Integer.MAX_VALUE || h.maxZ() == Integer.MAX_VALUE)
                throw new IllegalArgumentException("道路枢纽记录不合法");
        }
        this.worldHash=world;this.rulesHash=rules;this.slices=List.copyOf(by.values());this.routes=routes.stream().sorted(Comparator.comparing(Route::id)).toList();this.hubs=hubs.stream().sorted(Comparator.comparingInt(RoadJunctionPlanner.Hub::x).thenComparingInt(RoadJunctionPlanner.Hub::z)).toList();this.chunks=Long2ObjectMaps.unmodifiable(new Long2ObjectOpenHashMap<>(by));columns=total;
        this.pending = new Long2ObjectOpenHashMap<>();
        for (var branch : this.provisions) {
            var index = new Long2ObjectOpenHashMap<Slice>();
            for (var slice : branch.slices) {
                if (index.put(slice.key, slice) != null) throw new IllegalArgumentException("创宗位的道路区块重复");
                pending.computeIfAbsent(slice.key, k -> new ArrayList<>()).add(slice);
                total = Math.addExact(total, slice.size());
            }
            RoadStairPlanner.Treads reserved = (x,z) -> {
                var slice = index.get(ChunkPos.asLong(x >> 4, z >> 4));
                return slice == null ? null : slice.at(x,z);
            };
            var future = indexTowers(branch.towers, reserved, limits);
            for (long key : future.keySet()) if (futureTowers.put(key, future.get(key)) != null
                    || at((int)(key >> 32), (int)key) != null)
                throw new IllegalArgumentException("创宗阶楼与其他施工范围重叠");
            var used = new HashSet<RoadTower>();
            verifyPath(branch.route, reserved, branch.towers, used);
            if (used.size() != branch.towers.size()) throw new IllegalArgumentException("创宗位含未接入的阶楼");
        }
        if (total > limits.maxNetworkColumns) throw new IllegalArgumentException("含预留路段的道路列数超出预算");
        this.towerColumns = indexTowers(this.towers, this::at, limits);
        this.supports = RoadConstruction.supports(this.routes, limits);
        var occupied = new LongOpenHashSet();
        for (var hub : this.hubs) validateHub(hub, occupied, limits);
        this.guides = RoadDirections.index(this.routes, this.hubs, limits, this::at, this.towers);
        this.foundingChunks = indexFoundingChunks();
        hash=digest();
    }
    private static Long2ObjectMap<RoadTower> indexTowers(List<RoadTower> towers, RoadStairPlanner.Treads road,
                                                         RoadRules rules) {
        var index = new Long2ObjectOpenHashMap<RoadTower>();
        for (var tower : towers) {
            tower.columns(c -> {
                if (!c.equals(road.at(c.x(), c.z())) || index.put(c.key(), tower) != null)
                    throw new IllegalArgumentException("阶楼缺少专用施工列或占地重复：" + c);
            });
            tower.validate(rules, road);
        }
        return Long2ObjectMaps.unmodifiable(index);
    }

    private static void verifyPath(Route route, RoadStairPlanner.Treads road, List<RoadTower> towers,
                                   Set<RoadTower> used) {
        var row = new RoadPlan.Cell[route.width];
        int radius = route.width / 2;
        for (int i = 0; i < route.path.length; i += 2) {
            int x = route.path[i], z = route.path[i + 1];
            if (i > 0 && Math.max(Math.abs((long) x - route.path[i - 2]), Math.abs((long) z - route.path[i - 1])) > 1) {
                var a = new RoadAStar.Point(route.path[i - 2], route.path[i - 1]);
                var b = new RoadAStar.Point(x, z);
                var tower = towers.stream().filter(t -> t.width() == route.width &&
                        (t.entry().equals(a) && t.exit().equals(b) || t.entry().equals(b) && t.exit().equals(a)))
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("道路中线缺少换层接头：" + a + " → " + b));
                used.add(tower);
            }
            for (int dz = -radius; dz <= radius; dz++) {
                RoadPlan.Cell west = null;
                for (int dx = -radius; dx <= radius; dx++) {
                    var c = road.at(x + dx, z + dz);
                    if (c == null || c.band() >= 2) throw new IllegalArgumentException("缓存道路缺少完整通行面：" + x + "," + z);
                    if (west != null && !RoadStairPlanner.walkable(west, c, Direction.EAST)
                            || dz > -radius && !RoadStairPlanner.walkable(row[dx + radius], c, Direction.SOUTH))
                        throw new IllegalArgumentException("缓存道路踏面不连续：" + c);
                    west = c;
                    row[dx + radius] = c;
                }
            }
        }
    }

    private void validateHub(RoadJunctionPlanner.Hub hub, LongSet occupied, RoadRules rules) {
        for (var c : hub.pad()) {
            var actual = at(c.x(), c.z());
            if (!occupied.add(c.key()) || actual == null || actual.band() >= 2 || actual.cut() != RoadCut.PLAIN
                    || actual.stairFacing() != null || actual.feet2() != c.feet2())
                throw new IllegalArgumentException("道路缓存缺少完整平坦台地或有重叠");
        }
        for (var conn : hub.connectors()) {
            int dx = conn.uphill().getStepX(), dz = conn.uphill().getStepZ();
            int rise = conn.steps() + 1;
            if (rise % 2 != 0 || rise > 2 * rules.stairFlightLimit || conn.span() < rules.sectSpurs.width())
                throw new IllegalArgumentException("道路缓存的枢纽石阶尺寸无效");
            var start = conn.row(0).getFirst();
            var first = at(start.x(), start.z());
            var landing = at(start.x() - dx, start.z() - dz);
            if (first == null || landing == null) throw new IllegalArgumentException("枢纽石阶缺少起点");
            boolean stairs = first.stairFacing() != null;
            var second = at(start.x() + dx, start.z() + dz);
            var flight = new RoadStairPlanner.Flight(rise / 2,
                    conn.steps() > 1 && second != null && second.stairFacing() == null);
            for (int i = 0; i < conn.steps(); i++) {
                int feet = landing.feet2() + (stairs ? flight.rise2(i + 1) : i + 1);
                var facing = stairs && flight.stair(i + 1) ? conn.uphill() : null;
                for (var p : conn.row(i)) {
                    var actual = at(p.x(), p.z());
                    if (actual == null || !occupied.add(actual.key()) || actual.band() >= 2
                            || actual.cut() != RoadCut.PLAIN || actual.feet2() != feet || actual.stairFacing() != facing)
                        throw new IllegalArgumentException("道路缓存缺少连续的枢纽踏面");
                    if (i == 0 && !onTerrace(hub, p.x() - dx, p.z() - dz, landing.feet2())
                            || i == conn.steps() - 1 && !onTerrace(hub, p.x() + dx, p.z() + dz, landing.feet2() + rise))
                        throw new IllegalArgumentException("枢纽石阶没有接上两端台地");
                }
            }
        }
    }

    private static boolean onTerrace(RoadJunctionPlanner.Hub hub, int x, int z, int feet2) {
        return hub.terraces().stream().anyMatch(t -> t.contains(x, z) && t.feet2() == feet2);
    }

    RoadDirections.Guide guide(int x, int z) {
        return guides.get(RoadPlan.Cell.key(x, z));
    }
    public static RoadLayout empty(WorldPlan world,RoadRules rules){return new RoadLayout(world.fingerprint(),rules.fingerprint,List.of(),List.of());}
    public static RoadLayout from(WorldPlan world,RoadRules rules,RoadNetworkPlanner.Result network){
        var routes=network.routes().stream().map(r->route(world,r)).toList();
        var choices = new ArrayList<Provision>();
        for (var road : network.foundingRoutes()) {
            var towers = network.foundingTowers().getOrDefault(road.from(), List.of());
            var cells = new ArrayList<>(road.cells());
            for (var tower : towers) tower.columns(cells::add);
            choices.add(new Provision(route(world, road), slices(cells), towers));
        }
        return new RoadLayout(world.fingerprint(), rules.fingerprint, slices(network.cells()), routes,
                network.hubs(), choices, network.towers());
    }
    private static List<Slice> slices(List<RoadPlan.Cell> cells) {
        var grouped=new TreeMap<Long,List<Integer>>();for(var c:cells)if(!c.existing())grouped.computeIfAbsent(c.chunk(),k->new ArrayList<>()).add(pack(c));
        return grouped.entrySet().stream().map(e->new Slice(e.getKey(),e.getValue().stream().mapToInt(Integer::intValue).toArray())).toList();
    }
    private static Route route(WorldPlan world,RoadPlan road){
        int[] path=new int[road.centerline().size()*2];
        for(int j=0;j<road.centerline().size();j++){
            var point=road.centerline().get(j);
            path[j*2]=point.x();path[j*2+1]=point.z();
        }
        return new Route(road.from(),road.to(),road.width(),road.from().equals(HeavenStair.ID)?HeavenStair.ID:world.sectSite(road.from()).map(s->s.id()).orElse(""),path);
    }
    public static int pack(RoadPlan.Cell c) {
        if (c.existing() || c.feet2() < -1024 || c.feet2() > 1023)
            throw new IllegalArgumentException("道路列不能编码");
        // 低 21 位依次为区块内列、带符号半格高度、路带。高 11 位按路带解读。
        int detail = detail(c);
        if (detail > 2047) throw new IllegalArgumentException("官道断面编码越界");
        return (c.x()&15)|((c.z()&15)<<4)|((c.feet2()&2047)<<8)|(c.band()<<19)|(detail<<21);
    }
    static int detail(RoadPlan.Cell cell) {
        if (cell.band() == 2) {
            if (cell.fixture() == RoadPlan.Fixture.SIGNPOST && cell.rail() >= 0)
                return RAIL_POST + (cell.rail() == 5 ? 0 : 1);
            if (cell.fixture() != RoadPlan.Fixture.NONE) return FIXTURE_BASE + cell.fixture().ordinal() - 1;
            int rail = 0;
            if (cell.rail() >= 0) {
                for (int side = 3; side >= 0; side--) {
                    int mask = cell.rail() >> side;
                    rail = rail * 3 + (mask & 1) + ((mask >> 4) & 1);
                }
                rail++;
            }
            return cell.cut().ordinal() * RAIL_STATES + rail;
        }
        if (cell.stairFacing() != null) return cell.stairFacing().get2DDataValue() + 1;
        return cell.cut() == RoadCut.PLAIN ? 0 : 4 + cell.cut().ordinal();
    }
    private static RoadPlan.Cell decode(long key, int code) {
        int feet = (code >>> 8) & 2047;
        if (feet >= 1024) feet -= 2048;
        int x = Math.addExact(Math.multiplyExact((int)key, 16), code & 15);
        int z = Math.addExact(Math.multiplyExact((int)(key >>> 32), 16), (code >>> 4) & 15);
        int band = (code >>> 19) & 3;
        return cell(x, z, feet, false, band, code >>> 21);
    }
    static RoadPlan.Cell cell(int x, int z, int feet, boolean existing, int band, int detail) {
        if (detail < 0 || detail > 2047 || band == 3 && detail != 0)
            throw new IllegalArgumentException("道路列编码越界");
        if (band == 2) {
            if (detail == RAIL_POST || detail == RAIL_POST + 1)
                return new RoadPlan.Cell(x, z, feet, existing, band, detail == RAIL_POST ? 5 : 10,
                        null, RoadCut.PLAIN, RoadPlan.Fixture.SIGNPOST);
            if (detail >= FIXTURE_BASE) {
                int index = detail - FIXTURE_BASE + 1;
                if (index >= FIXTURES.length) throw new IllegalArgumentException("道路设施编号越界");
                return new RoadPlan.Cell(x, z, feet, existing, band, -1, null, RoadCut.PLAIN, FIXTURES[index]);
            }
            var cut = RoadCut.decode(detail / RAIL_STATES);
            int digits = detail % RAIL_STATES - 1;
            int rail = digits < 0 ? -1 : 0;
            for (int side = 0; digits > 0; side++, digits /= 3) {
                if (digits % 3 != 0) rail |= 1 << side;
                if (digits % 3 == 2) rail |= 16 << side;
            }
            return new RoadPlan.Cell(x, z, feet, existing, band, rail, null, cut);
        }
        if (detail > 4) return new RoadPlan.Cell(x, z, feet, existing, band, -1, null, RoadCut.decode(detail - 4));
        return new RoadPlan.Cell(x, z, feet, existing, band, -1,
                detail == 0 ? null : Direction.from2DDataValue(detail - 1));
    }
    public void requireIdentity(WorldPlan world,RoadRules rules){
        if(!worldHash.equals(world.fingerprint())||!rulesHash.equals(rules.fingerprint))throw new IllegalStateException("道路布局与当前世界或资源不一致，请使用当前开发版新世界");
        if(!rules.automatic)return;
        var reached=new HashSet<>(Set.of(world.cities().getFirst().regionId()));for(int n=0;n<world.cities().size();n++)for(var route:routes)if(route.sectSite.isEmpty()){if(reached.contains(route.from))reached.add(route.to);if(reached.contains(route.to))reached.add(route.from);}
        if(!reached.equals(rules.ports.keySet()))throw new IllegalStateException("缓存道路未连接全部省城");
        for(var border:RoadNetworkPlanner.progressionBorders(world))
            if(routes.stream().noneMatch(r->r.sectSite.isEmpty()&&Set.of(r.from,r.to).equals(Set.of(border.a(),border.b()))))
                throw new IllegalStateException("缓存道路缺少连续州之间的官道："+border.a()+"—"+border.b());
        var connected=new HashSet<String>();
        for(var route:routes)if(!route.sectSite.isEmpty()&&!route.sectSite.equals(HeavenStair.ID)){
            var site=world.sectSite(route.sectSite).orElseThrow(()->new IllegalStateException("缓存支路引用未知宗门地块"));
            if(site.foundingOnly()||!route.to.equals(site.regionId())||!connected.add(site.id()))throw new IllegalStateException("宗门支路归属或重复项无效");
        }
        if(connected.size()!=world.builtSectSites().size())throw new IllegalStateException("缓存道路没有接通全部开档山门");
        for(var route:foundingRoutes){
            var site=world.sectSite(route.sectSite).orElseThrow(()->new IllegalStateException("未知创宗位接路"));
            var exit=SectRoadPlanner.exit(world,rules,site).frame().outside(route.width/2);
            var end=at(route.path[route.path.length-2],route.path[route.path.length-1]);
            if(!site.foundingOnly()||!route.to.equals(site.regionId())||!connected.add(site.id())
                    ||route.path[0]!=exit.x()||route.path[1]!=exit.z()||end==null||end.band()>=2)
                throw new IllegalStateException("创宗位接路未独立接入开档路网");
        }
        if(connected.size()!=world.sectSites().size())throw new IllegalStateException("缺少创宗候选接路");
        var used = new HashSet<RoadTower>();
        var trunk = new LongOpenHashSet();
        for (var route : routes) if (route.sectSite.isEmpty())
            for (int i = 0; i < route.path.length; i += 2) trunk.add(RoadPlan.Cell.key(route.path[i], route.path[i + 1]));
        for (var route : routes) {
            verifyPath(route, this::at, towers, used);
            if (route.sectSite.isEmpty()) {
                checkPort(route, WorldRoadPlanner.exit(world, rules, route.from), 0);
                checkPort(route, WorldRoadPlanner.exit(world, rules, route.to), route.path.length - 2);
            } else if (route.sectSite.equals(HeavenStair.ID)) {
                checkPort(route, HeavenStairRoad.exit(world, rules), 0);
            } else {
                checkPort(route, SectRoadPlanner.exit(world, rules, world.sectSite(route.from).orElseThrow()), 0);
            }
        }
        if (used.size() != towers.size()) throw new IllegalStateException("存在未接入道路的阶楼");
        var waiting = new ArrayList<>(routes.stream().filter(r -> !r.sectSite.isEmpty()).toList());
        while (!waiting.isEmpty()) {
            boolean advanced = waiting.removeIf(route -> {
                if (!trunk.contains(RoadPlan.Cell.key(route.path[route.path.length - 2], route.path[route.path.length - 1])))
                    return false;
                for (int i = 0; i < route.path.length; i += 2) trunk.add(RoadPlan.Cell.key(route.path[i], route.path[i + 1]));
                return true;
            });
            if (!advanced) throw new IllegalStateException("山门支路未接入开档主干：" + waiting.getFirst().sectSite);
        }
        for (var branch : provisions) {
            var route = branch.route;
            if (!trunk.contains(RoadPlan.Cell.key(route.path[route.path.length - 2], route.path[route.path.length - 1])))
                throw new IllegalStateException("创宗支路未独立接入开档路网：" + route.sectSite);
            for (var slice : branch.slices) for (var c : slice.cells()) {
                var current = at(c.x(),c.z());
                if (current != null && current.band() < 2 && c.band() < 2 && current.feet2() != c.feet2())
                    throw new IllegalStateException("创宗位接头与开档道路标高不一致：" + c);
                if (!WorldRoadPlanner.columnAllowed(world, rules, route.from, route.to, c.x(), c.z()))
                    throw new IllegalStateException("创宗位预留段越界：" + c);
            }
        }
        for (var tower : towers) tower.columns(c -> {
            if (!permits(world, rules, c)) throw new IllegalStateException("阶楼占用保护地块：" + c);
        });
        for (var slice : slices) for (var cell : slice.cells()) {
            if (cell.fixture() == RoadPlan.Fixture.SIGNPOST && (guide(cell.x(), cell.z()) == null
                    || guide(cell.x(), cell.z()).lines().isEmpty()))
                throw new IllegalStateException("缓存路牌缺少对应路口和可达地点");
            if (cell.stairFacing() != null && !RoadStairPlanner.attached(cell, this::at))
                throw new IllegalStateException("缓存官道的楼梯未接通相邻踏面：" + cell.x() + "," + cell.z());
        }
    }
    private void checkPort(Route route, WorldRoadPlanner.Exit exit, int offset) {
        var f = exit.frame();
        var point = f.outside(route.width / 2);
        if (point.x() != route.path[offset] || point.z() != route.path[offset + 1])
            throw new IllegalStateException("道路没有接上声明的出口：" + exit.region());
        for (var floor : exit.existing()) {
            if ((floor.x() - f.edgeX()) * f.dx() + (floor.z() - f.edgeZ()) * f.dz() != -1) continue;
            var c = at(floor.x() + f.dx(), floor.z() + f.dz());
            if (c == null || c.band() >= 2 || Math.abs(c.feet2() - floor.feet2()) > 1)
                throw new IllegalStateException("城门或山门断面不连通：" + floor);
        }
    }
    public String worldHash(){return worldHash;}public String rulesHash(){return rulesHash;}public String hash(){return hash;}public int columns(){return columns;}public List<Slice> slices(){return slices;}public List<Route> routes(){return routes;}public List<RoadJunctionPlanner.Hub> hubs(){return hubs;}
    public List<Route> foundingRoutes(){return foundingRoutes;}
    public List<Provision> provisions() { return provisions; }
    public List<RoadTower> towers() { return towers; }
    public RoadTower towerAt(int x, int z) { return towerColumns.get(RoadPlan.Cell.key(x, z)); }
    public List<RoadPlan.Cell> treadsAt(int x, int z) {
        var tower = towerAt(x, z);
        if (tower != null) return tower.treads(tower.u(x, z), tower.v(x, z));
        var c = at(x, z);
        return c == null || c.band() >= 2 ? List.of() : List.of(c);
    }
    private RoadTower plannedTower(int x, int z) {
        var tower = towerAt(x, z);
        return tower != null ? tower : futureTowers.get(RoadPlan.Cell.key(x, z));
    }
    /** 只给出候选踏面。创宗接路可能只预留了位置，调用方必须核对实际路面。 */
    boolean hasTread(int x, int z, java.util.function.Predicate<RoadPlan.Cell> matches) {
        var tower = plannedTower(x, z);
        if (tower != null) {
            for (var tread : tower.treads(tower.u(x, z), tower.v(x, z))) {
                if (matches.test(tread)) return true;
            }
            return false;
        }
        var cell = at(x, z);
        if (cell != null && cell.band() < 3 && matches.test(cell)) return true;
        var branches = pending.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (branches != null) for (var slice : branches) {
            var reserved = slice.at(x, z);
            if (reserved != null && reserved.band() < 3 && matches.test(reserved)) return true;
        }
        return false;
    }
    public double walkingDistance(RoadAStar.Point a, RoadAStar.Point b) {
        double step = StrictMath.hypot(b.x() - a.x(), b.z() - a.z());
        if (step <= 2) return step;
        for (var tower : towers)
            if (tower.entry().equals(a) && tower.exit().equals(b) || tower.entry().equals(b) && tower.exit().equals(a))
                return tower.walkingLength();
        return step;
    }

    /** Founding spurs are built later and therefore absent from the initially paved slices. */
    private LongSet indexFoundingChunks() {
        LongSet foundingRoadChunks = new LongOpenHashSet(pending.keySet());
        for (var road : foundingRoutes) {
            int width = road.width / 2 + 1;
            for (var p : road.points()) {
                for (int cz = (p.z() - width) >> 4; cz <= (p.z() + width) >> 4; cz++) {
                    for (int cx = (p.x() - width) >> 4; cx <= (p.x() + width) >> 4; cx++) {
                        foundingRoadChunks.add(ChunkPos.asLong(cx, cz));
                    }
                }
            }
        }
        return LongSets.unmodifiable(foundingRoadChunks);
    }

    public LongSet foundingChunks() { return foundingChunks; }
    public Slice slice(long key){return chunks.get(key);}
    public RoadPlan.Cell at(int x,int z){Slice s=chunks.get((Math.floorDiv(x,16)&0xffffffffL)|((long)Math.floorDiv(z,16)<<32));return s==null?null:s.at(x,z);}
    RoadConstruction construction(WorldPlan world, RoadRules rules, RoadPlan.Cell c) {
        return RoadConstruction.section(world, rules, c, plannedTower(c.x(), c.z()), supports.contains(c.key()));
    }
    public boolean pendingAt(int x, int z) {
        var branches = pending.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (branches != null) for (var slice : branches) if (slice.at(x,z) != null) return true;
        return false;
    }
    public boolean occupied(int x, int z) { return at(x, z) != null || pendingAt(x, z); }
    public boolean reserved(WorldPlan world, RoadRules rules, int x, int y, int z) {
        var c = at(x,z);
        if (c != null && overlaps(world, rules, c, y, y, false)) return true;
        var branches = pending.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (branches != null) for (var slice : branches) {
            var future = slice.at(x, z);
            if (future != null && overlaps(world, rules, future, y, y, true)) return true;
        }
        return false;
    }
    private boolean overlaps(WorldPlan world, RoadRules rules, RoadPlan.Cell cell, int y0, int y1, boolean future) {
        var volume = future ? RoadConstruction.section(world, rules, cell, futureTowers.get(cell.key()), true)
                : construction(world, rules, cell);
        return volume.low() <= y1 && volume.high() >= y0;
    }
    public boolean intersects(WorldPlan world,RoadRules rules,int x0,int y0,int z0,int x1,int y1,int z1){
        for(int cz=Math.floorDiv(z0,16);cz<=Math.floorDiv(z1,16);cz++)for(int cx=Math.floorDiv(x0,16);cx<=Math.floorDiv(x1,16);cx++){
            long key = ChunkPos.asLong(cx,cz);
            var slice = chunks.get(key);
            if (slice != null && intersects(world,rules,slice,x0,y0,z0,x1,y1,z1,false)) return true;
            var branches = pending.get(key);
            if (branches != null) for (var branch : branches)
                if (intersects(world,rules,branch,x0,y0,z0,x1,y1,z1,true)) return true;
        }return false;
    }
    private boolean intersects(WorldPlan world, RoadRules rules, Slice slice, int x0, int y0, int z0,
                               int x1, int y1, int z1, boolean future) {
        for (var c : slice.cells()) if (c.x() >= x0 && c.x() <= x1 && c.z() >= z0 && c.z() <= z1
                && overlaps(world, rules, c, y0, y1, future)) return true;
        return false;
    }
    public boolean permits(WorldPlan world,RoadRules rules,RoadPlan.Cell cell){for(var route:routes)if(WorldRoadPlanner.columnAllowed(world,rules,route.from,route.to,cell.x(),cell.z()))return true;return false;}
    private String digest() {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            out.writeInt(FORMAT);
            out.writeUTF(worldHash);
            out.writeUTF(rulesHash);
            out.writeInt(slices.size());
            for (var slice : slices) {
                out.writeLong(slice.key);
                out.writeInt(slice.codes.length);
                for (int code : slice.codes) out.writeInt(code);
            }
            writeRoutes(out, routes);
            writeRoutes(out, foundingRoutes);
            writeTowers(out, towers);
            for (var provision : provisions) {
                out.writeInt(provision.slices.size());
                for (var slice : provision.slices) {
                    out.writeLong(slice.key);
                    out.writeInt(slice.codes.length);
                    for (int code : slice.codes) out.writeInt(code);
                }
                writeTowers(out, provision.towers);
            }
            out.writeInt(hubs.size());
            for (var h : hubs) {
                out.writeInt(h.x());
                out.writeInt(h.z());
                out.writeInt(h.feet2());
                out.writeInt(h.radius());
                out.writeInt(h.branches());
                out.writeInt(h.terraces().size());
                for (var t : h.terraces()) {
                    out.writeInt(t.minX());
                    out.writeInt(t.maxX());
                    out.writeInt(t.minZ());
                    out.writeInt(t.maxZ());
                    out.writeInt(t.cornerCut());
                    out.writeInt(t.feet2());
                }
                out.writeInt(h.connectors().size());
                for (var conn : h.connectors()) {
                    out.writeInt(conn.minX());
                    out.writeInt(conn.maxX());
                    out.writeInt(conn.minZ());
                    out.writeInt(conn.maxZ());
                    out.writeInt(conn.uphill().get2DDataValue());
                }
            }
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void writeTowers(DataOutputStream out, List<RoadTower> towers) throws IOException {
        out.writeInt(towers.size());
        for (var tower : towers) {
            out.writeInt(tower.x()); out.writeInt(tower.z()); out.writeInt(tower.along().get2DDataValue());
            out.writeInt(tower.width()); out.writeInt(tower.run());
            out.writeInt(tower.entryY()); out.writeInt(tower.exitY()); out.writeBoolean(tower.lift());
        }
    }
    private static void writeRoutes(DataOutputStream out,List<Route> routes)throws IOException{
        out.writeInt(routes.size());
        for(var route:routes){
            out.writeUTF(route.from);out.writeUTF(route.to);out.writeInt(route.width);out.writeUTF(route.sectSite);
            out.writeInt(route.path.length);
            for(int point:route.path)out.writeInt(point);
        }
    }
}
