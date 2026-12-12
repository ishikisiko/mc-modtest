package com.example.yuanxian.client.entity.beast;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.entity.beast.HumanBossRules;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

final class HumanBossAssetsTest {
    private static Reader read(String name) {
        var stream = HumanBossAssetsTest.class.getResourceAsStream("/assets/yuanxian/beast/" + name + ".json");
        assertNotNull(stream, name);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    @Test void everyStanceHasItsAttachmentSocketsAndEveryMoveHasAMatchingClip() throws Exception {
        var roster = HumanBossRules.get();
        assertEquals(.6F, roster.body().width());
        assertEquals(1.9F, roster.body().height());
        assertNotNull(getClass().getResource("/assets/yuanxian/textures/entity/human_bosses/art.png"));
        for (var name : roster.fighters().keySet()) {
            var id = ResourceLocation.parse("yuanxian:" + name);
            var definition = BeastDefinitions.bundled().require(id);
            try (var geometry = read(name + "_model"); var motion = read(name + "_animations");
                 var mesh = read(name + "_surface")) {
                var model = BeastModelFile.parse(name, id, geometry);
                var clips = BeastAnimationFile.parse(name, id, motion);
                clips.check(name, model, definition);
                var surface = BeastSurfaceMesh.parse(name, model, mesh);
                var bones = model.bonesOf(model.toLayerDefinition().bakeRoot());
                for (String bone : new String[]{"grip_r", "grip_l", "head", "boot_r", "boot_l"})
                    assertTrue(bones.containsKey(bone), name + " " + bone);
                if (name.equals("lu_tingzhou")) assertTrue(bones.containsKey("blade_tip"));
                if (name.equals("wen_jiansu")) {
                    assertTrue(surface.parts().stream().anyMatch(p -> p.bone().equals("dose_0")));
                    assertTrue(surface.parts().stream().anyMatch(p -> p.bone().equals("dose_1")));
                }
                for (var move : definition.moves()) {
                    var clip = clips.clip(move.animation()).orElseThrow();
                    assertEquals(move.totalTicks(), Math.round(clip.length() * 20));
                    assertTrue(clip.channels().stream().anyMatch(c -> c.bone().equals("grip_r")));
                }
                for (String gait : new String[]{"walk", "run"})
                    assertTrue(BeastGait.plantedFootSpeed(model, clips.clip(gait).orElseThrow()) > 0, name + " " + gait);
                assertTrue(clips.clip("death").isPresent());
                assertTrue(clips.clip("hurt").isPresent());
            }
        }
    }
}
