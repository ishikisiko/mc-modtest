package com.example.yuanxian.sect;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** Visual theme shared by lift car, terminal stele and station gates. */
public enum LiftTheme implements StringRepresentable {
    /** 玄铁灵辇（轿亭悬厢）：隧道关塔、主城阶楼与宗门默认制式。 */
    PAVILION("pavilion"),
    /** 青铜云台（敞口浮盘）：跨海高桥、洞天浮岛与观景高台。 */
    CLOUD("cloud"),
    /** 玄枢机楼（齿链重厢）：魔域重关与矿场重工井道。 */
    GEAR("gear");

    private final String serializedName;

    LiftTheme(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override public String getSerializedName() { return serializedName; }

    public static LiftTheme byId(int id) {
        var values = values();
        return id >= 0 && id < values.length ? values[id] : PAVILION;
    }

    public static LiftTheme byName(String name) {
        if (name == null || name.isBlank()) return PAVILION;
        String lower = name.toLowerCase(Locale.ROOT);
        for (var theme : values()) {
            if (theme.serializedName.equals(lower)) return theme;
        }
        return PAVILION;
    }
}
