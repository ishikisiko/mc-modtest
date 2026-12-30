package com.example.yuanxian.combat.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 只发给观察者。首包替换上一轮读数，密集目标按发送顺序追加。 */
public record ObservationState(int observerId, ResourceLocation dimension, boolean first, List<Entry> entries)
        implements CustomPacketPayload {
    public record Entry(int entityId, UUID uuid, Component label) { }
    public static final int BATCH_SIZE = 128;
    public static final Type<ObservationState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:observation_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ObservationState> STREAM_CODEC = StreamCodec.of((buf, state) -> {
        buf.writeVarInt(state.observerId);
        buf.writeResourceLocation(state.dimension);
        buf.writeBoolean(state.first);
        buf.writeVarInt(state.entries.size());
        for (Entry entry : state.entries) {
            buf.writeVarInt(entry.entityId);
            buf.writeUUID(entry.uuid);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, entry.label);
        }
    }, buf -> {
        int observer = buf.readVarInt();
        var dimension = buf.readResourceLocation();
        boolean first = buf.readBoolean();
        int count = buf.readVarInt();
        if (count < 0 || count > BATCH_SIZE) throw new IllegalArgumentException("观察目标数量超限");
        var entries = new ArrayList<Entry>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new Entry(buf.readVarInt(), buf.readUUID(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
        }
        return new ObservationState(observer, dimension, first, entries);
    });

    public ObservationState {
        entries = List.copyOf(entries);
        if (entries.size() > BATCH_SIZE) throw new IllegalArgumentException("观察目标数量超限");
    }

    private static Consumer<ObservationState> receiver = ignored -> {};
    public static void install(Consumer<ObservationState> handler) { receiver = handler; }
    public static void receive(ObservationState state) { receiver.accept(state); }
    @Override public Type<ObservationState> type() { return TYPE; }
}
