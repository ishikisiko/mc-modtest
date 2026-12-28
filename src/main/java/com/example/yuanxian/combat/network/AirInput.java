package com.example.yuanxian.combat.network;

import com.example.yuanxian.network.FlyingSwordInputFlags;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 复用御剑的七个按键位。升空、速度、目标、余量和位移都由服务端处理。 */
public record AirInput(byte flags) implements CustomPacketPayload {
    public static final Type<AirInput> TYPE = new Type<>(ResourceLocation.parse("yuanxian:air_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AirInput> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BYTE, AirInput::flags, AirInput::new);

    public AirInput {
        if (!FlyingSwordInputFlags.hasOnlyKnownFlags(flags)) throw new IllegalArgumentException("无效的身法输入");
    }
    @Override public Type<AirInput> type() { return TYPE; }
}
