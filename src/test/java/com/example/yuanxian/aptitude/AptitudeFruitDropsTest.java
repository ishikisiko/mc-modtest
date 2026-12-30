package com.example.yuanxian.aptitude;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AptitudeFruitDropsTest {
    @Test void companionFruitUsesTheProvinceOfTheSource() {
        var expected = Map.of("donghuang", 1, "lingyue", 2, "beiyuan", 2, "donghai", 3,
                "ximo", 3, "nanjiang", 4, "moyu", 4, "zhongzhou", 4);
        expected.forEach((province, tier) -> assertEquals(tier.intValue(), AptitudeFruitDrops.tier(province), province));
        assertEquals(1, AptitudeFruitDrops.tier(""));
    }
}
