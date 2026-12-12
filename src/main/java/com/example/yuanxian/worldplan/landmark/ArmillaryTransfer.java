package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.aptitude.AptitudeState;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class ArmillaryTransfer {
    private static final AptitudeRules RULES = AptitudeRules.get();
    public static final List<String> IDS = Stream.concat(RULES.elements().stream(),RULES.weapons().stream()).toList();
    public static final int ELEMENTS = RULES.elements().size();

    private ArmillaryTransfer() {}

    public static boolean pair(int from, int to) {
        return from >= 0 && from < IDS.size() && to >= 0 && to < IDS.size() && from != to
                && (from < ELEMENTS) == (to < ELEMENTS);
    }

    public static int limit(int trained, int target) {
        return Math.min(trained,Integer.MAX_VALUE-target);
    }

    static AptitudeState move(AptitudeState state, String from, String to, int source, int target, int amount) {
        int available = state.trained(from,source);
        if (!pair(IDS.indexOf(from),IDS.indexOf(to)) || amount <= 0 || amount > limit(available,target))
            throw new IllegalArgumentException("无效的资质转移");
        var next = state.withTrained(from,available-amount).withTrained(to,state.trained(to,target)+amount);
        if (RULES.weapons().contains(from)) {
            return next.withScores(state.scores().with(from,source-amount).with(to,target+amount));
        }
        return next;
    }

    static LandmarkProblem apply(ServerPlayer player, int from, int to, int amount, int expectedSource, int expectedTarget) {
        if (!pair(from,to)) return LandmarkProblem.TYPE;
        var profile = CultivationService.getProfile(player);
        if (!profile.awakened()) return LandmarkProblem.ROOT;
        String a = IDS.get(from), b = IDS.get(to);
        int source = AptitudeRuntime.score(player,a), target = AptitudeRuntime.score(player,b);
        var state = CultivationService.aptitudes(player);
        if (source != expectedSource || target != expectedTarget) return LandmarkProblem.CHANGED;
        if (amount <= 0 || amount > limit(state.trained(a,source),target)) return LandmarkProblem.LIMIT;
        var next = move(state,a,b,source,target,amount);
        var replacement = profile;
        if (from < ELEMENTS) {
            var root = profile.spiritualRoot().orElseThrow()
                    .with(ResourceLocation.fromNamespaceAndPath("yuanxian",a),source-amount)
                    .with(ResourceLocation.fromNamespaceAndPath("yuanxian",b),target+amount);
            replacement = profile.withSpiritualRoot(root);
        }
        var payment = SpiritStoneSources.open(player);
        var copies = payment.copies();
        int price = LandmarkRules.INSTANCE.transferCost(amount);
        if (!LandmarkInteraction.reserve(copies,price)) return LandmarkProblem.STONES;
        // 同一服务器调用内提交两端，灵石源若已变化则恢复原快照。
        CultivationService.replaceAptitudes(player,next,from >= ELEMENTS);
        if (from < ELEMENTS && !CultivationService.replaceProfile(player,replacement).success()) {
            CultivationService.replaceAptitudes(player,state,true);
            return LandmarkProblem.INVALID;
        }
        if (!payment.commit(copies)) {
            CultivationService.replaceAptitudes(player,state,from >= ELEMENTS);
            if (from < ELEMENTS) CultivationService.replaceProfile(player,profile);
            return LandmarkProblem.INVENTORY;
        }
        return LandmarkProblem.NONE;
    }
}
