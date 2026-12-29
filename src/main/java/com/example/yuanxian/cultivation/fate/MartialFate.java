package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.fate.ability.FateAbilityCooldowns;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/** 机制绑定到整组参数。缺一项就拒绝加载，避免把漏配的冷却当成零。 */
public enum MartialFate {
    WOUND("piercing_spear", "spear_wound_ticks", "spear_wound_range", "spear_wound_fraction", "spear_wound_cooldown"),
    LINE("hold_the_pass", "spear_line_ticks", "spear_line_multiplier", "spear_line_push_range", "spear_line_targets", "spear_line_cooldown"),
    GENERAL("general_star", "muster_ticks", "muster_volleys", "muster_fraction", "muster_target_hits"),
    STRENGTH("innate_strength", "fist_launch_range", "fist_crash_targets", "fist_crash_fraction", "fist_boss_fraction", "fist_launch_cooldown"),
    COURAGE("martial_courage", "fist_parry_ticks", "fist_parry_limit", "fist_parry_cooldown"),
    BEAST("beast_forms", "beast_forms");

    public final ResourceLocation id;
    private final Set<String> keys;

    MartialFate(String path, String... keys) {
        id = ResourceLocation.fromNamespaceAndPath("yuanxian", path);
        this.keys = Set.of(keys);
    }

    static void validate(Map<String, Double> effects) {
        for (var fate : values()) {
            if (fate.keys.stream().noneMatch(effects::containsKey)) continue;
            if (fate.keys.stream().anyMatch(k -> effects.getOrDefault(k, 0d) <= 0)
                    || fate == BEAST && effects.get("beast_forms") != 1)
                throw new IllegalArgumentException("天命参数不完整：" + fate.id);
        }
    }

    public Optional<FateDefinition> of(LivingEntity actor) {
        return FateService.activeDefinition(actor, id.toString()).filter(def -> def.effects().keySet().containsAll(keys));
    }

    boolean ready(LivingEntity actor, ResourceLocation key) {
        return FateAbilityCooldowns.get(actor.getServer().overworld())
                .remaining(FateActors.identity(actor), key, FateActors.now(actor)) == 0;
    }

    void start(LivingEntity actor, ResourceLocation key, double ticks) {
        FateAbilityCooldowns.get(actor.getServer().overworld())
                .start(FateActors.identity(actor), key, FateActors.now(actor), (int) ticks);
    }
}
