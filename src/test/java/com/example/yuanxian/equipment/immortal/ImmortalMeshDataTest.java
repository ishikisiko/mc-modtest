package com.example.yuanxian.equipment.immortal;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Pure data checks; no client initialization or simulated player acceptance. */
final class ImmortalMeshDataTest {
    private static JsonObject bundled(String id) {
        var stream = ImmortalMeshDataTest.class.getResourceAsStream("/assets/yuanxian/immortal_equipment/" + id + ".json");
        assertNotNull(stream, "缺正式网格 " + id);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static JsonObject surface(JsonObject source, int index) {
        return source.getAsJsonArray("surfaces").get(index).getAsJsonObject();
    }

    private static JsonArray quad(JsonObject source) { return surface(source, 0).getAsJsonArray("quads").get(0).getAsJsonArray(); }

    private static void rejects(Consumer<JsonObject> mutation) {
        var data = bundled("qi_moqing");
        mutation.accept(data);
        assertThrows(IllegalArgumentException.class, () -> ImmortalMeshData.parse(new StringReader(data.toString())));
    }

    @Test void everyLookHasBothProfilesAndFourVisibleSlots() {
        var names = List.of("xuantie", "qi_moqing", "qi_tingyu", "qi_chixia", "zhuji_baiqing_lingyun", "zhuji_yuheng_yizhuang",
                "zhuji_wuyao_yeque", "jindan_jinwu", "jindan_taiyin", "jindan_zixiao", "yuanying_xinghe",
                "yuanying_jiuse", "yuanying_qingdi", "huashen_taixu", "huashen_xuanji", "huashen_dari");
        for (String name : names) {
            var mesh = ImmortalMeshData.parse(new StringReader(bundled(name).toString()));
            assertEquals(name, mesh.setId());
            for (boolean slim : new boolean[]{false, true}) {
                assertEquals(Set.of("head", "chest", "legs", "feet"), mesh.surfaces().stream()
                        .filter(s -> s.light() == null && s.fits(slim)).map(ImmortalMeshData.Surface::slot).collect(Collectors.toSet()));
            }
        }
    }

    @Test void identityVersionTextureAndMissingSlotFailClosed() {
        rejects(d -> d.remove("set_id"));
        rejects(d -> d.addProperty("version", 1));
        rejects(d -> d.addProperty("texture", "yuanxian:textures/../private.png"));
        rejects(d -> {
            var kept = new JsonArray();
            for (var row : d.getAsJsonArray("surfaces")) if (!row.getAsJsonObject().get("slot").getAsString().equals("feet")) kept.add(row);
            d.add("surfaces", kept);
        });
    }

    @Test void wrongBoneMaterialAndUnknownReferencesFailClosed() {
        rejects(d -> {
            assertEquals("chest", surface(d, 0).get("slot").getAsString());
            surface(d, 0).addProperty("bone", "right_leg");
        });
        rejects(d -> surface(d, 0).addProperty("bone", "tail"));
        rejects(d -> surface(d, 0).addProperty("material", "missing"));
        rejects(d -> surface(d, 0).getAsJsonArray("moves").add(999));
        rejects(d -> surface(d, 0).addProperty("light", 999));
        rejects(d -> d.getAsJsonArray("emits").get(0).getAsJsonObject().addProperty("sprite", 999));
        rejects(d -> d.getAsJsonArray("emits").get(0).getAsJsonObject().addProperty("bone", "tail"));
    }

    @Test void invalidQuadsFailClosed() {
        rejects(d -> quad(d).remove(0));
        rejects(d -> quad(d).set(3, new JsonPrimitive(1e100)));
        rejects(d -> quad(d).set(6, new JsonPrimitive(1.1)));
        rejects(d -> { for (int i = 0; i < 3; i++) quad(d).set(i, new JsonPrimitive(0)); });
        rejects(d -> { for (int i = 0; i < 3; i++) quad(d).set(8 + i, quad(d).get(3 + i).deepCopy()); });
        rejects(d -> surface(d, 0).add("quads", new JsonArray()));
    }
}
