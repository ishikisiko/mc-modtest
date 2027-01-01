package com.example.yuanxian.combat.art;

import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RealmArtTimelinesTest {
    private static final List<String> REALMS = List.of("qi_refining", "foundation_establishment", "golden_core",
            "nascent_soul", "spirit_transformation");

    @Test void everyArtMatchesItsTechniqueAndLoadedAnimation() throws Exception {
        var byRealm = RealmArtTimeline.all().stream().collect(Collectors.groupingBy(RealmArtTimeline::realm));
        var counts = List.of(16, 20, 32, 32, 32);
        var actionSignatures = new HashSet<Integer>();
        var pal = json("/assets/yuanxian/player_animations/realm_arts.json").getAsJsonObject("animations");
        for (int i = 0; i < REALMS.size(); i++) {
            var group = byRealm.get(i);
            assertEquals(counts.get(i), group.size());
            assertEquals(Set.of(1, 2, 3, 4), group.stream().map(RealmArtTimeline::grade).collect(Collectors.toSet()));
            assertEquals(8, group.stream().map(RealmArtTimeline::route).distinct().count());
            for (var spec : group) {
                var id = spec.id();
                var art = ArtDefinition.find(id).orElseThrow();
                var data = json("/data/yuanxian/yuanxian/technique/" + id.getPath() + ".json");
                var definition = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
                assertEquals(REALMS.get(i), definition.requirements().minimumRealm().orElseThrow().getPath());
                assertEquals(spec.grade(), definition.grade());
                assertEquals(spec.school(), definition.school().orElseThrow());
                assertEquals(-1, art.slot());
                assertEquals(spec.qi(), definition.effects().orElseThrow().active().orElseThrow().qiCost());
                assertTrue(SkillBindingRules.assignable(id, Set.of(id), definition), id::toString);
                assertEquals(id, art.move(0, 1).animation().animationId());
                assertEquals(art.move(0, 1), CombatStyles.bundled().move(id).orElseThrow().move());
                var animation = pal.getAsJsonObject(id.getPath());
                assertEquals(spec.length() / 20.0, animation.get("animation_length").getAsDouble());
                assertTrue(actionSignatures.add(animation.getAsJsonObject("bones").hashCode()), id::toString);
                if (i == 0) {
                    var path = "/data/yuanxian/recipe/manual_" + id.getPath() + ".json";
                    assertNull(getClass().getResource(path), path);
                }
            }
        }
        assertEquals(132, actionSignatures.size());
    }

    @Test void allBundledPhasesHaveBoundedMeshData() throws Exception {
        int events = 0, hits = 0, conditional = 0, scenes = 0;
        for (var art : RealmArtTimeline.all()) {
            String base = "/assets/yuanxian/realm_art_fx/" + art.id().getPath(), f = base + ".rfx";
            if (getClass().getResource(f) == null) {
                // 单独制作的招式换成场景文件和贴图，读取规则在客户端
                try (var source = getClass().getResourceAsStream(base + ".scene");
                     var in = new DataInputStream(new GZIPInputStream(Objects.requireNonNull(source, base)))) {
                    assertEquals(0x59584131, in.readInt(), base);
                }
                assertNotNull(getClass().getResource("/assets/yuanxian/textures/effect/realm_art/" + art.id().getPath() + ".png"), base);
                scenes++;
                events += art.phases().size();
            } else try (var source = getClass().getResourceAsStream(f);
                 var in = new DataInputStream(new GZIPInputStream(Objects.requireNonNull(source, f)))) {
                assertEquals(0x59585232, in.readInt());
                var tracks = art.tracks();
                assertEquals(tracks.size(), in.readUnsignedByte(), f);
                int extra = switch (art.id().getPath()) {
                    case "jiuyao_zhuitian" -> 8;
                    case "dingjun_sanzhuang" -> 2;
                    case "baimu_chengchun" -> 5;
                    default -> 0;
                };
                assertEquals(art.phases().size() + extra, tracks.size());
                for (var track : tracks) {
                    var phase = art.phases().get(track.phase());
                    int frames = in.readUnsignedByte(), nonEmpty = 0;
                    assertTrue(frames >= 6 && frames <= 42, f);
                    for (int j = 0; j < frames; j++) {
                        int triangles = in.readUnsignedShort(), beams = in.readUnsignedShort(), sprites = in.readUnsignedShort();
                        assertTrue(triangles <= 780 && beams <= 1024 && sprites <= 180, f);
                        int length = triangles * 30 + beams * 22 + sprites * 13;
                        if (length > 0) nonEmpty++;
                        in.skipNBytes(length);
                    }
                    assertTrue(nonEmpty >= 3, f + " " + phase.effect());
                    if (track.wave() <= 0) events++;
                }
                assertEquals(-1, in.read(), f);
            }
            for (var hit : art.strikes()) {
                if (hit.trigger() == RealmArtTimeline.Trigger.TIMED) {
                    assertTrue(art.phases().get(hit.phase()).active(hit.tick()), art.id()::toString);
                    hits++;
                } else conditional++;
            }
        }
        assertEquals(3, scenes);
        assertEquals(245, events);
        assertEquals(253, hits + conditional);
        assertEquals(3, conditional);
    }

    @Test void rainGapsAndGapsInTerrainAreIndependentHitVolumes() {
        var rain = timeline("cangyu_chencheng");
        assertEquals(5, rain.strikes().size());
        assertEquals(1, rain.perEnemy());
        assertEquals(12, rain.targets());
        var first = rain.strikes().get(0).parts().getFirst();
        var next = rain.strikes().get(1).parts().getFirst();
        Vec3 inGap = first.center().lerp(next.center(), .5);
        assertTrue(first.contains(first.center(), 0));
        assertFalse(first.contains(inGap, 0));
        assertFalse(next.contains(inGap, 0));
        var fault = timeline("dimai_helong").strikes().getFirst();
        assertEquals(0, fault.phase());
        assertEquals(1, timeline("dimai_helong").strikes().getLast().phase());
        assertEquals(2, fault.parts().size());
        var start = fault.parts().get(0);
        var end = fault.parts().get(1);
        assertFalse(start.contains(start.at(start.a(), 0).lerp(end.start(), .5), 0.3));
    }

    @Test void primaryStrikeAndDistinctSecondHitRetainAuthoredCaps() {
        var yuan = timeline("yunbeng_erzhi");
        assertEquals(1, yuan.targets());
        assertEquals(2, yuan.perEnemy());
        assertEquals(558, yuan.singleMultiplier());
        assertEquals(List.of(254, 304), yuan.strikes().stream().map(RealmArtTimeline.Strike::base).toList());
        var thrust = timeline("yiqiang_pingguan");
        assertEquals(1, thrust.perEnemy());
        var hit = thrust.strikes().getFirst();
        assertEquals(528, hit.peak());
        assertEquals(208, hit.base());
        assertEquals(1, hit.peakTargets());
    }

    private static RealmArtTimeline timeline(String name) {
        return RealmArtTimeline.find(ResourceLocation.fromNamespaceAndPath("yuanxian", name)).orElseThrow();
    }

    private static com.google.gson.JsonObject json(String path) throws Exception {
        try (var in = RealmArtTimelinesTest.class.getResourceAsStream(path);
             var reader = new InputStreamReader(Objects.requireNonNull(in, path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
