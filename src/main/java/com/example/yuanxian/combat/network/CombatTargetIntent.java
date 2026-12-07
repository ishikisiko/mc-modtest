package com.example.yuanxian.combat.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CombatTargetIntent(TargetSelection selection) implements CustomPacketPayload {
    public enum TargetSelection { TOGGLE, LEFT, RIGHT }

    public static final Type<CombatTargetIntent> TYPE = new Type<>(ResourceLocation.parse("yuanxian:combat_target_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatTargetIntent> STREAM_CODEC =
            StreamCodec.of((buf, value) -> buf.writeEnum(value.selection), buf -> new CombatTargetIntent(buf.readEnum(TargetSelection.class)));

    @Override public Type<CombatTargetIntent> type() { return TYPE; }
}
