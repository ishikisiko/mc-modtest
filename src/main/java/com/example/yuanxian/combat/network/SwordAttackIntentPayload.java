package com.example.yuanxian.combat.network;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.definition.FinisherStep;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SwordAttackIntentPayload(FinisherStep step) implements CustomPacketPayload {
    public static final Type<SwordAttackIntentPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "sword_attack_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwordAttackIntentPayload> STREAM_CODEC =
            StreamCodec.of((buf, payload) -> buf.writeByte(payload.step().ordinal()),
                    buf -> new SwordAttackIntentPayload(FinisherStep.fromWire(buf.readUnsignedByte())));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
