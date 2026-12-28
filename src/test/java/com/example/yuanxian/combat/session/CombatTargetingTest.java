package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatTargetingRules;
import com.example.yuanxian.combat.runtime.CombatTargetingRules.Geometry;
import com.example.yuanxian.combat.runtime.CombatTargetingRules.Mode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CombatTargetingTest {
    @Test void airAimPivotsAtChestAndPlacesTheDamagingBandOnTheTarget() {
        var feet = new Vec3(2, 30, -5);
        var down = RealmArtGeometry.Plane.aimed(feet, 61, 90);
        assertEquals(0, down.world(new Vec3(0, 1.05, 15)).distanceTo(feet.add(0, 1.05 - 15, 0)), 1e-8);
        var target = new Vec3(12, 8, 7);
        var growth = new com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth(4, 0, 10000, 10000);
        for (String name : java.util.List.of("qinglian_tuori", "fuyue_hutai", "jincheng_zhujia",
                "canghai_guixu", "baimu_chengchun", "dimai_helong", "jiuyao_zhuitian")) {
            var art = RealmArtTimeline.find(ResourceLocation.parse("yuanxian:" + name)).orElseThrow();
            var strike = art.strikes().getFirst();
            var area = art.phases().get(strike.phase()).area();
            var focus = AirArtAim.focus(name, strike, area, growth);
            var placed = RealmArtGeometry.Plane.placed(target, focus, 35);
            var part = strike.parts().isEmpty() ? area : strike.parts().getFirst();
            assertTrue(growth.footprint(part).contains(placed.local(target), 0), name);
        }
    }

    @Test
    void aPitchedAttackUsesTheSameSpaceInBothDirections() {
        var plane = new RealmArtGeometry.Plane(new Vec3(15, 2, -4), 65, -37);
        var tip = new Vec3(0, 0, 10);
        var point = plane.world(tip);
        assertTrue(point.y > 7);
        assertEquals(0, plane.local(point).distanceTo(tip), 1e-8);
    }

    @Test
    void guidanceCannotSnapAcrossTheTurnBudgetOrLoseUnitLength() {
        var forward = new Vec3(0, 0, 1);
        var backwards = forward.scale(-1);
        var turned = CombatAim.turn(forward, backwards, 5);
        assertEquals(1, turned.length(), 1e-8);
        assertEquals(5, Math.toDegrees(Math.acos(forward.dot(turned))), 1e-8);
        assertEquals(forward, CombatAim.turn(forward, backwards, 0));
    }

    @Test
    void stageMetadataDistinguishesLocksFromTrajectoriesAndFixedGround() {
        assertTrue(rule("sha_unused", 0).has(Mode.MANUAL));
        assertTrue(rule("lingzhong_shu", 0).has(Mode.LOCK));
        assertTrue(rule("linghuo_shu", 0).has(Mode.GUIDE));
        assertTrue(rule("shuiren_shu", 0).has(Mode.AIM));
        assertFalse(rule("shuiren_shu", 0).has(Mode.LOCK));
        assertTrue(rule("qinglong_xuanqiang", 1).has(Mode.REAIM));
        assertTrue(rule("jiuyao_zhuitian", 1).has(Mode.SPLIT));
        assertEquals(Geometry.GROUND, rule("dianjiang_qingji", 1).geometry());
        assertEquals(8, rule("yunbi_tuotian", 0).height());
        for (var art : RealmArtTimeline.all()) {
            for (int i = 0; i < art.phases().size(); i++)
                assertFalse(CombatTargetingRules.phase(art.id(), i).modes().isEmpty(), art.id() + ":" + i);
        }
    }

    private static CombatTargetingRules.Phase rule(String id, int phase) {
        return CombatTargetingRules.phase(ResourceLocation.fromNamespaceAndPath("yuanxian", id), phase);
    }
}
