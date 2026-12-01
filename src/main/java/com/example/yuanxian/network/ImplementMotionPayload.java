package com.example.yuanxian.network;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/** A server-confirmed accent on one of the actor's held implements. */
public record ImplementMotionPayload(int actorId, InteractionHand hand, ResourceLocation item) implements CustomPacketPayload {
    public static final Type<ImplementMotionPayload> TYPE =
            new Type<>(ResourceLocation.parse("yuanxian:implement_motion"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ImplementMotionPayload> STREAM_CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeVarInt(value.actorId());
                buf.writeEnum(value.hand());
                buf.writeResourceLocation(value.item());
            }, buf -> new ImplementMotionPayload(buf.readVarInt(), buf.readEnum(InteractionHand.class),
                    buf.readResourceLocation()));

    private static Consumer<ImplementMotionPayload> receiver = ignored -> {};

    public ImplementMotionPayload {
        if (actorId < 0) throw new IllegalArgumentException("Invalid implement motion actor");
        Objects.requireNonNull(hand, "hand");
        Objects.requireNonNull(item, "item");
    }

    public static void installReceiver(Consumer<ImplementMotionPayload> handler) {
        receiver = Objects.requireNonNull(handler);
    }

    public static void receive(ImplementMotionPayload payload) { receiver.accept(payload); }

    @Override public Type<ImplementMotionPayload> type() { return TYPE; }
}
