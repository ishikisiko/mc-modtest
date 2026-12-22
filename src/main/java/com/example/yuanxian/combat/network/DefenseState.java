package com.example.yuanxian.combat.network;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 旁观者只接收服务器确认的姿态。 */
public record DefenseState(int entityId, ResourceLocation technique, Pose pose) implements CustomPacketPayload {
    public enum Pose { RAISE, LOWER, BLOCK, PERFECT, PHASE, RETURN }
    public static final Type<DefenseState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:defense_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DefenseState> STREAM_CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.entityId);
        buf.writeResourceLocation(value.technique);
        buf.writeEnum(value.pose);
    }, buf -> new DefenseState(buf.readVarInt(), ResourceLocation.parse(buf.readUtf(128)), buf.readEnum(Pose.class)));
    private static Consumer<DefenseState> receiver = ignored -> {};

    private static Predicate<LivingEntity> phase = ignored -> false;
    public static void install(Consumer<DefenseState> handler, Predicate<LivingEntity> phased) {
        receiver = handler;
        phase = phased;
    }
    public static boolean phased(LivingEntity actor) { return phase.test(actor); }
    public static void receive(DefenseState state) { receiver.accept(state); }
    @Override public Type<DefenseState> type() { return TYPE; }
}
