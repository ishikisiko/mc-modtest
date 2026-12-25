package com.example.yuanxian.combat.network;

import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** 仅发给出手者。坐标取实际命中部位，合并时按承伤者归组。 */
public record DamageNumber(int targetId, Vec3 point, float loss, boolean opening, boolean art, boolean periodic)
        implements CustomPacketPayload {
    public static final Type<DamageNumber> TYPE = new Type<>(ResourceLocation.parse("yuanxian:damage_number"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DamageNumber> STREAM_CODEC = StreamCodec.of((buf, hit) -> {
        buf.writeVarInt(hit.targetId);
        CombatImpactPayload.VEC3.encode(buf, hit.point);
        buf.writeFloat(hit.loss);
        buf.writeBoolean(hit.opening);
        buf.writeBoolean(hit.art);
        buf.writeBoolean(hit.periodic);
    }, buf -> new DamageNumber(buf.readVarInt(), CombatImpactPayload.VEC3.decode(buf), buf.readFloat(),
            buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));

    public DamageNumber {
        if (!Float.isFinite(loss) || loss <= 0 || !Double.isFinite(point.lengthSqr()))
            throw new IllegalArgumentException("伤害飘字需要有效的损血和命中位置");
    }

    private static Consumer<DamageNumber> receiver = ignored -> {};

    public static void install(Consumer<DamageNumber> handler) { receiver = handler; }
    static void receive(DamageNumber hit) { receiver.accept(hit); }
    @Override public Type<DamageNumber> type() { return TYPE; }
}
