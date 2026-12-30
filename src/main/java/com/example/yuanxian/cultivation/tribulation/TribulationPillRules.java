package com.example.yuanxian.cultivation.tribulation;

import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.resources.BuiltinResources;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** 天道从中品起算；凝金丹与化神丹共用四档减伤。 */
public record TribulationPillRules(int chargeTicks, List<Integer> heavenReductionPercent,
        List<Integer> heavenFailurePercent, int goldenFailurePercent, List<Integer> goldenSpiritReductionPercent,
        float survivalHealth) {
    public TribulationPillRules {
        heavenReductionPercent = List.copyOf(heavenReductionPercent);
        heavenFailurePercent = List.copyOf(heavenFailurePercent);
        goldenSpiritReductionPercent = List.copyOf(goldenSpiritReductionPercent);
        if (chargeTicks <= 0 || chargeTicks > 72000 || !Float.isFinite(survivalHealth) || survivalHealth <= 0
                || !validRates(heavenReductionPercent, 3) || !validRates(heavenFailurePercent, 3)
                || !validRates(goldenSpiritReductionPercent, 4) || goldenFailurePercent < 0 || goldenFailurePercent > 100)
            throw new IllegalArgumentException("引劫丹药规则无效");
    }

    private static boolean validRates(List<Integer> rates, int size) {
        return rates.size() == size && rates.stream().allMatch(rate -> rate >= 0 && rate < 100);
    }

    public record Effect(int quality, int reductionPercent, int failurePercent) {
        public Effect {
            PillQuality.require(quality);
            if (reductionPercent < 0 || reductionPercent >= 100 || failurePercent < 0 || failurePercent > 100)
                throw new IllegalArgumentException("引劫丹药效果无效");
        }
    }

    public Effect heaven(int quality) {
        if (quality < 2 || quality > 4) throw new IllegalArgumentException("引劫需要中品及以上筑基丹");
        return new Effect(quality, heavenReductionPercent.get(quality - 2), heavenFailurePercent.get(quality - 2));
    }

    public Effect golden(int quality) {
        return new Effect(quality, higherReduction(quality), goldenFailurePercent);
    }

    public int higherReduction(int quality) {
        return goldenSpiritReductionPercent.get(PillQuality.require(quality) - 1);
    }

    public static TribulationPillRules get() { return Holder.VALUE; }

    private static final class Holder {
        static final TribulationPillRules VALUE = load();
        private static TribulationPillRules load() {
            try (var stream = BuiltinResources.open("data/yuanxian/cultivation/tribulation_pills.json")) {
                if (stream == null) throw new IllegalStateException("缺少引劫丹药规则");
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
                return Objects.requireNonNull(TribulationRules.JSON.fromJson(reader, TribulationPillRules.class));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
