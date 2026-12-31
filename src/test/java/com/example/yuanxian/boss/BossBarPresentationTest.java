package com.example.yuanxian.boss;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BossBarPresentationTest {
    @Test void idleSkyBossKeepsItsBarWithTheWireFormatOfAnEmptyComponent() {
        var title = Component.translatable("entity.yuanxian.nine_tailed_fox");
        var realm = Component.translatable("world_sim.stage.spirit_transformation.3");
        var hp = Component.translatable("hud.yuanxian.sky_boss.health", 5700, 5700);
        var key = BossBarPresentation.SKY_KEY;
        var idle = BossBarPresentation.read(Component.translatable(key, title, realm, "", hp)).orElseThrow();
        assertEquals(Component.empty(), idle.status());
        assertEquals(hp, idle.health().orElseThrow());
        assertFalse(idle.emphasized());
        assertTrue(BossBarPresentation.read(Component.translatable(key, title, realm, "unknown", hp)).isEmpty());
    }

    @Test void onlyTheTwoFieldEliteEventUsesTheCompactRow() {
        var title = Component.literal("精英·松烟双尾狐");
        var realm = Component.translatable("world_sim.stage.golden_core.3");
        var key = BossBarPresentation.ELITE_KEY;
        var data = BossBarPresentation.read(Component.translatable(key, title, realm)).orElseThrow();
        assertTrue(data.compact());
        assertEquals(title, data.title());
        assertEquals(realm, data.realm());
        assertFalse(BossBarPresentation.read(BossBarPresentation.name(title, realm, false, false)).orElseThrow().compact());
        assertTrue(BossBarPresentation.read(Component.translatable(key, title)).isEmpty());
        assertTrue(BossBarPresentation.read(Component.translatable(key, title, realm, title)).isEmpty());
        assertTrue(BossBarPresentation.read(title).isEmpty());
    }

    @Test void preservesCustomTitleRealmAndIndependentServerStates() {
        var title = Component.literal("山谷守卫 · 自定义");
        var realm = Component.translatable("world_sim.stage.foundation.1");
        for (boolean enraged : new boolean[]{false, true}) for (boolean broken : new boolean[]{false, true}) {
            var data = BossBarPresentation.read(BossBarPresentation.name(title, realm, enraged, broken)).orElseThrow();
            assertEquals(title, data.title());
            assertEquals(realm, data.realm());
            assertEquals(enraged, data.emphasized());
            assertEquals(Component.empty()
                    .append(Component.translatable(enraged ? BossBarPresentation.PHASE_TWO : BossBarPresentation.PHASE_ONE))
                    .append(" · ")
                    .append(Component.translatable(broken ? BossBarPresentation.HORN_BROKEN : BossBarPresentation.HORN_INTACT)),
                    data.status());
        }
    }
    @Test void lotusGuardUsesItsOwnFlankStateAndEncounterRealm() {
        var title = Component.translatable("entity.yuanxian.lotus_guard");
        var realm = Component.translatable("world_sim.stage.qi_refining.9");
        String[] statuses = {BossBarPresentation.LOTUS_RIGHT_EXPOSED, BossBarPresentation.LOTUS_PROTECTED,
                BossBarPresentation.LOTUS_LEFT_EXPOSED};
        for (int flank = -1; flank <= 1; flank++) {
            var data = BossBarPresentation.read(BossBarPresentation.lotusName(title, realm, flank)).orElseThrow();
            assertEquals(title, data.title());
            assertEquals(realm, data.realm());
            assertEquals(Component.translatable(statuses[flank + 1]), data.status());
            assertEquals(flank != 0, data.emphasized());
        }
        assertTrue(BossBarPresentation.read(Component.translatable(BossBarPresentation.LOTUS_KEY, title, realm,
                Component.translatable(BossBarPresentation.HORN_INTACT))).isEmpty());
    }

    @Test void unrelatedNamesOldFormatsAndMalformedStatesUseVanillaFallback() {
        assertTrue(BossBarPresentation.read(Component.literal("雷角山君")).isEmpty());
        assertTrue(BossBarPresentation.read(Component.translatable("entity.minecraft.ender_dragon")).isEmpty());
        assertTrue(BossBarPresentation.read(Component.translatable(BossBarPresentation.KEY, Component.literal("boss"), Component.literal("realm"))).isEmpty());
        assertTrue(BossBarPresentation.read(Component.translatable(BossBarPresentation.KEY,
                Component.literal("boss"), Component.literal("realm"), Component.literal("Phase II"),
                Component.translatable(BossBarPresentation.HORN_INTACT))).isEmpty());
        assertTrue(BossBarPresentation.read(BossBarPresentation.name(Component.literal("boss"), Component.literal("realm"), false, false)
                .copy().append("extra")).isEmpty());
    }
}
