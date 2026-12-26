package com.example.yuanxian.worldplan.atlas;

import java.util.Base64;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/** 舆图放大后才用到的内容：高程、道路、村落、矿场和占地。坐标都来自存档的冻结规划。 */
public record AtlasDetail(int seaLevel, String heights, List<Road> roads, List<Place> places, List<Area> areas) {
    public static final int MAX_ROADS = 512;
    public static final int MAX_POINTS = 65536;
    public static final int MAX_MARKS = 512;
    public static final AtlasDetail EMPTY = new AtlasDetail(63, "", List.of(), List.of(), List.of());

    public enum PlaceKind { VILLAGE, CAVERN, MINE, WONDER, ARENA }

    /** path 按 x、z 交替排列。 */
    public record Road(boolean trunk, List<Integer> path) {
        public Road {
            path = List.copyOf(path);
            if (path.size() < 4 || path.size() % 2 != 0) throw new IllegalArgumentException("舆图道路缺少端点");
        }
    }

    public record Place(PlaceKind kind, String name, String regionId, int x, int y, int z, String opponent) implements WorldAtlas.Marker {
        public Place(PlaceKind kind,String name,String regionId,int x,int y,int z) {
            this(kind,name,regionId,x,y,z,"");
        }
        @Override public String id() { return kind.name().toLowerCase(java.util.Locale.ROOT) + "_" + x + "_" + z; }
    }

    public record Area(boolean sect, int x, int z, int width, int depth) { }

    public AtlasDetail {
        roads = List.copyOf(roads);
        places = List.copyOf(places);
        areas = List.copyOf(areas);
        if (!heights.isEmpty() && (heights.length() != WorldAtlas.MAX_RASTER_TEXT
                || Base64.getDecoder().decode(heights).length != WorldAtlas.RESOLUTION * WorldAtlas.RESOLUTION))
            throw new IllegalArgumentException("舆图高程尺寸无效");
        if (roads.size() > MAX_ROADS || roads.stream().mapToInt(r -> r.path().size() / 2).sum() > MAX_POINTS
                || places.size() > MAX_MARKS || areas.size() > MAX_MARKS)
            throw new IllegalArgumentException("舆图内容超出上限");
    }

    /** 每格一个字节，直接记录 0–255 的地表高度。 */
    public byte[] heightCells() { return Base64.getDecoder().decode(heights); }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(seaLevel);
        buf.writeUtf(heights, WorldAtlas.MAX_RASTER_TEXT);
        buf.writeCollection(roads, (b, road) -> {
            b.writeBoolean(road.trunk());
            b.writeVarInt(road.path().size());
            int x = 0, z = 0;
            for (int i = 0; i < road.path().size(); i += 2) {
                int nx = road.path().get(i), nz = road.path().get(i + 1);
                b.writeInt(nx - x);
                b.writeInt(nz - z);
                x = nx;
                z = nz;
            }
        });
        buf.writeCollection(places, (b, place) -> {
            b.writeEnum(place.kind());
            b.writeUtf(place.name(), WorldAtlas.MAX_TEXT);
            b.writeUtf(place.regionId(), WorldAtlas.MAX_TEXT);
            b.writeInt(place.x());
            b.writeInt(place.y());
            b.writeInt(place.z());
            if (place.kind() == PlaceKind.ARENA) b.writeUtf(place.opponent(), WorldAtlas.MAX_TEXT);
        });
        buf.writeCollection(areas, (b, area) -> {
            b.writeBoolean(area.sect());
            b.writeInt(area.x());
            b.writeInt(area.z());
            b.writeVarInt(area.width());
            b.writeVarInt(area.depth());
        });
    }

    public static AtlasDetail read(FriendlyByteBuf buf) {
        int sea = buf.readVarInt();
        String heights = buf.readUtf(WorldAtlas.MAX_RASTER_TEXT);
        var roads = buf.readList(b -> {
            boolean trunk = b.readBoolean();
            int size = b.readVarInt();
            if (size < 4 || size > MAX_POINTS * 2) throw new IllegalArgumentException("舆图道路长度越界");
            var path = new java.util.ArrayList<Integer>();
            int x = 0, z = 0;
            for (int i = 0; i < size; i += 2) {
                path.add(x += b.readInt());
                path.add(z += b.readInt());
            }
            return new Road(trunk, path);
        });
        var places = buf.readList(b -> {
            var kind=b.readEnum(PlaceKind.class);
            return new Place(kind,b.readUtf(WorldAtlas.MAX_TEXT),b.readUtf(WorldAtlas.MAX_TEXT),
                    b.readInt(),b.readInt(),b.readInt(),kind==PlaceKind.ARENA ? b.readUtf(WorldAtlas.MAX_TEXT) : "");
        });
        var areas = buf.readList(b -> new Area(b.readBoolean(), b.readInt(), b.readInt(), b.readVarInt(), b.readVarInt()));
        return new AtlasDetail(sea, heights, roads, places, areas);
    }
}
