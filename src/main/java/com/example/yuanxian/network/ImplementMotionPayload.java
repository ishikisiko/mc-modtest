package com.example.yuanxian.network;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** A server-confirmed action point and its presentation direction. */
public record ImplementMotionPayload(ResourceLocation item, Vec3 origin, float yaw) implements CustomPacketPayload {
    public static final Type<ImplementMotionPayload> TYPE =
            new Type<>(ResourceLocation.parse("yuanxian:implement_motion"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ImplementMotionPayload> STREAM_CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeResourceLocation(value.item());
                buf.writeDouble(value.origin().x);
                buf.writeDouble(value.origin().y);
                buf.writeDouble(value.origin().z);
                buf.writeFloat(value.yaw());
            }, buf -> new ImplementMotionPayload(buf.readResourceLocation(),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat()));

    private static Consumer<ImplementMotionPayload> receiver = ignored -> {};

    public ImplementMotionPayload {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(origin, "origin");
        if (!Float.isFinite(yaw) || Math.abs(yaw) > 180
                || !Double.isFinite(origin.x) || !Double.isFinite(origin.y) || !Double.isFinite(origin.z)) {
            throw new IllegalArgumentException("Invalid implement motion point");
        }
    }

    public static void installReceiver(Consumer<ImplementMotionPayload> handler) {
        receiver = Objects.requireNonNull(handler);
    }

    public static void receive(ImplementMotionPayload payload) { receiver.accept(payload); }

    @Override public Type<ImplementMotionPayload> type() { return TYPE; }
}
