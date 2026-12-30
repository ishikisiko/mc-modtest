package com.example.yuanxian.sim.runtime.net;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 行迹页只回传本人当前托付的收据号。 */
public record MentorCancelPayload(long serial) implements CustomPacketPayload {
    public static final Type<MentorCancelPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "mentor_cancel"));
    public static final StreamCodec<FriendlyByteBuf, MentorCancelPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, MentorCancelPayload::serial, MentorCancelPayload::new);

    @Override public Type<MentorCancelPayload> type() { return TYPE; }
}
