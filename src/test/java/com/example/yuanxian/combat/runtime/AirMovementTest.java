package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.AirMovementRules.Skill;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.example.yuanxian.combat.runtime.AirMovementRules.*;
import static org.junit.jupiter.api.Assertions.*;

class AirMovementTest {
    @Test void previousBookCanHelpStudyButDoesNotSetTheNextBookToMastered() throws Exception {
        var definitions = new HashMap<ResourceLocation, TechniqueDefinition>();
        var profile = CultivationProfile.defaultProfile();
        var growth = TechniqueGrowthRules.bundled();
        var chain = List.of(STEP, FLOAT, SKY);
        var caps = List.of(320, 400, 600);
        for (var id : chain) {
            String path = "/data/yuanxian/yuanxian/technique/" + id.getPath() + ".json";
            try (var in = getClass().getResourceAsStream(path);
                 var reader = new InputStreamReader(Objects.requireNonNull(in, path), StandardCharsets.UTF_8)) {
                definitions.put(id, TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow());
            }
            var spec = TechniqueGrowth.definition(growth, id, definitions::get).orElseThrow();
            assertEquals(caps.get(chain.indexOf(id)).intValue(), spec.cap());
            if (!id.equals(STEP)) {
                var prior = chain.get(chain.indexOf(id) - 1);
                assertEquals(prior, definitions.get(id).previous().orElseThrow());
                assertTrue(TechniqueGrowth.support(growth, id, profile, definitions::get).isEmpty());
                profile = profile.withTechniqueMastery(prior, caps.get(chain.indexOf(prior)));
                assertEquals(3000, TechniqueGrowth.support(growth, id, profile, definitions::get).orElseThrow().studyBonusBp());
            }
            profile = TechniqueGrowth.learn(growth, id, profile, definitions::get);
            assertEquals(id.equals(STEP) ? 0 : 1, spec.stage(profile.learnedTechniques().get(id).masteryPoints()));
        }
    }

    @Test void onlyOneCastCanOutlastTheStepPauseAndGroundContactCannotRefillFlight() {
        var step = new AirReserve(new Skill(STEP, 3, 3), true);
        assertFalse(step.hang(true, false, false));
        step.stepped = true;
        for (int i = 0; i < 39; i++) assertTrue(step.hang(true, false, false));
        assertTrue(step.hang(false, true, false));
        assertTrue(step.hang(false, true, true));
        assertFalse(step.hang(false, true, false));
        assertFalse(step.hang(true, false, false));

        var flight = new AirReserve(new Skill(SKY, 4, 1), true);
        assertEquals(1, flight.steps);
        assertEquals(200, flight.ticks);
        assertEquals(32, flight.skill.speed(true));
        assertEquals(7500, flight.skill.costBp(false));
        flight.standing = 0;
        flight.spend(200);
        assertTrue(flight.rebound());
        assertTrue(flight.rebound());
        assertFalse(flight.rebound());
        assertEquals(80, flight.ticks);
        flight.spend(80);
        flight.lastDash = false;
        for (int i = 0; i < 9; i++) flight.land();
        assertEquals(0, flight.ticks);
        assertEquals(0, flight.rebounds);
        assertFalse(flight.lastDash);
        flight.land();
        assertEquals(2, flight.ticks);
        assertEquals(2, flight.rebounds);
        assertTrue(flight.lastDash);
        for (int i = 0; i < 120; i++) flight.land();
        assertEquals(flight.skill.capacity(), flight.ticks);
    }

    @Test void fallingSwordCanReachCloseTargetsAndAimStraightDown() {
        var move = CombatStyles.bundled().move(ResourceLocation.parse("yuanxian:immortal_sword_03_fall"))
                .orElseThrow().move();
        var target = new Vec3(0, 1.05, 3);
        var close = BasicCombatGeometry.swordAim(move, Vec3.ZERO, target, 0, false, 1);
        var samples = BasicCombatGeometry.scale(move.hitbox(), close.scale()).samples();
        assertEquals(3, (samples.getFirst().endZ() + samples.getLast().endZ()) * .5, .001);
        var down = BasicCombatGeometry.swordAim(move, new Vec3(0, 7, 3), target, 20, true, 1);
        assertEquals(90, down.pitch());
        assertEquals(20, down.yaw());
    }
}
