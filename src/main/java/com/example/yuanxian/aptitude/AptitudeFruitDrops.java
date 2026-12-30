package com.example.yuanxian.aptitude;

import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 伴生灵果按采收或炼化地点定阶。凝元树属木，灵地使用实际炼化的五行。 */
public final class AptitudeFruitDrops {
    private AptitudeFruitDrops() {}

    static int tier(String province) {
        return WildernessRules.bundled().region(province)
                .map(region -> Math.clamp(StatsRules.bundled().definition(region.beast().max()).order() + 1,
                        1, AptitudeRules.get().growth("item_tiers")))
                .orElse(1);
    }

    private static ItemStack roll(ServerLevel level, BlockPos pos, String element, String chanceKey) {
        if (level.random.nextInt(100) >= AptitudeRules.get().growth(chanceKey)) return ItemStack.EMPTY;
        String province = WildernessRuntime.regionAt(level, pos).orElse("");
        return AptitudeContent.create("fruit", element, tier(province));
    }

    public static ItemStack harvest(ServerLevel level, BlockPos pos) {
        return roll(level, pos, SpiritGround.WOOD.element.getPath(), "orchard_fruit_percent");
    }

    static void landCompleted(ServerPlayer player, BlockPos source, String element) {
        var fruit = roll(player.serverLevel(), source, element, "land_fruit_percent");
        if (!fruit.isEmpty() && !player.addItem(fruit)) player.drop(fruit, false);
    }
}
