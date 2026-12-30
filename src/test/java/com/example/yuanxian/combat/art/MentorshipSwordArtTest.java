package com.example.yuanxian.combat.art;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.art.MentorshipSwordArt.Kind;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MentorshipSwordArtTest {
    private static final Path DATA = Path.of("src/main/resources/data/yuanxian");

    @Test void privateChainsUseTheEquippedSwordAndExplicitBindings() throws IOException {
        var sweep = check("hengjiang_jianjue", "jianqi_jue", Kind.SWEEP, true);
        var barrage = check("canglang_jianzhen", "hengjiang_jianjue", Kind.BARRAGE, false);
        var orbit = check("huti_jianzhen", "jianqi_jue", Kind.ORBIT, true);
        var sanctuary = check("hushan_jianzhen", "huti_jianzhen", Kind.SANCTUARY, false);
        assertTrue(sweep.halfHeight() > 0 && sweep.targets() > 1);
        assertTrue(barrage.intervalTicks() < barrage.durationTicks() && barrage.push() > 0 && barrage.targets() > 1);
        assertTrue(orbit.arrows() > 0 && orbit.range() == 0 && orbit.reduction() == 0);
        assertTrue(sanctuary.range() > 0 && sanctuary.arrows() > 0 && sanctuary.reduction() > 0);
        assertTrue(MentorshipSwordArt.find(id("jianqi_jue")).isEmpty());
    }

    private static MentorshipSwordArt check(String name, String previous, Kind kind, boolean foundation) throws IOException {
        var id = id(name);
        var json = JsonParser.parseString(Files.readString(DATA.resolve("yuanxian/technique/" + name + ".json")));
        var technique = TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(id(previous), technique.previous().orElseThrow());
        assertEquals(id(foundation ? "foundation_establishment" : "golden_core"), technique.requirements().minimumRealm().orElseThrow());
        assertTrue(AptitudeRules.get().minimumForGrade(technique.grade()) <= (foundation ? 100 : 200));
        assertEquals(SkillBindingRules.Kind.ART, SkillBindingRules.kind(id, technique));
        assertFalse(SkillBindingRules.assignable(id, Set.of(id(previous)), technique));
        assertTrue(SkillBindingRules.assignable(id, Set.of(id), technique));
        var art = ArtDefinition.find(id).orElseThrow();
        assertEquals(-1, art.slot());
        assertEquals("sword", art.family());
        assertTrue(art.move(0, 1).step().isEmpty());
        var spec = MentorshipSwordArt.find(id).orElseThrow();
        assertEquals(kind, spec.kind());
        return spec;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", path);
    }
}
