package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Content, density and named use positions are immutable within a world. */
public final class LandmarkRules {
    public enum Terrain { LAND, SHORE, SUBMERGED, BRIDGE, LIFT, FROZEN_SHORE, CHASM }
    public enum Layer { BASE, WILD, REGIONAL }

    public record Cell(BlockPos pos, int state) {}
    /** 索道的一座站台。y 为站台地面，出口朝占地外侧，西侧一座的 minX 为 0。 */
    public record Landing(int minX,int minZ,int maxX,int maxZ,int y) {
        boolean west() {return minX==0;}
    }
    public record Form(String id, String name, String region, String biome, boolean travel,
                       Terrain terrain, int width, int depth, BlockPos entry, List<Integer> surface,
                       List<String> palette, List<Cell> blocks, List<Cell> footings, List<Landing> landings,
                       Map<String,BlockPos> markers, int bottom, int top) {
        public int surfaceAt(int x,int z) { return surface.get(z*width+x); }
        public BlockPos marker(String name) { return markers.get(name); }
    }
    public record Regional(List<String> regions, Set<String> biomes) {}
    public record Border(String from, String to) {}
    public record Budget(Map<String,Integer> base, Map<String,Integer> wild, Map<String,Integer> regional) {
        public Map<String,Integer> slots(Layer layer) {
            return switch (layer) {
                case BASE -> base;
                case WILD -> wild;
                case REGIONAL -> regional;
            };
        }
    }

    public static final String RESOURCE="/data/yuanxian/wilderness/landmarks.json";
    public final String hash;
    public final Map<String,Form> forms;
    public final Map<String,Budget> budgets;
    final Map<String, Regional> regional;
    final List<Border> borders;
    final Map<String, Map<BlockPos, String>> inscriptions;
    private final Set<String> roadsideForms;
    private final Set<String> regionForms;
    private final Map<String,Integer> repeatSpacing;
    private final JsonObject terrain;
    private final JsonObject interaction;

    public LandmarkRules(JsonObject reference) {
        if (!reference.keySet().equals(Set.of("sha256"))) throw new IllegalArgumentException("野外结构资源引用无效");
        hash=reference.get("sha256").getAsString();
        JsonObject content;
        try(var stream=LandmarkRules.class.getResourceAsStream(RESOURCE)) {
            if(stream==null) throw new IllegalArgumentException("缺少野外结构模板");
            byte[] bytes=stream.readNBytes(2*1024*1024+1);
            String raw=new String(bytes,StandardCharsets.UTF_8);
            if(bytes.length>2*1024*1024 || !WorldPlanRules.sha256(raw).equals(hash))
                throw new IllegalArgumentException("野外结构模板摘要不一致");
            content=JsonParser.parseString(raw).getAsJsonObject();
        } catch(IOException error) {
            throw new IllegalArgumentException("野外结构模板读取失败",error);
        }
        if (content.get("schema").getAsInt()!=1) throw new IllegalArgumentException("野外结构模板格式无效");
        terrain=content.getAsJsonObject("terrain");
        interaction=content.getAsJsonObject("interaction");
        Map<String,Form> parsed=new LinkedHashMap<>();
        for(var item:content.getAsJsonArray("forms")) {
            Form form=parseForm(item.getAsJsonObject());
            if(parsed.putIfAbsent(form.id(),form)!=null) throw new IllegalArgumentException("重复的野外结构 "+form.id());
        }
        forms=Collections.unmodifiableMap(parsed);
        Map<String, Regional> regions = new LinkedHashMap<>();
        Map<String, Integer> regionalSlots = new LinkedHashMap<>();
        for (var row : content.getAsJsonObject("regional_sites").entrySet()) {
            var rule = row.getValue().getAsJsonObject();
            var hosts = rule.getAsJsonArray("regions").asList().stream().map(v -> v.getAsString()).toList();
            Set<String> biomes = new HashSet<>();
            if (rule.has("biomes")) rule.getAsJsonArray("biomes").forEach(v -> biomes.add("minecraft:" + v.getAsString()));
            Form form = forms.get(row.getKey());
            if (form == null || hosts.isEmpty() || new HashSet<>(hosts).size() != hosts.size()
                    || !hosts.contains(form.region()) || (form.terrain() == Terrain.LAND) == biomes.isEmpty())
                throw new IllegalArgumentException("各州野外结构选址规则无效 " + row.getKey());
            regions.put(row.getKey(), new Regional(hosts, Set.copyOf(biomes)));
            regionalSlots.put(row.getKey(), hosts.size());
        }
        regional = Collections.unmodifiableMap(regions);
        var routes = new ArrayList<Border>();
        var letters = new LinkedHashMap<String, Map<BlockPos, String>>();
        var stele = forms.get("border_stele");
        var cells = new HashSet<BlockPos>();
        for (var cell : stele.blocks()) cells.add(cell.pos());
        for (var row : content.getAsJsonArray("border_routes")) {
            String a = row.getAsJsonArray().get(0).getAsString(), b = row.getAsJsonArray().get(1).getAsString();
            routes.add(new Border(a, b));
            for (String key : List.of(a + ":" + b, b + ":" + a)) {
                Map<BlockPos, String> edits = new LinkedHashMap<>();
                for (var letter : content.getAsJsonObject("inscriptions").getAsJsonArray(key)) {
                    var v = letter.getAsJsonArray();
                    var pos = new BlockPos(v.get(0).getAsInt(), v.get(1).getAsInt(), v.get(2).getAsInt());
                    if (!cells.contains(pos) || edits.putIfAbsent(pos, v.get(3).getAsString()) != null)
                        throw new IllegalArgumentException("州界碑刻字位置无效 " + key);
                }
                if (letters.putIfAbsent(key, Map.copyOf(edits)) != null)
                    throw new IllegalArgumentException("州界碑重复 " + key);
            }
        }
        borders = List.copyOf(routes);
        inscriptions = Map.copyOf(letters);
        regionalSlots.put(stele.id(), borders.size());
        roadsideForms=Set.copyOf(content.getAsJsonArray("roadside_forms").asList().stream().map(v->v.getAsString()).toList());
        if(roadsideForms.stream().anyMatch(id->!forms.containsKey(id)||forms.get(id).terrain()!=Terrain.LAND))
            throw new IllegalArgumentException("沿路结构必须可在陆地择址");
        regionForms=Set.copyOf(content.getAsJsonArray("region_forms").asList().stream().map(v->v.getAsString()).toList());
        if(regionForms.stream().anyMatch(id->!forms.containsKey(id)||forms.get(id).terrain()!=Terrain.LIFT))
            throw new IllegalArgumentException("全州择址目前只支持索道");
        Map<String,Integer> spacing=new LinkedHashMap<>();
        for(var row:content.getAsJsonObject("repeat_spacing").entrySet()){
            int distance=row.getValue().getAsInt();
            if(!forms.containsKey(row.getKey())||distance<terrain("minimum_spacing")||distance>terrain("same_form_spacing"))
                throw new IllegalArgumentException("野外结构重复间距无效 "+row.getKey());
            spacing.put(row.getKey(),distance);
        }
        repeatSpacing=Map.copyOf(spacing);
        Map<String,Budget> limits=new LinkedHashMap<>();
        for(String size:List.of("small","medium","large")) {
            JsonObject budget=content.getAsJsonObject("budgets").getAsJsonObject(size);
            var base=slots(budget.getAsJsonObject("base"));
            var wild=slots(budget.getAsJsonObject("wild"));
            var ordinary = new HashSet<>(forms.keySet());
            ordinary.removeAll(regionalSlots.keySet());
            if(!base.keySet().equals(ordinary) || !ordinary.containsAll(wild.keySet()))
                throw new IllegalArgumentException("野外结构名额与名录不一致");
            limits.put(size,new Budget(base,wild,Collections.unmodifiableMap(regionalSlots)));
        }
        budgets=Map.copyOf(limits);
    }

    private Map<String,Integer> slots(JsonObject json) {
        Map<String,Integer> result=new LinkedHashMap<>();
        for(var row:json.entrySet()) {
            int n=row.getValue().getAsInt();
            if(!forms.containsKey(row.getKey())||n<1||n>8)
                throw new IllegalArgumentException("野外结构落点数量无效 "+row.getKey());
            result.put(row.getKey(),n);
        }
        return Collections.unmodifiableMap(result);
    }

    public Budget budget(int radius) {
        return budgets.get(mapSize(radius));
    }
    public boolean canUseRoadside(Form form) {return roadsideForms.contains(form.id());}
    /** 对应群系里没有合适位置时，可以落在同州其他地方。 */
    public boolean canLeaveBiome(Form form) {return regionForms.contains(form.id());}
    public int repeatSpacing(Form form) {return repeatSpacing.getOrDefault(form.id(),terrain("same_form_spacing"));}
    private static String mapSize(int radius) {return radius<=6000?"small":radius<=8000?"medium":"large";}
    public int terrain(String key) { return terrain.get(key).getAsInt(); }
    public int interaction(String key) { return interaction.get(key).getAsInt(); }

    private static Form parseForm(JsonObject json) {
        String id=json.get("id").getAsString();
        var dimensions=json.getAsJsonArray("size");
        int w=dimensions.get(0).getAsInt(),d=dimensions.get(1).getAsInt();
        if(w<1||w>16||d<1||d>16) throw new IllegalArgumentException("野外结构占地出界 "+id);
        var at=json.getAsJsonArray("entry");
        var entry=BlockPos.containing(at.get(0).getAsDouble(),at.get(1).getAsDouble(),at.get(2).getAsDouble());
        if(entry.getX()<0||entry.getX()>=w||entry.getZ()<0||entry.getZ()>=d)
            throw new IllegalArgumentException("野外结构入口出界 "+id);
        var palette=json.getAsJsonArray("palette").asList().stream().map(v->v.getAsString()).toList();
        var heightRows=json.getAsJsonArray("surface");
        List<Integer> surface=new ArrayList<>(w*d);
        if(heightRows.size()!=d) throw new IllegalArgumentException("野外结构地面采样不全 "+id);
        for(var row:heightRows) {
            if(row.getAsJsonArray().size()!=w) throw new IllegalArgumentException("野外结构地面采样不全 "+id);
            row.getAsJsonArray().forEach(v->surface.add(v.getAsInt()));
        }
        List<Cell> blocks=new ArrayList<>();
        Set<BlockPos> used=new HashSet<>();
        int bottom=0,top=0;
        for(var element:json.getAsJsonArray("blocks")) {
            var block=element.getAsJsonArray();
            var position=new BlockPos(block.get(0).getAsInt(),block.get(1).getAsInt(),block.get(2).getAsInt());
            int state=block.get(3).getAsInt();
            if(position.getX()<0||position.getX()>=w||position.getZ()<0||position.getZ()>=d
                ||position.getY()<-9||position.getY()>40||state<0||state>=palette.size()||!used.add(position))
                throw new IllegalArgumentException("野外结构方块记录无效 "+id);
            bottom=Math.min(bottom,position.getY());top=Math.max(top,position.getY());
            blocks.add(new Cell(position,state));
        }
        List<Cell> footings=new ArrayList<>();
        for(var element:json.getAsJsonArray("footings")) {
            var foot=element.getAsJsonArray();
            var position=new BlockPos(foot.get(0).getAsInt(),foot.get(1).getAsInt(),foot.get(2).getAsInt());
            int state=foot.get(3).getAsInt();
            if(!used.contains(position)||position.getY()>=0||state<0||state>=palette.size())
                throw new IllegalArgumentException("野外结构桩脚记录无效 "+id);
            footings.add(new Cell(position,state));
        }
        List<Landing> landings=new ArrayList<>();
        for(var element:json.getAsJsonArray("landings")) {
            var v=element.getAsJsonArray();
            var pad=new Landing(v.get(0).getAsInt(),v.get(1).getAsInt(),v.get(2).getAsInt(),v.get(3).getAsInt(),v.get(4).getAsInt());
            if(pad.minX()<0||pad.minZ()<0||pad.maxX()>=w||pad.maxZ()>=d||pad.minX()>pad.maxX()||pad.minZ()>pad.maxZ()
                ||pad.west()==(pad.maxX()==w-1))
                throw new IllegalArgumentException("野外结构站台范围无效 "+id);
            landings.add(pad);
        }
        if(landings.isEmpty()==json.get("terrain").getAsString().equals("lift"))
            throw new IllegalArgumentException("索道须写明站台范围 "+id);
        Map<String,BlockPos> markers=new LinkedHashMap<>();
        for(var item:json.getAsJsonObject("markers").entrySet()) {
            var v=item.getValue().getAsJsonArray();
            markers.put(item.getKey(),new BlockPos(v.get(0).getAsInt(),v.get(1).getAsInt(),v.get(2).getAsInt()));
        }
        return new Form(id,json.get("name").getAsString(),json.get("region").getAsString(),
            json.has("biome") ? "yuanxian:"+json.get("biome").getAsString() : "",json.get("kind").getAsString().equals("travel"),
            Terrain.valueOf(json.get("terrain").getAsString().toUpperCase(java.util.Locale.ROOT)),w,d,
            entry,List.copyOf(surface),palette,List.copyOf(blocks),List.copyOf(footings),List.copyOf(landings),Map.copyOf(markers),bottom,top);
    }
}
