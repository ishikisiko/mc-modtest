package com.example.yuanxian.tempering;

import com.example.yuanxian.cultivation.CultivationAttachments;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 皮、骨、筋、脏各练到第几层。存在玩家身上，死亡不掉。 */
public record BodyTempering(int skin, int bone, int sinew, int organ) {
    public enum Part {
        SKIN, BONE, SINEW, ORGAN;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public boolean hide() { return this == SKIN || this == SINEW; }
    }

    public static final BodyTempering NONE = new BodyTempering(0, 0, 0, 0);
    private static final Codec<Integer> LAYER = Codec.intRange(0, 64);
    public static final Codec<BodyTempering> CODEC = RecordCodecBuilder.create(i -> i.group(
            LAYER.optionalFieldOf("skin", 0).forGetter(BodyTempering::skin),
            LAYER.optionalFieldOf("bone", 0).forGetter(BodyTempering::bone),
            LAYER.optionalFieldOf("sinew", 0).forGetter(BodyTempering::sinew),
            LAYER.optionalFieldOf("organ", 0).forGetter(BodyTempering::organ)).apply(i, BodyTempering::new));
    /** 只发给本人，修行面板要用。 */
    public static final StreamCodec<ByteBuf, BodyTempering> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BodyTempering::skin, ByteBufCodecs.VAR_INT, BodyTempering::bone,
            ByteBufCodecs.VAR_INT, BodyTempering::sinew, ByteBufCodecs.VAR_INT, BodyTempering::organ, BodyTempering::new);

    public static BodyTempering of(Player player) { return player.getData(CultivationAttachments.BODY_TEMPERING); }

    public static void set(ServerPlayer player, BodyTempering body) {
        player.setData(CultivationAttachments.BODY_TEMPERING, body);
        StatsRuntime.refreshPlayer(player);
    }

    /** 当前境界准许练到第几层。凡人为零。 */
    public static int cap(ServerPlayer player) {
        var rules = TemperingRules.get();
        return (rules.realms().indexOf(CultivationService.getProfile(player).realmId().getPath()) + 1) * rules.layersPerRealm();
    }

    public int level(Part part) {
        return switch (part) {
            case SKIN -> skin;
            case BONE -> bone;
            case SINEW -> sinew;
            case ORGAN -> organ;
        };
    }

    public BodyTempering with(Part part, int layer) {
        return new BodyTempering(part == Part.SKIN ? layer : skin, part == Part.BONE ? layer : bone,
                part == Part.SINEW ? layer : sinew, part == Part.ORGAN ? layer : organ);
    }

    /** 四处都练满的大境界数，对应铜身到金身。 */
    public int stage() {
        return Math.min(Math.min(skin, bone), Math.min(sinew, organ)) / TemperingRules.get().layersPerRealm();
    }

    public int health() {
        return TemperingRules.get().health().stream().limit(stage()).mapToInt(Integer::intValue).sum();
    }

    private static double share(double full, int layer) { return full * layer / TemperingRules.get().maximum(); }

    public double resistance() { return share(TemperingRules.get().resistance(), skin); }
    public double poise() { return share(TemperingRules.get().poise(), bone); }
    public double dodge() { return share(TemperingRules.get().dodge(), sinew); }
    public double medicine() { return share(TemperingRules.get().medicine(), organ); }

    public int dodgeCooldown(int ticks) { return (int) Math.round(ticks * (1 - dodge())); }

    public int airTicks() {
        var rules = TemperingRules.get();
        return sinew < rules.airFrom() ? 0 : sinew * rules.airTicks();
    }

    /** 丹药和灵膳的持续时间。 */
    public int digest(int ticks) { return (int) Math.round(ticks * (1 + medicine())); }

    /** 练满脏时一份药最长能撑多久，读档时用来截断坏数据。 */
    public static int longest(int ticks) { return (int) Math.ceil(ticks * (1 + TemperingRules.get().medicine())); }
}
