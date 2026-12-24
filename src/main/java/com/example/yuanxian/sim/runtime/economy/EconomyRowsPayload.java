package com.example.yuanxian.sim.runtime.economy;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 换页签或成交后就地更换货单。界面不重开，鼠标位置和滚动位置都能留住。 */
public record EconomyRowsPayload(int menuId, long token, List<EconomyMenu.Row> rows, String view)
        implements CustomPacketPayload {
    public static final Type<EconomyRowsPayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:economy_rows"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EconomyRowsPayload> STREAM_CODEC =
            StreamCodec.of(EconomyRowsPayload::write, EconomyRowsPayload::read);

    public EconomyRowsPayload { rows = List.copyOf(rows); }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof EconomyMenu menu) menu.receiveRows(payload);
        }));
    }

    private static void write(RegistryFriendlyByteBuf buf, EconomyRowsPayload payload) {
        buf.writeVarInt(payload.menuId());
        buf.writeLong(payload.token());
        EconomyMenu.writeRows(buf, payload.rows());
        buf.writeUtf(payload.view(), 96);
    }

    private static EconomyRowsPayload read(RegistryFriendlyByteBuf buf) {
        return new EconomyRowsPayload(buf.readVarInt(), buf.readLong(), EconomyMenu.readRows(buf), buf.readUtf(96));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
