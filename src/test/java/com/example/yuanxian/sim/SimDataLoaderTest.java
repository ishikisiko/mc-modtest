package com.example.yuanxian.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.yuanxian.sim.data.SimDataLoader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class SimDataLoaderTest {

    /** The shipped opener, with one file's text rewritten. */
    private static SimData.ResourceOpener patched(String file, UnaryOperator<String> edit) {
        SimData.ResourceOpener base = SimFixtures.opener();
        return path -> {
            InputStream in = base.open(path);
            if (!path.equals(file) || in == null) {
                return in;
            }
            String text;
            try (in) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            return new ByteArrayInputStream(edit.apply(text).getBytes(StandardCharsets.UTF_8));
        };
    }

    @Test
    void shippedDataLoads() {
        SimData data = SimFixtures.data();
        assertEquals(5, data.realms().size());
        assertEquals("spirit_transformation", data.realms().get(4).id());
        assertTrue(data.rules().tiers().keySet().containsAll(java.util.List.of("small", "medium", "large")));
        assertFalse(data.encounters().encounters().isEmpty());
        assertFalse(data.techniques().isEmpty());
        assertEquals(java.util.List.of("patrol_beasts", "tribute_stones", "courier_letter"),
                data.sectTasks().stream().map(com.example.yuanxian.sim.data.ContentTables.SectTask::id).toList());
        assertEquals("courier", data.sectTask("courier_letter").kind());
    }

    @Test
    void publicScriptureReferencesAreValidatedAndMayBeDisabled() {
        String publicTechniques = "(\"public_techniques\":\\s*)\\[[^]]*]";
        SimDataException unknown = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.RULES, t -> t.replaceFirst(publicTechniques, "$1[\"missing_art\"]"))));
        assertEquals("player.scripture_hall.public_techniques", unknown.field());
        assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.RULES, t -> t.replaceFirst(publicTechniques, "$1[\"jianqi_jue\", \"jianqi_jue\"]"))));
        assertTrue(WorldSim.loadData(patched(SimDataLoader.RULES,
                t -> t.replaceFirst(publicTechniques, "$1[]"))).rules().player().scriptureHall().publicTechniques().isEmpty());
    }

    @Test
    void unknownFieldNamesFileAndField() {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.RULES, t -> t.replaceFirst("\"chronicle\": \\{", "\"chronicle\": {\"bogus\": 1, "))));
        assertEquals(SimDataLoader.RULES, e.file());
        assertEquals("chronicle.bogus", e.field());
    }

    @Test
    void badValueNamesFileAndField() {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.REALMS, t -> t.replaceFirst("\"lifespan_years\": 120", "\"lifespan_years\": -5"))));
        assertEquals(SimDataLoader.REALMS, e.file());
        assertEquals("realms[0].lifespan_years", e.field());
    }

    @Test
    void duplicateKeyAndMissingFileAreRejected() {
        assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.RULES, t -> t.replaceFirst("\\{", "{\"schema\": 1, "))));
        SimData.ResourceOpener base = SimFixtures.opener();
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                path -> path.equals(SimDataLoader.ENCOUNTERS) ? null : base.open(path)));
        assertEquals(SimDataLoader.ENCOUNTERS, e.file());
    }

    @Test
    void heritageNamingAnUnknownTechniqueOrTooShortIsRejected() {
        SimDataException unknown = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.HERITAGES, t -> t.replaceFirst("\"gengjin_yinqi_fa\"", "\"no_such_art\""))));
        assertEquals(SimDataLoader.HERITAGES, unknown.file());
        assertTrue(unknown.field().endsWith("techniques"), unknown.field());
        SimDataException shortChain = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.HERITAGES, t -> t.replaceFirst(
                        "\\[\"gengjin_yinqi_fa\"[^\\]]*\\]", "[\"gengjin_yinqi_fa\"]"))));
        assertTrue(shortChain.field().endsWith("techniques"), shortChain.field());
    }

    @Test
    void masterGuidanceIsCappedAtTen() {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.RULES, t -> t.replaceFirst("\"master_guidance\": [0-9.]+", "\"master_guidance\": 10.5"))));
        assertEquals(SimDataLoader.RULES, e.file());
        assertEquals("cultivation.master_guidance", e.field());
        assertEquals(10.0, WorldSim.loadData(patched(SimDataLoader.RULES,
                t -> t.replaceFirst("\"master_guidance\": [0-9.]+", "\"master_guidance\": 10.0")))
                .rules().cultivation().masterGuidance(), 0.0);
    }

    @Test
    void gateRealizationGuardsLoad() {
        com.example.yuanxian.sim.data.Rules.PlayerGates gates = SimFixtures.data().rules().player().gates();
        assertEquals(3600L, gates.inhabitedTicksMax());
        assertEquals(0, gates.playerBlockEntitiesMax());
    }

    @Test
    void missingSectTasksFileIsRejected() {
        SimData.ResourceOpener base = SimFixtures.opener();
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                path -> path.equals(SimDataLoader.SECT_TASKS) ? null : base.open(path)));
        assertEquals(SimDataLoader.SECT_TASKS, e.file());
    }

    @Test
    void sectTaskWithAnUnknownKindIsRejected() {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.SECT_TASKS, t -> t.replaceFirst("\"kind\": \"patrol\"", "\"kind\": \"hunt\""))));
        assertEquals(SimDataLoader.SECT_TASKS, e.file());
        assertEquals("tasks[0].kind", e.field());
    }

    @Test
    void heritageEffectTakesNoGradeOrAmount() {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.ENCOUNTERS, t -> {
                    var root = com.google.gson.JsonParser.parseString(t).getAsJsonObject();
                    for (var entry : root.getAsJsonArray("encounters")) {
                        for (var effect : entry.getAsJsonObject().getAsJsonArray("effects")) {
                            var fields = effect.getAsJsonObject();
                            if (fields.get("kind").getAsString().equals("heritage")) {
                                fields.addProperty("grade", "di");
                                return root.toString();
                            }
                        }
                    }
                    throw new AssertionError("缺少传承效果样本");
                })));
        assertEquals(SimDataLoader.ENCOUNTERS, e.file());
    }

    @Test
    void encounterNamingAnUnknownRealmIsRejected() throws IOException {
        SimDataException e = assertThrows(SimDataException.class, () -> WorldSim.loadData(
                patched(SimDataLoader.ENCOUNTERS, t -> t.replaceFirst("\"realms\": \\[\\]", "\"realms\": [\"immortal\"]"))));
        assertTrue(e.field().endsWith("realms"), e.field());
    }
}
