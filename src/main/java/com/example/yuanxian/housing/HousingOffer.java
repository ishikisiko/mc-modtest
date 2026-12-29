package com.example.yuanxian.housing;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 布局为岛内相对坐标，客户端无须持有任何传送目标。 */
public record HousingOffer(UUID nonce, boolean open, boolean hasReturn, int width, int depth, int defaultZ,
        int padX, int padZ, int padEndX, int padEndZ, String status, int buildCost, String currency, String message,
        String currentHouse, int currentTurn, int currentX, int currentZ, Operation operation) implements CustomPacketPayload {
    public enum Operation {
        OFF, ON, QUEUED, DISABLED, SUSPENDED;

        public boolean requested() { return this == ON || this == QUEUED || this == SUSPENDED; }
    }

    public static final Type<HousingOffer> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "housing_offer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HousingOffer> STREAM_CODEC = new StreamCodec<>() {
        @Override public HousingOffer decode(RegistryFriendlyByteBuf b) {
            return new HousingOffer(b.readUUID(), b.readBoolean(), b.readBoolean(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readUtf(32), b.readVarInt(), b.readUtf(256), b.readUtf(512),
                    b.readUtf(48), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readEnum(Operation.class));
        }
        @Override public void encode(RegistryFriendlyByteBuf b, HousingOffer p) {
            b.writeUUID(p.nonce);
            b.writeBoolean(p.open);
            b.writeBoolean(p.hasReturn);
            b.writeVarInt(p.width);
            b.writeVarInt(p.depth);
            b.writeVarInt(p.defaultZ);
            b.writeVarInt(p.padX);
            b.writeVarInt(p.padZ);
            b.writeVarInt(p.padEndX);
            b.writeVarInt(p.padEndZ);
            b.writeUtf(p.status, 32);
            b.writeVarInt(p.buildCost);
            b.writeUtf(p.currency, 256);
            b.writeUtf(p.message, 512);
            b.writeUtf(p.currentHouse, 48);
            b.writeVarInt(p.currentTurn);
            b.writeVarInt(p.currentX);
            b.writeVarInt(p.currentZ);
            b.writeEnum(p.operation);
        }
    };
    private static Consumer<HousingOffer> receiver = p -> {};
    public static void installReceiver(Consumer<HousingOffer> value) { receiver = value; }
    public static void receive(HousingOffer p) { receiver.accept(p); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
