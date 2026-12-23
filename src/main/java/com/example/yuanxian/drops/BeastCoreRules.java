package com.example.yuanxian.drops;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.random.RandomGenerator;

/** Which element each beast's core carries, and how likely each rarity is at birth. */
public final class BeastCoreRules {
    private static final int MAX_BYTES=64*1024;
    private final Map<String,String> elements;
    private final Set<String> bosses;
    private final List<Integer> weights,bossWeights;

    private BeastCoreRules(Map<String,String> elements,Set<String> bosses,List<Integer> weights,List<Integer> bossWeights) {
        this.elements=Collections.unmodifiableMap(elements);this.bosses=Set.copyOf(bosses);
        this.weights=List.copyOf(weights);this.bossWeights=List.copyOf(bossWeights);
    }
    public static BeastCoreRules bundled(){return Holder.VALUE;}
    private static final class Holder {
        static final BeastCoreRules VALUE=load();
        private static BeastCoreRules load() {
            try(var stream=BuiltinResources.open("data/yuanxian/beast_cores/rules.json")) {
                if(stream==null)throw new IllegalStateException("缺少妖丹规则");
                return parse(new String(stream.readNBytes(MAX_BYTES+1),StandardCharsets.UTF_8));
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    public static BeastCoreRules parse(String text) {
        if(text.length()>MAX_BYTES)throw new IllegalArgumentException("妖丹规则过大");
        var root=JsonParser.parseString(text).getAsJsonObject();
        if(!root.keySet().equals(Set.of("schema","birth_weights","boss_birth_weights","bosses","elements"))
                ||root.get("schema").getAsInt()!=1)throw new IllegalArgumentException("妖丹规则格式错误");
        var known=BeastMaterialRules.bundled().elements();
        Map<String,String> elements=new LinkedHashMap<>();
        for(var row:root.getAsJsonObject("elements").entrySet()) {
            if(!known.contains(row.getKey()))throw new IllegalArgumentException("未知五行："+row.getKey());
            for(var value:row.getValue().getAsJsonArray()) {
                String id=value.getAsString();
                if(!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")||elements.put(id,row.getKey())!=null)
                    throw new IllegalArgumentException("妖丹物种重复或格式错误："+id);
            }
        }
        Set<String> bosses=new LinkedHashSet<>();
        for(var value:root.getAsJsonArray("bosses"))
            if(!elements.containsKey(value.getAsString())||!bosses.add(value.getAsString()))
                throw new IllegalArgumentException("首领缺少五行或重复："+value.getAsString());
        return new BeastCoreRules(elements,bosses,weights(root,"birth_weights"),weights(root,"boss_birth_weights"));
    }
    private static List<Integer> weights(JsonObject root,String key) {
        List<Integer> out=new ArrayList<>();
        for(var value:root.getAsJsonArray(key)) {
            int weight=value.getAsBigDecimal().intValueExact();
            if(weight<0||weight>1_000_000)throw new IllegalArgumentException("妖丹权重超出范围："+key);
            out.add(weight);
        }
        if(out.size()!=BeastMaterialRules.bundled().rarities().size()||out.stream().allMatch(weight->weight==0))
            throw new IllegalArgumentException("妖丹权重须为四项且总和大于零："+key);
        return out;
    }
    public Optional<String> element(String entity){return Optional.ofNullable(elements.get(entity));}
    public Set<String> species(){return elements.keySet();}
    public boolean boss(String entity){return bosses.contains(entity);}
    /** Rarity index of a newborn beast, 0 for common up to 3 for legendary. */
    public int birthRarity(String entity,RandomGenerator random){return pick(boss(entity)?bossWeights:weights,random);}
    static int pick(List<Integer> weights,RandomGenerator random) {
        int selected=random.nextInt(weights.stream().mapToInt(Integer::intValue).sum()),index=0;
        while(selected>=weights.get(index)){selected-=weights.get(index);index++;}
        return index;
    }
}
