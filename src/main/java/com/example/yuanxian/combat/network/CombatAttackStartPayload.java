package com.example.yuanxian.combat.network;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record CombatAttackStartPayload(
        int attackerEntityId,
        ResourceLocation moveId,
        long serverStartTick,
        long revision,
        float facingYaw,
        float speed, float pitch, float projection, boolean freeMovement, int swordTarget, boolean airborne) implements CustomPacketPayload {
    public static final Type<CombatAttackStartPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "combat_attack_start"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatAttackStartPayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> {
                buffer.writeVarInt(payload.attackerEntityId());
                buffer.writeResourceLocation(payload.moveId());
                buffer.writeVarLong(payload.serverStartTick());
                buffer.writeVarLong(payload.revision());
                buffer.writeFloat(payload.facingYaw());
                buffer.writeFloat(payload.speed());
                buffer.writeFloat(payload.pitch());
                buffer.writeFloat(payload.projection());
                buffer.writeBoolean(payload.freeMovement());
                buffer.writeVarInt(payload.swordTarget());
                buffer.writeBoolean(payload.airborne());
            }, buffer -> new CombatAttackStartPayload(buffer.readVarInt(), buffer.readResourceLocation(),
                    buffer.readVarLong(), buffer.readVarLong(), buffer.readFloat(), buffer.readFloat(),
                    buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(), buffer.readVarInt(), buffer.readBoolean()));

    public CombatAttackStartPayload(int attackerEntityId, ResourceLocation moveId, long serverStartTick,
                                    long revision, float facingYaw, float speed) {
        this(attackerEntityId, moveId, serverStartTick, revision, facingYaw, speed, 0, 1, false, -1, false);
    }

    public CombatAttackStartPayload(int attackerEntityId, ResourceLocation moveId, long serverStartTick,
                                    long revision, float facingYaw, float speed, float pitch, float projection,
                                    boolean freeMovement) {
        this(attackerEntityId, moveId, serverStartTick, revision, facingYaw, speed, pitch, projection, freeMovement, -1, false);
    }

    public CombatAttackStartPayload {
        Objects.requireNonNull(moveId, "moveId");
        if (attackerEntityId < 0 || serverStartTick < 0 || revision <= 0) {
            throw new IllegalArgumentException("Attack start fields must be non-negative with positive revision");
        }
        if(!Float.isFinite(speed)||speed<0.5f||speed>2f)throw new IllegalArgumentException("Invalid attack playback speed");
        if (!Float.isFinite(pitch) || Math.abs(pitch) > (airborne ? 90 : 45) || swordTarget < -1 || !Float.isFinite(projection)
                || projection < 0.25f || projection > 1.25f) throw new IllegalArgumentException("Invalid attack geometry");
        if (!Float.isFinite(facingYaw)) {
            throw new IllegalArgumentException("Attack facing yaw must be finite");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
