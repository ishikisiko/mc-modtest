package com.example.yuanxian.client.combat;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 头顶血条与韧性条各有开关。整合包里别的模组已经画了血条时，可以只关血条。 */
public final class EnemyBarConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue HEALTH, POISE, NUMBERS;
    static {
        var b = new ModConfigSpec.Builder();
        HEALTH = b.comment("在打中的敌人头顶显示血条。首领的血条在屏幕顶部，不受影响。")
                .translation("yuanxian.configuration.enemy_bars.health").define("health", true);
        POISE = b.comment("在打中的敌人头顶显示韧性条。")
                .translation("yuanxian.configuration.enemy_bars.poise").define("poise", true);
        NUMBERS = b.comment("显示自己命中敌人时实际扣掉的生命。")
                .translation("yuanxian.configuration.enemy_bars.damage_numbers").define("damage_numbers", true);
        SPEC = b.build();
    }
    static boolean health() { return HEALTH.get(); }
    static boolean poise() { return POISE.get(); }
    static boolean numbers() { return NUMBERS.get(); }
    private EnemyBarConfig() { }
}
