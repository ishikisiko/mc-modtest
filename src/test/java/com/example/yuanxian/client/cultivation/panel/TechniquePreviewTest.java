package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TechniquePreviewTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void fullHeightCardKeepsThePointerAndWindowEdgesClear() {
        for (int width : List.of(320, 427, 480, 640, 960)) {
            int height = Math.max(240, width * 9 / 16);
            for (var source : TechniqueReading.Source.values()) {
                for (int x = 0; x < width; x++) {
                    var position = TechniquePreview.place(width, height, x, height - 1, height - 8, source);
                    assertTrue(position.x() >= 4 && position.x() + position.width() <= width - 4);
                    assertTrue(x < position.x() || x >= position.x() + position.width());
                    assertEquals(4, position.y());
                }
            }
        }
    }

    @Test void everyActiveAndMovementManualHasItsActualCostOrGuardRule() throws Exception {
        try (var paths = Files.list(Path.of("src/main/resources/data/yuanxian/yuanxian/technique"))) {
            for (var file : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                var raw = JsonParser.parseString(Files.readString(file));
                var d = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, raw).getOrThrow();
                if (d.isCore()) continue;
                var id = ResourceLocation.fromNamespaceAndPath("yuanxian", file.getFileName().toString().replace(".json", ""));
                // 学会就一直生效的没有施放消耗，空中身法的数值由 AirMovementRules 另写。
                if (AirMovementRules.isManual(id) || SkillBindingRules.kind(id, d) == SkillBindingRules.Kind.NONE) continue;
                var lines = new ArrayList<Component>();
                TechniqueArtText.append(lines, id, d, TechniqueCombatGrowth.fromProgress(null, id, d));
                var text = String.join("\n", lines.stream().map(Component::getString).toList());
                assertTrue(text.contains("耗灵"), id.toString());
                if (d.effects().orElseThrow().guard().isEmpty()) assertTrue(text.contains("冷却"), id.toString());
                else assertTrue(text.contains("减伤"), id.toString());
                if (id.getPath().equals("xingqiao_duanjie")) {
                    assertTrue(text.contains("最多 9 个目标"));
                    assertTrue(text.contains("最多 10 个目标"));
                }
            }
        }
    }
}
