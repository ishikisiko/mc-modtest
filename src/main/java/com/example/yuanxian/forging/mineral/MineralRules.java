package com.example.yuanxian.forging.mineral;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Bounded search and reaction costs shared by the world features and live blocks. */
public record MineralRules(int host_radius, int frost_length, int seabed_depth, int regrow_chance,
                           int strike_radius, int strike_limit, int amber_chance, int heart_chance,
                           int mother_search) {
    private static final String FILE = "data/yuanxian/forging/mineral_rules.json";

    public MineralRules {
        if (host_radius < 1 || host_radius > 6 || frost_length < 1 || frost_length > 8
                || seabed_depth < 2 || seabed_depth > 96 || regrow_chance < 1
                || strike_radius < 1 || strike_radius > 4 || strike_limit < 1 || strike_limit > 32
                || amber_chance < 1 || heart_chance < 1 || mother_search < 1 || mother_search > 8)
            throw new IllegalArgumentException("Invalid mineral settings");
    }

    private static class Holder {
        static final MineralRules RULES = load();
    }

    public static MineralRules get() {
        return Holder.RULES;
    }

    private static MineralRules load() {
        try (var file = BuiltinResources.open(FILE);
             var reader = new InputStreamReader(Objects.requireNonNull(file, FILE), StandardCharsets.UTF_8)) {
            return Objects.requireNonNull(new Gson().fromJson(reader, MineralRules.class), FILE);
        } catch (IOException error) {
            throw new IllegalStateException("Unable to load " + FILE, error);
        }
    }
}
