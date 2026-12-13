package com.example.yuanxian.story.net;

import com.example.yuanxian.story.craft.CraftHint;
import com.example.yuanxian.story.craft.FirstCraftProgress;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FirstCraftViewPayload(FirstCraftProgress progress, CraftHint hint, boolean inventoryFull)
        implements CustomPacketPayload {
    public static final Type<FirstCraftViewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "first_craft_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FirstCraftViewPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override public FirstCraftViewPayload decode(RegistryFriendlyByteBuf b) {
            return StoryWire.decode(() -> {
                var progress = FirstCraftProgress.of(b.readByte(), b.readUnsignedByte(), b.readUnsignedByte());
                var steps = CraftHint.Step.values();
                var step = steps[StoryWire.count(b, steps.length - 1, "cue")];
                var hint = new CraftHint(step, b.readBoolean() ? b.readBlockPos() : null);
                return new FirstCraftViewPayload(progress, hint, b.readBoolean());
            });
        }
        @Override public void encode(RegistryFriendlyByteBuf b, FirstCraftViewPayload p) {
            b.writeByte(p.progress.index());
            b.writeByte(p.progress.completed());
            b.writeByte(p.progress.claimed());
            b.writeVarInt(p.hint.step().ordinal());
            b.writeBoolean(p.hint.target() != null);
            if (p.hint.target() != null) b.writeBlockPos(p.hint.target());
            b.writeBoolean(p.inventoryFull);
        }
    };

    private static volatile Consumer<FirstCraftViewPayload> receiver = ignored -> { };
    public static void installReceiver(Consumer<FirstCraftViewPayload> next) { receiver = next; }
    static void receive(FirstCraftViewPayload payload) { receiver.accept(payload); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
