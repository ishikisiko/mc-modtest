package com.example.yuanxian.combat.runtime;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

public final class CombatTargetingRules {
    private static final String PATH = "/data/yuanxian/combat/targeting.json";

    public enum Mode { MANUAL, SELF, ALLY, CONTACT, RECALL, INHERIT, AIM, PLACE, TRACK, REAIM, SPLIT, GUIDE, LOCK }
    public enum Geometry { TILT, MELEE, INHERIT, REFLECTION, VOLUME, GROUND, SPACE, ENDPOINT, LANDING, NATIVE }

    public record Phase(Set<Mode> modes, Geometry geometry, double height) {
        private static final Phase MANUAL = new Phase(Set.of(Mode.MANUAL), Geometry.NATIVE, 0);

        public Phase {
            modes = Set.copyOf(modes);
        }

        public boolean has(Mode mode) { return modes.contains(mode); }

        public boolean findsEnemy() {
            return has(Mode.AIM) || has(Mode.PLACE) || has(Mode.TRACK) || has(Mode.REAIM)
                    || has(Mode.SPLIT) || has(Mode.GUIDE) || has(Mode.LOCK);
        }

        public boolean tilted() { return geometry == Geometry.TILT || geometry == Geometry.MELEE; }
    }

    public record Tuning(double halfAngle, int guideTicks, double turn) {}
    private record Data(double range, int telegraph, List<Tuning> tuning, Map<ResourceLocation, List<Phase>> rules) {}
    private static final class Bundled { private static final Data DATA = load(); }

    private CombatTargetingRules() {}

    public static double range() { return Bundled.DATA.range(); }
    public static int telegraphTicks() { return Bundled.DATA.telegraph(); }
    public static Tuning tuning(int realm) { return Bundled.DATA.tuning().get(Math.clamp(realm, 0, 4)); }

    public static Phase phase(ResourceLocation skill, int phase) {
        var rules = Bundled.DATA.rules().get(skill);
        return rules != null && phase >= 0 && phase < rules.size() ? rules.get(phase) : Phase.MANUAL;
    }

    private static Data load() {
        try (var resource = CombatTargetingRules.class.getResourceAsStream(PATH)) {
            var root = JsonParser.parseReader(new InputStreamReader(resource, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.get("schema").getAsInt() != 1) throw new IllegalArgumentException("Targeting schema");
            var rows = root.getAsJsonObject("techniques");
            var rules = new HashMap<ResourceLocation, List<Phase>>();
            for (var row : rows.entrySet()) {
                var phases = row.getValue().getAsJsonArray().asList().stream().map(entry -> {
                    var value = entry.getAsJsonObject();
                    var modes = EnumSet.noneOf(Mode.class);
                    for (var mode : value.getAsJsonArray("modes")) modes.add(Mode.valueOf(mode.getAsString().toUpperCase(Locale.ROOT)));
                    return new Phase(modes, Geometry.valueOf(value.get("geometry").getAsString().toUpperCase(Locale.ROOT)),
                            value.has("height") ? value.get("height").getAsDouble() : 0);
                }).toList();
                rules.put(ResourceLocation.fromNamespaceAndPath("yuanxian", row.getKey()), phases);
            }
            var tuning = root.getAsJsonArray("tuning").asList().stream().map(entry -> {
                var row = entry.getAsJsonObject();
                return new Tuning(row.get("half_angle").getAsDouble(), row.get("guide_ticks").getAsInt(), row.get("turn").getAsDouble());
            }).toList();
            if (tuning.size() != 5 || rules.isEmpty()) throw new IllegalArgumentException("Incomplete targeting rules");
            return new Data(root.get("selection_range").getAsDouble(), root.get("telegraph_ticks").getAsInt(),
                    tuning, Map.copyOf(rules));
        } catch (Exception error) {
            throw new IllegalStateException("Cannot load " + PATH, error);
        }
    }
}
