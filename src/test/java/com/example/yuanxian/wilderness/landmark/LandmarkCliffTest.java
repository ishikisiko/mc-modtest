package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.wilderness.habitat.HabitatLayout;
import com.example.yuanxian.wilderness.landmark.LandmarkRules.Landing;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.FrozenRulesEncoding;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadRules;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 悬根索台的选址和两站地面。 */
class LandmarkCliffTest {
    private static final Landing LOW = new Landing(13, 1, 15, 8, 0), HIGH = new Landing(0, 8, 1, 15, 18);

    @Test void theLowerStationStandsOnLevelGround() {
        assertEquals(70, LandmarkGround.landingGoal(LOW, 14, 70, 0, 73, false));
        assertEquals(70, LandmarkGround.landingGoal(LOW, 14, 70, 0, 66, false));
        // 门外两格平，再远每格放宽一格。
        assertEquals(70, LandmarkGround.landingGoal(LOW, 17, 70, 2, 72, false));
        assertEquals(68, LandmarkGround.landingGoal(LOW, 19, 70, 4, 60, false));
        assertEquals(60, LandmarkGround.landingGoal(LOW, 17, 70, 2, 60, true));
    }

    @Test void theUpperStationOverhangsTheCliffInsteadOfFillingIt() {
        assertEquals(74, LandmarkGround.landingGoal(HIGH, 1, 70, 0, 74, false));
        assertEquals(88, LandmarkGround.landingGoal(HIGH, 1, 70, 0, 90, false));
        assertEquals(74, LandmarkGround.landingGoal(HIGH, 0, 70, 3, 74, false));
        assertEquals(88, LandmarkGround.landingGoal(HIGH, -1, 70, 1, 85, false));
    }

    @Test void everySampledSmallMapHasACableWhoseStationsOpenOntoLevelGround() throws Exception {
        var generator = json("cultivation_small").getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
        var rules = new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
        for (long seed : new long[]{1, 42, 173}) {
            var world = new WorldPlan(seed, rules);
            var roadRules = RoadRules.load();
            var roads = RoadLayout.empty(world, roadRules);
            var mines = new StarterMineGeneration(Optional.empty(), Optional.of(List.of()));
            mines.bind(world, roads);
            var habitats = new HabitatLayout(rules.habitats, List.of(), Map.of());
            var fields = new FieldBiomeLayout(world, roads, mines, habitats).withProvincial(List.of(), null, null);
            var layout = LandmarkLayout.plan(world, fields, roads, roadRules, mines, habitats, null, null, List.of(), -64, 320);
            var site = layout.sites().stream().filter(s -> s.form().id().equals("root_cable")).findFirst()
                    .orElseGet(() -> fail("种子 " + seed + " 没有索道：" + layout.shortfalls()));
            for (var pad : site.form().landings()) for (int out = 1; out <= LandmarkGround.APRON; out++) for (int z = pad.minZ(); z <= pad.maxZ(); z++) {
                var at = site.block(new BlockPos(pad.west() ? -out : pad.maxX() + out, 0, z));
                var column = fields.surface(at.getX(), at.getZ());
                assertEquals(site.origin().getY() + pad.y(), LandmarkGround.settled(site, layout.rules(), at.getX(), at.getZ(),
                        LandmarkGround.away(site, at.getX(), at.getZ()), column), "种子 " + seed + " " + at);
                assertTrue(column.height() >= column.liquidY());
                assertTrue(layout.reserved(at.getX(), site.origin().getY() + pad.y(), at.getZ()));
            }
        }
    }

    private static com.google.gson.JsonObject json(String preset) throws Exception {
        try (var in = LandmarkCliffTest.class.getResourceAsStream("/data/yuanxian/worldgen/world_preset/" + preset + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
