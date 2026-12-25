package com.example.yuanxian.network;

import com.example.yuanxian.item.RealmPicker.Choice;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 只传编辑前后的菜单选项，玩家身份取自连接。 */
public record RealmPickerPayload(Choice expected, Choice selection) implements CustomPacketPayload {
    public static final Type<RealmPickerPayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:realm_picker"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Choice> CHOICE = StreamCodec.of(
            (buf, choice) -> {
                buf.writeVarInt(choice.slot());
                buf.writeByte(choice.foundation());
                buf.writeByte(choice.golden());
                buf.writeByte(choice.nascent());
                buf.writeByte(choice.spirit());
            },
            buf -> new Choice(buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                    buf.readUnsignedByte(), buf.readUnsignedByte()));
    public static final StreamCodec<RegistryFriendlyByteBuf, RealmPickerPayload> STREAM_CODEC = StreamCodec.composite(
            CHOICE, RealmPickerPayload::expected, CHOICE, RealmPickerPayload::selection, RealmPickerPayload::new);

    @Override public Type<RealmPickerPayload> type() { return TYPE; }

    public record Feedback(Choice selection, String message) implements CustomPacketPayload {
        public static final Type<Feedback> TYPE = new Type<>(ResourceLocation.parse("yuanxian:realm_picker_feedback"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Feedback> STREAM_CODEC = StreamCodec.composite(
                CHOICE, Feedback::selection, ByteBufCodecs.stringUtf8(96), Feedback::message, Feedback::new);
        private static Consumer<Feedback> receiver = feedback -> {};

        public static void installReceiver(Consumer<Feedback> next) { receiver = next; }
        public void receive() { receiver.accept(this); }
        @Override public Type<Feedback> type() { return TYPE; }
    }
}
