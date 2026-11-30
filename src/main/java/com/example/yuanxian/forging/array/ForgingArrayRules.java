package com.example.yuanxian.forging.array;

import com.google.gson.*;
import com.google.gson.stream.*;
import net.minecraft.network.chat.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** One layout definition is used by formation, collision and the blueprint. */
public final class ForgingArrayRules {
    public enum Role {
        AIR, CONTROLLER, FOUNDATION, CASING, HEARTH, PYLON,
        FIRE_SEAT, FIRE_BOX, STAR_COLUMN, BALANCE_BEAM
    }

    public enum Tier {
        NONE, BASE, CONDENSED, STELLAR;

        public static final List<Tier> FORMED = List.of(BASE, CONDENSED, STELLAR);
        private static final Tier[] BY_ID = values();

        public String id() { return name().toLowerCase(Locale.ROOT); }
        public String meshFile() { return "formed_mesh" + (this == BASE ? "" : "_" + id()) + ".json"; }
        public Component label() { return Component.translatable("forging.yuanxian.array.tier." + id()); }
        public boolean atLeast(Tier other) { return ordinal() >= other.ordinal(); }
        public Tier next() { return BY_ID[Math.min(ordinal() + 1, STELLAR.ordinal())]; }
        public Tier lower() { return BY_ID[Math.max(0, ordinal() - 1)]; }
        public static Tier byIndex(int index) {
            return index >= 0 && index < BY_ID.length ? BY_ID[index] : NONE;
        }
    }

    public record Cell(int x, int y, int z, Role role) { }
    public record IndexedCell(int index, Cell cell) { }
    public record Layout(int radius, int top, List<Cell> cells, List<IndexedCell> additions) { }

    public static final int CENTER_Z = 2;
    private final Map<Tier, Layout> layouts = new EnumMap<>(Tier.class);
    private final int duration, light, particleInterval;
    private final double ringSpeed, bob;

    private ForgingArrayRules(JsonObject root) {
        fields(root, "version", "duration_ticks", "light_level", "particle_interval_ticks",
                "ring_degrees_per_tick", "item_bob", "cells", "expansions");
        integer(root, "version", 2, 2);
        duration = integer(root, "duration_ticks", 1, 30000);
        light = integer(root, "light_level", 0, 15);
        particleInterval = integer(root, "particle_interval_ticks", 1, 200);
        ringSpeed = decimal(root, "ring_degrees_per_tick", 0, 10);
        bob = decimal(root, "item_bob", 0, .2);
        var placed = new HashMap<Position, Role>();
        for (var element : root.getAsJsonArray("cells")) {
            var cell = cell(element.getAsJsonObject(), 2, 3);
            if (cell.role().ordinal() > Role.PYLON.ordinal()) throw new IllegalArgumentException("Invalid base role");
            add(placed, cell);
        }
        if (placed.size() != 125 || placed.get(new Position(0, 0, 0)) != Role.CONTROLLER
                || Collections.frequency(placed.values(), Role.CONTROLLER) != 1
                || Collections.frequency(placed.values(), Role.HEARTH) != 1
                || Collections.frequency(placed.values(), Role.PYLON) != 4) {
            throw new IllegalArgumentException("Invalid base array");
        }
        layouts.put(Tier.BASE, build(placed, 2, 3, null));
        var expansions = root.getAsJsonObject("expansions");
        fields(expansions, Tier.CONDENSED.id(), Tier.STELLAR.id());
        for (var tier : List.of(Tier.CONDENSED, Tier.STELLAR)) {
            var spec = expansions.getAsJsonObject(tier.id());
            fields(spec, "radius", "top", "parts");
            var prior = layouts.get(tier.lower());
            int radius = integer(spec, "radius", prior.radius() + 1, prior.radius() + 1);
            int top = integer(spec, "top", prior.top(), 4);
            for (var entry : spec.getAsJsonArray("parts")) {
                var cell = cell(entry.getAsJsonObject(), radius, top);
                boolean onRing = Math.max(Math.abs(cell.x()), Math.abs(cell.z() - CENTER_Z)) == radius;
                boolean allowed = cell.y() == -1 ? cell.role() == Role.FOUNDATION
                        : tier == Tier.CONDENSED ? cell.role() == Role.FIRE_SEAT || cell.role() == Role.FIRE_BOX
                        : cell.role() == Role.STAR_COLUMN || cell.role() == Role.BALANCE_BEAM;
                if (!onRing || !allowed) throw new IllegalArgumentException("Invalid expansion part " + cell);
                add(placed, cell);
            }
            layouts.put(tier, build(placed, radius, top, prior));
        }
    }

    private record Position(int x, int y, int z) { }

    private static Layout build(Map<Position, Role> parts, int radius, int top, Layout prior) {
        var cells = new ArrayList<Cell>();
        var additions = new ArrayList<IndexedCell>();
        for (int y = -1; y <= top; y++) {
            for (int z = CENTER_Z - radius; z <= CENTER_Z + radius; z++) {
                for (int x = -radius; x <= radius; x++) {
                    var role = parts.getOrDefault(new Position(x, y, z), Role.AIR);
                    if (y == -1 && role != Role.FOUNDATION) throw new IllegalArgumentException("Incomplete array floor");
                    var cell = new Cell(x, y, z, role);
                    if (prior == null || y > prior.top()
                            || Math.max(Math.abs(x), Math.abs(z - CENTER_Z)) > prior.radius()) {
                        additions.add(new IndexedCell(cells.size(), cell));
                    }
                    cells.add(cell);
                }
            }
        }
        return new Layout(radius, top, List.copyOf(cells), List.copyOf(additions));
    }

    private static void add(Map<Position, Role> parts, Cell cell) {
        if (parts.putIfAbsent(new Position(cell.x(), cell.y(), cell.z()), cell.role()) != null) {
            throw new IllegalArgumentException("Duplicate array position " + cell);
        }
    }

    private static Cell cell(JsonObject obj, int radius, int top) {
        fields(obj, "x", "y", "z", "role");
        return new Cell(integer(obj, "x", -radius, radius), integer(obj, "y", -1, top),
                integer(obj, "z", CENTER_Z - radius, CENTER_Z + radius),
                Role.valueOf(obj.get("role").getAsString().toUpperCase(Locale.ROOT)));
    }

    private static void fields(JsonObject obj, String... allowed) {
        if (!obj.keySet().equals(Set.of(allowed))) throw new IllegalArgumentException("Unexpected forging array fields");
    }

    private static int integer(JsonObject obj, String key, int min, int max) {
        var value = obj.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(key);
        int n = value.getAsBigDecimal().intValueExact();
        if (n < min || n > max) throw new IllegalArgumentException(key);
        return n;
    }

    private static double decimal(JsonObject obj, String key, double min, double max) {
        var value = obj.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(key);
        double n = value.getAsDouble();
        if (!Double.isFinite(n) || n < min || n > max) throw new IllegalArgumentException(key);
        return n;
    }

    public static ForgingArrayRules parse(Reader reader) {
        try (var json = new JsonReader(reader)) {
            json.setLenient(false);
            var root = read(json, 0);
            if (json.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing JSON");
            return new ForgingArrayRules(root.getAsJsonObject());
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Invalid forging array rules", error);
        }
    }

    private static JsonElement read(JsonReader reader, int depth) throws IOException {
        if (depth > 8) throw new IllegalArgumentException("JSON too deep");
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                reader.beginObject();
                var obj = new JsonObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (obj.has(key)) throw new IllegalArgumentException("Duplicate key " + key);
                    obj.add(key, read(reader, depth + 1));
                }
                reader.endObject();
                yield obj;
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                var array = new JsonArray();
                while (reader.hasNext()) array.add(read(reader, depth + 1));
                reader.endArray();
                yield array;
            }
            case NUMBER -> new JsonPrimitive(new java.math.BigDecimal(reader.nextString()));
            case STRING -> new JsonPrimitive(reader.nextString());
            default -> throw new IllegalArgumentException("Unexpected JSON token");
        };
    }

    private static class Holder { static final ForgingArrayRules INSTANCE = load(); }
    public static ForgingArrayRules get() { return Holder.INSTANCE; }

    private static ForgingArrayRules load() {
        try (var stream = ForgingArrayRules.class.getResourceAsStream("/data/yuanxian/forging/array.json")) {
            if (stream == null) throw new IllegalStateException("Missing forging array rules");
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public Layout layout(Tier tier) { return Objects.requireNonNull(layouts.get(tier)); }
    public List<Cell> cells() { return layout(Tier.BASE).cells(); }
    public int duration() { return duration; }
    public int light() { return light; }
    public int particleInterval() { return particleInterval; }
    public double ringSpeed() { return ringSpeed; }
    public double bob() { return bob; }
}
