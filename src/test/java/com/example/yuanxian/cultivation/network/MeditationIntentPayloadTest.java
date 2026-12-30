package com.example.yuanxian.cultivation.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.meditation.MeditationStatus;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import java.lang.reflect.Method;
import java.util.List;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

class MeditationIntentPayloadTest {
    @Test
    void actionSurfaceContainsOnlyTheDefinedIntents() {
        assertEquals(
                List.of(
                        MeditationIntentAction.START_NORMAL,
                        MeditationIntentAction.START_SPIRIT,
                        MeditationIntentAction.STOP,
                        MeditationIntentAction.TRIAL_GOLDEN_LOW,
                        MeditationIntentAction.TRIAL_GOLDEN_MIDDLE, MeditationIntentAction.TRIAL_GOLDEN_HIGH,
                        MeditationIntentAction.NASCENT_REFINE, MeditationIntentAction.NASCENT_DUEL,
                        MeditationIntentAction.NASCENT_REFORM, MeditationIntentAction.SPIRIT_LOW,
                        MeditationIntentAction.SPIRIT_MIDDLE, MeditationIntentAction.SPIRIT_HIGH,
                        MeditationIntentAction.AWAKEN, MeditationIntentAction.RESUME_FATES,
                        MeditationIntentAction.RESTORE_STAGE, MeditationIntentAction.NASCENT_PILL,
                        MeditationIntentAction.NASCENT_SHATTER),
                List.of(MeditationIntentAction.values()));
    }

    @Test
    void codecRoundTripsEveryBoundedActionAsOneByte() {
        for (MeditationIntentAction action : MeditationIntentAction.values()) {
            RegistryFriendlyByteBuf buffer = buffer();
            try {
                MeditationIntentPayload payload = new MeditationIntentPayload(action);
                MeditationIntentPayload.STREAM_CODEC.encode(buffer, payload);
                assertEquals(1, buffer.readableBytes());
                assertEquals(payload, MeditationIntentPayload.STREAM_CODEC.decode(buffer));
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void codecRejectsRetiredBreakthroughAndHeavenlyTrialIdsAndUnknownActions() {
        for (int id : List.of(3, 4, 255)) {
            RegistryFriendlyByteBuf buffer = buffer();
            try {
                buffer.writeByte(id);
                assertThrows(IllegalArgumentException.class,
                        () -> MeditationIntentPayload.STREAM_CODEC.decode(buffer));
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void clientDisconnectCleanupClearsAllCultivationSnapshots() throws Exception {
        CultivationProfile profile = CultivationProfile.defaultProfile();
        CultivationTimeSnapshotPayload time = new CultivationTimeSnapshotPayload(
                1, 2, 24_000, 24, 2, -1, -1, -1, false);
        MeditationStatus meditation = MeditationStatus.idle(MeditationStopReason.NONE);

        invokeClientState("replace", CultivationSnapshotPayload.class, new CultivationSnapshotPayload(profile));
        invokeClientState("replaceTime", CultivationTimeSnapshotPayload.class, time);
        invokeClientState("replaceMeditation", MeditationStatus.class, meditation);
        assertEquals(profile, ClientCultivationState.latest().orElseThrow());
        assertEquals(time, ClientCultivationState.time().orElseThrow());
        assertEquals(meditation, ClientCultivationState.meditation().orElseThrow());

        invokeClientState("clear", null, null);

        assertTrue(ClientCultivationState.latest().isEmpty());
        assertEquals(com.example.yuanxian.cultivation.fate.FateState.empty(), ClientCultivationState.fates());
        assertEquals(8, ClientCultivationState.fateBudget());
        assertTrue(ClientCultivationState.time().isEmpty());
        assertTrue(ClientCultivationState.meditation().isEmpty());
    }

    private static void invokeClientState(String name, Class<?> parameterType, Object value)
            throws Exception {
        Method method = parameterType == null
                ? ClientCultivationState.class.getDeclaredMethod(name)
                : ClientCultivationState.class.getDeclaredMethod(name, parameterType);
        method.setAccessible(true);
        if (parameterType == null) {
            method.invoke(null);
        } else {
            method.invoke(null, value);
        }
    }

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(
                Unpooled.buffer(),
                RegistryAccess.EMPTY,
                ConnectionType.NEOFORGE);
    }
}
