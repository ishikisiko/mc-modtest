package com.example.yuanxian.combat.session;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class SwordLessonTest {
    @Test void swordSchoolAndExecutionCatalogueAgreeAndContextChangesPriority() throws IOException {
        var dir = Path.of("src/main/resources/data/yuanxian/yuanxian/technique");
        Map<String, SwordLesson> lessons = new HashMap<>();
        try (var entries = Files.list(dir)) {
            for (var file : entries.filter(path -> path.toString().endsWith(".json")).toList()) {
                var row = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!row.get("category").getAsString().equals("active")) continue;
                String name = file.getFileName().toString().replace(".json", "");
                var technique = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, row).getOrThrow();
                var lesson = SwordLesson.resolve(ResourceLocation.fromNamespaceAndPath("yuanxian", name), technique);
                boolean sword = technique.school().filter(ResourceLocation.parse("yuanxian:sword")::equals).isPresent();
                assertEquals(sword, lesson.isPresent(), name);
                if (sword) {
                    var value = lesson.orElseThrow();
                    assertEquals(technique.effects().orElseThrow().active().orElseThrow().qiCost(), value.cost());
                    assertTrue(value.cooldown() > 0);
                    lessons.put(name, value);
                }
            }
        }
        var cut = lessons.get("qinglian_jiange");
        var chase = lessons.get("chuanyun_yijian");
        var area = lessons.get("canglang_jianzhen");
        var ward = lessons.get("huti_jianzhen");
        assertTrue(cut.priority(false, false, false, 3, 6) > chase.priority(false, false, false, 3, 6));
        assertEquals(0, cut.priority(false, false, false, 12, 6));
        assertTrue(chase.priority(false, false, false, 12, 6) > 0);
        assertTrue(ward.priority(true, false, true, 3, 6) > area.priority(true, false, true, 3, 6));
        assertTrue(area.priority(false, false, true, 3, 6) > cut.priority(false, false, true, 3, 6));
        assertEquals(0, ward.priority(false, true, true, 3, 6));
        assertNotNull(lessons.get("jianqi_jue").wave());
    }
}
