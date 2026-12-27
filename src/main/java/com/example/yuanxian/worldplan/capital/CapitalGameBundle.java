package com.example.yuanxian.worldplan.capital;

import com.example.yuanxian.worldplan.DecorationColumns;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Production schema, independent of the preview exchange and the legacy single-city catalogue. */
public final class CapitalGameBundle {
    private static final List<String> IDENTITY_KEYS = List.of("schema", "format", "city_id", "region_id",
            "display_name", "layout_family_id", "size", "source_offset", "placement", "terrain", "tiles", "entries", "life");
    public record Entry(String id, int x, int y, int z, String facing) { }
    public record Gate(Entry door, Entry controller) {}
    public record PerimeterCliff(int depth, int bandHeight, List<String> strata, List<String> edges) {}
    public record QianjiOffice(String variant,String name,String scale,Entry entry,Entry board,Entry reader) { }
    public record Household(String home,String work){}
    /** 只读提示消费实际施工的三维范围，不参与选址或世界生成。 */
    public record ManorSite(int x,int y,int z,int width,int height,int depth) {
        public boolean contains(int px,int py,int pz) {
            return px>=x&&px<x+width&&py>=y&&py<y+height&&pz>=z&&pz<z+depth;
        }
    }
    public final String cityId, regionId, displayName, layoutFamily, resource, resourceVersion, manifestHash, bundleHash;
    public final String verticalMode, terrainResource, terrainHash, topBlock, fillBlock, subsurfaceBlock, lifeLayout;
    public final int width, height, depth, anchorY, blendMargin, subsurfaceDepth;
    public final PerimeterCliff perimeterCliff;
    public final List<WorldPlanRules.Tile> tiles;
    public final List<Entry> entries;
    public final Map<String, Gate> gates;
    public final List<CapitalWaystone> waystones;
    public final Optional<ManorSite> manorSite;
    public final QianjiOffice qianji;
    public final List<com.example.yuanxian.estate.EstateDefinition> estates;
    public final List<com.example.yuanxian.housing.HousingPlot> housingPlots;
    public final List<Household> npcHouseholds;
    private final Map<Long, WorldPlanRules.Tile> tileIndex;
    private final short[] topSolid, streetFeet2;
    public final DecorationColumns decorationColumns;
    private final DecorationColumns lampClearColumns;
    private final JsonObject life;

    public CapitalGameBundle(JsonObject frozen) {
        cityId = text(frozen, "city_id"); regionId = text(frozen, "region_id");
        CapitalRegion.fromId(regionId);
        if (!cityId.equals("capital_" + regionId)) throw new IllegalArgumentException("Capital city identity");
        resource = text(frozen, "resource");
        resourceVersion = manifestVersion(cityId, resource);
        manifestHash = hashText(frozen, "manifest_sha256"); bundleHash = hashText(frozen, "bundle_sha256");
        JsonObject root = JsonParser.parseString(new String(readResource(resource, 8 * 1024 * 1024), StandardCharsets.UTF_8)).getAsJsonObject();
        requireManifest(root);
        displayName = text(root, "display_name"); layoutFamily = text(root, "layout_family_id");
        int[] size = point(root.getAsJsonArray("size"));
        width = size[0]; height = size[1]; depth = size[2];
        if (width < 16 || width > 2048 || depth < 16 || depth > 2048 || width % 16 != 0 || depth % 16 != 0 || height < 8 || height > 320)
            throw new IllegalArgumentException("V8 capital dimensions");
        point(root.getAsJsonArray("source_offset")); // provenance only, never applied twice
        waystones = CapitalWaystone.read(root, width, height, depth);
        JsonObject placement = root.getAsJsonObject("placement");
        verticalMode = text(placement, "vertical_mode");
        if (!Set.of("absolute", "sea_relative", "terrain_relative").contains(verticalMode)
                || integer(placement, "rotation_quarters", 0, 0) != 0) throw new IllegalArgumentException("Capital placement semantics");
        anchorY = integer(placement, "anchor_y", -64, 319); blendMargin = integer(placement, "blend_margin", 16, 256);
        if (regionId.equals("zhongzhou") && (!verticalMode.equals("absolute") || anchorY != 0))
            throw new IllegalArgumentException("Zhongzhou requires absolute originY=0");
        JsonObject terrain = root.getAsJsonObject("terrain");
        terrainResource = text(terrain, "resource"); terrainHash = hashText(terrain, "sha256");
        requireTerrainPath(cityId, resourceVersion, terrainResource);
        if (!text(terrain, "encoding").equals("i16le_z_major_top_solid")
                || integer(terrain, "width", width, width) != width || integer(terrain, "depth", depth, depth) != depth)
            throw new IllegalArgumentException("Capital heightfield contract");
        topBlock = blockId(terrain, "top_block"); fillBlock = blockId(terrain, "fill_block");
        subsurfaceBlock = blockId(terrain, "subsurface_block"); subsurfaceDepth = integer(terrain, "subsurface_depth", 0, 16);
        perimeterCliff = readPerimeterCliff(terrain.getAsJsonObject("perimeter_cliff"));
        decorationColumns = new DecorationColumns(width, depth, text(terrain, "decoration_columns"));
        lampClearColumns = terrain.has("lamp_clear_columns")
                ? new DecorationColumns(width, depth, text(terrain, "lamp_clear_columns")) : null;
        byte[] packed = readResource(terrainResource, 16 * 1024 * 1024);
        requireHash(packed, terrainHash, terrainResource);
        topSolid = heights(packed, height - 1);
        streetFeet2 = heights(Base64.getDecoder().decode(text(terrain, "street_feet2")), 2 * height);
        Map<Long, WorldPlanRules.Tile> index = new HashMap<>(); List<WorldPlanRules.Tile> records = new ArrayList<>();
        JsonObject files = new JsonObject(); files.addProperty(terrainResource, terrainHash);
        JsonArray tileData = root.getAsJsonArray("tiles");
        if (tileData.size() > width * depth / 256) throw new IllegalArgumentException("Too many capital tiles");
        for (JsonElement item : tileData) {
            JsonObject tile = item.getAsJsonObject();
            int x = integer(tile, "x", 0, width - 16), z = integer(tile, "z", 0, depth - 16);
            String template = text(tile, "template"), hash = hashText(tile, "sha256");
            requireTilePath(cityId, resourceVersion, template);
            if (x % 16 != 0 || z % 16 != 0)
                throw new IllegalArgumentException("Capital tile coordinates/path");
            var record = new WorldPlanRules.Tile(template, x, z, hash);
            if (index.putIfAbsent(key(x, z), record) != null) throw new IllegalArgumentException("Overlapping capital tiles");
            records.add(record); files.addProperty(templateFile(template), hash);
        }
        tileIndex = Map.copyOf(index); tiles = List.copyOf(records);
        JsonObject identity = new JsonObject(); identity.addProperty("manifest_sha256", manifestHash); identity.add("files", files);
        if (!WorldPlanRules.sha256(WorldPlanRules.canonical(identity)).equals(bundleHash)) throw new IllegalArgumentException("Capital bundle identity mismatch");
        List<Entry> points = new ArrayList<>(); Set<String> entryIds = new HashSet<>();
        JsonArray entryData = root.getAsJsonArray("entries");
        if (entryData.isEmpty() || entryData.size() > 32) throw new IllegalArgumentException("Capital needs bounded entries");
        for (JsonElement item : entryData) {
            JsonObject entry = item.getAsJsonObject(); String id = text(entry, "id");
            int[] pos = localPoint(entry.getAsJsonArray("position"));
            String facing = text(entry, "facing");
            if (!entryIds.add(id) || !Set.of("north", "south", "east", "west").contains(facing)) throw new IllegalArgumentException("Capital entry");
            points.add(new Entry(id, pos[0], pos[1], pos[2], facing));
        }
        entries = List.copyOf(points);
        gates = readGates(root);
        life = root.getAsJsonObject("life").deepCopy();
        lifeLayout = text(life, "layout_id");
        if (!lifeLayout.matches("[a-z0-9_]{1,96}") || life.getAsJsonArray("places").isEmpty() || life.getAsJsonArray("places").size() > 256)
            throw new IllegalArgumentException("Capital life layout");
        Set<String> placeIds = new HashSet<>();
        for (JsonElement item : life.getAsJsonArray("places")) {
            JsonObject place = item.getAsJsonObject(); String id = text(place, "id");
            if (!id.matches("[a-z0-9_]+") || !placeIds.add(id)) throw new IllegalArgumentException("Duplicate capital life place");
            if(!Set.of("rest","work","gather","garden","market","social","entry","cultivate").contains(text(place,"kind")))
                throw new IllegalArgumentException("Capital life place kind");
            localPoint(place.getAsJsonArray("pos")); integer(place, "capacity", 1, 64);
            if (!place.get("block").getAsString().isEmpty()) localPoint(place.getAsJsonArray("block_pos"));
        }
        if(!placeIds.containsAll(Set.of("inn_work","inn_rest","inn_social","guest_west","herbalist_work","herbalist_rest","smith_work","smith_rest")))
            throw new IllegalArgumentException("Capital bundle missing required service slots");
        qianji=readQianji(root);
        manorSite=readManorSite(root);
        var properties = new ArrayList<com.example.yuanxian.estate.EstateDefinition>();
        if (root.has("player_estates")) for (var value : root.getAsJsonArray("player_estates"))
            properties.add(com.example.yuanxian.estate.EstateDefinition.read(value.getAsJsonObject(),width,height,depth));
        if (properties.size()>4 || properties.stream().map(com.example.yuanxian.estate.EstateDefinition::id).distinct().count()!=properties.size())
            throw new IllegalArgumentException("庄园数量或身份无效");
        estates=List.copyOf(properties);
        var housing=new ArrayList<com.example.yuanxian.housing.HousingPlot>();
        if(root.has("player_housing"))for(var value:root.getAsJsonArray("player_housing"))
            housing.add(com.example.yuanxian.housing.HousingPlot.read(value.getAsJsonObject(),width,height,depth));
        if(housing.size()>1)throw new IllegalArgumentException("每城只安排一块街坊留地");
        housingPlots=List.copyOf(housing);
        var households=new ArrayList<Household>();
        if(root.has("npc_households"))for(var e:root.getAsJsonArray("npc_households")){
            var o=e.getAsJsonObject();String home=text(o,"home"),work=text(o,"work");
            if(!placeIds.contains(home)||!placeIds.contains(work))throw new IllegalArgumentException("院宅生活点不存在");
            households.add(new Household(home,work));
        }
        if(households.size()>9||households.stream().map(Household::home).distinct().count()!=households.size())throw new IllegalArgumentException("院宅住户位置重复或过多");
        npcHouseholds=List.copyOf(households);
    }

    public boolean allowsStreetLamp(int x, int z) {
        return lampClearColumns == null || !lampClearColumns.contains(x, z);
    }

    private QianjiOffice readQianji(JsonObject root) {
        var q=root.getAsJsonObject("qianji");
        if(q==null||!text(q,"group").equals("qianji"))throw new IllegalArgumentException("当前主城缺少千机阁署区");
        String variant=text(q,"variant"),name=text(q,"name"),scale=text(q,"scale");
        if(!variant.matches("[a-z0-9_]{1,64}")||!Set.of("compact","large","headquarters").contains(scale))throw new IllegalArgumentException("千机阁分档无效");
        int[] e=localPoint(q.getAsJsonArray("entry"));var board=q.getAsJsonObject("board");
        int[] b=localPoint(board.getAsJsonArray("position")),r=localPoint(board.getAsJsonArray("reader"));
        String facing=text(q,"facing"),boardFacing=text(board,"facing");
        if(!Set.of("north","east","south","west").contains(facing)||!Set.of("north","east","south","west").contains(boardFacing))throw new IllegalArgumentException("千机阁朝向无效");
        int dx=boardFacing.equals("east")?1:boardFacing.equals("west")?-1:0;
        int dz=boardFacing.equals("south")?1:boardFacing.equals("north")?-1:0;
        if(r[0]-b[0]!=dx||b[1]!=r[1]||r[2]-b[2]!=dz)throw new IllegalArgumentException("千机阁任务榜与读者点不相邻");
        var place=life.getAsJsonArray("places").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(p->text(p,"id").equals("jianghu_board")).findFirst().orElseThrow(()->new IllegalArgumentException("千机阁任务榜缺少生活场所绑定"));
        if(!Arrays.equals(b,point(place.getAsJsonArray("block_pos")))||!Arrays.equals(r,point(place.getAsJsonArray("pos"))))throw new IllegalArgumentException("千机阁任务榜绑定不一致");
        return new QianjiOffice(variant,name,scale,new Entry("qianji",e[0],e[1],e[2],facing),new Entry("qianji_board",b[0],b[1],b[2],boardFacing),new Entry("qianji_reader",r[0],r[1],r[2],boardFacing));
    }

    private Optional<ManorSite> readManorSite(JsonObject root) {
        if(!root.has("blueprint")||!root.getAsJsonObject("blueprint").has("manor"))return Optional.empty();
        var data=root.getAsJsonObject("blueprint").getAsJsonObject("manor");
        int[] origin=point(data.getAsJsonArray("origin")),size=point(data.getAsJsonArray("size"));
        int turn=integer(data,"rotation_quarters",0,3),w=turn%2==0?size[0]:size[2],d=turn%2==0?size[2]:size[0];
        // 魔域原样板的地景底部低于城市本地 Y=0；提示只覆盖实际城市体积。
        int bottom=Math.max(0,origin[1]),top=Math.min(height,origin[1]+size[1]);
        if(w<1||size[1]<1||d<1||origin[0]<0||origin[2]<0||bottom>=top
                ||origin[0]+w>width||origin[2]+d>depth)
            throw new IllegalArgumentException("城主府提示范围越出实际城市");
        var bounds=data.getAsJsonArray("bounds");
        if(bounds.size()!=4||bounds.get(0).getAsInt()!=origin[0]||bounds.get(1).getAsInt()!=origin[2]
                ||bounds.get(2).getAsInt()!=origin[0]+w-1||bounds.get(3).getAsInt()!=origin[2]+d-1)
            throw new IllegalArgumentException("城主府提示范围与施工不一致");
        return Optional.of(new ManorSite(origin[0],bottom,origin[2],w,top-bottom,d));
    }

    /** Metadata hash rejects geometry changes but ignores status/provenance-only edits. */
    public void requireManifest(JsonObject root) {
        if (integer(root, "schema", 1, 1) != 1 || !text(root, "format").equals("capital_game_bundle")
                || !text(root, "city_id").equals(cityId) || !text(root, "region_id").equals(regionId)
                || !WorldPlanRules.sha256(identityJson(root)).equals(manifestHash))
            throw new IllegalStateException("Frozen capital manifest differs: " + resource + "; 请恢复此世界匹配的主城资源");
    }
    /** Only explicitly supported resource versions are valid; the bundle schema and identity projection stay unchanged. */
    static String manifestVersion(String cityId, String manifest) {
        requireCityId(cityId);
        for (String version : List.of("v4")) {
            if (manifest.equals("yuanxian:capitals/" + version + "/" + cityId + "/city.json")) return version;
        }
        throw new IllegalArgumentException("主城清单仅允许同城的显式资源版本路径");
    }
    static void requireTerrainPath(String cityId, String version, String terrain) {
        requireCityId(cityId); requireVersion(version);
        if (!terrain.startsWith("yuanxian:capitals/" + version + "/" + cityId + "/")
                || !terrain.matches("yuanxian:[a-z0-9_/.-]+") || terrain.contains(".."))
            throw new IllegalArgumentException("主城地形必须与清单的城 ID 和资源版本一致");
    }
    static void requireTilePath(String cityId, String version, String template) {
        requireCityId(cityId); requireVersion(version);
        if (!template.matches("yuanxian:province_capitals/" + version + "/" + cityId + "/[a-z0-9_]+"))
            throw new IllegalArgumentException("主城切片必须与清单的城 ID 和资源版本一致");
    }
    private static void requireCityId(String cityId) {
        if (!cityId.matches("capital_[a-z0-9_]+")) throw new IllegalArgumentException("主城资源身份不合法");
    }
    private static void requireVersion(String version) {
        if (!Set.of("v4").contains(version)) throw new IllegalArgumentException("主城资源版本不在白名单中");
    }
    public static String identityJson(JsonObject root) {
        JsonObject projection = new JsonObject();
        if(root.has("qianji"))projection.add("qianji",root.get("qianji"));
        if(root.has("player_estates"))projection.add("player_estates",root.get("player_estates"));
        if(root.has("player_housing"))projection.add("player_housing",root.get("player_housing"));
        if(root.has("npc_households"))projection.add("npc_households",root.get("npc_households"));
        for (String key : IDENTITY_KEYS) {
            if (!root.has(key)) throw new IllegalArgumentException("Missing capital field " + key);
            projection.add(key, root.get(key));
        }
        projection.add("placement",pick(root.getAsJsonObject("placement"),"vertical_mode anchor_y rotation_quarters blend_margin"));
        projection.add("terrain",pick(root.getAsJsonObject("terrain"),"resource sha256 encoding width depth top_block fill_block subsurface_block subsurface_depth decoration_columns street_feet2"));
        var terrain = root.getAsJsonObject("terrain");
        if (terrain.has("lamp_clear_columns")) {
            projection.getAsJsonObject("terrain").add("lamp_clear_columns", terrain.get("lamp_clear_columns"));
        }
        projection.add("tiles",pickArray(root.getAsJsonArray("tiles"),"x z template sha256"));
        projection.add("entries",pickArray(root.getAsJsonArray("entries"),"id position facing"));
        if (root.has("waystones")) projection.add("waystones",pickArray(root.getAsJsonArray("waystones"),"id name position facing block"));
        JsonObject life=new JsonObject();life.add("layout_id",root.getAsJsonObject("life").get("layout_id"));
        life.add("places",pickArray(root.getAsJsonObject("life").getAsJsonArray("places"),"id kind pos capacity block block_pos"));
        projection.add("life",life);
        return WorldPlanRules.canonical(projection);
    }
    private static JsonObject pick(JsonObject root,String fields) {
        JsonObject selected=new JsonObject();
        for(String key:fields.split(" ")) {
            if(!root.has(key))throw new IllegalArgumentException("Missing capital identity field "+key);
            selected.add(key,root.get(key));
        }
        return selected;
    }
    private static JsonArray pickArray(JsonArray root,String fields) {
        JsonArray selected=new JsonArray();for(var item:root)selected.add(pick(item.getAsJsonObject(),fields));return selected;
    }
    private Map<String, Gate> readGates(JsonObject root) {
        if (!root.has("city_gates")) return Map.of();
        var result = new HashMap<String, Gate>();
        for (var element : root.getAsJsonArray("city_gates")) {
            var gate = element.getAsJsonObject();
            String id = text(gate, "id"), facing = text(gate, "facing");
            int[] door = localPoint(gate.getAsJsonArray("door"));
            int[] winch = localPoint(gate.getAsJsonArray("controller"));
            var pair = new Gate(new Entry(id, door[0], door[1], door[2], facing),
                    new Entry(id, winch[0], winch[1], winch[2], facing));
            if (!Set.of("north", "south", "east", "west").contains(facing) || result.putIfAbsent(id, pair) != null)
                throw new IllegalArgumentException("城门方向或编号无效：" + id);
        }
        return Map.copyOf(result);
    }

    public JsonObject life() { return life.deepCopy(); }
    private short[] heights(byte[] packed, int maximum) {
        int count = Math.multiplyExact(width, depth);
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] data = gzip.readNBytes(count * Short.BYTES + 1);
            if (data.length != count * Short.BYTES) throw new IllegalArgumentException("主城标高表尺寸不符");
            short[] values = new short[count];
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(values);
            for (short y : values) if (y < 0 || y > maximum) throw new IllegalArgumentException("主城标高越界");
            return values;
        } catch (IOException e) {
            throw new IllegalArgumentException("主城标高表解码失败", e);
        }
    }

    /** 本地脚底高度，以半格计。街道以外的列返回 0。 */
    public int streetFeet2(int x, int z) {
        return x < 0 || z < 0 || x >= width || z >= depth ? 0 : streetFeet2[z * width + x];
    }

    public int topSolid(int x, int z) { return topSolid[Math.clamp(z, 0, depth - 1) * width + Math.clamp(x, 0, width - 1)]; }
    public Optional<WorldPlanRules.Tile> tile(int x, int z) { return Optional.ofNullable(tileIndex.get(key(x, z))); }
    public Entry entrance() { return entries.stream().filter(e -> e.id().equals("main_gate")).findFirst().orElse(entries.getFirst()); }
    private PerimeterCliff readPerimeterCliff(JsonObject cliff) {
        if (cliff == null) return null;
        var edges = cliff.getAsJsonArray("edges").asList().stream().map(JsonElement::getAsString).toList();
        if (edges.size()!=4) throw new IllegalArgumentException("城郊岩层需要四条边缘");
        for (int i=0;i<4;i++) if (edges.get(i).length()!=(i<2?width:depth) || !edges.get(i).matches("[01]+"))
            throw new IllegalArgumentException("城郊岩层边缘范围错误");
        var palette = cliff.getAsJsonArray("strata").asList().stream().map(JsonElement::getAsString).toList();
        if (palette.isEmpty() || palette.size()>8 || palette.stream().anyMatch(id -> !id.matches("minecraft:[a-z0-9_]+")))
            throw new IllegalArgumentException("城郊岩层用料错误");
        return new PerimeterCliff(integer(cliff,"depth",1,32),integer(cliff,"band_height",1,8),palette,edges);
    }
    public static String templateFile(String template) { return "yuanxian:structure/" + template.substring("yuanxian:".length()) + ".nbt"; }
    private int[] localPoint(JsonArray data) {
        int[] p = point(data);
        if (p[0] < 0 || p[0] >= width || p[2] < 0 || p[2] >= depth || p[1] < 1 || p[1] + 1 >= height)
            throw new IllegalArgumentException("Capital entry/life position outside local volume");
        return p;
    }
    private static int[] point(JsonArray array) {
        if (array == null || array.size() != 3) throw new IllegalArgumentException("Capital integer triple");
        int[] p = new int[3];
        for (int i = 0; i < 3; i++) {
            if(!array.get(i).isJsonPrimitive()||!array.get(i).getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("Capital numeric coordinate");
            double n = array.get(i).getAsDouble();
            if (!Double.isFinite(n) || n != StrictMath.rint(n) || n < -30000000 || n > 30000000) throw new IllegalArgumentException("Capital integer coordinate");
            p[i] = (int)n;
        }
        return p;
    }
    private static long key(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }
    public static byte[] readResource(String id, int maximum) {
        if (!id.matches("yuanxian:[a-z0-9_/.-]+") || id.contains("..")) throw new IllegalArgumentException("Capital resource path");
        try (var stream = com.example.yuanxian.resources.BuiltinResources.open("data/yuanxian/" + id.substring("yuanxian:".length()))) {
            if (stream == null) throw new IllegalStateException("Missing frozen capital resource " + id);
            byte[] bytes = stream.readNBytes(maximum + 1);
            if (bytes.length > maximum) throw new IllegalArgumentException("Capital resource too large " + id);
            return bytes;
        } catch (IOException e) { throw new IllegalStateException("Cannot read capital resource " + id, e); }
    }
    public static void requireHash(byte[] bytes, String expected, String name) {
        try {
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            if (!actual.equals(expected)) throw new IllegalStateException("Frozen capital asset differs: " + name + "; 请恢复此世界匹配的主城资源");
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static String blockId(JsonObject root, String key) {
        String id = text(root, key);
        if (!id.matches("[a-z0-9_]+:[a-z0-9_/]+")) throw new IllegalArgumentException("Capital ground block ID");
        return id;
    }
    static String text(JsonObject root, String key) {
        JsonElement e = root.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString() || e.getAsString().isBlank()) throw new IllegalArgumentException("Capital text " + key);
        return e.getAsString();
    }
    private static String hashText(JsonObject root, String key) {
        String hash = text(root, key);
        if (!hash.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Capital SHA-256 " + key);
        return hash;
    }
    static int integer(JsonObject root, String key, int low, int high) {
        JsonElement e = root.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("Capital integer " + key);
        double n = e.getAsDouble();
        if (!Double.isFinite(n) || n != StrictMath.rint(n) || n < low || n > high) throw new IllegalArgumentException("Capital bounds " + key);
        return (int)n;
    }
}
