package com.example.yuanxian.combat.network;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** 位置仍走原版追踪。受控飞行期间仅本人使用服务器给出的下一刻速度。 */
public record AirState(int entityId, Pose pose, int steps, int rebounds, int halfTicks, int capacity,
                       boolean lastDash, boolean controlled, Vec3 velocity) implements CustomPacketPayload {
    public enum Pose {
        NONE, AIR_STEP_RIGHT, AIR_STEP_LEFT, AIR_STEP_HIGH, AIR_FALL, AIR_LAND, AIR_STAND,
        FLOAT_RISE, FLOAT_HOVER, FLOAT_MOVE, SKY_HOVER, SKY_FLY, DRIFT_DOWN,
        AIR_DASH, SKY_PURSUIT, SKY_TAP, SKY_PASS, PLUNGE_RISE, PLUNGE_FALL, PLUNGE_LAND, KNOCK_FALL, KNOCK_LAND
    }
    public static final Type<AirState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:air_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AirState> STREAM_CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.entityId);
        buf.writeEnum(value.pose);
        buf.writeByte(value.steps);
        buf.writeByte(value.rebounds);
        buf.writeVarInt(value.halfTicks);
        buf.writeVarInt(value.capacity);
        buf.writeBoolean(value.lastDash);
        buf.writeBoolean(value.controlled);
        buf.writeFloat((float) value.velocity.x);
        buf.writeFloat((float) value.velocity.y);
        buf.writeFloat((float) value.velocity.z);
    }, buf -> new AirState(buf.readVarInt(), buf.readEnum(Pose.class), buf.readUnsignedByte(), buf.readUnsignedByte(),
            buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
            new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat())));

    private static Consumer<AirState> receiver = ignored -> {};
    public static void install(Consumer<AirState> handler) { receiver = handler; }
    public static void receive(AirState state) { receiver.accept(state); }
    @Override public Type<AirState> type() { return TYPE; }
}
