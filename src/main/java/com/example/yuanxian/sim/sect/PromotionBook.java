package com.example.yuanxian.sim.sect;

import com.example.yuanxian.aptitude.AptitudeRules;

/** 在晋升时确定流派和阶数。玩家离线或没有空位时，回执留在命簿中。 */
public record PromotionBook(long event, String aptitude, int tier) {
    public PromotionBook {
        var rules = AptitudeRules.get();
        if (event <= 0 || !rules.weapons().contains(aptitude) || tier < 1 || tier > rules.growth("item_tiers"))
            throw new IllegalArgumentException("宗门晋升通论无效");
    }
}
