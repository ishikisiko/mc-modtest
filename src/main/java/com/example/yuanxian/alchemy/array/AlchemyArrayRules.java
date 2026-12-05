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

    public enum Face { FRONT, BACK, LEFT, RIGHT }

    public record Cell(int x, int y, int z, Role role, Face face, int bay) {
        public boolean modular() { return bay >= 0; }
        public boolean oriented() { return modular() || role == Role.CONTROLLER; }
    }

    private record Layout(int radius, int height, List<Cell> cells) { }
    public static final List<Tier> FORMATIONS = List.of(Tier.BRONZE, Tier.RETURN_FLAME, Tier.CONDENSING);
    private final Map<Tier, Layout> layouts;
    private final Map<String, Tier> recipeTiers;
    private final int lightLevel, assemblyTicks;

    private AlchemyArrayRules(JsonObject root) {
        fields(root, "version", "light_level", "assembly_ticks", "layouts");
        integer(root, "version", 3, 3);
        lightLevel = integer(root, "light_level", 0, 15);
        assemblyTicks = integer(root, "assembly_ticks", 1, 100);
        var configuredLayouts = new EnumMap<Tier, Layout>(Tier.class);
        var configuredRecipes = new HashMap<String, Tier>();
        var forms = root.getAsJsonObject("layouts");
        fields(forms, "bronze", "return_flame", "condensing");
        for (Tier tier : FORMATIONS) {
            var form = forms.getAsJsonObject(tier.name().toLowerCase(Locale.ROOT));
            fields(form, "radius", "height", "recipes", "cells");
            int radius = integer(form, "radius", 1, 7);
            int height = integer(form, "height", 1, 14);
            var cells = parseCells(form.getAsJsonArray("cells"), radius, height);
            configuredLayouts.put(tier, new Layout(radius, height, cells));
            for (JsonElement value : form.getAsJsonArray("recipes")) {
                String id = value.getAsString();
                if (AlchemyRules.get().recipe(id).isEmpty() || configuredRecipes.putIfAbsent(id, tier) != null)
                    throw new IllegalArgumentException("Unknown or duplicate array recipe " + id);
            }
        }
        for (var recipe : AlchemyRules.get().recipes()) {
            if (recipe.stageBreakthrough() && !configuredRecipes.containsKey(recipe.id()))
                throw new IllegalArgumentException("Missing array tier for stage breakthrough recipe " + recipe.id());
        }
        layouts = Map.copyOf(configuredLayouts);
        recipeTiers = Map.copyOf(configuredRecipes);
    }

    private static List<Cell> parseCells(JsonArray source, int radius, int height) {
        var parsed = new ArrayList<Cell>();
        var seen = new HashSet<String>();
        int bays = 0, controllers = 0;
        for (JsonElement value : source) {
            JsonObject c = value.getAsJsonObject();
            fields(c, "x", "y", "z", "role", "face", "bay");
            int x = integer(c, "x", -radius, radius);
            int y = integer(c, "y", -1, height);
            int z = integer(c, "z", 0, radius * 2);
            int bay = integer(c, "bay", -1, 15);
            var role = Role.valueOf(c.get("role").getAsString().toUpperCase(Locale.ROOT));
            var face = Face.valueOf(c.get("face").getAsString().toUpperCase(Locale.ROOT));
            if (!seen.add(x + "," + y + "," + z)) throw new IllegalArgumentException("Duplicate array cell");
            if (role == Role.CONTROLLER) {
                if (x != 0 || y != 0 || z != 0 || face != Face.FRONT)
                    throw new IllegalArgumentException("Invalid array controller");
                controllers++;
            }
            if (bay >= 0) {
                if (role == Role.CASING || role == Role.CONTROLLER || role == Role.AIR || (bays & 1 << bay) != 0)
                    throw new IllegalArgumentException("Invalid array bay");
            } else if (role.port() || role == Role.VENT) {
                throw new IllegalArgumentException("Array outlet requires a replaceable bay");
            }
            if (bay >= 0) bays |= 1 << bay;
            parsed.add(new Cell(x, y, z, role, face, bay));
        }
        if (controllers != 1 || bays == 0 || (bays & (bays + 1)) != 0)
            throw new IllegalArgumentException("Incomplete array layout");
        return List.copyOf(parsed);
    }

    private static int integer(JsonObject o,String name,int min,int max) {
        JsonElement e=o.get(name);if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(name);
        int n=e.getAsBigDecimal().intValueExact();
        if(n<min||n>max) throw new IllegalArgumentException(name); return n;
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
    public List<Cell> cells() { return cells(Tier.BRONZE); }
    public List<Cell> cells(Tier tier) { return tier == Tier.NONE ? List.of() : layouts.get(tier).cells(); }
    public int radius(Tier tier) { return layouts.get(tier).radius(); }
    public int height(Tier tier) { return layouts.get(tier).height(); }
    public Tier tier(String recipe) { return recipeTiers.getOrDefault(recipe, Tier.BRONZE); }
    public int lightLevel() { return lightLevel; }
    public int assemblyTicks() { return assemblyTicks; }
}
