package com.example.yuanxian.combat.network;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 一次削韧的结果，只供头顶韧性条显示。lost 是已削部分占平时上限的比例，guard 大于 0 表示这一下打出失衡。 */
public record PoiseState(int entityId, int attackerId, float lost, int stun, int guard, boolean slowMove)
        implements CustomPacketPayload {
    public static final Type<PoiseState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:poise_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PoiseState> STREAM_CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.entityId);
        buf.writeVarInt(value.attackerId);
        buf.writeFloat(value.lost);
        buf.writeVarInt(value.stun);
        buf.writeVarInt(value.guard);
        buf.writeBoolean(value.slowMove);
    }, buf -> new PoiseState(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
    private static Consumer<PoiseState> receiver = ignored -> {};

    public static void install(Consumer<PoiseState> handler) { receiver = handler; }
    public static void receive(PoiseState state) { receiver.accept(state); }
    @Override public Type<PoiseState> type() { return TYPE; }
}
