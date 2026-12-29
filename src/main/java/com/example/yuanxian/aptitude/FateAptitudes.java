package com.example.yuanxian.aptitude;

import java.util.function.ToDoubleFunction;

/** 只在天命确定时结算。初始加点不消耗培养额度，也不能作为后天培养点转移。 */
public final class FateAptitudes {
    public static final String SUFFIX = "_aptitude_points";

    private FateAptitudes() {}

    public static int apply(String id, int current, ToDoubleFunction<String> effects) {
        var rules = AptitudeRules.get();
        if (!rules.elements().contains(id) && !rules.weapons().contains(id)) return current;
        double bonus = effects.applyAsDouble(id + SUFFIX);
        return AptitudeRules.add(current, (int) bonus);
    }

    public static AptitudeValues grant(AptitudeValues values, ToDoubleFunction<String> effects) {
        var next = values;
        for (var entry : values.values().entrySet()) {
            int score = apply(entry.getKey(), entry.getValue(), effects);
            if (score != entry.getValue()) next = next.with(entry.getKey(), score);
        }
        return next;
    }
}
