package com.example.yuanxian.equipment.immortal;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Kind;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;

/** Equipment identity and realm gates are checked on the actual four armor slots. */
public final class ArmorSetEquipment {
    private static final List<EquipmentSlot> SLOTS = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final List<ResourceLocation> REALMS = List.of(ModCultivationRegistries.QI_REFINING_REALM_ID,
            ModCultivationRegistries.FOUNDATION_ESTABLISHMENT_REALM_ID, ModCultivationRegistries.GOLDEN_CORE_REALM_ID,
            ModCultivationRegistries.NASCENT_SOUL_REALM_ID, ModCultivationRegistries.SPIRIT_TRANSFORMATION_REALM_ID);
    private static final List<String> REALM_NAMES = List.of("炼气", "筑基", "金丹", "元婴", "化神");
    private static final ResourceLocation DODGE_SPEED = ResourceLocation.parse("yuanxian:armor_set/dodge_speed");

    private ArmorSetEquipment() { }

    public static String realmName(int level) { return REALM_NAMES.get(level - 1); }

    public static int count(LivingEntity entity, Kind kind) {
        int count = 0;
        for (EquipmentSlot slot : SLOTS) {
            if (entity.getItemBySlot(slot).getItem() instanceof ImmortalArmorItem armor
                    && armor.set() == kind && armor.definition().type().getSlot() == slot) count++;
        }
        return count;
    }

    public static boolean eligible(LivingEntity entity, CultivationProfile profile, Kind kind, int count) {
        return entity != null && profile != null && profile.awakened() && !entity.isSpectator()
                && REALMS.indexOf(profile.realmId()) + 1 >= ArmorSetRules.get(kind).level() && count(entity, kind) >= count;
    }

    public static boolean active(LivingEntity entity, Kind kind, int count) {
        return entity instanceof ServerPlayer player && player.isAlive()
                && eligible(player, CultivationService.getProfile(player), kind, count);
    }

    public static double two(LivingEntity entity, Kind kind) {
        return active(entity, kind, 2) ? ArmorSetRules.get(kind).two() : 0;
    }

    public static long spiritBonus(LivingEntity entity, CultivationProfile profile) {
        return eligible(entity, profile, Kind.YUHENG, 2) ? (long) ArmorSetRules.get(Kind.YUHENG).two() : 0;
    }

    static EnumSet<Kind> equipped(ServerPlayer player, int count) {
        var profile = CultivationService.getProfile(player);
        var result = EnumSet.noneOf(Kind.class);
        if (!player.isAlive() || player.isSpectator() || !profile.awakened()) return result;
        int realm = REALMS.indexOf(profile.realmId()) + 1;
        if (realm <= 0) return result;
        int[] parts = new int[Kind.values().length];
        for (EquipmentSlot slot : SLOTS) {
            if (player.getItemBySlot(slot).getItem() instanceof ImmortalArmorItem armor
                    && armor.definition().type().getSlot() == slot && armor.definition().level() <= realm
                    && ++parts[armor.set().ordinal()] == count) result.add(armor.set());
        }
        return result;
    }

    static void applyPassives(ServerPlayer player, EnumSet<Kind> sets, boolean speedBuff) {
        double priorMaximum = player.getMaxHealth();
        set(player, NeoForgeMod.SWIM_SPEED, Kind.TINGYU.source(), amount(sets, Kind.TINGYU),
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.MOVEMENT_SPEED, Kind.MOQING.source(),
                player.onGround() && player.isSprinting() ? amount(sets, Kind.MOQING) : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.MOVEMENT_SPEED, DODGE_SPEED, player.onGround() && speedBuff
                        ? ArmorSetRules.get(Kind.MOQING).number("speed") : 0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        add(player, Attributes.MAX_HEALTH, Kind.CHIXIA, amount(sets, Kind.CHIXIA));
        add(player, Attributes.SAFE_FALL_DISTANCE, Kind.BAIQING, amount(sets, Kind.BAIQING));
        add(player, Attributes.KNOCKBACK_RESISTANCE, Kind.ZIXIAO, amount(sets, Kind.ZIXIAO));
        add(player, ModStatsAttributes.FIRE_RESISTANCE, Kind.JINWU, amount(sets, Kind.JINWU));
        add(player, ModStatsAttributes.WATER_RESISTANCE, Kind.TAIYIN, amount(sets, Kind.TAIYIN));
        double elements = amount(sets, Kind.JIUSE);
        for (var resistance : List.of(ModStatsAttributes.METAL_RESISTANCE, ModStatsAttributes.WOOD_RESISTANCE,
                ModStatsAttributes.WATER_RESISTANCE, ModStatsAttributes.FIRE_RESISTANCE, ModStatsAttributes.EARTH_RESISTANCE))
            add(player, resistance, Kind.JIUSE, elements);
        if (player.getMaxHealth() < priorMaximum && player.getHealth() > player.getMaxHealth())
            player.setHealth(player.getMaxHealth());
    }

    private static double amount(EnumSet<Kind> sets, Kind kind) {
        return sets.contains(kind) ? ArmorSetRules.get(kind).two() : 0;
    }

    private static void add(ServerPlayer player, Holder<Attribute> attribute, Kind kind, double amount) {
        set(player, attribute, kind.source(), amount, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void set(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount,
                            AttributeModifier.Operation operation) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        var previous = instance.getModifier(id);
        if (previous == null && amount == 0 || previous != null && previous.amount() == amount) return;
        if (previous != null) instance.removeModifier(id);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }
}
