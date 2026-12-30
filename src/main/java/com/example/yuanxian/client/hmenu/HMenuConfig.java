package com.example.yuanxian.client.hmenu;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/** 记住玩家给修行面板挑的材质。 */
public final class HMenuConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.EnumValue<Material> SKIN;

    public enum Material implements TranslatableEnum {
        LACQUER("螺钿漆"), BRONZE("铜镜");

        private final String name;
        Material(String name) { this.name = name; }
        @Override public Component getTranslatedName() { return Component.literal(name); }
    }

    static {
        var b = new ModConfigSpec.Builder();
        SKIN = b.comment("修行面板的材质：LACQUER 是螺钿漆，BRONZE 是铜镜。面板里也能随时切换。")
                .translation("yuanxian.configuration.menu.skin").defineEnum("skin", Material.LACQUER);
        SPEC = b.build();
    }

    static Skin skin() { return SPEC.isLoaded() && SKIN.get() == Material.BRONZE ? Skin.BRONZE : Skin.LACQUER; }

    static void skin(Skin skin) {
        if (!SPEC.isLoaded()) return;
        SKIN.set(skin.lacquer() ? Material.LACQUER : Material.BRONZE);
        SKIN.save();
    }

    private HMenuConfig() { }
}
