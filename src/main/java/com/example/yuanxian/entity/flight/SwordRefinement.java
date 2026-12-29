package com.example.yuanxian.entity.flight;

import com.example.yuanxian.forging.ForgingQualityDisplay;
import com.example.yuanxian.item.ModDataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** 一把飞剑三条祭炼线的层数。升档时随物品组件一起带走。 */
public record SwordRefinement(int feather, int wing, int scale) {
    public enum Line {
        FEATHER, WING, SCALE;
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final SwordRefinement NONE = new SwordRefinement(0, 0, 0);
    private static final Codec<Integer> LEVEL = Codec.intRange(0, 16);
    public static final Codec<SwordRefinement> CODEC = RecordCodecBuilder.create(i -> i.group(
            LEVEL.optionalFieldOf("feather", 0).forGetter(SwordRefinement::feather),
            LEVEL.optionalFieldOf("wing", 0).forGetter(SwordRefinement::wing),
            LEVEL.optionalFieldOf("scale", 0).forGetter(SwordRefinement::scale)).apply(i, SwordRefinement::new));
    public static final StreamCodec<ByteBuf, SwordRefinement> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SwordRefinement::feather, ByteBufCodecs.VAR_INT, SwordRefinement::wing,
            ByteBufCodecs.VAR_INT, SwordRefinement::scale, SwordRefinement::new);

    public static SwordRefinement of(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.SWORD_REFINEMENT.get(), NONE);
    }

    public int total() { return feather + wing + scale; }

    public int level(Line line) {
        return switch (line) {
            case FEATHER -> feather;
            case WING -> wing;
            case SCALE -> scale;
        };
    }

    public SwordRefinement raise(Line line) {
        return switch (line) {
            case FEATHER -> new SwordRefinement(feather + 1, wing, scale);
            case WING -> new SwordRefinement(feather, wing + 1, scale);
            case SCALE -> new SwordRefinement(feather, wing, scale + 1);
        };
    }

    /** 档次给底数，品质每高一品多一格。 */
    public static int slots(ItemStack stack) {
        var tier = SwordTier.of(stack);
        return tier == null ? 0 : tier.rules().slots() + Math.max(0, ForgingQualityDisplay.quality(stack) - 1);
    }

    /** 祭炼一层要的妖丹、特产和灵石。 */
    public static Map<String, Integer> costs(SwordTier tier, Line line) {
        return Map.of("#yuanxian:beast_cores/" + tier.rules().realm(), 1,
                "#yuanxian:sword_refining/" + line.key(), FlyingSwordRules.get().refining().materials(),
                "#c:spirit_stones/low_grade", tier.rules().stones());
    }

    /** 回潮鳞这类地形首领的材料一份顶一整层的特产。 */
    public static Map<String, Integer> prime(SwordTier tier, Line line) {
        return line != Line.SCALE ? null : Map.of("#yuanxian:beast_cores/" + tier.rules().realm(), 1,
                "#yuanxian:sword_refining/scale_prime", 1, "#c:spirit_stones/low_grade", tier.rules().stones());
    }
}
