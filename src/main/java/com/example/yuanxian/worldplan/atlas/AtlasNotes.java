package com.example.yuanxian.worldplan.atlas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 服务器同步的个人舆图。track 是刚用罗盘标出的古迹，客户端收到后立即追踪。 */
public record AtlasNotes(List<Ruin> ruins, List<Pin> pins, String track) implements CustomPacketPayload {
    public static final AtlasNotes EMPTY = new AtlasNotes(List.of(), List.of(), "");
    public static final int MAX_NAME = 12;
    public static final List<String> ICONS = List.of("flag", "camp", "herb", "ore", "risk", "star");

    /** 罗盘标出、到过、三只赤匣全部打开。 */
    public enum State { LEAD, SEEN, DONE }

    public record Ruin(String id, String kind, String title, String layout, String regionId, int x, int y, int z,
                       int centerX, int centerZ, State state) implements WorldAtlas.Marker {
        @Override public String name() { return title.replaceAll("（.）$", ""); }

        private static Ruin read(FriendlyByteBuf buf) {
            return new Ruin(buf.readUtf(96), buf.readUtf(32), buf.readUtf(96), buf.readUtf(96), buf.readUtf(96),
                    buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readEnum(State.class));
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(id, 96); buf.writeUtf(kind, 32); buf.writeUtf(title, 96); buf.writeUtf(layout, 96); buf.writeUtf(regionId, 96);
            buf.writeInt(x); buf.writeInt(y); buf.writeInt(z); buf.writeInt(centerX); buf.writeInt(centerZ); buf.writeEnum(state);
        }
    }

    public record Pin(int number, String icon, String name, int x, int z) {
        public static final Codec<Pin> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("number").forGetter(Pin::number), Codec.STRING.fieldOf("icon").forGetter(Pin::icon),
                Codec.STRING.fieldOf("name").forGetter(Pin::name), Codec.INT.fieldOf("x").forGetter(Pin::x),
                Codec.INT.fieldOf("z").forGetter(Pin::z)).apply(i, Pin::new));
        public static final StreamCodec<FriendlyByteBuf, Pin> STREAM_CODEC = StreamCodec.of((buf, pin) -> {
            buf.writeVarInt(pin.number); buf.writeUtf(pin.icon, 16); buf.writeUtf(pin.name, 64); buf.writeInt(pin.x); buf.writeInt(pin.z);
        }, buf -> new Pin(buf.readVarInt(), buf.readUtf(16), buf.readUtf(64), buf.readInt(), buf.readInt()));

        public String id() { return "pin_" + number; }
    }

    public static final Type<AtlasNotes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "atlas_notes"));
    public static final StreamCodec<FriendlyByteBuf, AtlasNotes> STREAM_CODEC = StreamCodec.of((buf, notes) -> {
        buf.writeCollection(notes.ruins, (b, ruin) -> ruin.write(b));
        buf.writeCollection(notes.pins, Pin.STREAM_CODEC);
        buf.writeUtf(notes.track, 96);
    }, buf -> new AtlasNotes(buf.readList(Ruin::read), buf.readList(Pin.STREAM_CODEC), buf.readUtf(96)));

    private static volatile Consumer<AtlasNotes> receiver = notes -> { };

    public AtlasNotes {
        ruins = List.copyOf(ruins);
        pins = List.copyOf(pins);
    }

    public static void installReceiver(Consumer<AtlasNotes> next) { receiver = next; }
    public static void receive(AtlasNotes notes) { receiver.accept(notes); }
    @Override public Type<AtlasNotes> type() { return TYPE; }
}
