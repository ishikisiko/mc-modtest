package com.example.yuanxian.wilderness.arena;

import com.example.yuanxian.wilderness.arena.ArenaLedger.Phase;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Reward;
import com.example.yuanxian.wilderness.arena.ArenaLedger.Round;
import com.example.yuanxian.worldplan.FrozenRulesEncoding;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArenaGroundsTest {
    @Test void generatedDrawingsKeepRootsOutsideConstructionAfterRotation() throws Exception {
        String path = "/data/yuanxian/worldgen/world_preset/cultivation.json";
        try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in);
            var generator = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator");
            var rules = new WorldPlanRules(FrozenRulesEncoding.decode(generator.get("rules").getAsString()));
            var forms = rules.dungeons.arenas().grounds();
            assertEquals(Set.of("han_fushan","wen_jiansu","lu_tingzhou","yan_dengzhen","zhu_jiuyin",
                    "pei_shoudeng","zhaopo_peacock"), forms.stream().map(ArenaRules.Form::id).collect(Collectors.toSet()));
            assertEquals(forms.size(), forms.stream().map(ArenaRules.Form::reward).distinct().count());
            var center = new BlockPos(-17, 100, 15);
            for (var form : forms) {
                int tier = switch (form.id()) {
                    case "han_fushan" -> 2;
                    case "wen_jiansu", "lu_tingzhou" -> 3;
                    default -> 4;
                };
                assertEquals(tier, form.treatise().tier(), form.id());
                String family = switch (form.id()) {
                    case "han_fushan" -> "fist";
                    case "lu_tingzhou" -> "sword";
                    default -> "spear";
                };
                assertEquals(family, form.treatise().forChallenger("spear"), form.id());
                assertFalse(form.palette().stream().anyMatch(name -> name.startsWith("minecraft:")
                        && (name.contains("_leaves") || name.contains("_log"))), form.id());
                if (form.landform() == ArenaRules.Landform.RIFT) checkFoundations(form);
                if (form.landform() == ArenaRules.Landform.LAKE) {
                    assertFalse(form.palette().contains("minecraft:light_blue_stained_glass"));
                    var sheet = form.changes().stream().filter(change -> change.at().getY() == -1).toList();
                    assertFalse(sheet.isEmpty());
                    for (var change : sheet) {
                        assertEquals("yuanxian:dungeon_glassice", form.palette().get(change.rest()));
                        assertEquals("minecraft:air", form.palette().get(change.active()));
                    }
                }
                if (form.landform() == ArenaRules.Landform.RIDGE) assertTrue(form.changes().isEmpty());
                if (form.landform() == ArenaRules.Landform.SHORE) {
                    assertFalse(form.changes().isEmpty());
                    // 拔剑时只收走船头的剑和钓具，海侧的桅杆保持原样。
                    assertTrue(form.changes().stream().allMatch(change -> change.at().getX() <= form.trigger()[3]));
                }
                for (var rotation : Rotation.values()) {
                    var site = new ArenaLayout.Site(form, center, rotation, BoundingBox.fromCorners(center,center).inflatedBy(160));
                    var layout = new ArenaLayout(List.of(site), Map.of());
                    if (form.landform() == ArenaRules.Landform.PEAK) {
                        assertTrue(form.columns().isEmpty());
                        assertTrue(form.airEntry().getY() < form.home().getY());
                        continue;
                    }
                    var marker = site.trigger().getCenter();
                    assertTrue(form.columns().stream().anyMatch(c -> {
                        if (c.runs().length == 0) return false;
                        var p = site.block(c.x(), 0, c.z());
                        var trigger = site.trigger();
                        if (trigger.minX() > p.getX() || trigger.maxX() < p.getX()
                                || trigger.minZ() > p.getZ() || trigger.maxZ() < p.getZ()) return false;
                        for (int i = 0; i < c.runs().length; i += 3) {
                            if (p.getY()+c.runs()[i] <= trigger.maxY() && p.getY()+c.runs()[i+1] > trigger.minY()) return true;
                        }
                        return false;
                    }), form.id() + " " + marker);
                    for (var tree : form.trees()) {
                        var p = site.block(tree.x(), 0, tree.z());
                        assertFalse(layout.reserved(p.getX(),p.getY(),p.getZ()), form.id() + " " + tree);
                        assertNotNull(layout.slice(new net.minecraft.world.level.ChunkPos(p)));
                    }
                    for (var column : form.columns()) {
                        var p = site.block(column.x(), column.height(), column.z());
                        assertEquals(column.owns(), layout.reserved(p.getX(),p.getY(),p.getZ()));
                    }
                }
            }
        }
    }

    private static void checkFoundations(ArenaRules.Form form) {
        // 铁索和悬棺允许离地；支承它们的玄武岩石锚与桥墩必须一直落在沟床上。
        var foundations = Set.of("minecraft:smooth_basalt", "minecraft:tuff");
        for (var col : form.columns()) {
            int floor = col.height();
            int[] runs = col.runs();
            for (int i = 0; i < runs.length; i += 3) {
                if (foundations.contains(form.palette().get(runs[i + 2])))
                    assertTrue(runs[i] <= floor, "柱脚悬空：" + col.x() + ", " + col.z());
                floor = Math.max(floor, runs[i + 1]);
            }
        }
    }

    @Test void blendedApronReachesBothBanksWithoutOvershooting() {
        for (int rise : List.of(-24,-8,0,13,24)) {
            int previous = 64;
            for (int distance = 0; distance <= 12; distance++) {
                int y = ArenaPlacement.blend(64+rise,64,distance,12);
                assertTrue(rise >= 0 ? previous <= y : previous >= y);
                previous = y;
            }
            assertEquals(64+rise, previous);
        }
    }

    @Test void savedRoundSeparatesTheSummonAndRemembersEachFirstWin() {
        var r = new Round("pei_shoudeng");
        UUID guest = UUID.randomUUID(), veteran = UUID.randomUUID();
        r.primary = UUID.randomUUID();
        r.corpse = UUID.randomUUID();
        r.phase = Phase.FIGHT;
        r.players.addAll(List.of(guest,veteran));
        r.victories.put(veteran, 0L);
        r.contributors.put(guest, "spear");
        r.placed.set(522);
        r.lastPosition = new BlockPos(-74,148,22);
        var saved = new CompoundTag();
        r.save(saved);
        var restored = new Round(r.key);
        restored.load(saved);
        assertTrue(restored.active());
        assertTrue(restored.owns(r.primary));
        assertTrue(restored.owns(r.corpse));
        assertFalse(restored.owns(guest));
        assertEquals(Set.of(guest,veteran), restored.players);
        assertEquals(Map.of(guest, "spear"), restored.contributors);
        assertEquals(Map.of(veteran, 0L), restored.victories);
        assertEquals(r.placed, restored.placed);
        assertEquals(r.lastPosition, restored.lastPosition);
    }

    @Test void firstWinUsesThisMonthsRewardAndOnlyPresentContributorsCanClaim() {
        var round = new Round("han_fushan");
        UUID player = UUID.randomUUID(), ally = UUID.randomUUID();
        round.players.addAll(List.of(player, ally));
        round.contributors.put(player, "sword");
        assertEquals(Reward.NONE, round.claim(ally, 0));
        assertEquals(Reward.FIRST, round.claim(player, 0));
        assertEquals(Reward.NONE, round.claim(player, 0));
        round.contributors.put(ally, "fist");
        assertEquals(Reward.FIRST, round.claim(ally, 0));
        round.players.remove(ally);
        assertEquals(Reward.NONE, round.claim(ally, 1));
        assertEquals(Reward.MONTHLY, round.claim(player, 1));
        var saved = new CompoundTag();
        round.save(saved);
        var restored = new Round(round.key);
        restored.load(saved);
        assertEquals(Reward.NONE, restored.claim(player, 1));
        assertEquals(Reward.NONE, restored.claim(player, 0));
        assertEquals(Reward.MONTHLY, restored.claim(player, 5));
        assertEquals(Reward.NONE, restored.claim(player, 5));
    }
}
