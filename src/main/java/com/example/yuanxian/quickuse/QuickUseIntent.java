package com.example.yuanxian.quickuse;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Objects;

/** 请求只描述入口和位置。客户端不能指定背包来源、物品、品质或使用时间。 */
public record QuickUseIntent(Action action, int index) implements CustomPacketPayload {
    public enum Action { MARK, UNMARK, HOTBAR, WHEEL }

    public static final Type<QuickUseIntent> TYPE = new Type<>(ResourceLocation.parse("yuanxian:quick_use"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuickUseIntent> CODEC = StreamCodec.of((buf, intent) -> {
        buf.writeEnum(intent.action);
        buf.writeByte(intent.index);
    }, buf -> new QuickUseIntent(buf.readEnum(Action.class), buf.readUnsignedByte()));

    public QuickUseIntent {
        Objects.requireNonNull(action);
        int limit = action == Action.WHEEL ? QuickSlots.WHEEL_SIZE : QuickSlots.SIZE;
        if (index < 0 || index >= limit) throw new IllegalArgumentException("丹符快捷位置越界");
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, CODEC, (intent, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) QuickUseRuntime.handle(player, intent);
        }));
        registrar.playToClient(QuickUseSnapshot.TYPE, QuickUseSnapshot.CODEC, (snapshot, context) ->
                context.enqueueWork(snapshot::receive));
    }

    @Override public Type<QuickUseIntent> type() { return TYPE; }
}
