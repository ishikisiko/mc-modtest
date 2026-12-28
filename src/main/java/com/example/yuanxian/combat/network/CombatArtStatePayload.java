package com.example.yuanxian.combat.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Server-produced presentation cue. Ordinary attack packets still own animation playback. */
public record CombatArtStatePayload(int entityId, ResourceLocation artId, int kind, int phase,
        int age, long revision, long serverTick, Vec3 origin, float yaw, int cooldown, int masteryStage, int refinementSteps, float pitch) implements CustomPacketPayload {
    public static final int START=0, PULSE=1, STOP=2, WARD=3, COOLDOWN=4, HIT=5, PHASE_FRAME=6, PART_FRAME=7;
    public static final Type<CombatArtStatePayload> TYPE = new Type<>(ResourceLocation.parse("yuanxian:art_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CombatArtStatePayload> STREAM_CODEC =
            StreamCodec.of((b,p) -> {
                b.writeVarInt(p.entityId); b.writeResourceLocation(p.artId); b.writeByte(p.kind);
                b.writeByte(p.phase); b.writeVarInt(p.age); b.writeVarLong(p.revision); b.writeLong(p.serverTick);
                b.writeDouble(p.origin.x); b.writeDouble(p.origin.y); b.writeDouble(p.origin.z);
                b.writeFloat(p.yaw); b.writeVarInt(p.cooldown); b.writeByte(p.masteryStage); b.writeByte(p.refinementSteps); b.writeFloat(p.pitch);
            }, b -> new CombatArtStatePayload(b.readVarInt(),b.readResourceLocation(),b.readUnsignedByte(),
                    b.readUnsignedByte(),b.readVarInt(),b.readVarLong(),b.readLong(),
                    new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readFloat(),b.readVarInt(),b.readUnsignedByte(),b.readUnsignedByte(),b.readFloat()));
    public CombatArtStatePayload(int entityId, ResourceLocation artId, int kind, int phase, int age,
            long revision, long serverTick, Vec3 origin, float yaw, int cooldown, int masteryStage, int refinementSteps) {
        this(entityId, artId, kind, phase, age, revision, serverTick, origin, yaw, cooldown, masteryStage, refinementSteps, 0);
    }

    public CombatArtStatePayload(int entityId, ResourceLocation artId, int kind, int phase, int age,
            long revision, long serverTick, Vec3 origin, float yaw, int cooldown) {
        this(entityId, artId, kind, phase, age, revision, serverTick, origin, yaw, cooldown, 0, 0);
    }
    public CombatArtStatePayload {
        java.util.Objects.requireNonNull(artId,"artId");
        java.util.Objects.requireNonNull(origin,"origin");
        if (entityId<0 || revision<0 || kind<START || kind>PART_FRAME || phase<0 || phase>com.example.yuanxian.combat.elemental.ElementalCombos.MAX_PHASE || age<0 || age>1200
                || kind == PART_FRAME && age >= 9
                || masteryStage < 0 || masteryStage > 4 || refinementSteps < 0 || refinementSteps > 4
                || cooldown<0 || cooldown>1200 || !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90
                || !Double.isFinite(origin.x) || !Double.isFinite(origin.y) || !Double.isFinite(origin.z))
            throw new IllegalArgumentException("Invalid art cue");
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
