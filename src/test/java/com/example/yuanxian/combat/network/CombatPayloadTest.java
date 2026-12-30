package com.example.yuanxian.combat.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.definition.FinisherStep;
import com.example.yuanxian.combat.session.CombatStopReason;
import com.example.yuanxian.network.ModPayloads;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

class CombatPayloadTest {
    private static final ResourceLocation MOVE =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "basic_sword_01_thrust");

    @Test
    void c2sIntentsCarryNoAuthorityFieldsOrBytes() {
        assertEquals(1, SwordAttackIntentPayload.class.getRecordComponents().length);
        assertEquals(0, CombatChargeIntentPayload.class.getRecordComponents().length);
        assertEquals(0, CombatReleaseIntentPayload.class.getRecordComponents().length);
        assertEquals(0, CombatCancelChargeIntentPayload.class.getRecordComponents().length);

        RegistryFriendlyByteBuf buffer = buffer();
        try {
            CombatChargeIntentPayload.STREAM_CODEC.encode(buffer, CombatChargeIntentPayload.INSTANCE);
            CombatReleaseIntentPayload.STREAM_CODEC.encode(buffer, CombatReleaseIntentPayload.INSTANCE);
            CombatCancelChargeIntentPayload.STREAM_CODEC.encode(buffer, CombatCancelChargeIntentPayload.INSTANCE);
            assertEquals(0, buffer.readableBytes());
            for (FinisherStep step : FinisherStep.values()) {
                var intent = new SwordAttackIntentPayload(step);
                SwordAttackIntentPayload.STREAM_CODEC.encode(buffer, intent);
                assertEquals(1, buffer.readableBytes());
                assertEquals(intent, SwordAttackIntentPayload.STREAM_CODEC.decode(buffer));
            }
            buffer.writeByte(3);
            assertThrows(IllegalArgumentException.class, () -> SwordAttackIntentPayload.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void skillStateRoundTripsEveryPhaseAndRejectsNonFiniteOrUnboundedValues() {
        for (CombatSkillStatePayload.Phase phase : CombatSkillStatePayload.Phase.values()) {
            assertRoundTrip(new CombatSkillStatePayload(42, MOVE, 5, 200, phase,
                    new Vec3(1, 2, 3), new Vec3(0, .6, .8), 255), CombatSkillStatePayload.STREAM_CODEC);
        }
        assertThrows(IllegalArgumentException.class, () -> new CombatSkillStatePayload(42, MOVE, 5, 200,
                CombatSkillStatePayload.Phase.WAVE, Vec3.ZERO, Vec3.ZERO, 256));
    }

    @Test
    void clientboundPayloadsRoundTripBoundedAuthority() {
        assertRoundTrip(
                new CombatModeSnapshotPayload(CombatMode.CULTIVATION, 7),
                CombatModeSnapshotPayload.STREAM_CODEC);
        assertRoundTrip(
                new CombatAttackStartPayload(
                        42,
                        ResourceLocation.fromNamespaceAndPath(
                                "yuanxian", "basic_sword_03_rising_cut"),
                        1_234,
                        8,
                        -37.5F, 1.15F, 18.0F, 0.72F, true),
                CombatAttackStartPayload.STREAM_CODEC);
        assertRoundTrip(
                new CombatAttackStopPayload(42, 8, CombatStopReason.WEAPON_CHANGED),
                CombatAttackStopPayload.STREAM_CODEC);
        assertRoundTrip(
                new CombatHitConfirmPayload(42, 8, 2),
                CombatHitConfirmPayload.STREAM_CODEC);
        assertRoundTrip(
                new CombatImpactPayload(
                        42,
                        8,
                        ResourceLocation.fromNamespaceAndPath("yuanxian", "basic_sword_05_lunge_thrust"),
                        List.of(7, 99),
                        List.of(new Vec3(1.25, 65.5, -3.0), new Vec3(-0.125, 64.0, 2.75))),
                CombatImpactPayload.STREAM_CODEC);
    }

    @Test
    void impactPayloadNeedsAlignedBoundedContacts() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CombatImpactPayload(42, 8, MOVE, List.of(), List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CombatImpactPayload(42, 8, MOVE, List.of(1, 2), List.of(Vec3.ZERO)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CombatImpactPayload(42, 0, MOVE, List.of(1), List.of(Vec3.ZERO)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CombatImpactPayload(42, 8, MOVE, List.of(1), List.of(new Vec3(Double.NaN, 0.0, 0.0))));
    }

    @Test
    void impactNamesTheMoveByIdAndProtocolIsBumped() {
        CombatImpactPayload impact = new CombatImpactPayload(42, 8, MOVE, List.of(1), List.of(Vec3.ZERO));
        assertEquals(MOVE, impact.moveId());
        assertThrows(
                NullPointerException.class,
                () -> new CombatImpactPayload(42, 8, null, List.of(1), List.of(Vec3.ZERO)));
        // Attacker, revision, move id, struck ids and contact points only: no damage or health.
        assertEquals(
                List.of("attackerEntityId", "revision", "moveId", "struckEntityIds", "contactPoints"),
                java.util.Arrays.stream(CombatImpactPayload.class.getRecordComponents())
                        .map(java.lang.reflect.RecordComponent::getName)
                        .toList());
        assertEquals("143", ModPayloads.PROTOCOL_VERSION);
        assertRoundTrip(new AirInput((byte) 0x51), AirInput.STREAM_CODEC);
        assertThrows(IllegalArgumentException.class, () -> new AirInput((byte) 0x80));
        assertRoundTrip(new CombatAttackStartPayload(7, MOVE, 44, 5, 30, 1, 90, 1, true, 42, true),
                CombatAttackStartPayload.STREAM_CODEC);
        assertRoundTrip(new AirState(7, AirState.Pose.SKY_FLY, 2, 1, 137, 200, false, true,
                new Vec3(1.25, -.25, .5)), AirState.STREAM_CODEC);
        assertRoundTrip(new DamageNumber(7, new Vec3(2, 70, -4), 12.5F, true, true, false), DamageNumber.STREAM_CODEC);
        assertThrows(IllegalArgumentException.class, () -> new DamageNumber(7, Vec3.ZERO, Float.NaN, false, false, false));
    }

    @Test
    void observationTransmitsOnlyVisibleLabelsAndTargetIdentities() {
        // 文本组件编解码器会读取原版注册表。
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var level = ResourceLocation.parse("minecraft:overworld");
        var exact = new ObservationState.Entry(11, java.util.UUID.randomUUID(),
                net.minecraft.network.chat.Component.translatable("exploration.yuanxian.qi", 2));
        var hidden = new ObservationState.Entry(12, java.util.UUID.randomUUID(),
                net.minecraft.network.chat.Component.literal("深不可测"));
        assertRoundTrip(new ObservationState(7, level, true, List.of(exact, hidden)), ObservationState.STREAM_CODEC);
        assertRoundTrip(new ObservationState(7, level, true, List.of()), ObservationState.STREAM_CODEC);
        assertRoundTrip(new ObservationState(7, level, false, List.of(exact)), ObservationState.STREAM_CODEC);
        assertThrows(IllegalArgumentException.class, () -> new ObservationState(7, level, true,
                java.util.Collections.nCopies(ObservationState.BATCH_SIZE + 1, exact)));
    }

    @Test
    void hitConfirmationRequiresAnActionAndAHit() {
        assertThrows(IllegalArgumentException.class, () -> new CombatHitConfirmPayload(42, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new CombatHitConfirmPayload(42, 8, 0));
        assertThrows(IllegalArgumentException.class, () -> new CombatHitConfirmPayload(-1, 8, 1));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CombatAttackStartPayload(
                        42,
                        ResourceLocation.fromNamespaceAndPath("yuanxian", "basic_sword_01_thrust"),
                        1,
                        1,
                        Float.NaN,1F));
    }

    @Test
    void dodgeIntentIsOneByteOfMovementInput() {
        assertEquals(
                List.of("direction"),
                java.util.Arrays.stream(CombatDodgeIntentPayload.class.getRecordComponents())
                        .map(java.lang.reflect.RecordComponent::getName)
                        .toList());
        for (DodgeDirection direction : DodgeDirection.values()) {
            RegistryFriendlyByteBuf buffer = buffer();
            try {
                CombatDodgeIntentPayload payload = new CombatDodgeIntentPayload(direction);
                CombatDodgeIntentPayload.STREAM_CODEC.encode(buffer, payload);
                assertEquals(1, buffer.readableBytes());
                assertEquals(payload, CombatDodgeIntentPayload.STREAM_CODEC.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
        assertThrows(NullPointerException.class, () -> new CombatDodgeIntentPayload(null));
        RegistryFriendlyByteBuf malformed = buffer();
        try {
            malformed.writeByte(DodgeDirection.values().length);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> CombatDodgeIntentPayload.STREAM_CODEC.decode(malformed));
        } finally {
            malformed.release();
        }
    }

    @Test
    void dodgeStartRoundTripsAndRejectsOutOfBoundsFields() {
        ResourceLocation technique = ResourceLocation.fromNamespaceAndPath("yuanxian", "taxue_wuhen");
        CombatDodgeStartPayload start = new CombatDodgeStartPayload(42, 1_234L, -135.0F, 3.5F, 7, 7, 24, technique);
        assertRoundTrip(start, CombatDodgeStartPayload.STREAM_CODEC);
        assertRoundTrip(
                new CombatDodgeStartPayload(0, 0L, 180.0F, 0.0F, 0, 6, 0, technique),
                CombatDodgeStartPayload.STREAM_CODEC);
        assertNotNull(start.type());

        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(-1, 1L, 0.0F, 3.5F, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, -1L, 0.0F, 3.5F, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, -0.1F, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, Float.NaN, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, Float.POSITIVE_INFINITY, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, Float.NaN, 3.5F, 5, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, 3.5F, -1, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, 3.5F, 5, 6, -1, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, 3.5F, 7, 6, 30, technique));
        assertThrows(IllegalArgumentException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, 3.5F, 0, 0, 30, technique));
        assertThrows(NullPointerException.class,
                () -> new CombatDodgeStartPayload(42, 1L, 0.0F, 3.5F, 5, 6, 30, null));
    }

    @Test
    void malformedEnumsAreRejected() {
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            buffer.writeByte(255);
            buffer.writeVarLong(0);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> CombatModeSnapshotPayload.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    private static <T> void assertRoundTrip(
            T payload,
            net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            codec.encode(buffer, payload);
            assertEquals(payload, codec.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(
                Unpooled.buffer(),
                RegistryAccess.EMPTY,
                ConnectionType.NEOFORGE);
    }
}
