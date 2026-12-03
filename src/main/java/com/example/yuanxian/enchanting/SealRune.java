package com.example.yuanxian.enchanting;

import com.example.yuanxian.YuanxianMod;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Bundled strength thresholds and effect values for the runes drawn in the seal array. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public enum SealRune {
    ZHENGFENG, SHOUYUAN, ZHENXIN, JULING, HUIYUAN, QIANGSHEN, YUFA, JIXING, CHENZU,
    RONGKUANG, TUOMAI, KUAIFA, FENGCAI, CUISHU, FENGYAO, KUAICHENG, JINGDUAN, JINGGONG, GUIKU, JIELING;

    private record Effect(List<Double> values) {}
    private record Config(List<Integer> thresholds, double guard_min_qi, double resolve_max_health,
                          int growth_radius, int growth_durability, Map<String, Effect> runes) {}
    private static final Config CONFIG = EnchantingRules.read("runes", Config.class);
    private static final Map<ResourceLocation, SealRune> BY_ID = new HashMap<>();
    private static final String WORK_REMAINDER = "YuanxianSealWorkRemainder";

    static {
        for (SealRune rune : values()) {
            var effect = CONFIG.runes().get(rune.id.getPath());
            if (effect == null || effect.values().size() != CONFIG.thresholds().size()) {
                throw new IllegalStateException("Missing or incomplete seal rune " + rune.id);
            }
            BY_ID.put(rune.id, rune);
        }
        if (BY_ID.size() != CONFIG.runes().size()) throw new IllegalStateException("Unknown seal rune in bundled rules");
    }

    private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID,
            name().toLowerCase(Locale.ROOT));

    public ResourceLocation id() { return id; }

    static SealRune of(Holder<Enchantment> enchantment) {
        return enchantment.unwrapKey().map(key -> BY_ID.get(key.location())).orElse(null);
    }

    public static int maxLevel() { return CONFIG.thresholds().size(); }

    static int maxLevel(int strength) {
        int level = 0;
        while (level < maxLevel() && CONFIG.thresholds().get(level) <= strength) level++;
        return level;
    }

    public static double guardMinQi() { return CONFIG.guard_min_qi(); }
    public static double resolveMaxHealth() { return CONFIG.resolve_max_health(); }
    public static int growthRadius() { return CONFIG.growth_radius(); }
    public static int growthDurability() { return CONFIG.growth_durability(); }

    public int level(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        for (var entry : stack.getEnchantments().entrySet()) {
            if (of(entry.getKey()) == this) return Math.clamp(entry.getIntValue(), 0, maxLevel());
        }
        return 0;
    }

    public double amount(int level) {
        return level <= 0 ? 0 : CONFIG.runes().get(id.getPath()).values().get(Math.min(level, maxLevel()) - 1);
    }

    public int integer(ItemStack stack) { return (int) amount(level(stack)); }

    public double fraction(ItemStack stack) { return amount(level(stack)) / 100; }

    public double worn(LivingEntity wearer, EquipmentSlot slot) { return fraction(wearer.getItemBySlot(slot)); }

    public static int toolExperience(ItemStack stack, int base) {
        int percent = JINGGONG.integer(stack);
        if (base <= 0 || percent == 0) return base;
        int prior = Math.clamp(RuneStorage.read(stack).getInt(WORK_REMAINDER), 0, 99);
        int accrued = base * percent + prior;
        int remainder = accrued % 100;
        if (prior != remainder) RuneStorage.update(stack, tag -> tag.putInt(WORK_REMAINDER, remainder));
        return base + accrued / 100;
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        if (stack.has(DataComponents.HIDE_TOOLTIP) || stack.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP)) return;
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            var rune = of(entry.getKey());
            if (rune != null && entry.getIntValue() > 0) {
                event.getToolTip().add(Component.translatable("enchantment." + rune.id.getNamespace() + "."
                        + rune.id.getPath() + ".effect." + Math.min(entry.getIntValue(), maxLevel())).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
