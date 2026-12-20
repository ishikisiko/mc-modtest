package com.example.yuanxian.worldplan;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WorldPlanExportCacheTest {
    @Test void reuseRequiresCompleteFilesAndMatchingInputs(@TempDir Path directory) throws Exception {
        var plan = new WorldPlan(729631083L, WorldPlanEcologyTest.rules(WorldPlanRules.RESOURCE));
        var dungeons = new JsonObject();
        dungeons.add("sites", new com.google.gson.JsonArray());
        assertTrue(WorldPlanExporter.exportForServer(plan, directory, 64, 12000, plan::sample, dungeons, "a", true));
        assertFalse(WorldPlanExporter.exportForServer(plan, directory, 64, 12000,
                (x,z) -> fail("unexpected resample"), dungeons, "a", true));
        Files.writeString(directory.resolve("atlas.svg"), "damaged");
        assertTrue(WorldPlanExporter.exportForServer(plan, directory, 64, 12000, plan::sample, dungeons, "a", true));
        assertTrue(Files.readString(directory.resolve("atlas.svg")).startsWith("<svg"));
        assertTrue(WorldPlanExporter.exportForServer(plan, directory, 64, 12000, plan::sample, dungeons, "b", true));
        assertTrue(WorldPlanExporter.exportForServer(plan, directory, 64, 12000, plan::sample, dungeons, "b", false));
    }
}
