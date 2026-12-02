package com.example.yuanxian.golem;

import com.example.yuanxian.forging.FoundryRules;
import com.google.gson.Gson;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record GolemRules(int local_range, int network_range, List<Map<String, Integer>> upgrades, List<Handle> handles) {
    public record Handle(String id, String name, int grade, double speed, double durability) {
        public FoundryRules.Handle equipmentHandle() {
            return new FoundryRules.Handle(id, name, "minecraft:stick", 1, 1, durability, 1, 0, 0, "none", 0, 0, "#987349");
        }
    }

    public static final GolemRules INSTANCE;
    static {
        try (var stream = Objects.requireNonNull(GolemRules.class.getResourceAsStream("/data/yuanxian/workshop_golem/rules.json"));
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            INSTANCE = new Gson().fromJson(reader, GolemRules.class);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public GolemRules {
        upgrades = upgrades.stream().map(Map::copyOf).toList();
        handles = List.copyOf(handles);
        if (upgrades.size() != 3 || handles.size() != 7 || local_range < 2 || network_range < local_range
                || handles.stream().map(Handle::id).distinct().count() != handles.size()
                || handles.stream().anyMatch(h -> h.grade() < 1 || h.grade() > 4
                    || !Double.isFinite(h.speed()) || h.speed() <= 0 || !Double.isFinite(h.durability()) || h.durability() <= 0))
            throw new IllegalArgumentException("Invalid workshop golem rules");
    }

    public static Handle handle(String id) {
        return INSTANCE.handles.stream().filter(h -> h.id().equals(id)).findFirst().orElse(null);
    }
}
