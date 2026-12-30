package com.example.yuanxian.npc;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.story.net.StoryDialoguePayload;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Reuses the bounded paper-page format; its channel and authority are independent of story. */
public record NpcDialoguePayload(StoryDialoguePayload page, com.example.yuanxian.sim.fate.NpcFateRoll fates,
        NpcDialogueDetails details, MentorPage mentorship) implements CustomPacketPayload {
    public NpcDialoguePayload(StoryDialoguePayload page, com.example.yuanxian.sim.fate.NpcFateRoll fates,
                              NpcDialogueDetails details) {
        this(page, fates, details, MentorPage.EMPTY);
    }
    public static final Type<NpcDialoguePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "npc_dialogue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcDialoguePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override public NpcDialoguePayload decode(RegistryFriendlyByteBuf buf) {
                    return new NpcDialoguePayload(StoryDialoguePayload.STREAM_CODEC.decode(buf), NpcFateSync.read(buf),
                            NpcDialogueDetails.read(buf), MentorPage.read(buf));
                }
                @Override public void encode(RegistryFriendlyByteBuf buf, NpcDialoguePayload value) {
                    StoryDialoguePayload.STREAM_CODEC.encode(buf, value.page());
                    NpcFateSync.write(buf, value.fates());
                    value.details().write(buf);
                    value.mentorship().write(buf);
                }
            };
    private static Consumer<NpcDialoguePayload> receiver = ignored -> { };
    public NpcDialoguePayload {
        Objects.requireNonNull(page);
        Objects.requireNonNull(details);
        Objects.requireNonNull(mentorship);
    }
    public static void installReceiver(Consumer<NpcDialoguePayload> next) { receiver = Objects.requireNonNull(next); }
    public static void receive(NpcDialoguePayload page) { receiver.accept(page); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
