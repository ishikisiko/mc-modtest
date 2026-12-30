package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.network.MentorTrialState;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.stats.RealmKey;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MentorTrialTest {
    @Test void curriculumUsesCompleteMovesAndSkipsHeartMethods() throws IOException {
        var rules = MentorTrial.Rules.load();
        for (var path : MentorRules.get().paths()) {
            if (!path.kind().equals("art")) continue;
            for (String volume : path.volumes()) {
                var id = ResourceLocation.fromNamespaceAndPath("yuanxian", volume);
                var definition = definition(volume);
                if (definition.category() == TechniqueCategory.CORE) {
                    assertFalse(MentorTrial.canDemonstrate(id, definition), volume);
                    continue;
                }
                assertTrue(MentorTrial.canDemonstrate(id, definition), volume);
                var action = new MentorTrialAction(id, definition, rules, ResourceLocation.parse("minecraft:overworld"), 0);
                assertTrue(action.ticks() > 0, volume);
                var art = ArtDefinition.find(id).orElse(null);
                if (art == null) continue;
                int recovery = 0;
                for (int i = 0; i < art.phases().size(); i++) recovery += art.move(i, 1).totalTicks();
                for (int tick = 0; tick < recovery; tick++) assertFalse(action.advance(tick), volume);
                assertTrue(action.advance(recovery), volume);
                int effect = MentorshipSwordArt.find(id)
                        .map(sword -> art.move(0, 1).activeStartTick() + sword.durationTicks()).orElse(0);
                assertTrue(action.ticks() >= Math.max(recovery, effect), volume);
            }
        }
    }

    @Test void onlyTheTicketAndCancelFlagTravelToServer() {
        var ticket = UUID.randomUUID();
        var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            var intent = new MentorTrialState.Intent(ticket, false);
            MentorTrialState.Intent.CODEC.encode(b, intent);
            assertEquals(17, b.readableBytes());
            assertEquals(intent, MentorTrialState.Intent.CODEC.decode(b));
            for (var phase : MentorTrialState.Phase.values()) {
                var state = new MentorTrialState(ticket, phase, ResourceLocation.parse("yuanxian:jianqi_jue"),
                        new RealmKey("qi_refining", 3), "师长", "default", -1, Vec3.ZERO, 45, 60);
                MentorTrialState.CODEC.encode(b, state);
                assertEquals(state, MentorTrialState.CODEC.decode(b));
                assertEquals(0, b.readableBytes());
            }
        } finally {
            b.release();
        }
    }

    private static TechniqueDefinition definition(String id) throws IOException {
        String path = "/data/yuanxian/yuanxian/technique/" + id + ".json";
        try (var input = MentorTrialTest.class.getResourceAsStream(path);
             var reader = new InputStreamReader(Objects.requireNonNull(input, path), StandardCharsets.UTF_8)) {
            return TechniqueDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }
}
