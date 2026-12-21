package com.example.yuanxian.quickuse;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.function.Consumer;

/** 只发给本人。服丹进度贴在触发位置，冷却由原版物品冷却包同步。 */
public record QuickUseSnapshot(int entityId, ResourceLocation dimension, QuickSlots slots,
                               int drinking, int remaining, int duration) implements CustomPacketPayload {
    public static final int IDLE = -1, WHEEL = QuickSlots.SIZE;
    public static final Type<QuickUseSnapshot> TYPE = new Type<>(ResourceLocation.parse("yuanxian:quick_use_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuickUseSnapshot> CODEC = StreamCodec.of((buf, view) -> {
        buf.writeVarInt(view.entityId);
        buf.writeResourceLocation(view.dimension);
        buf.writeShort(view.slots.mask());
        buf.writeByte(view.slots.wheel());
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            buf.writeBoolean(view.slots.reserved(i));
            if (view.slots.reserved(i)) buf.writeResourceLocation(view.slots.ghosts().get(i));
        }
        buf.writeByte(view.drinking);
        buf.writeVarInt(view.remaining);
        buf.writeVarInt(view.duration);
    }, buf -> {
        int owner = buf.readVarInt();
        var dimension = buf.readResourceLocation();
        int mask = buf.readUnsignedShort(), wheel = buf.readUnsignedByte();
        var ghosts = new ArrayList<ResourceLocation>(QuickSlots.SIZE);
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            ghosts.add(buf.readBoolean() ? buf.readResourceLocation() : QuickSlots.EMPTY);
        }
        return new QuickUseSnapshot(owner, dimension, new QuickSlots(mask, wheel, ghosts),
                buf.readByte(), buf.readVarInt(), buf.readVarInt());
    });

    public QuickUseSnapshot {
        if (drinking < IDLE || drinking > WHEEL || remaining < 0 || remaining > duration
                || (drinking == IDLE) != (duration == 0)) throw new IllegalArgumentException("速用服丹进度无效");
    }

    private static Consumer<QuickUseSnapshot> receiver = ignored -> {};
    public static void install(Consumer<QuickUseSnapshot> handler) { receiver = handler; }
    void receive() { receiver.accept(this); }
    @Override public Type<QuickUseSnapshot> type() { return TYPE; }
}
