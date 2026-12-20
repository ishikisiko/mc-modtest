package com.example.yuanxian.cultivation.network;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record MeditationIntentPayload(MeditationIntentAction action) implements CustomPacketPayload {
    public static final Type<MeditationIntentPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "meditation_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MeditationIntentPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public MeditationIntentPayload decode(RegistryFriendlyByteBuf buffer) {
                    int networkId = buffer.readUnsignedByte();
                    MeditationIntentAction action = switch (networkId) {
                        case 0 -> MeditationIntentAction.START_NORMAL;
                        case 1 -> MeditationIntentAction.START_SPIRIT;
                        case 2 -> MeditationIntentAction.STOP;
                        case 3 -> MeditationIntentAction.START_BREAKTHROUGH;
                        case 4 -> MeditationIntentAction.TRIAL_FOUNDATION_HEAVEN;
                        case 5 -> MeditationIntentAction.TRIAL_GOLDEN_LOW;
                        case 6 -> MeditationIntentAction.TRIAL_GOLDEN_MIDDLE;
                        case 7 -> MeditationIntentAction.TRIAL_GOLDEN_HIGH;
                        case 8 -> MeditationIntentAction.NASCENT_REFINE;
                        case 9 -> MeditationIntentAction.NASCENT_DUEL;
                        case 10 -> MeditationIntentAction.NASCENT_REFORM;
                        case 11 -> MeditationIntentAction.SPIRIT_LOW;
                        case 12 -> MeditationIntentAction.SPIRIT_MIDDLE;
                        case 13 -> MeditationIntentAction.SPIRIT_HIGH;
                        case 14 -> MeditationIntentAction.AWAKEN;
                        case 15 -> MeditationIntentAction.RESUME_FATES;
                        default -> throw new IllegalArgumentException(
                                "Unknown meditation intent network id " + networkId);
                    };
                    return new MeditationIntentPayload(action);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, MeditationIntentPayload payload) {
                    buffer.writeByte(switch (payload.action()) {
                        case START_NORMAL -> 0;
                        case START_SPIRIT -> 1;
                        case STOP -> 2;
                        case START_BREAKTHROUGH -> 3;
                        case TRIAL_FOUNDATION_HEAVEN -> 4;
                        case TRIAL_GOLDEN_LOW -> 5;
                        case TRIAL_GOLDEN_MIDDLE -> 6;
                        case TRIAL_GOLDEN_HIGH -> 7;
                        case NASCENT_REFINE -> 8;
                        case NASCENT_DUEL -> 9;
                        case NASCENT_REFORM -> 10;
                        case SPIRIT_LOW -> 11;
                        case SPIRIT_MIDDLE -> 12;
                        case SPIRIT_HIGH -> 13;
                        case AWAKEN -> 14;
                        case RESUME_FATES -> 15;
                    });
                }
            };

    public MeditationIntentPayload {
        Objects.requireNonNull(action, "action");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
