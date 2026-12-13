package com.example.yuanxian.story.net;

import com.example.yuanxian.story.craft.FirstCraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Explicit stop/track rather than toggle: a duplicate or late stop cannot select another task. */
public record FirstCraftIntentPayload(FirstCraft task, Action action) implements CustomPacketPayload {
    public enum Action { TRACK, STOP, CLAIM }
    public static final Type<FirstCraftIntentPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "first_craft_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FirstCraftIntentPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override public FirstCraftIntentPayload decode(RegistryFriendlyByteBuf b) {
            return new FirstCraftIntentPayload(
                    FirstCraft.values()[StoryWire.count(b, FirstCraft.values().length - 1, "task")],
                    Action.values()[StoryWire.count(b, Action.values().length - 1, "action")]);
        }
        @Override public void encode(RegistryFriendlyByteBuf b, FirstCraftIntentPayload p) {
            b.writeVarInt(p.task.ordinal());
            b.writeVarInt(p.action.ordinal());
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
