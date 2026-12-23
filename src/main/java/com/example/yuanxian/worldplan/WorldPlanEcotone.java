package com.example.yuanxian.worldplan;

import com.google.gson.*;
import java.util.*;
import java.util.function.BiFunction;

/** Transitions apply only where a bounded local probe finds a configured incompatible
 * neighbour. Probes always read the original land cells,
 * so transitions cannot propagate, depend on visit order or consume interiors. */
public final class WorldPlanEcotone {
    private final LandBiomeCells cells;
    private record Transition(String from, Set<String> near, String biome) {}
    public final int radius;
    public final boolean clearSpawnCanopy;
    private final Map<String,String> groups;
    private final Map<String,List<Transition>> transitions;
    private final List<int[]> offsets;
    private final Set<String> biomes;

    public WorldPlanEcotone(JsonObject json, Set<String> requiredBiomes) {
        if(json==null)throw new IllegalArgumentException("V3 requires local ecotone rules");
        JsonElement n=json.get("radius");
        if(n==null||!n.isJsonPrimitive()||!n.getAsJsonPrimitive().isNumber()||!Double.isFinite(n.getAsDouble())
            ||n.getAsDouble()!=n.getAsInt()||n.getAsInt()<4||n.getAsInt()>64)
            throw new IllegalArgumentException("Ecotone radius must be an integer in [4,64]");
        radius=n.getAsInt();
        JsonElement canopy=json.get("clear_spawn_canopy");
        if(canopy==null||!canopy.isJsonPrimitive()||!canopy.getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException("Missing canopy rule");
        clearSpawnCanopy=canopy.getAsBoolean();
        Map<String,String> mapping=new HashMap<>();Set<String> groupIds=new HashSet<>();
        for(var e:json.getAsJsonObject("groups").entrySet()){
            groupIds.add(e.getKey());
            for(var value:e.getValue().getAsJsonArray()){
                String id=biomeId(value);
                if(mapping.put(id,e.getKey())!=null)throw new IllegalArgumentException("Duplicate ecotone biome "+id);
            }
        }
        if(!mapping.keySet().containsAll(requiredBiomes))throw new IllegalArgumentException("Ecotone groups must cover all original biomes");
        cells = new LandBiomeCells(json.getAsJsonObject("land_cells"));
        cells.variants.forEach((base, variant) -> {
            String climate = mapping.get(base);
            if (climate == null || !climate.equals(mapping.getOrDefault(variant, climate)))
                throw new IllegalArgumentException("群系变体缺少对应气候组 " + base + " -> " + variant);
            mapping.put(variant, climate);
        });
        groups=Map.copyOf(mapping);List<Transition> rules=new ArrayList<>();Set<String> outputs=new HashSet<>(cells.variants.values());Set<String> pairs=new HashSet<>();
        for(var value:json.getAsJsonArray("transitions")){
            JsonObject o=value.getAsJsonObject();String from=o.get("from").getAsString();Set<String> near=new HashSet<>();
            if(!groupIds.contains(from))throw new IllegalArgumentException("Unknown ecotone source group");
            for(var g:o.getAsJsonArray("near")){
                String peer=g.getAsString();
                if(!groupIds.contains(peer)||peer.equals(from)||!pairs.add(from+":"+peer))throw new IllegalArgumentException("Invalid ecotone peer");
                near.add(peer);
            }
            if(near.isEmpty())throw new IllegalArgumentException("Empty ecotone transition");
            String result=biomeId(o.get("biome"));outputs.add(result);rules.add(new Transition(from,Set.copyOf(near),result));
        }
        transitions=rules.stream().collect(java.util.stream.Collectors.groupingBy(Transition::from));
        biomes=Set.copyOf(outputs);
        int d=(int)StrictMath.floor(radius/StrictMath.sqrt(2));
        offsets=List.of(new int[]{radius,0},new int[]{-radius,0},new int[]{0,radius},new int[]{0,-radius},
            new int[]{d,d},new int[]{d,-d},new int[]{-d,d},new int[]{-d,-d});
    }
    public Set<String> biomes(){return biomes;}
    String landBiome(long seed, WorldPlanRules.Profile profile, int x, int z) {
        return cells.biome(seed, profile, x, z);
    }
    public String group(String biome){return Objects.requireNonNull(groups.get(biome),"Unclassified source biome "+biome);}
    public String apply(int x,int z,String original,BiFunction<Integer,Integer,String> source){
        var eligible = transitions.get(group(original));
        if (eligible == null) return original;
        // 多个邻区同时匹配时按配置顺序选取。后续探针只需检查优先级更高的规则。
        int best = eligible.size();
        for (int[] offset : offsets) {
            String neighbour = group(source.apply(x + offset[0], z + offset[1]));
            for (int i = 0; i < best; i++) {
                if (eligible.get(i).near().contains(neighbour)) {
                    if (i == 0) return eligible.getFirst().biome();
                    best = i;
                    break;
                }
            }
        }
        return best == eligible.size() ? original : eligible.get(best).biome();
    }
    private static String biomeId(JsonElement value){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString()||!value.getAsString().matches("minecraft:[a-z0-9_]+"))
            throw new IllegalArgumentException("Invalid ecotone biome ID");
        return value.getAsString();
    }
}
