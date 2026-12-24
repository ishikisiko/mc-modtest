package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Fight;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DungeonProgressTest {
    private static DungeonRules rules;
    private final UUID player = UUID.randomUUID();
    private final DungeonProgress progress = new DungeonProgress();

    @BeforeAll static void load() throws Exception {
        rules = DungeonLayoutTest.preset("cultivation_small").dungeons;
    }

    private static Site site(String id) {
        var form = rules.forms().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow();
        return new Site(id,"donghuang",1,form,BlockPos.ZERO,Rotation.NONE,100,0,DungeonLayout.Approach.LAND,
                DungeonLayout.objectives(form,42,id),DungeonLayout.planRooms(form,42,id));
    }

    @Test void aLateVisitorCanRechallengeWithoutClearingAnyoneElsesRewards() {
        var site = site("pagoda");
        var room = site.form().room("boss");
        var first = progress.start(site,room,player,1);
        assertFalse(first.replay);
        assertThrows(IllegalStateException.class,() -> progress.finish(first));
        first.participants.add(player);
        first.slots.forEach(slot -> slot.dead = true);
        progress.finish(first);
        var other = UUID.randomUUID();
        assertFalse(progress.earned(other,"boss"));
        assertTrue(progress.earned(player,"boss"));
        var replay = progress.start(site,room,other,2);
        assertTrue(replay.replay);
        assertNotEquals(first.slots.getFirst().id,replay.slots.getFirst().id);
        assertSame(replay,progress.start(site,room,player,1));
        assertEquals(2,replay.partySize);
        replay.slots.forEach(slot -> slot.dead = true);
        replay.participants.add(other);
        progress.finish(replay);
        assertTrue(progress.earned(player,"boss"));
        assertTrue(progress.earned(other,"boss"));
    }

    @Test void allNinePairsRequireTheirOwnTwoOfficersAndLeaveOptionalRoomsIndependent() {
        var form = site("tomb").form();
        var pairs = new HashSet<List<String>>();
        for (int seed = 0; seed < 128; seed++) pairs.add(DungeonLayout.objectives(form,seed,"tomb"));
        assertEquals(9,pairs.size());
        for (var pair : pairs) {
            Site site = new Site("tomb","lingyue",1,form,BlockPos.ZERO,Rotation.NONE,100,0,DungeonLayout.Approach.LAND,
                    pair,DungeonLayout.planRooms(form,42,"tomb"));
            var state = new DungeonProgress();
            for (String room : pair) {
                assertFalse(state.canSummon(site,player));
                var fight = state.start(site,form.room(room),player,1);
                fight.participants.add(player);
                fight.slots.forEach(slot -> slot.dead = true);
                fight.time = 73;
                assertTrue(fight.nextWave(site,rules.combat().wavePause()));
                assertEquals(0,fight.time);
                assertEquals(1,fight.slots.size());
                assertEquals(DungeonRules.Rank.ELITE,fight.slots.getFirst().guard.rank());
                fight.slots.getFirst().dead = true;
                assertFalse(fight.nextWave(site,0));
                state.finish(fight);
            }
            assertTrue(state.canSummon(site,player));
            var credits = state.visitor(player).victories;
            assertTrue(DungeonProgress.missing(site,credits,16).isEmpty());
            assertEquals(List.of("boss"),DungeonProgress.missing(site,credits,17));
            assertTrue(DungeonProgress.missing(site,Set.of("east","west"),15).isEmpty());
        }
    }

    @Test void reserveIsMovedNotDuplicatedAndOnlySurvivorsRespond() {
        Site site = site("fort");
        Fight prior = progress.start(site,site.form().room("barrack"),player,1);
        prior.slots.getFirst().dead = true;
        var remaining = prior.slots.getLast();
        remaining.health = 4;
        prior.paused = true;
        var boss = progress.start(site,site.form().room("boss"),player,1);
        assertEquals("barrack",progress.callReserve(site,boss));
        assertEquals(4,boss.slots.size());
        assertSame(remaining,boss.slots.getLast());
        assertFalse(progress.fights.containsKey("barrack"));
        assertTrue(progress.transferred.contains("barrack"));
        progress.cleared.add("epost");
        assertEquals("yard",progress.callReserve(site,boss));
        assertNull(progress.callReserve(site,boss));
        assertEquals(6,boss.slots.size());
        assertFalse(progress.cleared.contains("smith"));
        assertFalse(DungeonProgress.missing(site,Set.of("barrack","smith","yard"),16).isEmpty());
        assertTrue(DungeonProgress.missing(site,Set.of("wpost","npost"),16).isEmpty());
    }

    @Test void onlySteppingOntoTheDaisStartsTheFortBossAutomatically() {
        var boss = site("fort").form().room("boss");
        assertFalse(boss.automatic(boss.marker().above(2)));
        assertFalse(boss.automatic(new BlockPos(0,46,41))); // 跳过殿门时仍在地毯上方。
        assertTrue(boss.automatic(new BlockPos(0,46,49)));
        assertTrue(boss.automatic(new BlockPos(0,48,51)));
    }

    @Test void loweringAStandardOnlyReplacesItsOwnExistingRoofParts() {
        var fort = site("fort").form();
        var volume = rules.volume(fort);
        assertEquals(Set.copyOf(fort.objectives()),fort.standards().keySet());
        var occupied = new HashSet<BlockPos>();
        for (var cells : fort.standards().values()) {
            assertTrue(cells.stream().anyMatch(c -> c.lowered() == 0));
            assertTrue(cells.stream().anyMatch(c -> c.lowered() != 0));
            for (var cell : cells) {
                var pos = cell.pos();
                assertTrue(occupied.add(pos));
                int offset = volume.offset(pos.getX(),pos.getZ());
                assertTrue(pos.getY() >= volume.start(offset) && pos.getY() < volume.end(offset));
                assertEquals(cell.raised(),volume.state(offset + 4 + 2 * (pos.getY()-volume.start(offset))));
            }
        }
    }

    @Test void aGuardCannotTrackAPlayerOnTheNextFloorThroughTheCeiling() {
        var tower = site("pagoda").form();
        assertFalse(tower.room("mirror").contains(tower.room("boss").marker().above(),rules.combat().leash()));
        assertFalse(tower.room("arrow").contains(tower.room("floor1").marker().above(),rules.combat().leash()));
    }

    @Test void roundTripKeepsOutstandingAndDeadIdentitiesAndThePinnedBookSeparate() {
        var data = new DungeonData();
        var site = site("pagoda");
        var state = data.visit(site.id());
        var fight = state.start(site,site.form().room("arrow"),player,1);
        fight.slots.getFirst().dead = true;
        fight.slots.getLast().spawned = true;
        fight.participants.add(player);
        var visitor = state.visitor(player);
        visitor.opened.add(17);
        visitor.technique = "yuanxian:test";
        visitor.victories.add("cellar");
        var copy = DungeonData.load(data.save(new CompoundTag(),null)).find(site.id());
        var restored = copy.fights.get("arrow");
        assertFalse(restored.complete());
        assertTrue(restored.slots.getFirst().dead);
        assertTrue(restored.slots.getLast().spawned);
        assertEquals(fight.slots.getLast().id,restored.slots.getLast().id);
        assertEquals(Set.of(player),restored.participants);
        assertEquals(visitor.technique,copy.visitor(player).technique);
        assertEquals(Set.of(17),copy.visitor(player).opened);
        assertNull(copy.visitor(UUID.randomUUID()).technique);
    }

    @Test void firstVictoryAndBonusRoomsUseThePublishedRoster() {
        for (String id : List.of("pagoda","tomb","fort")) {
            var site = site(id);
            var all = new HashSet<String>();
            int total = 0;
            for (var room : site.rooms()) {
                all.add(room.id());
                var fight = progressFor(site,room);
                do {
                    total += fight.slots.size();
                    fight.slots.forEach(s -> s.dead = true);
                } while (fight.nextWave(site,0));
            }
            if (id.equals("tomb")) {
                // 照井环陵的固定战区有 60 名守卫和两名掌灯校尉，支室只计实际开出的波次。
                var wings = site.form().expansion().wings();
                int extra = wings.stream().filter(wing -> !site.chambers().closed().contains(wing))
                        .flatMap(wing -> site.form().room(wing.room()).waves().stream())
                        .mapToInt(List::size).sum();
                assertEquals(62 + extra, total);
            } else {
                assertEquals(id.equals("pagoda") ? 39 : 44, total);
            }
            for (int n=1; n<=17; n++) {
                assertEquals(n<=8 || site.sharedChests().containsKey(n),DungeonProgress.missing(site,Set.of(),n).isEmpty());
                assertTrue(DungeonProgress.missing(site,all,n).isEmpty());
            }
        }
    }

    private Fight progressFor(Site site,DungeonRules.Room room) {
        return new DungeonProgress().start(site,room,player,1);
    }
}
