package com.example.yuanxian.worldplan.atlas;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 新增、修改或删除自己的一枚标记。编号 0 表示新增，由服务器分配编号。 */
public record AtlasPinIntent(AtlasNotes.Pin pin, boolean remove) implements CustomPacketPayload {
    public static final Type<AtlasPinIntent> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "atlas_pin"));
    public static final StreamCodec<FriendlyByteBuf, AtlasPinIntent> STREAM_CODEC = StreamCodec.composite(
            AtlasNotes.Pin.STREAM_CODEC, AtlasPinIntent::pin, ByteBufCodecs.BOOL, AtlasPinIntent::remove, AtlasPinIntent::new);

    @Override public Type<AtlasPinIntent> type() { return TYPE; }
}
