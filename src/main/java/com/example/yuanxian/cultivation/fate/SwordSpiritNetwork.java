package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.network.CombatArtStatePayload;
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

/** 指派和召回走已有技能键。传法只接收格号和功法 ID；其他消息均由服务端发出。 */
public final class SwordSpiritNetwork {
    private SwordSpiritNetwork() {}
    private static Consumer<Status> status = ignored -> {};
    private static Consumer<Flight> flight = ignored -> {};
    private static Consumer<Spell> spell = ignored -> {};

    public static void install(Consumer<Status> state, Consumer<Flight> blades, Consumer<Spell> casts) {
        status = state;
        flight = blades;
        spell = casts;
    }

    public record Teach(int slot, ResourceLocation technique) implements CustomPacketPayload {
        static final Type<Teach> TYPE = new Type<>(ResourceLocation.parse("yuanxian:sword_teach"));
        static final StreamCodec<RegistryFriendlyByteBuf, Teach> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.slot);
            b.writeUtf(v.technique.toString(), 128);
        }, b -> new Teach(b.readUnsignedByte(), ResourceLocation.parse(b.readUtf(128))));

        public Teach {
            if (slot < 0 || slot >= SwordBond.SLOTS || technique.toString().length() > 128)
                throw new IllegalArgumentException("无效的剑灵传法请求");
        }
        @Override public Type<Teach> type() { return TYPE; }
    }

    public record Status(UUID owner, ResourceLocation dimension, int form, boolean ready, boolean directed,
                         SwordBond bond, long volleyReadyAt) implements CustomPacketPayload {
        static final Type<Status> TYPE = new Type<>(ResourceLocation.parse("yuanxian:sword_status"));
        private static final StreamCodec<RegistryFriendlyByteBuf, SwordBond> BOND = ByteBufCodecs.fromCodecWithRegistries(SwordBond.CODEC);
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeResourceLocation(v.dimension);
            b.writeByte(v.form);
            b.writeBoolean(v.ready);
            b.writeBoolean(v.directed);
            BOND.encode(b, v.bond);
            b.writeVarLong(v.volleyReadyAt);
        }, b -> new Status(b.readUUID(), b.readResourceLocation(), b.readByte(), b.readBoolean(),
                b.readBoolean(), BOND.decode(b), b.readVarLong()));

        public Status {
            if (form < -1 || form >= MartialLegacy.STAGES || volleyReadyAt < 0)
                throw new IllegalArgumentException("无效的剑灵状态");
        }
        @Override public Type<Status> type() { return TYPE; }
    }

    public record Blade(int form, Vec3 center, float yaw, float pitch, boolean cutting) {
        public Blade {
            if (form < 0 || form >= MartialLegacy.STAGES || !Double.isFinite(center.lengthSqr())
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90)
                throw new IllegalArgumentException("无效的剑形或方向");
        }
    }

    /** 一帧包含同一位主人的所有剑形，空帧撤下整组。 */
    public record Flight(UUID owner, ResourceLocation dimension, List<Blade> blades) implements CustomPacketPayload {
        static final Type<Flight> TYPE = new Type<>(ResourceLocation.parse("yuanxian:sword_flight"));
        static final StreamCodec<RegistryFriendlyByteBuf, Flight> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeResourceLocation(v.dimension);
            b.writeByte(v.blades.size());
            for (var blade : v.blades) {
                b.writeByte(blade.form);
                b.writeVec3(blade.center);
                b.writeFloat(blade.yaw);
                b.writeFloat(blade.pitch);
                b.writeBoolean(blade.cutting);
            }
        }, b -> {
            var owner = b.readUUID();
            var level = b.readResourceLocation();
            int count = b.readUnsignedByte();
            if (count > MartialLegacy.STAGES) throw new IllegalArgumentException("剑形过多");
            var blades = new ArrayList<Blade>(count);
            for (int i = 0; i < count; i++) blades.add(new Blade(b.readUnsignedByte(), b.readVec3(),
                    b.readFloat(), b.readFloat(), b.readBoolean()));
            return new Flight(owner, level, blades);
        });
        public Flight {
            blades = List.copyOf(blades);
            if (blades.size() > MartialLegacy.STAGES || blades.stream().map(Blade::form).distinct().count() != blades.size())
                throw new IllegalArgumentException("剑形重复或过多");
        }
        @Override public Type<Flight> type() { return TYPE; }
    }

    /** 剑灵沿用原有招式特效，单独派发，绝不接管主人的动作时间轴。 */
    public record Spell(UUID owner, ResourceLocation dimension, CombatArtStatePayload cue) implements CustomPacketPayload {
        static final Type<Spell> TYPE = new Type<>(ResourceLocation.parse("yuanxian:sword_spell"));
        static final StreamCodec<RegistryFriendlyByteBuf, Spell> CODEC = StreamCodec.of((b, v) -> {
            b.writeUUID(v.owner);
            b.writeResourceLocation(v.dimension);
            CombatArtStatePayload.STREAM_CODEC.encode(b, v.cue);
        }, b -> new Spell(b.readUUID(), b.readResourceLocation(), CombatArtStatePayload.STREAM_CODEC.decode(b)));
        @Override public Type<Spell> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Teach.TYPE, Teach.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer player) CompanionSwordRuntime.teach(player, p.slot, p.technique);
        }));
        registrar.playToClient(Status.TYPE, Status.CODEC, (p, c) -> c.enqueueWork(() -> status.accept(p)));
        registrar.playToClient(Flight.TYPE, Flight.CODEC, (p, c) -> c.enqueueWork(() -> flight.accept(p)));
        registrar.playToClient(Spell.TYPE, Spell.CODEC, (p, c) -> c.enqueueWork(() -> spell.accept(p)));
    }
}
