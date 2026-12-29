package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeState;
import com.example.yuanxian.aptitude.FateAptitudes;
import com.example.yuanxian.cultivation.SpiritualRoot;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/** 记下实际入账点数。管理员重置天命时只撤销这部分，不影响研读、实战或转移所得。 */
public record FatePointGrant(SpiritualRoot root, AptitudeState state) {
    public static long credited(AptitudeState state, String key) {
        return state.receipts().getOrDefault("fate/" + key, 0L);
    }

    public static FatePointGrant settle(SpiritualRoot root, AptitudeState state, List<FateDefinition> selected) {
        var scores = state.scores();
        var receipts = new TreeMap<>(state.receipts());
        var rules = AptitudeRules.get();
        for (String key : rules.ids()) {
            if (rules.crafts().contains(key)) continue;
            String receipt = "fate/" + key;
            boolean elemental = rules.elements().contains(key);
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", key);
            int current = elemental ? root.points().getOrDefault(id, 0) : scores.get(key);
            int previousBonus = Math.clamp(credited(state, key), 0, current);
            int base = Math.max(current - previousBonus, state.trained(key, current));
            int next = FateAptitudes.apply(key, base, effect -> selected.stream().mapToDouble(def -> def.effect(effect)).sum());
            if (next == base) receipts.remove(receipt);
            else receipts.put(receipt, (long) next - base);
            if (current == next) continue;
            if (elemental) root = root.with(id, next);
            else scores = scores.with(key, next);
        }
        return new FatePointGrant(root, new AptitudeState(state.initialized(), scores,
                state.progress(), receipts, state.training()));
    }
}
