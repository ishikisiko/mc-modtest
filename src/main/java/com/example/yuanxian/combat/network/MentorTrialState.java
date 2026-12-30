package com.example.yuanxian.combat.network;

import com.example.yuanxian.stats.RealmKey;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** 仅发给赴约的本人。投影不占普通实体编号、战斗 revision 或技能槽。 */
public record MentorTrialState(UUID ticket, Phase phase, ResourceLocation technique, RealmKey realm,
        String name, String look, int colours, Vec3 origin, float yaw, int ticks) implements CustomPacketPayload {
    public enum Phase { TRAVEL, DEMONSTRATE, READY, PRACTICE, END }
    public static final Type<MentorTrialState> TYPE = new Type<>(ResourceLocation.parse("yuanxian:mentor_trial"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MentorTrialState> CODEC = StreamCodec.of((b, p) -> {
        b.writeUUID(p.ticket);
        b.writeEnum(p.phase);
        b.writeResourceLocation(p.technique);
        b.writeUtf(p.realm.realmId(), 128);
        b.writeVarInt(p.realm.stage());
        b.writeUtf(p.name, 128);
        b.writeUtf(p.look, 128);
        b.writeInt(p.colours);
        b.writeDouble(p.origin.x);
        b.writeDouble(p.origin.y);
        b.writeDouble(p.origin.z);
        b.writeFloat(p.yaw);
        b.writeVarInt(p.ticks);
    }, b -> new MentorTrialState(b.readUUID(), b.readEnum(Phase.class), b.readResourceLocation(),
            new RealmKey(b.readUtf(128), b.readVarInt()), b.readUtf(128), b.readUtf(128), b.readInt(),
            new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readVarInt()));

    private static Consumer<MentorTrialState> receiver = ignored -> {};
    public static void install(Consumer<MentorTrialState> handler) { receiver = handler; }
    public void receive() { receiver.accept(this); }
    @Override public Type<MentorTrialState> type() { return TYPE; }

    /** 按键只能确认本次试招或退出；招式、人物、地点和时间均由服务器决定。 */
    public record Intent(UUID ticket, boolean cancel) implements CustomPacketPayload {
        public static final Type<Intent> TYPE = new Type<>(ResourceLocation.parse("yuanxian:mentor_trial_intent"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Intent> CODEC = StreamCodec.of((b, p) -> {
            b.writeUUID(p.ticket);
            b.writeBoolean(p.cancel);
        }, b -> new Intent(b.readUUID(), b.readBoolean()));
        @Override public Type<Intent> type() { return TYPE; }
    }
}
