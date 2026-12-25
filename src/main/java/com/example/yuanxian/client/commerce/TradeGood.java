package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.profession.ProfessionRules;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 货单上的一行和它的详情。各界面按菜单的当前状态重新算出，自身不保存交易状态。 */
final class TradeGood {
    /** 一种货币的价钱。coin 为空时用 unit 写出名称，purse 是身上现有的数量。 */
    record Cost(ItemStack coin, String unit, BigInteger amount, BigInteger purse, String purseName) {
        Cost times(int count) {
            return new Cost(coin, unit, amount.multiply(BigInteger.valueOf(count)), purse, purseName);
        }
        BigInteger missing() { return amount.subtract(purse).max(BigInteger.ZERO); }
    }
    record Fact(String label, String value) { }
    record Goal(String label, int value, int target) { }

    static final String OTHER = "其他", CORE = "妖丹";
    static final List<String> ORDER = List.of("功法", "灵药", "丹药", "丹方", "器谱", "符箓", "饮食", "矿材", "材料",
            "妖兽皮", "妖兽骨", CORE, "器具", "行囊", OTHER);

    final String id;
    final int index;
    final ItemStack icon;
    final String name;
    int color = CultivationInkTheme.INK;
    String category = OTHER;
    List<Cost> price = List.of();
    String priceLabel;
    /** 按数量算总价。为空时用单价乘数量。 */
    IntFunction<List<Cost>> total;
    /** 没有单价时写在名称下面的文字。 */
    String sub = "";
    String corner = "", note = "", text = "";
    String verb = "买入", unit = "件", over = "只剩";
    /** 不能成交的原因，写在成交按钮上。 */
    String refusal;
    /** 有多种货可选时，切换按钮上的文字。 */
    String swap;
    boolean dim, counted, gain;
    /** 图标带着完整数据，可以显示物品说明。 */
    boolean exact = true;
    List<ResourceLocation> techniques = List.of();
    int held = -1;
    /** cap 是这次最多能成交的数量，handy 还算上身上的灵石和背包空位。 */
    int cap = 1, handy = 1;
    final List<Fact> facts = new ArrayList<>();
    Goal goal;

    TradeGood(String id, int index, ItemStack icon, String name) {
        this.id = id;
        this.index = index;
        this.icon = icon;
        this.name = name;
    }

    void fact(String label, String value) { facts.add(new Fact(label, value)); }

    void refuse(String reason, String shortNote) {
        refusal = reason;
        note = shortNote;
        dim = true;
    }

    List<Cost> due(int count) {
        return total != null ? total.apply(count) : price.stream().map(cost -> cost.times(count)).toList();
    }

    int affordable() {
        var most = BigInteger.valueOf(cap);
        for (var cost : price) if (cost.amount().signum() > 0) most = most.min(cost.purse().divide(cost.amount()));
        return most.max(BigInteger.ZERO).intValue();
    }

    static String kindOf(ItemStack stack) {
        if (stack.isEmpty()) return OTHER;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String path = id.substring(id.indexOf(':') + 1);
        if (path.contains("manual") && !path.startsWith("storage_bag") || path.equals("book")) return "功法";
        if (path.startsWith("pill_")) return "丹药";
        if (path.startsWith("formula_")) return "丹方";
        if (path.startsWith("pattern_")) return "器谱";
        if (path.startsWith("talisman_")) return "符箓";
        if (path.startsWith("beast_hide")) return "妖兽皮";
        if (path.startsWith("beast_bone")) return "妖兽骨";
        if (path.startsWith("beast_core")) return CORE;
        if (path.endsWith("_bag") || path.startsWith("storage_bag")) return "行囊";
        if (ProfessionRules.HERBS.contains(id)) return "灵药";
        if (path.endsWith("_ingot") || path.endsWith("_ore")) return "矿材";
        if (stack.has(DataComponents.FOOD)) return "饮食";
        if (ProductionOrderRules.get().equipment().containsKey(id)) return "器具";
        return ProductionOrderRules.get().materials().containsKey(id) ? "材料" : OTHER;
    }
}
