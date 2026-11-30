package com.example.myvillage.exploration.treasure;

import com.example.myvillage.MyVillageMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = MyVillageMod.MOD_ID)
public record FragmentFocusPayload(int choice) implements CustomPacketPayload {
    public static final Type<FragmentFocusPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian","fragment_focus"));
    private static final StreamCodec<RegistryFriendlyByteBuf, FragmentFocusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FragmentFocusPayload::choice, FragmentFocusPayload::new);
    @Override public Type<FragmentFocusPayload> type() { return TYPE; }

    public static void register(PayloadRegistrar registrar) {
        registrar.playBidirectional(TYPE, CODEC, (message, context) -> context.enqueueWork(() -> {
            var options = FragmentSearch.Focus.values();
            if (message.choice < 0 || message.choice >= options.length) return;
            var player = context.player();
            var prior = FragmentSearch.of(player);
            new FragmentSearch(options[message.choice], prior.misses()).save(player);
            if (player instanceof ServerPlayer server) sync(server);
        }));
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new FragmentFocusPayload(FragmentSearch.of(player).focus().ordinal()));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }
}
