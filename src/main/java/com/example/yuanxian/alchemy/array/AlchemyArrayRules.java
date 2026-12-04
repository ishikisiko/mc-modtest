package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bundled immutable layout and presentation tuning; recipe economics remain in AlchemyRules. */
public final class AlchemyArrayRules {
    public enum Role {
        AIR, CONTROLLER, CASING, INPUT, OUTPUT, FUEL, VENT, RETORT, RETURN_PIPE, CONDENSER, SORTING_TRAY;

        public boolean port() {
            return this == INPUT || this == OUTPUT || this == FUEL || this == RETORT || this == SORTING_TRAY;
        }

        public boolean output() { return this == OUTPUT || this == SORTING_TRAY; }
    }

    public enum Tier {
        NONE, BRONZE, RETURN_FLAME, CONDENSING;

        public boolean supports(Tier required) { return ordinal() >= required.ordinal(); }
    }

    public record Cell(int x, int y, int z, Role role) { }
    private final List<Cell> cells;
    private final List<Cell> allCells;
    private final Map<Tier, List<Cell>> additions;
    private final Map<String, Tier> recipeTiers;
    private final int smokeIntervalTicks, lightLevel, assemblyTicks;
    private final double ringSpeedDegrees, coreSpeedDegrees, coreBob;
    private AlchemyArrayRules(JsonObject root) {
        fields(root,"version","smoke_interval_ticks","light_level","ring_speed_degrees",
                "assembly_ticks","core_speed_degrees","core_bob","cells","bronze_recipes","expansions");
        integer(root,"version",2,2);
        smokeIntervalTicks=integer(root,"smoke_interval_ticks",1,200);
        lightLevel=integer(root,"light_level",0,15);
        ringSpeedDegrees=decimal(root,"ring_speed_degrees",0,20,false);
        assemblyTicks=integer(root,"assembly_ticks",1,100);
        coreSpeedDegrees=decimal(root,"core_speed_degrees",0,20,true);
        coreBob=decimal(root,"core_bob",0,0.25,true);
        Set<String> seen = new HashSet<>();
        cells = parseCells(root.getAsJsonArray("cells"), 1, seen);
        requireRoles(cells, Map.of(Role.CASING, 21, Role.AIR, 1, Role.CONTROLLER, 1, Role.INPUT, 1,
                Role.OUTPUT, 1, Role.FUEL, 1, Role.VENT, 1));
        if (!cells.contains(new Cell(0, 0, 0, Role.CONTROLLER))
                || !cells.contains(new Cell(0, 0, 1, Role.AIR))
                || !cells.contains(new Cell(-1, 0, 1, Role.INPUT))
                || !cells.contains(new Cell(1, -1, 1, Role.OUTPUT))
                || !cells.contains(new Cell(0, 0, 2, Role.FUEL))
                || !cells.contains(new Cell(0, 1, 1, Role.VENT)))
            throw new IllegalArgumentException("Invalid base alchemy ports or core");
        JsonObject expansions = root.getAsJsonObject("expansions");
        fields(expansions, "return_flame", "condensing");
        var extraCells = new EnumMap<Tier, List<Cell>>(Tier.class);
        var configuredRecipes = new HashMap<String, Tier>();
        for (JsonElement value : root.getAsJsonArray("bronze_recipes")) {
            String id = value.getAsString();
            if (AlchemyRules.get().recipe(id).isEmpty() || configuredRecipes.putIfAbsent(id, Tier.BRONZE) != null)
                throw new IllegalArgumentException("Unknown or duplicate array recipe " + id);
        }
        var complete = new ArrayList<>(cells);
        for (Tier tier : List.of(Tier.RETURN_FLAME, Tier.CONDENSING)) {
            JsonObject expansion = expansions.getAsJsonObject(tier.name().toLowerCase(Locale.ROOT));
            fields(expansion, "cells", "recipes");
            List<Cell> extra = parseCells(expansion.getAsJsonArray("cells"), tier.ordinal(), seen);
            requireRoles(extra, tier == Tier.RETURN_FLAME ? Map.of(Role.CASING, 12, Role.RETORT, 2, Role.RETURN_PIPE, 2)
                    : Map.of(Role.CASING, 18, Role.CONDENSER, 4, Role.SORTING_TRAY, 2));
            Role pair = tier == Tier.RETURN_FLAME ? Role.RETORT : Role.SORTING_TRAY;
            if (extra.stream().filter(c -> c.role() == pair && c.x() > 0).count() != 1
                    || extra.stream().filter(c -> c.role() == pair && c.x() < 0).count() != 1)
                throw new IllegalArgumentException("Expansion ports must be on opposite sides");
            for (JsonElement value : expansion.getAsJsonArray("recipes")) {
                String id = value.getAsString();
                if (AlchemyRules.get().recipe(id).isEmpty()
                        || configuredRecipes.putIfAbsent(id, tier) != null)
                    throw new IllegalArgumentException("Unknown or duplicate array recipe " + id);
            }
            extraCells.put(tier, extra);
            complete.addAll(extra);
        }
        for (String corridor : List.of("-2,0,1", "2,-1,1", "1,-2,1", "0,0,3", "0,0,-1"))
            if (seen.contains(corridor)) throw new IllegalArgumentException("Blocked array access at " + corridor);
        allCells = List.copyOf(complete);
        additions = Map.copyOf(extraCells);
        for (var recipe : AlchemyRules.get().recipes()) {
            if (recipe.stageBreakthrough() && !configuredRecipes.containsKey(recipe.id()))
                throw new IllegalArgumentException("Missing array tier for stage breakthrough recipe " + recipe.id());
        }
        recipeTiers = Map.copyOf(configuredRecipes);
    }

    private static List<Cell> parseCells(JsonArray source, int radius, Set<String> seen) {
        List<Cell> parsed = new ArrayList<>();
        for (JsonElement value : source) {
            JsonObject c = value.getAsJsonObject();
            fields(c,"x","y","z","role");
            int x = integer(c, "x", -radius, radius);
            int y = integer(c, "y", -1, 1);
            int z = integer(c, "z", 1 - radius, 1 + radius);
            if ((radius > 1 && Math.max(Math.abs(x), Math.abs(z - 1)) != radius)
                    || !seen.add(x + "," + y + "," + z)) throw new IllegalArgumentException("Invalid array cell");
            parsed.add(new Cell(x, y, z, Role.valueOf(c.get("role").getAsString().toUpperCase(Locale.ROOT))));
        }
        parsed.sort(Comparator.comparingInt(Cell::y).thenComparingInt(Cell::z).thenComparingInt(Cell::x));
        return List.copyOf(parsed);
    }

    private static void requireRoles(List<Cell> cells, Map<Role, Integer> expected) {
        var counts = new EnumMap<Role, Integer>(Role.class);
        cells.forEach(c -> counts.merge(c.role(), 1, Integer::sum));
        if (!counts.equals(expected)) throw new IllegalArgumentException("Invalid array role counts");
    }
    private static int integer(JsonObject o,String name,int min,int max) {
        JsonElement e=o.get(name);if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(name);
        int n=e.getAsBigDecimal().intValueExact();
        if(n<min||n>max) throw new IllegalArgumentException(name); return n;
    }
    private static double decimal(JsonObject o,String name,double min,double max,boolean allowMin) {
        JsonElement e=o.get(name);if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(name);
        double n=e.getAsDouble();
        if(!Double.isFinite(n)||n<min||n>max||(!allowMin&&n==min)) throw new IllegalArgumentException(name); return n;
    }
    private static class Holder { static final AlchemyArrayRules INSTANCE=load(); }
    public static AlchemyArrayRules get(){return Holder.INSTANCE;}
    private static AlchemyArrayRules load() {
        try(InputStream stream=AlchemyArrayRules.class.getResourceAsStream("/data/yuanxian/alchemy/array.json")) {
            if(stream==null) throw new IllegalStateException("Missing alchemy array rules");
            return parse(new InputStreamReader(stream,StandardCharsets.UTF_8));
        } catch(IOException e){throw new IllegalStateException(e);}
    }
    public static AlchemyArrayRules parse(Reader reader){
        try(JsonReader json=new JsonReader(reader)){
            json.setLenient(false);JsonElement root=read(json,0);if(json.peek()!=JsonToken.END_DOCUMENT)throw new IllegalArgumentException("Trailing array JSON");
            return new AlchemyArrayRules(root.getAsJsonObject());
        }catch(IOException|IllegalStateException|ArithmeticException e){throw new IllegalArgumentException("Invalid array JSON",e);}
    }
    private static JsonElement read(JsonReader reader,int depth)throws IOException{
        if(depth>8)throw new IllegalArgumentException("Array JSON too deep");
        return switch(reader.peek()){
            case BEGIN_OBJECT->{reader.beginObject();JsonObject obj=new JsonObject();while(reader.hasNext()){String key=reader.nextName();if(obj.has(key))throw new IllegalArgumentException("Duplicate key "+key);obj.add(key,read(reader,depth+1));}reader.endObject();yield obj;}
            case BEGIN_ARRAY->{reader.beginArray();JsonArray a=new JsonArray();while(reader.hasNext())a.add(read(reader,depth+1));reader.endArray();yield a;}
            case NUMBER->new JsonPrimitive(new java.math.BigDecimal(reader.nextString()));
            case STRING->new JsonPrimitive(reader.nextString());
            default->throw new IllegalArgumentException("Unexpected array JSON token");
        };
    }
    private static void fields(JsonObject obj,String... expected){if(!obj.keySet().equals(Set.of(expected)))throw new IllegalArgumentException("Unexpected array fields");}
    public List<Cell> cells(){return cells;}
    public List<Cell> allCells() { return allCells; }
    public List<Cell> cells(Tier tier) {
        return switch (tier) {
            case NONE -> List.of();
            case BRONZE -> cells;
            case RETURN_FLAME -> allCells.subList(0, cells.size() + additions.get(tier).size());
            case CONDENSING -> allCells;
        };
    }
    public List<Cell> additions(Tier tier) { return tier == Tier.BRONZE ? cells : additions.getOrDefault(tier, List.of()); }
    public Tier tier(Cell cell) {
        int radius = Math.max(Math.abs(cell.x()), Math.abs(cell.z() - 1));
        return radius <= 1 ? Tier.BRONZE : Tier.values()[radius];
    }
    public Tier tier(String recipe) { return recipeTiers.getOrDefault(recipe, Tier.BRONZE); }
    public int smokeIntervalTicks(){return smokeIntervalTicks;}
    public int lightLevel(){return lightLevel;}
    public double ringSpeedDegrees(){return ringSpeedDegrees;}
    public int assemblyTicks(){return assemblyTicks;}
    public double coreSpeedDegrees(){return coreSpeedDegrees;}
    public double coreBob(){return coreBob;}
}
