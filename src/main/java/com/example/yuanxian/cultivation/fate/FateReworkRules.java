package com.example.yuanxian.cultivation.fate;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 数据决定伴生形态与一次性物资，服务器负责生效资格。 */
public record FateReworkRules(List<ResourceLocation> armor, List<ResourceLocation> weapons, int quality,
        int pills, int stones, Sword sword, double trialFraction, int trialIdle, List<Stage> stages) {
    public record Stage(ResourceLocation realm, double swordBonus, double reach, int capacity, int charge,
            int interval, double strike, double speed, int lessons, double health, double defense,
            double earthBonus, double earthResistance) { }

    public record Sword(int commandTicks, int recallTicks, int scanTicks, int memoryTicks, int obscuredTicks,
            double turnDegrees, double side, double height, double flank, double overshoot,
            int windupTicks, int interceptTicks, int deflectTicks, int chargeTicks, double baseAttack,
            int strikeCost, double hitRadius, double sweepRadius, int sweepTicks, double sweepPush,
            double returnPush, double chaseSpeed, double threatRange, double artDamage, int wardLookahead,
            int volleyCost, int volleyTicks, int volleyCooldown, double echoDamage) {
        public Sword {
            if (commandTicks < 1 || recallTicks < 1 || scanTicks < 1 || memoryTicks < scanTicks || obscuredTicks < 1
                    || !(turnDegrees > 0 && turnDegrees <= 180 && side > 0 && height > 0 && flank > 0 && overshoot > 0)
                    || interceptTicks < 1 || windupTicks < interceptTicks || deflectTicks < 1 || chargeTicks < 1
                    || strikeCost < 1 || sweepTicks < 2 || wardLookahead < 1 || wardLookahead > 40
                    || !(baseAttack > 0 && hitRadius > 0 && hitRadius <= 1 && sweepRadius > hitRadius && sweepRadius <= 8)
                    || !(sweepPush > 0 && returnPush > 0 && chaseSpeed > 0 && threatRange > 0 && threatRange <= 16)
                    || !(artDamage > 0 && artDamage <= 1 && echoDamage > 0 && echoDamage <= 1)
                    || volleyCost < 1 || volleyTicks < 1 || volleyCooldown < volleyTicks)
                throw new IllegalArgumentException("伴生灵剑参数无效");
        }
    }

    public static final String GIFT_ID = "yuanxian:starter_wealth";
    public static final ResourceLocation HEART_ID = ResourceLocation.parse("yuanxian:sacred_earth_heart");
    public static final ResourceLocation SWORD_ART = ResourceLocation.parse("yuanxian:sword_command");
    private static final class Holder { static final FateReworkRules VALUE = load(); }
    public static FateReworkRules get() { return Holder.VALUE; }

    public int stage(ResourceLocation realm) {
        for (int i = 0; i < stages.size(); i++) if (stages.get(i).realm().equals(realm)) return i;
        return -1;
    }

    public boolean weaponChoice(int choice) { return choice >= 0 && choice < weapons.size(); }

    public Component weaponName(int choice) {
        var id = weapons.get(choice);
        return Component.translatable("item." + id.getNamespace() + "." + id.getPath());
    }

    private static FateReworkRules load() {
        try (var in = FateReworkRules.class.getResourceAsStream("/data/yuanxian/fates/rework.json")) {
            if (in == null) throw new IllegalStateException("缺少天命进化数表");
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var opening = root.getAsJsonObject("opening");
            List<ResourceLocation> armor = new ArrayList<>(), weapons = new ArrayList<>();
            opening.getAsJsonArray("armor").forEach(id -> armor.add(ResourceLocation.parse(id.getAsString())));
            opening.getAsJsonArray("weapons").forEach(id -> weapons.add(ResourceLocation.parse(id.getAsString())));
            List<Stage> stages = new ArrayList<>();
            for (var element : root.getAsJsonArray("stages")) {
                var v = element.getAsJsonObject();
                stages.add(new Stage(ResourceLocation.parse(v.get("realm").getAsString()), v.get("sword_bonus").getAsDouble(),
                        v.get("reach").getAsDouble(), v.get("capacity").getAsInt(), v.get("charge").getAsInt(),
                        v.get("interval").getAsInt(), v.get("strike").getAsDouble(), v.get("speed").getAsDouble(),
                        v.get("lessons").getAsInt(), v.get("health").getAsDouble(),
                        v.get("defense").getAsDouble(), v.get("earth_bonus").getAsDouble(), v.get("earth_resistance").getAsDouble()));
            }
            var rules = new FateReworkRules(List.copyOf(armor), List.copyOf(weapons), opening.get("quality").getAsInt(),
                    opening.get("pills").getAsInt(), opening.get("stones").getAsInt(), new Gson().fromJson(root.get("sword"), Sword.class),
                    root.get("sword_trial_fraction").getAsDouble(), root.get("sword_trial_idle_ticks").getAsInt(), List.copyOf(stages));
            if (rules.armor.size() != 4 || rules.weapons.isEmpty() || rules.weapons.size() > 6 || rules.stages.size() != 5
                    || rules.quality < 1 || rules.quality > 4 || rules.pills <= 0 || rules.stones <= 0
                    || rules.trialFraction <= 0 || rules.trialFraction > 1 || rules.sword == null || rules.trialIdle < 1
                    || rules.sword.volleyCost > stages.getLast().capacity
                    || stages.stream().map(Stage::realm).distinct().count() != 5
                    || stages.stream().anyMatch(s -> s.reach <= 0 || s.reach > 32 || s.lessons < 0 || s.lessons > SwordBond.SLOTS
                            || s.capacity < rules.sword.strikeCost || s.capacity > SwordBond.MAX_POWER || s.charge < 1
                            || s.charge > s.capacity || s.interval < 1 || s.strike <= 0 || s.swordBonus < 0 || !(s.speed > 0 && s.speed <= 4)
                            || s.health < 0 || s.defense < 0 || s.earthBonus < 0 || s.earthResistance < 0 || s.earthResistance > 1))
                throw new IllegalArgumentException("天命进化数表无效");
            return rules;
        } catch (java.io.IOException ex) { throw new IllegalStateException("无法读取天命进化数表", ex); }
    }
}
