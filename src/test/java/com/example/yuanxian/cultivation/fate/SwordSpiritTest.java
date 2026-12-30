package com.example.yuanxian.cultivation.fate;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.cultivation.fate.SwordSpiritNetwork.Blade;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityCooldowns;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SwordSpiritTest {
    private static final ResourceLocation CUT = ResourceLocation.parse("yuanxian:qinglian_jiange");
    private static final ResourceLocation WARD = ResourceLocation.parse("yuanxian:huti_jianzhen");
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID SWORD = UUID.randomUUID();

    @BeforeAll static void setup() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void chargeAndLessonsAreBoundToTheSwordAcrossOtherFateChanges() {
        var stages = FateReworkRules.get().stages();
        assertEquals(List.of(0, 0, 1, 3, 3), stages.stream().map(FateReworkRules.Stage::lessons).toList());
        var extras = FateExtras.EMPTY.withSword(SWORD).withVictory(1, "筑基").withVictory(2, "金丹");
        var learned = extras.bond().teach(0, stages.get(2).lessons(), CUT);
        assertThrows(IllegalArgumentException.class, () -> learned.teach(1, stages.get(2).lessons(), WARD));
        var next = extras.withBond(learned).withVictory(3, "元婴");
        var stage = stages.get(3);
        int capacity = stage.capacity();
        var edited = next.bond().teach(2, stage.lessons(), CUT).teach(1, stage.lessons(), WARD);
        assertEquals(List.of(SkillBindings.EMPTY, WARD, CUT), edited.lessons());
        assertThrows(IllegalArgumentException.class, () -> new SwordBond(1, List.of(CUT, CUT, WARD)));
        assertThrows(IllegalArgumentException.class, () -> edited.spend(capacity + 1));
        var used = edited.spend(stage.charge() + 1).charged(stage.charge(), capacity);
        assertEquals(capacity - 1, used.power());
        assertEquals(capacity, used.charged(stage.charge(), capacity).power());
        var saved = next.withBond(used).choose(1).redeemed().examined(java.util.Set.of("cache"));
        var json = FateExtras.CODEC.encodeStart(JsonOps.INSTANCE, saved).getOrThrow();
        var read = FateExtras.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(used, read.bond());
        assertEquals(SWORD, read.sword().orElseThrow());
        assertEquals(3, read.victories().size());
        var cooldowns = new FateAbilityCooldowns();
        cooldowns.start(SWORD, CUT, 100, 60);
        assertEquals(0, cooldowns.remaining(OWNER, CUT, 120));
        assertEquals(40, cooldowns.remaining(SWORD, CUT, 120));
    }

    @Test void evolutionNeedsBothContributorsOnOneTargetAndExpiresAtIdleLimit() {
        var rules = FateReworkRules.get();
        var trial = new CompanionSwordRuntime.Trial(SWORD, 1, 50, 0, false, false);
        double threshold = rules.trialFraction() * 100;
        assertFalse(trial.hit(51, threshold, false).complete(52, 100));
        assertFalse(trial.hit(51, threshold, true).complete(52, 100));
        var combined = trial.hit(51, threshold / 2, true).hit(53, threshold / 2, false);
        assertTrue(combined.complete(53, 100));
        assertFalse(combined.complete(53, 101));
        assertFalse(combined.complete(53 + rules.trialIdle(), 100));
    }

    @Test void boundedRequestsAndIndependentFlightAndSpellPacketsRoundTrip() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry, ConnectionType.NEOFORGE);
        var world = ResourceLocation.parse("minecraft:overworld");
        try {
            var intent = new SwordSpiritNetwork.Teach(2, WARD);
            SwordSpiritNetwork.Teach.CODEC.encode(buffer, intent);
            assertEquals(intent, SwordSpiritNetwork.Teach.CODEC.decode(buffer));
            var state = new SwordSpiritNetwork.Status(OWNER, world, 4, true, true,
                    SwordBond.EMPTY.charged(100, 200).teach(1, 3, CUT), 1579);
            SwordSpiritNetwork.Status.CODEC.encode(buffer, state);
            assertEquals(state, SwordSpiritNetwork.Status.CODEC.decode(buffer));
            var blades = java.util.stream.IntStream.range(0, 5)
                    .mapToObj(i -> new Blade(i, new Vec3(i, -14, 20), 60, -45, true)).toList();
            var frame = new SwordSpiritNetwork.Flight(OWNER, world, blades);
            SwordSpiritNetwork.Flight.CODEC.encode(buffer, frame);
            assertEquals(frame, SwordSpiritNetwork.Flight.CODEC.decode(buffer));
            var spell = new SwordSpiritNetwork.Spell(OWNER, world, new CombatArtStatePayload(3, CUT,
                    CombatArtStatePayload.PULSE, 2, 7, 32, 1234, Vec3.ZERO, 95, 0, 1, 0, -22));
            SwordSpiritNetwork.Spell.CODEC.encode(buffer, spell);
            assertEquals(spell, SwordSpiritNetwork.Spell.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
            assertThrows(IllegalArgumentException.class, () -> new SwordSpiritNetwork.Flight(OWNER, world,
                    List.of(blades.getFirst(), blades.getFirst())));
            buffer.writeByte(SwordBond.SLOTS);
            buffer.writeUtf(CUT.toString());
            assertThrows(IllegalArgumentException.class, () -> SwordSpiritNetwork.Teach.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }
}
