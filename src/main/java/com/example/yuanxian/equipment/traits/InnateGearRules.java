package com.example.yuanxian.equipment.traits;

import com.example.yuanxian.stats.DamageType;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 固有效果按注册物品读取，装配和成器品质不改动这些规则。 */
public final class InnateGearRules {
    public enum Signal { HOLD, HIT, HURT, KILL, HEAL, COST, PAID, SHIELD_HIT, SHIELD_TAKE, TEAM_HURT, TICK, MINE, HARVEST, SPECIAL }
    public enum Effect {
        RESIST, KNOCKBACK, IMPULSE, MOVE, ATTACK_RATE, QI_CAP, QI_RATE, QI_COST, DAMAGE, CONVERT,
        WARD, HEALING, HEAL_BLOCK, HEAL_TEAM, OUTGOING, SHIELD_BLOCK, IGNITE, QI, QI_DRAIN,
        BURST, EXPOSURE, RECOLLECT, MITIGATION, SHIELD_TEAM, SETTLE, DELAY, MINING, WATER_MINING,
        FREEZE, DURABILITY, SAFE_DROP, WATER_DROP, CUSTOM
    }
    public enum Check { ANY, WET, WATER, FIRE, PHYSICAL, MELEE, PROJECTILE, ELEMENT, SLOW, NETHER,
        BELOW, TARGET_BELOW, GUARD, TARGET_RESIST, COMBAT, HIGH_QI, NEAR_TEAM, SHIELD_BROKEN,
        TARGET_WET, ROCK, ORE, WOOD, SOIL, SNOW, TRAIL, FIRE_EDGE }
    public record Trait(String name, String text, Signal signal, Effect effect, double value,
                        Check check, String element, double threshold, int duration, int cooldown,
                        double step, int layers, double range, double secondary) {
        public Trait {
            if (name == null || name.isBlank() || text == null || text.isBlank()
                    || signal == null || effect == null || check == null || !Double.isFinite(value)
                    || !Double.isFinite(threshold) || !Double.isFinite(step) || !Double.isFinite(range)
                    || !Double.isFinite(secondary) || duration < 0 || cooldown < 0 || step < 0 || layers < 0
                    || range < 0) throw new IllegalArgumentException("Invalid innate trait " + name);
            if (element != null && !element.equals("all")) DamageType.fromId(element);
        }
        public ResourceLocation source(ResourceLocation item, int index) {
            return ResourceLocation.fromNamespaceAndPath("yuanxian", "innate_gear/" + item.getPath() + "/" + index);
        }
        public int ticks(int fallback) { return duration > 0 ? duration : fallback; }
    }

    private InnateGearRules() { }

    public static ResourceLocation id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }
    public static List<Trait> traits(ItemStack stack) { return com.example.yuanxian.forging.WeaponUpgrade.traits(stack, traits(id(stack))); }
    public static List<Trait> traits(ResourceLocation id) { return Data.GEAR.getOrDefault(id, List.of()); }
    public static Trait special(String item, int index) {
        return traits(ResourceLocation.fromNamespaceAndPath("yuanxian", item)).stream()
                .filter(r -> r.signal() == Signal.SPECIAL).skip(index).findFirst().orElseThrow();
    }
    public static Trait special(ItemStack stack, int index) {
        return traits(stack).stream().filter(rule -> rule.signal() == Signal.SPECIAL).skip(index).findFirst().orElseThrow();
    }
    public static Map<ResourceLocation, List<Trait>> entries() { return Data.GEAR; }

    private static final class Data {
        static final Map<ResourceLocation, List<Trait>> GEAR = read();
        private static Map<ResourceLocation, List<Trait>> read() {
            var result = new java.util.TreeMap<ResourceLocation, List<Trait>>();
            var type = new TypeToken<Map<String, List<Trait>>>() {}.getType();
            try (var reader = new InputStreamReader(InnateGearRules.class.getResourceAsStream(
                    "/data/yuanxian/forging/innate_gear.json"), StandardCharsets.UTF_8)) {
                Map<String, List<Trait>> data = new Gson().fromJson(reader, type);
                data.forEach((id, traits) -> {
                    var names = new HashSet<String>();
                    if (traits.isEmpty() || !traits.stream().allMatch(trait -> names.add(trait.name())))
                        throw new IllegalArgumentException("Invalid innate traits for " + id);
                    result.put(ResourceLocation.parse(id), List.copyOf(traits));
                });
                return Map.copyOf(result);
            } catch (Exception error) {
                throw new IllegalStateException("Cannot load innate equipment traits", error);
            }
        }
    }
}
