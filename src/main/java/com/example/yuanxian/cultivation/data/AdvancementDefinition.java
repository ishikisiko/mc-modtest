package com.example.yuanxian.cultivation.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.Optional;

public record AdvancementDefinition(
        ResourceLocation targetRealm,
        ResourceLocation targetStage,
        AdvancementKind kind,
        int durationTicks,
        int requiredStability,
        int stabilityCost,
        int interruptionStabilityLoss,
        Optional<ResourceLocation> breakthroughPill) {
    private static final Codec<SerializedAdvancement> SERIALIZED_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    ResourceLocation.CODEC.fieldOf("target_realm")
                            .forGetter(SerializedAdvancement::targetRealm),
                    ResourceLocation.CODEC.fieldOf("target_stage")
                            .forGetter(SerializedAdvancement::targetStage),
                    AdvancementKind.CODEC.fieldOf("kind")
                            .forGetter(SerializedAdvancement::kind),
                    Codec.INT.fieldOf("duration_ticks")
                            .forGetter(SerializedAdvancement::durationTicks),
                    Codec.INT.fieldOf("required_stability")
                            .forGetter(SerializedAdvancement::requiredStability),
                    Codec.INT.fieldOf("stability_cost")
                            .forGetter(SerializedAdvancement::stabilityCost),
                    Codec.INT.fieldOf("interruption_stability_loss")
                            .forGetter(SerializedAdvancement::interruptionStabilityLoss),
                    ResourceLocation.CODEC.optionalFieldOf("breakthrough_pill")
                            .forGetter(SerializedAdvancement::breakthroughPill)
            ).apply(instance, SerializedAdvancement::new));

    public static final Codec<AdvancementDefinition> CODEC = SERIALIZED_CODEC
            .comapFlatMap(SerializedAdvancement::decode, AdvancementDefinition::serialize);

    public AdvancementDefinition(ResourceLocation targetRealm, ResourceLocation targetStage, AdvancementKind kind,
            int durationTicks, int requiredStability, int stabilityCost, int interruptionStabilityLoss) {
        this(targetRealm, targetStage, kind, durationTicks, requiredStability, stabilityCost, interruptionStabilityLoss,
                Optional.empty());
    }

    public AdvancementDefinition {
        Objects.requireNonNull(targetRealm, "targetRealm");
        Objects.requireNonNull(targetStage, "targetStage");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(breakthroughPill, "breakthroughPill");
        if (durationTicks <= 0) {
            throw new IllegalArgumentException(
                    "Advancement duration_ticks must be positive, got " + durationTicks);
        }
        requireNonNegative(requiredStability, "required_stability");
        requireNonNegative(stabilityCost, "stability_cost");
        requireNonNegative(interruptionStabilityLoss, "interruption_stability_loss");
        if (stabilityCost > requiredStability) {
            throw new IllegalArgumentException(
                    "Advancement stability_cost must not exceed required_stability");
        }
    }

    public boolean acceptsBreakthroughPill(ResourceLocation item, int quality) {
        return quality >= 1 && quality <= 4 && breakthroughPill.filter(item::equals).isPresent();
    }

    public boolean automaticFrom(ResourceLocation sourceRealm, ResourceLocation sourceStage) {
        if (kind != AdvancementKind.ORDINARY || breakthroughPill.isPresent()) return false;
        if (targetRealm.equals(sourceRealm)) return true;
        // 只有感气入炼气能随打坐跨境界。结婴也标为普通进阶，但必须由玩家选择路线。
        return sourceRealm.equals(ModCultivationRegistries.MORTAL_REALM_ID)
                && sourceStage.equals(ModCultivationRegistries.MORTAL_QI_SENSED_STAGE_ID)
                && targetRealm.equals(ModCultivationRegistries.QI_REFINING_REALM_ID)
                && targetStage.equals(ModCultivationRegistries.QI_REFINING_1_STAGE_ID);
    }

    private static void requireNonNegative(int value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(
                    "Advancement " + name + " must be non-negative, got " + value);
        }
    }

    private SerializedAdvancement serialize() {
        return new SerializedAdvancement(
                targetRealm,
                targetStage,
                kind,
                durationTicks,
                requiredStability,
                stabilityCost,
                interruptionStabilityLoss,
                breakthroughPill);
    }

    private record SerializedAdvancement(
            ResourceLocation targetRealm,
            ResourceLocation targetStage,
            AdvancementKind kind,
            int durationTicks,
            int requiredStability,
            int stabilityCost,
            int interruptionStabilityLoss,
            Optional<ResourceLocation> breakthroughPill) {
        private DataResult<AdvancementDefinition> decode() {
            try {
                return DataResult.success(new AdvancementDefinition(
                        targetRealm,
                        targetStage,
                        kind,
                        durationTicks,
                        requiredStability,
                        stabilityCost,
                        interruptionStabilityLoss,
                        breakthroughPill));
            } catch (IllegalArgumentException | NullPointerException exception) {
                return DataResult.error(exception::getMessage);
            }
        }
    }
}
