package com.example.yuanxian.worldplan.landmark;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record DonghuangTransferIntent(int container, long session, ResourceLocation from, ResourceLocation to,
                                     int amount, long fromPoints, long toPoints) implements CustomPacketPayload {
    public static final Type<DonghuangTransferIntent> TYPE = new Type<>(ResourceLocation.parse("yuanxian:donghuang_transfer"));
    private static final StreamCodec<RegistryFriendlyByteBuf, DonghuangTransferIntent> CODEC = new StreamCodec<>() {
        @Override public DonghuangTransferIntent decode(RegistryFriendlyByteBuf data) {
            return new DonghuangTransferIntent(data.readVarInt(), data.readLong(), data.readResourceLocation(),
                    data.readResourceLocation(), data.readVarInt(), data.readVarLong(), data.readVarLong());
        }

        @Override public void encode(RegistryFriendlyByteBuf data, DonghuangTransferIntent p) {
            data.writeVarInt(p.container());
            data.writeLong(p.session());
            data.writeResourceLocation(p.from());
            data.writeResourceLocation(p.to());
            data.writeVarInt(p.amount());
            data.writeVarLong(p.fromPoints());
            data.writeVarLong(p.toPoints());
        }
    };

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof DonghuangTransferMenu menu) menu.transfer(player, payload);
        }));
    }
}
