package com.example.yuanxian.housing;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 岛主与区块范围均由服务端确定，只有建房才需要模板和位移。 */
public record HousingIntent(UUID nonce, Action action, String house, int turn, int x, int z) implements CustomPacketPayload {
    public enum Action { BUILD, LEAVE, ENABLE_TICKING, DISABLE_TICKING }
    public static final Type<HousingIntent> TYPE = new Type<>(ResourceLocation.parse("yuanxian:housing_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HousingIntent> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeUUID(p.nonce);
                b.writeEnum(p.action);
                if (p.action == Action.BUILD) {
                    b.writeUtf(p.house, 48);
                    b.writeVarInt(p.turn);
                    b.writeVarInt(p.x);
                    b.writeVarInt(p.z);
                }
            }, b -> {
                var nonce = b.readUUID();
                var action = b.readEnum(Action.class);
                return action == Action.BUILD
                        ? new HousingIntent(nonce, action, b.readUtf(48), b.readVarInt(), b.readVarInt(), b.readVarInt())
                        : new HousingIntent(nonce, action);
            });

    public HousingIntent(UUID nonce, Action action) { this(nonce, action, "", 0, 0, 0); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
