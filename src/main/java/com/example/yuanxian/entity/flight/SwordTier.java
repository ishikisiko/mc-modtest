package com.example.yuanxian.entity.flight;

import com.example.yuanxian.item.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 四档飞剑。后一档带着前面各档的本事，次序与 rules.json 的 swords 一致。 */
public enum SwordTier {
    XUANTIE, QINGXIAO, XINGHE, TAIXU;

    /** 水面起落，碰水不迫降。 */
    public boolean skims() { return ordinal() >= QINGXIAO.ordinal(); }
    /** 半空唤剑，收剑转入御空。 */
    public boolean midair() { return ordinal() >= XINGHE.ordinal(); }
    /** 御空余量耗尽时自己飞来。 */
    public boolean catches() { return this == TAIXU; }

    public FlyingSwordRules.Sword rules() { return FlyingSwordRules.get().swords().get(ordinal()); }

    public ResourceLocation realm() { return ResourceLocation.fromNamespaceAndPath("yuanxian", rules().realm()); }

    public SwordTier next() { return this == TAIXU ? null : values()[ordinal() + 1]; }

    public Item item() {
        return switch (this) {
            case XUANTIE -> ModItems.RIDEABLE_FLYING_SWORD.get();
            case QINGXIAO -> ModItems.AZURE_CLOUD_FLYING_SWORD.get();
            case XINGHE -> ModItems.XINGHE_FLYING_SWORD.get();
            case TAIXU -> ModItems.TAIXU_FLYING_SWORD.get();
        };
    }

    public static SwordTier of(int ordinal) { return values()[Math.clamp(ordinal, 0, values().length - 1)]; }

    /** 不是飞剑时为 null。 */
    public static SwordTier of(ItemStack stack) {
        return stack.getItem() instanceof com.example.yuanxian.item.RideableFlyingSwordItem sword ? sword.tier() : null;
    }
}
