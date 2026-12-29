package com.example.yuanxian.equipment.immortal;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.equipment.immortal.ArmorSetRules.Kind;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class ArmorSetRulesTest {
    @Test void pieceTotalsMatchTheAgreedBalance() {
        var expected = Map.ofEntries(
                Map.entry(Kind.TINGYU, "17/2/1.5"), Map.entry(Kind.MOQING, "15/5/1.75"), Map.entry(Kind.CHIXIA, "15/1/2"),
                Map.entry(Kind.WUYAO, "24/8/5.5"), Map.entry(Kind.BAIQING, "21/13/4"), Map.entry(Kind.YUHENG, "20/6/4.5"),
                Map.entry(Kind.JINWU, "33/13/10"), Map.entry(Kind.ZIXIAO, "30/18/13"), Map.entry(Kind.TAIYIN, "27/11/11"),
                Map.entry(Kind.XINGHE, "44/22/20.5"), Map.entry(Kind.JIUSE, "40/30/24"), Map.entry(Kind.QINGDI, "36/19/18"),
                Map.entry(Kind.XUANJI, "55/34/29"), Map.entry(Kind.TAIXU, "50/42/38"), Map.entry(Kind.DARI, "45/31/33.5"));
        for (var set : ImmortalEquipmentCatalogue.sets()) {
            var parts = set.armor().stream().map(ImmortalEquipmentCatalogue.ArmorDefinition::stats).toList();
            var totals = expected.get(Kind.fromId(set.id())).split("/");
            assertEquals(Integer.parseInt(totals[0]), parts.stream().mapToInt(ImmortalEquipmentCatalogue.PieceStats::armor).sum());
            assertEquals(Double.parseDouble(totals[1]), parts.stream().mapToDouble(ImmortalEquipmentCatalogue.PieceStats::toughness).sum());
            assertEquals(Double.parseDouble(totals[2]), parts.stream().mapToDouble(ImmortalEquipmentCatalogue.PieceStats::bodyDefense).sum());
        }
    }

    @Test void overflowUsesDamagePressureAndApproachesTheArmorSoftCeiling() {
        var curve = ArmorSetRules.curve();
        assertEquals(120, curve.armorLimit());
        assertEquals(80, curve.toughnessLimit());
        assertEquals(20, curve.effectiveArmor(30, 20, 10, 1));
        assertTrue(curve.effectiveArmor(55, 34, 45, 1) > 20);
        assertTrue(curve.effectiveArmor(55, 34, 150, 1) < curve.effectiveArmor(55, 34, 45, 1));
        assertTrue(curve.effectiveArmor(55, 34, 150, .8f) < curve.effectiveArmor(55, 34, 150, 1));
        assertTrue(curve.effectiveArmor(120, 80, 0, 1) < 22.5f);
    }

    @Test void activeCostsAndTheLateCorrectionsComeFromTheCatalogue() {
        assertEquals(5, ArmorSetRules.skills().size());
        assertEquals(8, ArmorSetRules.get(Kind.CHIXIA).two());
        assertEquals(.10, ArmorSetRules.get(Kind.XUANJI).two());
        assertEquals(.045, ArmorSetRules.get(Kind.XUANJI).number("health_cap"));
        assertEquals(36, ArmorSetRules.get(Kind.XINGHE).spiritCost(800));
        assertEquals(56, ArmorSetRules.get(Kind.TAIXU).spiritCost(1600));
        assertEquals(57, ArmorSetRules.get(Kind.TAIXU).spiritCost(1601));
    }
}
