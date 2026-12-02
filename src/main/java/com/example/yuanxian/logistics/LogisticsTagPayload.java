package com.example.yuanxian.logistics;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record LogisticsTagPayload(int menu, String tag) implements CustomPacketPayload {
    public static final Type<LogisticsTagPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "logistics_tag"));
    private static final StreamCodec<RegistryFriendlyByteBuf, LogisticsTagPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LogisticsTagPayload::menu,
            ByteBufCodecs.stringUtf8(128), LogisticsTagPayload::tag,
            LogisticsTagPayload::new);

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof LogisticsMenu menu
                    && menu.containerId == payload.menu) {
                var id = ResourceLocation.tryParse(payload.tag);
                if (id != null) menu.addTag(player, id);
            }
        });
    }

    @Override public Type<LogisticsTagPayload> type() { return TYPE; }
}
