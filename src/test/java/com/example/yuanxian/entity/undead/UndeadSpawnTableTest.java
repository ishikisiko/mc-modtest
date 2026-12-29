package com.example.yuanxian.entity.undead;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class UndeadSpawnTableTest {
    private static final Path DATA = Path.of("src/main/resources/data/yuanxian");
    // 正式实体依赖模组注册。这里用不同的原版怪物类型代表 18 个款式，抽取规则只比较类型身份。
    private static final Map<String, EntityType<?>> TYPES = new HashMap<>();
    private static UndeadRules rules;
    private static UndeadSpawnTable table;

    @BeforeAll static void bootstrap() throws Exception {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (var reader = Files.newBufferedReader(DATA.resolve("wilderness/undead.json"))) { rules = UndeadRules.parse(reader); }
        var stand = BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(t -> t.getCategory() == MobCategory.MONSTER && t != EntityType.ZOMBIE).iterator();
        for (var v : rules.variants()) TYPES.put(v.id(), stand.next());
        table = new UndeadSpawnTable(rules, TYPES::get);
    }

    /** 按正式群系标签和 biome modifier 组出某个原版群系的亡灵条目，另放一条原版僵尸。 */
    private static List<SpawnerData> biome(String biome) throws Exception {
        var entries = new ArrayList<SpawnerData>();
        entries.add(new SpawnerData(EntityType.ZOMBIE, 67, 4, 4));
        for (var v : rules.variants()) {
            var tag = JsonParser.parseString(Files.readString(DATA.resolve("tags/worldgen/biome/has_" + v.id() + ".json"))).getAsJsonObject();
            if (tag.getAsJsonArray("values").asList().stream().noneMatch(b -> b.getAsString().equals(biome))) continue;
            var modifier = JsonParser.parseString(Files.readString(DATA.resolve("neoforge/biome_modifier/add_" + v.id() + "_spawns.json"))).getAsJsonObject();
            for (var item : modifier.getAsJsonArray("spawners")) {
                var row = item.getAsJsonObject();
                entries.add(new SpawnerData(TYPES.get(v.id()), row.get("weight").getAsInt(), row.get("minCount").getAsInt(), row.get("maxCount").getAsInt()));
            }
        }
        return entries;
    }

    private static List<SpawnerData> draw(List<SpawnerData> source, String region) {
        var event = new LevelEvent.PotentialSpawns(null, MobCategory.MONSTER, BlockPos.ZERO, WeightedRandomList.create(source));
        table.localize(event, () -> Optional.ofNullable(region));
        return List.copyOf(event.getSpawnerDataList());
    }

    private static int weight(List<SpawnerData> entries) { return entries.stream().mapToInt(e -> e.getWeight().asInt()).sum(); }
    private static int weight(List<SpawnerData> entries, String id) {
        return weight(entries.stream().filter(e -> e.type == TYPES.get(id)).toList());
    }

    /** 权重乘平均组数，即这一行刷出的数量份额。 */
    private static double share(List<SpawnerData> entries) {
        return entries.stream().mapToDouble(e -> e.getWeight().asInt() * (e.minCount + e.maxCount) / 2.0).sum();
    }
    private static double share(List<SpawnerData> entries, String id) {
        return share(entries.stream().filter(e -> e.type == TYPES.get(id)).toList());
    }

    @Test void sharedForestOnlyOffersLocalVariantsWithTheSameShare() throws Exception {
        var forest = biome("minecraft:forest");
        assertTrue(weight(forest, "donghai_corpse") > 0 && weight(forest, "zhongzhou_corpse") > 0);
        for (String region : List.of("donghuang", "donghai", "zhongzhou")) {
            var drawn = draw(forest, region);
            for (var v : rules.variants()) if (!v.acceptsRegion(region)) assertEquals(0, weight(drawn, v.id()), region + " " + v.id());
            for (String family : List.of("corpse", "bone_archer"))
                assertEquals(share(forest, "donghuang_" + family) + share(forest, "donghai_" + family) + share(forest, "zhongzhou_" + family),
                        share(drawn, region + "_" + family), 3, region);
            assertEquals(weight(forest, "wandering_corpse"), weight(drawn, "wandering_corpse"));
            assertEquals(67, weight(drawn.stream().filter(e -> e.type == EntityType.ZOMBIE).toList()));
        }
    }

    @Test void everyRegionReplacesForeignEntriesInEveryTaggedBiome() throws Exception {
        for (String biome : List.of("minecraft:plains", "minecraft:meadow", "minecraft:dark_forest", "minecraft:badlands",
                "minecraft:taiga", "minecraft:jungle", "minecraft:beach")) {
            var source = biome(biome);
            for (String region : UndeadRules.REGIONS) {
                if (region.equals("common")) continue;
                var drawn = draw(source, region);
                assertEquals(share(source), share(drawn), 8, biome + " " + region);
                for (var v : rules.variants()) if (!v.acceptsRegion(region)) assertEquals(0, weight(drawn, v.id()), biome + " " + region);
            }
        }
    }

    /** 原版在落点处重新取表，用 contains 核对抽中的条目；该条目没有重写 equals。 */
    @Test void repeatedLookupsReturnTheSameReplacementObjects() throws Exception {
        var forest = biome("minecraft:forest");
        var first = draw(forest, "donghuang");
        var second = draw(forest, "donghuang");
        for (var entry : first) assertTrue(second.stream().anyMatch(e -> e == entry), entry.toString());
    }

    @Test void placesWithoutARegionKeepOnlyOtherMonsters() throws Exception {
        var drawn = draw(biome("minecraft:forest"), null);
        assertEquals(1, drawn.size());
        assertSame(EntityType.ZOMBIE, drawn.getFirst().type);
    }

    @Test void untouchedTablesSkipTheRegionLookup() {
        var source = List.of(new SpawnerData(EntityType.ZOMBIE, 67, 4, 4));
        var event = new LevelEvent.PotentialSpawns(null, MobCategory.MONSTER, BlockPos.ZERO, WeightedRandomList.create(source));
        table.localize(event, () -> { throw new AssertionError("没有亡灵条目时不应查询州域"); });
        assertEquals(source, event.getSpawnerDataList());
    }
}
