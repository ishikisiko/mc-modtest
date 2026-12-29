package com.example.yuanxian.cultivation.network;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.cultivation.fate.FateSelection;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 只提交选中的注册 ID 和附属选择，费用、效果和点数上限由服务器读取。 */
public record FateIntentPayload(long revision, List<String> selected, long sessionToken,
                                String school, byte weapon) implements CustomPacketPayload {
    public static final Type<FateIntentPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "fate_intent"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FateIntentPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, FateIntentPayload::revision,
            ByteBufCodecs.stringUtf8(FateSelection.ID_LENGTH).apply(ByteBufCodecs.list(FateSelection.MAX_POINTS)), FateIntentPayload::selected,
            ByteBufCodecs.VAR_LONG, FateIntentPayload::sessionToken,
            ByteBufCodecs.stringUtf8(128), FateIntentPayload::school,
            ByteBufCodecs.BYTE, FateIntentPayload::weapon, FateIntentPayload::new);

    public FateIntentPayload {
        selected = List.copyOf(selected);
        if (selected.size() > FateSelection.MAX_POINTS || selected.stream().anyMatch(id -> id.length() > FateSelection.ID_LENGTH)
                || school == null || school.length() > 128 || weapon < -1 || weapon > 5)
            throw new IllegalArgumentException("天命选择数据无效");
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
