package com.example.yuanxian.client.combat;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 生成的场景文件能由客户端完整读入，引用的声音都在原版里。 */
class RealmArtSceneTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void bundledScenesLoadCompletely() {
        int loaded = 0;
        for (var art : RealmArtTimeline.all()) {
            if (getClass().getResource("/assets/yuanxian/realm_art_fx/" + art.id().getPath() + ".scene") == null) continue;
            String name = art.id().getPath();
            var scene = RealmArtScene.get(art).orElseThrow(() -> new AssertionError("读不出场景 " + name));
            loaded++;
            assertTrue(scene.actors().length > 50 && scene.drapes().length > 0, name);
            var row = new double[15];
            for (var actor : scene.actors()) {
                assertTrue(actor.from() + actor.samples() - 1 <= art.length(), name);
                assertTrue(actor.sample(actor.from() + .5, row), name);
                for (double value : row) assertTrue(Double.isFinite(value), name);
            }
            for (var shape : scene.shapes()) for (float uv : shape.uvs()) assertTrue(uv >= 0 && uv <= 1, name);
            sounds(name, scene.cues().hit().layers);
            for (var cue : scene.cues().cues()) {
                assertTrue(cue.tick <= art.length(), name);
                switch (cue.kind) {
                    case "sound" -> sounds(name, cue.layers);
                    case "shake" -> assertTrue(cue.power > 0 && cue.reach > 0 && cue.at != null, name);
                    case "bits" -> assertTrue(cue.points.length > 0 && cue.count > 0 && cue.life > 0 && cue.colors.length > 0, name);
                    case "debris" -> assertTrue(cue.points.length > 0 && cue.count > 0 && cue.size > 0, name);
                    default -> fail(name + " 含未知事件 " + cue.kind);
                }
            }
        }
        assertEquals(3, loaded);
    }

    private static void sounds(String name, Object[][] layers) {
        for (var layer : layers)
            assertTrue(BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse((String) layer[0])), name + " " + layer[0]);
    }
}
