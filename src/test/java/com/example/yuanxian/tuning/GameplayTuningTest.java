package com.example.yuanxian.tuning;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.cultivation.fate.HerbalLoreRuntime;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.data.SimResources;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameplayTuningTest {
    private static TuningPayload original;

    @BeforeAll static void start() throws Exception {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        original = TuningPayload.read(BuiltinResources::open);
    }

    @AfterEach void reset() {
        GameplayTuning.disconnect();
    }

    private static void edit(Map<String, String> docs, String file, Consumer<JsonObject> change) {
        var json = JsonParser.parseString(docs.get(file)).getAsJsonObject();
        change.accept(json);
        docs.put(file, json.toString());
    }

    @Test void sameApprovedRecipesReachPlayerNpcAndPricesAcrossWire() {
        var docs = new HashMap<>(original.documents());
        edit(docs, AlchemyRules.RESOURCE, json -> {
            var first = json.getAsJsonArray("recipes").get(0).getAsJsonObject();
            first.addProperty("duration_ticks", 320);
            first.addProperty("output_count", 3);
        });
        edit(docs, TuningPayload.ORDERS, json -> json.addProperty("pillRetailRate", 130));
        var before = DingCrafting.recipes().getFirst().ingredients();
        int diamonds = before.get("minecraft:diamond") + 1;
        edit(docs, ForgingRules.RESOURCE, json -> json.getAsJsonArray("recipes").get(0).getAsJsonObject()
                .getAsJsonObject("costs").addProperty("minecraft:diamond", diamonds));
        edit(docs, WorkshopRules.RESOURCE, json -> json.getAsJsonObject("operation_ticks").addProperty("quench", 41));
        edit(docs, KitchenRules.RESOURCE, json -> json.getAsJsonArray("meals").get(0).getAsJsonObject().addProperty("ticks", 162));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            TuningPayload.CODEC.encode(buffer, new TuningPayload(docs));
            GameplayTuning.receive(TuningPayload.CODEC.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
        var recipe = AlchemyRules.get().recipe("huiling").orElseThrow();
        var trade = SimResources.trade();
        var npc = trade.professions().recipes().stream().filter(r -> r.id().equals(recipe.id())).findFirst().orElseThrow();
        assertEquals(320, recipe.durationTicks());
        assertEquals(recipe.durationTicks(), npc.durationTicks());
        assertEquals(3, recipe.outputCount());
        assertEquals(recipe.outputCount(), npc.outputCount());
        assertEquals(41, WorkshopRules.get().operation_ticks().get("quench"));
        assertEquals(diamonds, DingCrafting.recipes().getFirst().ingredients().get("minecraft:diamond"));
        assertEquals(162, KitchenRules.get().meals.getFirst().recipe().ticks());
        assertEquals(130, ProductionOrderRules.get().pillRetailRate());
        assertEquals(ProductionOrderRules.get().retail(recipe.output(), 1), trade.commerce().offer("buy_pill_huiling").price());
        GameplayTuning.disconnect();
        assertSame(AlchemyRules.bundled(), AlchemyRules.get());
        assertEquals(before, DingCrafting.recipes().getFirst().ingredients());
        assertNull(SimResources.trade());
    }

    @Test void herbalLoreUsesOnlyIngredientsInTheCurrentSnapshot() {
        var previous = HerbalLoreRuntime.materials();
        assertTrue(previous.contains("yuanxian:frost_plume"));
        var docs = new HashMap<>(original.documents());
        edit(docs, AlchemyRules.RESOURCE, json -> {
            for (var value : json.getAsJsonArray("recipes")) {
                var recipe = value.getAsJsonObject();
                if (recipe.get("id").getAsString().equals("qingshen")) {
                    recipe.getAsJsonArray("ingredients").set(0, new com.google.gson.JsonPrimitive("yuanxian:sunroot"));
                }
            }
        });
        GameplayTuning.receive(new TuningPayload(docs));
        // 轻身丹不用寒翎后，拓基丹仍在使用；最后一张相关丹方更新后才应移出药材池。
        assertTrue(AlchemyRules.get().isHerb("yuanxian:frost_plume"));
        assertTrue(HerbalLoreRuntime.materials().contains("yuanxian:frost_plume"));
        edit(docs, AlchemyRules.RESOURCE, json -> {
            for (var value : json.getAsJsonArray("recipes")) {
                var ingredients = value.getAsJsonObject().getAsJsonArray("ingredients");
                for (int i = 0; i < ingredients.size(); i++) {
                    if (ingredients.get(i).getAsString().equals("yuanxian:frost_plume"))
                        ingredients.set(i, new com.google.gson.JsonPrimitive("yuanxian:blood_berry"));
                }
            }
        });
        GameplayTuning.receive(new TuningPayload(docs));
        assertFalse(AlchemyRules.get().isHerb("yuanxian:frost_plume"));
        assertFalse(HerbalLoreRuntime.materials().contains("yuanxian:frost_plume"));
        GameplayTuning.disconnect();
        assertEquals(previous, HerbalLoreRuntime.materials());
    }

    @Test void itemChecksIncludeAuxiliaryInputsOutsideOrdinaryRecipes() {
        var docs = new HashMap<>(original.documents());
        edit(docs, TuningPayload.MARKET, json -> json.getAsJsonObject("realms").getAsJsonObject("qi_refining")
                .getAsJsonArray("herbs").set(0, new com.google.gson.JsonPrimitive("example:auction_herb")));
        edit(docs, KitchenRules.RESOURCE, json -> json.getAsJsonArray("tiers").get(1).getAsJsonObject()
                .addProperty("catalyst", "example:catalyst"));
        edit(docs, ForgingRules.RESOURCE, json -> json.getAsJsonObject("repair").getAsJsonObject("other_materials")
                .addProperty("example:blade", "example:repair"));
        var checked = new HashSet<String>();
        TuningSnapshot.parse(new TuningPayload(docs)).checkItems(checked::add);
        assertTrue(checked.containsAll(List.of("example:auction_herb", "example:catalyst", "example:blade", "example:repair")));
    }

    @Test void invalidReferencesAndRegistrationChangesCannotPartiallyReplaceAnActiveSet() {
        GameplayTuning.receive(original);
        var previous = GameplayTuning.current();
        var bad = new HashMap<>(original.documents());
        edit(bad, AlchemyRules.RESOURCE, json -> json.getAsJsonArray("recipes").get(0).getAsJsonObject()
                .getAsJsonArray("ingredients").set(0, new com.google.gson.JsonPrimitive("yuanxian:absent_herb")));
        assertThrows(IllegalArgumentException.class, () -> GameplayTuning.receive(new TuningPayload(bad)));
        bad.putAll(original.documents());
        edit(bad, ForgingRules.RESOURCE, json -> json.getAsJsonArray("recipes").get(0).getAsJsonObject()
                .addProperty("pattern", "yuanxian:another_pattern"));
        assertThrows(IllegalArgumentException.class, () -> GameplayTuning.receive(new TuningPayload(bad)));
        bad.putAll(original.documents());
        edit(bad, ForgingRules.RESOURCE, json -> json.getAsJsonArray("recipes").get(0).getAsJsonObject()
                .getAsJsonArray("traits").remove(0));
        assertThrows(IllegalArgumentException.class, () -> GameplayTuning.receive(new TuningPayload(bad)));
        bad.putAll(original.documents());
        edit(bad, KitchenRules.RESOURCE, json -> json.addProperty("knife_durability", 1));
        assertThrows(IllegalArgumentException.class, () -> GameplayTuning.receive(new TuningPayload(bad)));
        assertSame(previous, GameplayTuning.current());
        assertSame(previous.trade(), SimResources.trade());
    }
}
