package com.example.myvillage.sim.runtime.economy;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Names occupying the two bidder seats for the current lot. */
public record AuctionRosterPayload(int menuId, long token, List<String> bidders) implements CustomPacketPayload {
    public static final Type<AuctionRosterPayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:auction_roster"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionRosterPayload> STREAM_CODEC =
            StreamCodec.of(AuctionRosterPayload::write, AuctionRosterPayload::read);

    public AuctionRosterPayload {
        bidders = List.copyOf(bidders);
        if (menuId < 0 || menuId > 255 || bidders.size() > 2 || bidders.stream().anyMatch(name -> name.length() > 64))
            throw new IllegalArgumentException("竞拍者名单越界");
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof EconomyMenu menu) menu.receiveAuctionBidders(payload);
        }));
    }

    private static void write(RegistryFriendlyByteBuf buf, AuctionRosterPayload payload) {
        buf.writeVarInt(payload.menuId());
        buf.writeLong(payload.token());
        buf.writeVarInt(payload.bidders().size());
        for (String name : payload.bidders()) buf.writeUtf(name, 64);
    }

    private static AuctionRosterPayload read(RegistryFriendlyByteBuf buf) {
        int id = buf.readVarInt();
        long token = buf.readLong();
        int count = buf.readVarInt();
        if (count < 0 || count > 2) throw new IllegalArgumentException("竞拍者人数越界");
        var names = new ArrayList<String>(count);
        for (int i = 0; i < count; i++) names.add(buf.readUtf(64));
        return new AuctionRosterPayload(id, token, names);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
