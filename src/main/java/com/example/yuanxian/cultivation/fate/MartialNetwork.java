package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Warrior;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 客户端只能选拳形。战影的装备、阵位、朝向、出招时机全部由服务器下发。 */
public final class MartialNetwork {
    private MartialNetwork() {}
    private static Consumer<Status> status = ignored -> {};
    private static Consumer<Formation> formation = ignored -> {};
    private static Consumer<Motion> motion = ignored -> {};

    public static void install(Consumer<Status> state, Consumer<Formation> shadows, Consumer<Motion> moves) {
        status = state;
        formation = shadows;
        motion = moves;
    }

    public record Select(Form form) implements CustomPacketPayload {
        static final Type<Select> TYPE = new Type<>(ResourceLocation.parse("yuanxian:select_beast_form"));
        static final StreamCodec<RegistryFriendlyByteBuf, Select> CODEC = StreamCodec.of(
                (b, v) -> b.writeEnum(v.form), b -> new Select(b.readEnum(Form.class)));
        @Override public Type<Select> type() { return TYPE; }
    }

    public record Status(UUID owner, boolean banner, int stages, int forms, Form selected) implements CustomPacketPayload {
        static final Type<Status> TYPE = new Type<>(ResourceLocation.parse("yuanxian:martial_status"));
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeBoolean(v.banner);
            b.writeByte(v.stages);
            b.writeByte(v.forms);
            b.writeEnum(v.selected);
        }, b -> new Status(b.readUUID(), b.readBoolean(), b.readUnsignedByte(), b.readUnsignedByte(), b.readEnum(Form.class)));
        @Override public Type<Status> type() { return TYPE; }
    }

    public record Motion(UUID owner, Form form, int ticks) implements CustomPacketPayload {
        static final Type<Motion> TYPE = new Type<>(ResourceLocation.parse("yuanxian:beast_motion"));
        static final StreamCodec<RegistryFriendlyByteBuf, Motion> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeEnum(v.form);
            b.writeByte(v.ticks);
        }, b -> new Motion(b.readUUID(), b.readEnum(Form.class), b.readUnsignedByte()));
        @Override public Type<Motion> type() { return TYPE; }
    }

    public record Shadow(Vec3 feet, Warrior warrior) {}
    public record Formation(UUID owner, List<Shadow> shadows, int remaining, float yaw, float pitch, boolean strike)
            implements CustomPacketPayload {
        static final Type<Formation> TYPE = new Type<>(ResourceLocation.parse("yuanxian:muster"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Warrior> GEAR = ByteBufCodecs.fromCodecWithRegistries(Warrior.CODEC);
        static final StreamCodec<RegistryFriendlyByteBuf, Formation> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeByte(v.shadows.size());
            for (var shadow : v.shadows) {
                b.writeVec3(shadow.feet);
                GEAR.encode(b, shadow.warrior);
            }
            b.writeVarInt(v.remaining);
            b.writeFloat(v.yaw);
            b.writeFloat(v.pitch);
            b.writeBoolean(v.strike);
        }, b -> {
            var owner = b.readUUID();
            int size = b.readUnsignedByte();
            if (size > MartialLegacy.STAGES) throw new IllegalArgumentException("战影数越界");
            var shadows = new ArrayList<Shadow>(size);
            for (int i = 0; i < size; i++) {
                shadows.add(new Shadow(b.readVec3(), GEAR.decode(b)));
            }
            return new Formation(owner, List.copyOf(shadows), b.readVarInt(), b.readFloat(), b.readFloat(), b.readBoolean());
        });
        @Override public Type<Formation> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Select.TYPE, Select.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer player) MartialRuntime.select(player, p.form);
        }));
        registrar.playToClient(Status.TYPE, Status.CODEC, (p, c) -> c.enqueueWork(() -> status.accept(p)));
        registrar.playToClient(Formation.TYPE, Formation.CODEC, (p, c) -> c.enqueueWork(() -> formation.accept(p)));
        registrar.playToClient(Motion.TYPE, Motion.CODEC, (p, c) -> c.enqueueWork(() -> motion.accept(p)));
    }
}
