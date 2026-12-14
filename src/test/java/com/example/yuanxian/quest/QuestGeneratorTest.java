package com.example.yuanxian.quest;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import net.neoforged.fml.loading.LoadingModList;
import static org.junit.jupiter.api.Assertions.*;

class QuestGeneratorTest {
    @BeforeAll static void bootstrap(){
        if(LoadingModList.get()==null)LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    }
    @Test void allLayoutsMatchTheirIndependentlyCompiledVoxelsIncludingCarvedAir() throws Exception {
        for (String id : QuestRules.get().maps()) {
            var expected = new HashMap<String,String>();
            try (var input = getClass().getResourceAsStream("/data/yuanxian/expedition/" + id + ".json.gz");
                 var reader = new InputStreamReader(new GZIPInputStream(input), StandardCharsets.UTF_8)) {
                var root = JsonParser.parseReader(reader).getAsJsonObject();
                expected.put("base", root.get("grid_sha256").getAsString());
                for (var value : root.getAsJsonArray("variants")) {
                    var v = value.getAsJsonObject();
                    expected.put(v.get("layout").getAsString(), v.get("grid_sha256").getAsString());
                }
            }
            assertEquals(4, new HashSet<>(expected.values()).size());
            assertEquals(expected.keySet(), QuestMap.layouts(id).keySet());
            var exits = new HashSet<String>();
            for (var map : QuestMap.layouts(id).values()) {
                var size = map.size();
                var grid = ByteBuffer.allocate(2 * size[0] * size[1] * size[2]);
                for (var run : map.runs()) {
                    for (int y = run.y(); y < run.y() + run.height(); y++) {
                        int index = (y * size[2] + run.z()) * size[0] + run.x();
                        grid.putShort(2 * index, (short)run.material());
                    }
                }
                String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(grid.array()));
                assertEquals(expected.get(map.layout()), digest, map.layoutName());
                var p = map.exit();
                int offset = 2 * ((p[1] * size[2] + p[2]) * size[0] + p[0]);
                assertEquals("minecraft:lodestone", map.palette().get(grid.getShort(offset)));
                exits.add(map.exitName());
            }
            assertEquals(2, exits.size());
        }
    }

    @Test void decoratingOneInstanceDoesNotCorruptTheNextInstancesAirLayer(){
        var biome=Holder.direct(new Biome.BiomeBuilder().hasPrecipitation(false).temperature(.5f).downfall(0)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        var settings=new FlatLevelGeneratorSettings(Optional.empty(),biome,List.of());
        settings.getLayersInfo().add(new FlatLayerInfo(1,Blocks.AIR));settings.updateLayers();
        var template=new FlatLevelSource(settings);
        var first=QuestRuntime.freshGenerator(template);
        first.settings().adjustGenerationSettings(biome);
        assertNull(first.settings().getLayers().getFirst());
        assertSame(Blocks.AIR.defaultBlockState(),template.settings().getLayers().getFirst());
        var second=QuestRuntime.freshGenerator(template);
        assertNotSame(first.settings(),second.settings());
        assertDoesNotThrow(()->second.settings().adjustGenerationSettings(biome));
        assertSame(Blocks.AIR.defaultBlockState(),template.settings().getLayers().getFirst());
    }
}
