package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.cultivation.CultivationMemory;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.data.AdvancementDefinition;
import com.example.yuanxian.cultivation.data.AdvancementKind;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import net.minecraft.core.RegistryAccess;

import java.util.Objects;
import java.util.Optional;

public final class AdvancementProfileTransition {
    private AdvancementProfileTransition() {
    }

    /** 开始打坐和每批吐纳结算后都只检查当前这一级。 */
    static Optional<CultivationProfile> automaticReplacement(
            RegistryAccess access, CultivationProfile profile, RealmStageDefinition source) {
        var definition = source.advancement().orElse(null);
        long cap = source.cultivationCap().orElse(0L);
        if (!profile.stageId().equals(source.id()) || definition == null || cap == 0
                || profile.cultivationProgress() < cap) {
            return Optional.empty();
        }
        var context = new AdvancementContext(profile.realmId(), profile.stageId(), cap, definition);
        if (CultivationRecovery.canRestore(access, profile)) {
            var target = new CultivationMemory.Stage(definition.targetRealm(), definition.targetStage());
            return CultivationRecovery.covers(access, profile, target)
                    ? Optional.of(restorationReplacement(profile, context)) : Optional.empty();
        }
        if (!definition.automaticFrom(profile.realmId(), source.id())
                || !full(profile, context, source.stabilityCap().orElseThrow())) return Optional.empty();
        var targetRealm = access.registry(ModCultivationRegistries.REALMS)
                .map(realms -> realms.get(definition.targetRealm())).orElse(null);
        return targetRealm != null && targetRealm.containsStage(definition.targetStage())
                ? Optional.of(successReplacement(profile, context)) : Optional.empty();
    }

    /** 只在刚达到手动冲关条件的这一批收功，之后仍可主动打坐调息。 */
    static boolean reachedManualGate(RegistryAccess access, CultivationProfile before,
            CultivationProfile after, RealmStageDefinition source) {
        var rule = source.advancement().orElse(null);
        long cap = source.cultivationCap().orElse(0L);
        if (rule == null || cap == 0 || after.cultivationProgress() < cap
                || rule.automaticFrom(after.realmId(), source.id()) || CultivationRecovery.canRestore(access, after)) return false;
        int required = rule.requiredStability();
        return after.stability() >= required
                && (before.cultivationProgress() < cap || before.stability() < required);
    }

    static CultivationProfile restorationReplacement(CultivationProfile current, AdvancementContext context) {
        requireSource(current, context);
        if (current.cultivationProgress() < context.cultivationCap()) {
            throw new IllegalArgumentException("Restoration progress requirement is not satisfied");
        }
        var definition = context.definition();
        return current.withRealmAndStage(definition.targetRealm(), definition.targetStage())
                .withCultivationProgress(0).withStability(0);
    }

    static boolean full(CultivationProfile profile, AdvancementContext context, int stabilityCap) {
        return profile.cultivationProgress() >= context.cultivationCap()
                && profile.stability() >= Math.max(stabilityCap, context.definition().requiredStability());
    }

    public static CultivationProfile successReplacement(
            CultivationProfile current, AdvancementContext context) {
        requireSource(current, context);
        AdvancementDefinition definition = context.definition();
        if (current.cultivationProgress() < context.cultivationCap()) {
            throw new IllegalArgumentException("Advancement progress requirement is not satisfied");
        }
        if (current.stability() < definition.requiredStability()) {
            throw new IllegalArgumentException("Advancement stability requirement is not satisfied");
        }
        return current
                .withRealmAndStage(definition.targetRealm(), definition.targetStage())
                .withCultivationProgress(0)
                .withStability(current.stability() / 2);
    }

    public static CultivationProfile interruptionPenaltyReplacement(
            CultivationProfile current, AdvancementContext context) {
        requireSource(current, context);
        AdvancementDefinition definition = context.definition();
        if (definition.kind() != AdvancementKind.BOTTLENECK
                || definition.interruptionStabilityLoss() == 0) {
            return current;
        }
        return current.withStability(Math.max(
                0, current.stability() - definition.interruptionStabilityLoss()));
    }

    private static void requireSource(
            CultivationProfile current, AdvancementContext context) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(context, "context");
        if (!current.realmId().equals(context.sourceRealm())
                || !current.stageId().equals(context.sourceStage())) {
            throw new IllegalArgumentException("Cultivation profile no longer matches advancement source");
        }
    }
}
