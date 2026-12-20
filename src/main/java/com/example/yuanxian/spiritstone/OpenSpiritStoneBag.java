package com.example.yuanxian.spiritstone;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record OpenSpiritStoneBag(int menuId, String source) implements CustomPacketPayload {
    private static final Type<OpenSpiritStoneBag> TYPE = new Type<>(ResourceLocation.parse("yuanxian:open_spirit_stone_bag"));
    private static final StreamCodec<RegistryFriendlyByteBuf, OpenSpiritStoneBag> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpenSpiritStoneBag::menuId,
            ByteBufCodecs.stringUtf8(160), OpenSpiritStoneBag::source, OpenSpiritStoneBag::new);

    @Override public Type<OpenSpiritStoneBag> type() { return TYPE; }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, CODEC, (msg, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) msg.open(player);
        }));
    }

    private void open(ServerPlayer player) {
        var menu = player.containerMenu;
        if (menu.containerId != menuId || !menu.getCarried().isEmpty() || !menu.stillValid(player)
                || player.isSpectator() || !player.isAlive() || menu instanceof SpiritStoneBagMenu) return;
        for (var slot : SpiritStoneSources.slots(player, true)) {
            if (!slot.key().equals(source)) continue;
            var bag = slot.read().get();
            if (!SpiritStoneStorage.isBag(bag)) return;
            player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
                    new SpiritStoneBagMenu(id, inventory, source), bag.getHoverName()), buf -> buf.writeUtf(source, 160));
            return;
        }
    }
}
