package com.example.yuanxian.network;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TechniquePickerPayload(ResourceLocation technique, Action action, int points) implements CustomPacketPayload {
    public enum Action { MANUAL, LEARN, MASTERY }

    public static final Type<TechniquePickerPayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:technique_picker"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TechniquePickerPayload> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeResourceLocation(value.technique);
                buf.writeEnum(value.action);
                buf.writeVarInt(value.points);
            },
            buf -> new TechniquePickerPayload(buf.readResourceLocation(), buf.readEnum(Action.class), buf.readVarInt()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public record Feedback(ResourceLocation technique, String message) implements CustomPacketPayload {
        public static final Type<Feedback> TYPE = new Type<>(ResourceLocation.parse("yuanxian:technique_picker_feedback"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Feedback> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Feedback::technique,
                ByteBufCodecs.stringUtf8(96), Feedback::message, Feedback::new);
        private static Consumer<Feedback> receiver = feedback -> {};
        public static void installReceiver(Consumer<Feedback> next) { receiver = next; }
        public void receive() { receiver.accept(this); }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
