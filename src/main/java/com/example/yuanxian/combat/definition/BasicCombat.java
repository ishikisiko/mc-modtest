package com.example.yuanxian.combat.definition;

import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** 共用的普攻档位。玩家由境界、已学功法和形态选择决定，修士由境界决定。 */
public final class BasicCombat {
    private static final ResourceLocation IMMORTAL_SWORD = ResourceLocation.parse("yuanxian:immortal_sword");

    public enum Tier { BASIC, GOLDEN, IMMORTAL, TRANSFORMATION }

    public record Retreat(double distance, double reach, double halfAngle, double damage) {}
    public record Weapon(ResourceLocation base, ResourceLocation immortal, List<Double> projectionRanges,
                         List<Double> projectionDamage, Retreat retreat, double immortalRetreatRange, double transformationRange) {
        public double reach(AttackMoveDefinition move, int index, Tier tier) {
            return switch (tier) {
                case BASIC -> move.range();
                case GOLDEN -> projectionRanges.get(index);
                case IMMORTAL -> move.range();
                case TRANSFORMATION -> move.range() * transformationRange;
            };
        }
    }

    private record Rules(List<ResourceLocation> manuals, Map<ResourceLocation, Weapon> weapons,
                         JsonObject movement, JsonObject hand) {}

    private static final class Holder { private static final Rules RULES = load(); }
    private BasicCombat() {}

    private static Rules load() {
        String path = "/data/yuanxian/combat/basic_combat.json";
        try (var input = BasicCombat.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing " + path);
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            List<ResourceLocation> manuals = root.getAsJsonArray("manuals").asList().stream()
                    .map(id -> ResourceLocation.parse(id.getAsString())).toList();
            if (manuals.size() != 2 || manuals.getFirst().equals(manuals.getLast()))
                throw new IllegalArgumentException("需要两门不同的普攻功法");
            var weapons = new LinkedHashMap<ResourceLocation, Weapon>();
            root.getAsJsonObject("weapons").entrySet().forEach(entry -> {
                var base = ResourceLocation.parse(entry.getKey());
                var row = entry.getValue().getAsJsonObject();
                var immortal = ResourceLocation.parse(row.get("immortal_style").getAsString());
                var ranges = numbers(row, "projection_ranges", 5, 1, 16);
                var damage = numbers(row, "projection_damage", 5, 0.1, 1);
                var retreat = numbers(row, "retreat", 4, 0.1, 60);
                var weapon = new Weapon(base, immortal, ranges, damage,
                        new Retreat(retreat.get(0), retreat.get(1), retreat.get(2), retreat.get(3)),
                        number(row, "immortal_retreat_range", 4, 12),
                        number(row, "transformation_range_multiplier", 1, 1.25));
                if (weapon.retreat().distance() > StepDefinition.MAXIMUM_STEP_DISTANCE
                        || weapon.retreat().reach() > 8 || weapon.retreat().damage() > 1)
                    throw new IllegalArgumentException("撤步参数超出范围：" + base);
                weapons.put(base, weapon);
                weapons.put(immortal, weapon);
            });
            return new Rules(manuals, Map.copyOf(weapons), root.getAsJsonObject("movement"), root.getAsJsonObject("hand"));
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load " + path, failure);
        }
    }

    private static List<Double> numbers(JsonObject row, String field, int count, double min, double max) {
        var list = row.getAsJsonArray(field).asList().stream()
                .map(value -> bounded(field, value.getAsDouble(), min, max)).toList();
        if (list.size() != count) throw new IllegalArgumentException(field);
        return list;
    }

    private static double bounded(String field, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(field);
        return value;
    }

    private static double number(JsonObject row, String field, double min, double max) {
        return bounded(field, row.get(field).getAsDouble(), min, max);
    }

    public static List<ResourceLocation> manuals() { return Holder.RULES.manuals(); }
    public static boolean manual(ResourceLocation id) { return manuals().contains(id); }

    private static Tier realmTier(String realm) {
        return switch (realm) {
            case "yuanxian:golden_core" -> Tier.GOLDEN;
            case "yuanxian:nascent_soul" -> Tier.IMMORTAL;
            case "yuanxian:spirit_transformation" -> Tier.TRANSFORMATION;
            default -> Tier.BASIC;
        };
    }

    public static Tier tier(CultivationProfile profile, ResourceLocation selection) {
        if (profile == null || SkillBindings.EMPTY.equals(selection)) return Tier.BASIC;
        Tier realm = realmTier(profile.realmId().toString());
        boolean golden = realm != Tier.BASIC && profile.learnedTechniques().containsKey(manuals().getFirst());
        if (!golden) return Tier.BASIC;
        if (manuals().getFirst().equals(selection) || realm == Tier.GOLDEN
                || !profile.learnedTechniques().containsKey(manuals().getLast())) return Tier.GOLDEN;
        return realm;
    }

    public static List<ResourceLocation> choices(CultivationProfile profile) {
        return switch (tier(profile, SkillBindings.AUTO)) {
            case BASIC -> List.of(SkillBindings.EMPTY);
            case GOLDEN -> List.of(SkillBindings.AUTO, SkillBindings.EMPTY);
            default -> List.of(SkillBindings.AUTO, SkillBindings.EMPTY, manuals().getFirst());
        };
    }

    public static Tier tier(LivingEntity actor) {
        if (actor instanceof ServerPlayer player)
            return tier(CultivationService.getProfile(player), CombatService.getPreference(player).basicForm());
        if (actor instanceof NpcEntity)
            return StatsRuntime.assignedRealm(actor).map(key -> realmTier(key.realmId())).orElse(Tier.BASIC);
        return Tier.BASIC;
    }

    public static Optional<CombatStyleDefinition> style(ItemStack held, Tier tier) {
        var styles = CombatStyles.bundled();
        return styles.styleFor(held).map(base -> {
            var weapon = weapon(base);
            return tier.ordinal() >= Tier.IMMORTAL.ordinal() && weapon != null
                    ? styles.style(weapon.immortal()).orElseThrow() : base;
        });
    }

    public static Weapon weapon(CombatStyleDefinition style) { return Holder.RULES.weapons().get(style.id()); }

    public static boolean projected(CombatStyleDefinition style) {
        var weapon = weapon(style);
        return weapon != null && weapon.immortal().equals(style.id());
    }

    public static boolean detachedSword(CombatStyleDefinition style) {
        return style.id().equals(IMMORTAL_SWORD);
    }

    public static boolean matches(CombatStyleDefinition held, CombatStyleDefinition active) {
        if (held.equals(active)) return true;
        var weapon = weapon(held);
        return weapon != null && weapon.equals(weapon(active));
    }

    public static double movement(Tier tier, boolean hand, boolean finisher, AttackMoveDefinition move, int frame) {
        if (frame > move.activeEndTick()) return 0;
        var config = Holder.RULES.movement();
        if (finisher && frame >= move.activeStartTick() - number(config, "finisher_windup_ticks", 0, 5))
            return number(config, "finisher", 0.1, 1) - 1;
        String field = hand ? "hand" : tier.ordinal() >= Tier.IMMORTAL.ordinal() ? "immortal" : "light";
        return number(config, field, 0.1, 1) - 1;
    }

    public static JsonObject handPattern(Tier tier, String element, int index) {
        String stage = tier == Tier.GOLDEN ? "golden" : "immortal";
        return Holder.RULES.hand().getAsJsonObject(stage).getAsJsonArray(element).get(index).getAsJsonObject();
    }

    public static double hand(String field, double min, double max) {
        return number(Holder.RULES.hand(), field, min, max);
    }
}
