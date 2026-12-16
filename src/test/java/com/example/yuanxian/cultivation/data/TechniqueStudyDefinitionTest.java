package com.example.yuanxian.cultivation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.yuanxian.cultivation.data.TechniqueDefinition.TechniqueStudy;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The optional {@code study} block of a technique (docs/technique-manual-brief.md section 4). */
class TechniqueStudyDefinitionTest {
    @Test
    void absentStudyReadsAsTheDefaultAndIsNotWrittenBack() {
        TechniqueDefinition technique = decode(technique(""));
        assertEquals(TechniqueStudy.DEFAULT, technique.study());
        assertEquals(new TechniqueStudy(4000, 0, 0), technique.study());

        JsonElement encoded = TechniqueDefinition.CODEC.encodeStart(JsonOps.INSTANCE, technique).getOrThrow();
        assertFalse(encoded.getAsJsonObject().has("study"));
    }

    @Test
    void studyBlockDecodesAndRoundTrips() {
        TechniqueDefinition technique = decode(technique(
                ", \"study\": {\"points\": 12000, \"gates\": 1, \"gate_stability_cost\": 50}"));
        assertEquals(new TechniqueStudy(12000, 1, 50), technique.study());

        JsonElement encoded = TechniqueDefinition.CODEC.encodeStart(JsonOps.INSTANCE, technique).getOrThrow();
        assertEquals(12000, encoded.getAsJsonObject().getAsJsonObject("study").get("points").getAsInt());
        assertEquals(technique, TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void gatesAndCostDefaultToZeroWhenOnlyPointsAreGiven() {
        TechniqueDefinition technique = decode(technique(", \"study\": {\"points\": 500}"));
        assertEquals(new TechniqueStudy(500, 0, 0), technique.study());
    }

    @Test
    void invalidStudyBlocksAreDecodeErrors() {
        for (String study : List.of(
                "{\"points\": 0}",
                "{\"points\": -5, \"gates\": 0, \"gate_stability_cost\": 0}",
                "{\"points\": 100, \"gates\": -1}",
                "{\"points\": 100, \"gates\": 1, \"gate_stability_cost\": -1}",
                "{\"gates\": 1}")) {
            DataResult<TechniqueDefinition> result = TechniqueDefinition.CODEC.parse(
                    JsonOps.INSTANCE, JsonParser.parseString(technique(", \"study\": " + study)));
            assertTrue(result.error().isPresent(), () -> "expected a decode error for " + study);
        }
    }

    @Test
    void constructorRejectsOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class, () -> new TechniqueStudy(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new TechniqueStudy(1, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new TechniqueStudy(1, 0, -1));
    }

    @Test
    void everyShippedManualTechniqueCarriesTheStudyBlockOfItsGrade() throws Exception {
        Path directory = Path.of("src/main/resources/data/yuanxian/yuanxian/technique");
        int checked = 0;
        var authored = new java.util.HashMap<String, TechniqueStudy>();
        var studyByGrade = new java.util.HashMap<Integer, TechniqueStudy>();
        var catalogueRules = JsonParser.parseString(Files.readString(Path.of("tools/technique_catalogue/rules.json"))).getAsJsonObject();
        for (var entry : catalogueRules.getAsJsonObject("study_by_grade").entrySet()) {
            var study = entry.getValue().getAsJsonObject();
            studyByGrade.put(Integer.parseInt(entry.getKey()), new TechniqueStudy(study.get("points").getAsInt(),
                    study.get("gates").getAsInt(), study.get("gate_stability_cost").getAsInt()));
        }
        for(var row:JsonParser.parseString(Files.readString(Path.of("tools/advanced_arts/arts.json"))).getAsJsonObject().getAsJsonArray("arts")) {
            var a=row.getAsJsonObject();var study=a.getAsJsonObject("study");
            authored.put(a.get("id").getAsString().substring("yuanxian:".length()),new TechniqueStudy(study.get("points").getAsInt(),study.get("gates").getAsInt(),study.get("gate_stability_cost").getAsInt()));
        }
        for(var row:JsonParser.parseString(Files.readString(Path.of("tools/elemental_arts/arts.json"))).getAsJsonObject().getAsJsonArray("arts")) {
            var a=row.getAsJsonObject();authored.put(a.get("id").getAsString(),new TechniqueStudy(a.get("study_points").getAsInt(),0,0));
        }
        var legacy = JsonParser.parseString(Files.readString(Path.of("tools/legacy_encounters/catalogue.json"))).getAsJsonObject();
        for (var row : legacy.getAsJsonArray("arts")) {
            authored.put(row.getAsJsonObject().get("id").getAsString(),
                    new TechniqueStudy(legacy.getAsJsonObject("runtime").get("study_points").getAsInt(), 0, 0));
        }
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                JsonElement json = JsonParser.parseString(Files.readString(file));
                TechniqueDefinition technique = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
                if (technique.grade() == 0 || file.getFileName().toString().equals(
                        com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.getPath() + ".json")) {
                    assertFalse(json.getAsJsonObject().has("study"), () -> file + " should not require study");
                    continue;
                }
                assertTrue(json.getAsJsonObject().has("study"), () -> file + " has no study block");
                assertEquals(authored.getOrDefault(file.getFileName().toString().replace(".json",""),studyByGrade.get(technique.grade())), technique.study(), file::toString);
                checked++;
            }
        }
        assertTrue(checked > 0);
    }

    private static TechniqueDefinition decode(String json) {
        return TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static String technique(String extra) {
        return """
                {
                  "translation_key": "cultivation.technique.yuanxian.sample",
                  "category": "active",
                  "grade": 2,
                  "elements": [],
                  "requirements": {}%s
                }
                """.formatted(extra);
    }
}
