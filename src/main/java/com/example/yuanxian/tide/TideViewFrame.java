package com.example.yuanxian.tide;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Read-only projection. Requesting a report cannot change the encounter or grant its rewards. */
public record TideViewFrame(UUID event, Phase phase, String city, BlockPos muster,
        boolean trial, boolean open, int days, int wave, int waves, int leaderWave,
        int remaining, int wall, int wallMax, int guards, int guardLimit, int rank, int reputation)
        implements CustomPacketPayload {
    public enum Phase { WARNING, BATTLE, WON, LOST, STOPPED }
    public static final Type<TideViewFrame> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "beast_tide_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TideViewFrame> STREAM_CODEC = new StreamCodec<>() {
        @Override public TideViewFrame decode(RegistryFriendlyByteBuf b) {
            return new TideViewFrame(b.readUUID(), b.readEnum(Phase.class), b.readUtf(96), b.readBlockPos(),
                    b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt());
        }

        @Override public void encode(RegistryFriendlyByteBuf b, TideViewFrame p) {
            b.writeUUID(p.event());
            b.writeEnum(p.phase());
            b.writeUtf(p.city(), 96);
            b.writeBlockPos(p.muster());
            b.writeBoolean(p.trial());
            b.writeBoolean(p.open());
            b.writeVarInt(p.days());
            b.writeVarInt(p.wave());
            b.writeVarInt(p.waves());
            b.writeVarInt(p.leaderWave());
            b.writeVarInt(p.remaining());
            b.writeVarInt(p.wall());
            b.writeVarInt(p.wallMax());
            b.writeVarInt(p.guards());
            b.writeVarInt(p.guardLimit());
            b.writeVarInt(p.rank());
            b.writeVarInt(p.reputation());
        }
    };

    private static volatile Consumer<TideViewFrame> receiver = ignored -> {};
    public static void installReceiver(Consumer<TideViewFrame> next) { receiver = Objects.requireNonNull(next); }
    public static void receive(TideViewFrame frame) { receiver.accept(frame); }
    public boolean live() { return phase == Phase.WARNING || phase == Phase.BATTLE; }
    @Override public Type<TideViewFrame> type() { return TYPE; }
}
