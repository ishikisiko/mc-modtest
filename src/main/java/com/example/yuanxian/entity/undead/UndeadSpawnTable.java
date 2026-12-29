package com.example.yuanxian.entity.undead;

import com.example.yuanxian.entity.undead.UndeadRules.Variant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * 多个州共用同一原版群系时，群系刷怪表会列出这些州各自的亡灵。
 * 抽取前把别州款式换成所在州的同类款式，抽中的名额不再因州域不符作废。每组数量按本州款式自己的来，
 * 权重按两边的平均组数折算，出现的总数大致不变。
 */
final class UndeadSpawnTable {
    private record Slot(EntityType<?> type, int weight, int min, int max) {}

    private final UndeadRules rules;
    private final Function<String, EntityType<?>> types;
    private final Map<EntityType<?>, Variant> variants = new HashMap<>();
    // NaturalSpawner 选定位置后会再取一次刷怪表，按对象身份核对抽中的条目，同样的替换须返回同一对象。
    private final Map<Slot, SpawnerData> replacements = new HashMap<>();

    UndeadSpawnTable(UndeadRules rules, Function<String, EntityType<?>> types) {
        this.rules = rules;
        this.types = types;
        for (var variant : rules.variants()) variants.put(types.apply(variant.id()), variant);
    }

    void localize(LevelEvent.PotentialSpawns event, Supplier<Optional<String>> region) {
        String here = null;
        for (var entry : List.copyOf(event.getSpawnerDataList())) {
            var variant = variants.get(entry.type);
            if (variant == null) continue;
            if (here == null) here = region.get().orElse("");
            // 没有州域的地方，两类亡灵都不能出生，直接移出抽取。
            if (!here.isEmpty() && variant.acceptsRegion(here)) continue;
            event.removeSpawnerData(entry);
            rules.local(variant.family(), here).ifPresent(local -> {
                var group = local.data().getAsJsonObject("spawn");
                int min = group.get("min_count").getAsInt(), max = group.get("max_count").getAsInt();
                int weight = Math.max(1, Math.round(entry.getWeight().asInt() * (entry.minCount + entry.maxCount) / (float) (min + max)));
                event.addSpawnerData(replacements.computeIfAbsent(new Slot(types.apply(local.id()), weight, min, max),
                        slot -> new SpawnerData(slot.type(), slot.weight(), slot.min(), slot.max())));
            });
        }
    }
}
