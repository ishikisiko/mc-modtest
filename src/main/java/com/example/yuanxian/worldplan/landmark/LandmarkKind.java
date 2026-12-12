package com.example.yuanxian.worldplan.landmark;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** 标号同时用于地标核心和生成器的格表。 */
public enum LandmarkKind {
    DONGHUANG, LINGYUE, BEIYUAN, DONGHAI, XIMO, NANJIANG, MOYU, ZHONGZHOU;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("landmark.yuanxian." + id());
    }

    public boolean collectsWater() {
        return this == DONGHAI || this == XIMO;
    }
}
