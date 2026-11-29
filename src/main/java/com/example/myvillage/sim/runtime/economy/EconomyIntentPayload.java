package com.example.myvillage.sim.runtime.economy;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EconomyIntentPayload(int menuId, long token, int sequence, int row, int quote, int operation) implements CustomPacketPayload {
    public static final int DEFAULT = 0, ONLY_LOT = 1, PASS = 2;
    public static final Type<EconomyIntentPayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:economy_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EconomyIntentPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EconomyIntentPayload::menuId, ByteBufCodecs.VAR_LONG, EconomyIntentPayload::token,
            ByteBufCodecs.VAR_INT, EconomyIntentPayload::sequence, ByteBufCodecs.VAR_INT, EconomyIntentPayload::row,
            ByteBufCodecs.VAR_INT, EconomyIntentPayload::quote, ByteBufCodecs.VAR_INT, EconomyIntentPayload::operation,
            EconomyIntentPayload::new);
    public EconomyIntentPayload(int menuId, long token, int sequence, int row) {
        this(menuId, token, sequence, row, 0, DEFAULT);
    }
    public EconomyIntentPayload(int menuId, long token, int sequence, int row, int quote) {
        this(menuId, token, sequence, row, quote, DEFAULT);
    }
    public EconomyIntentPayload {
        if (menuId < 0 || menuId > 255 || sequence < 0 || sequence > 30000 || row < 0 || row >= EconomyMenu.MAX_ROWS
                || quote < 0 || quote > TianhengAuctionData.PRICE_LIMIT || operation < DEFAULT || operation > PASS)
            throw new IllegalArgumentException("兑换意图越界");
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
