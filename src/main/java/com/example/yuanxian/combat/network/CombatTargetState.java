package com.example.yuanxian.combat.network;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CombatTargetState(int entityId) implements CustomPacketPayload {
    public static final Type<CombatTargetState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:combat_target"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatTargetState> STREAM_CODEC =
            StreamCodec.of((buf, value) -> buf.writeVarInt(value.entityId), buf -> new CombatTargetState(buf.readVarInt()));
    private static Consumer<CombatTargetState> receiver = ignored -> {};

    public static void install(Consumer<CombatTargetState> handler) { receiver = handler; }
    public static void receive(CombatTargetState state) { receiver.accept(state); }
    @Override public Type<CombatTargetState> type() { return TYPE; }
}
