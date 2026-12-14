package com.example.yuanxian.quest;

import com.example.yuanxian.wilderness.WildernessRules;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuestStateTest {
    private QuestState.Instance issue(QuestState state,String map,String region,UUID player){
        return state.issue(player, map, "board_"+region, "签发地", region, 723);
    }
    @Test void eightIssuingRegionsFreezeEveryGuardAndBossThroughReload(){
        for(String map:QuestRules.get().maps())for(String region:WildernessRules.bundled().regions().keySet()){
            var state=new QuestState();var r=issue(state,map,region,UUID.randomUUID());
            var rules=WildernessRules.bundled().region(region).orElseThrow();
            var definition=QuestMap.get(r);
            var range=definition.realmPool().equals("rogue")?rules.rogue():rules.beast();
            var restored=QuestState.decode(state.encode()).instances.get(r.id);
            assertEquals(region,restored.region);assertEquals(r.sourceName,restored.sourceName);
            for(int i=0;i<r.slots.size();i++){assertEquals(r.slots.get(i).id,restored.slots.get(i).id);assertEquals(r.slots.get(i).key(),restored.slots.get(i).key());}
            for(var slot:r.slots){
                var group=definition.groups().stream().filter(g->g.id().equals(slot.group)).findFirst().orElseThrow();
                if(group.actors().get(slot.index).boss())assertEquals(rules.encounterMax(),slot.key());
                else assertTrue(range.contains(slot.key()));
            }
        }
    }
    @Test void onlyBoundSpawnedDeathsCompleteRequiredGroups(){
        var state=new QuestState();var r=issue(state,"beast_den","ximo",UUID.randomUUID());var map=QuestMap.get(r);
        assertFalse(state.killed(r.id,UUID.randomUUID()));assertFalse(state.killed(r.id,r.slots.getFirst().id));assertFalse(state.goal(r,map));
        for(var s:r.slots)if(map.groups().stream().anyMatch(g->g.required()&&g.id().equals(s.group))){s.spawned=true;assertTrue(state.killed(r.id,s.id));assertFalse(state.killed(r.id,s.id));}
        assertTrue(state.goal(r,map));assertTrue(r.slots.stream().filter(s->s.group.equals("side_optional")).noneMatch(s->s.dead));
        var restored=QuestState.decode(state.encode());assertTrue(restored.goal(restored.instances.get(r.id),map));
    }
    @Test void ascendantManualRequiresAZhongzhouBossReceiptAndSurvivesInstanceReclaim() {
        for (String name : QuestRules.get().maps()) {
            for (String region : List.of("zhongzhou", "ximo")) {
                var state = new QuestState();
                var player = UUID.randomUUID();
                var run = issue(state, name, region, player);
                var map = QuestMap.get(run);
                var boss = run.slots.stream().filter(slot -> map.groups().stream().anyMatch(group ->
                        group.id().equals(slot.group) && group.actors().get(slot.index).boss())).findFirst().orElseThrow();
                for (var slot : run.slots) {
                    if (slot == boss) continue;
                    slot.spawned = true;
                    assertTrue(state.killed(run.id, slot.id));
                }
                assertFalse(state.earnsAscendantManual(run, map));
                boss.spawned = true;
                assertTrue(state.killed(run.id, boss.id));
                assertEquals(region.equals("zhongzhou"), state.earnsAscendantManual(run, map));
                var member = state.members.get(player);
                member.result = "SUCCESS";
                member.pendingReward = true;
                member.ascendantManual = state.earnsAscendantManual(run, map);
                state.instances.remove(run.id);
                assertEquals(member.ascendantManual, QuestState.decode(state.encode()).members.get(player).ascendantManual);
            }
        }
    }

    @Test void layoutIsFrozenAcrossPartyReloadAndAvoidedOnTheNextIssueEvenAfterReclaim() {
        var leader = UUID.randomUUID();
        var guest = UUID.randomUUID();
        for (String id : QuestRules.get().maps()) {
            var state = new QuestState();
            var run = issue(state, id, "ximo", leader);
            state.register(run, guest);
            run.state = "SUSPENDED";
            run.buildRun = QuestMap.get(run).runs().size();
            var loaded = QuestState.decode(state.encode());
            var restored = loaded.instances.get(run.id);
            assertSame(QuestMap.get(run), QuestMap.get(restored));
            assertEquals(run.marker(), restored.marker());
            assertEquals(List.of(leader, guest), restored.party);
            loaded.instances.remove(run.id);
            for (UUID player : restored.party) {
                loaded.members.get(player).result = "ABANDONED";
                String other = QuestRules.get().maps().stream().filter(key -> !id.equals(key)).findFirst().orElseThrow();
                var detour = issue(loaded, other, "ximo", player);
                loaded.members.get(player).result = "FAILED";
                loaded.instances.remove(detour.id);
                var next = issue(QuestState.decode(loaded.encode()), id, "ximo", player);
                assertNotEquals(run.layout, next.layout);
            }
        }
    }

    @Test void repeatContractsVisitAllFourLayoutsBeforeStartingANewCycle() {
        for (String id : QuestRules.get().maps()) {
            var player = UUID.randomUUID();
            var state = new QuestState();
            QuestMap previous = null;
            for (int cycle = 0; cycle < 3; cycle++) {
                var seen = new HashSet<String>();
                for (int i = 0; i < 4; i++) {
                    var run = issue(state, id, "ximo", player);
                    var map = QuestMap.get(run);
                    assertTrue(seen.add(map.layout()));
                    if (previous != null) {
                        assertNotEquals(previous.layout(), map.layout());
                        if (i == 1 || i == 3) {
                            assertFalse(Arrays.equals(previous.entry(), map.entry()));
                            assertFalse(Arrays.equals(previous.exit(), map.exit()));
                        }
                    }
                    state.instances.remove(run.id);
                    state.members.get(player).result = "ABANDONED";
                    state = QuestState.decode(state.encode());
                    previous = map;
                }
                assertEquals(QuestMap.layouts(id).keySet(), seen);
            }
        }
    }

    @Test void invalidLayoutMarkerOrBuildCursorNeverFallsBackToTheBaseMap() {
        var state = new QuestState();
        var run = issue(state, "beast_den", "ximo", UUID.randomUUID());
        String actual = run.layout;
        String marker = run.marker();
        run.layout = "ravine";
        assertThrows(IllegalStateException.class, state::validate);
        run.layout = QuestMap.choose(run.map, run.seed, List.of(actual)).layout();
        assertNotEquals(marker, run.marker());
        assertThrows(IllegalStateException.class, state::validate);
        run.layout = actual;
        run.buildRun = QuestMap.get(run).runs().size() + 1;
        assertThrows(IllegalStateException.class, state::validate);
        run.buildRun = 0;
        run.hash = "0".repeat(64);
        assertThrows(IllegalStateException.class, state::validate);
    }

    @Test void aPlayerCannotReplaceAnActiveRunOrPendingReceipt(){
        var state=new QuestState();var p=UUID.randomUUID();var r=issue(state,"bandit_stronghold","ximo",p);
        assertThrows(IllegalArgumentException.class,()->issue(state,"beast_den","zhongzhou",p));
        var m=state.members.get(p);m.result="SUCCESS";m.pendingReward=true;state.instances.remove(r.id);
        assertThrows(IllegalArgumentException.class,()->issue(state,"beast_den","zhongzhou",p));
        m.pendingReward=false;m.claimed=true;assertDoesNotThrow(()->issue(state,"beast_den","zhongzhou",p));
    }
    @Test void incompleteRosterAndForgedSourceAssignmentsFailClosed(){
        var state=new QuestState();var r=issue(state,"bandit_stronghold","ximo",UUID.randomUUID());
        var slot=r.slots.removeFirst();assertThrows(IllegalStateException.class,state::validate);r.slots.addFirst(slot);
        slot.stage=8;assertThrows(IllegalStateException.class,state::validate);slot.stage=0;
        r.party.clear();assertThrows(IllegalStateException.class,state::validate);
    }
    @Test void reservedDimensionsCannotBecomeExternalReturnLocations(){
        var state=new QuestState();var p=UUID.randomUUID();var r=issue(state,"beast_den","ximo",p);
        state.members.get(p).outside=new QuestState.Place(QuestState.dimension(r.id),1,80,1,0,0);
        assertThrows(IllegalStateException.class,state::validate);
        assertEquals(r.id,QuestState.identity(QuestState.dimension(r.id)).orElseThrow());assertTrue(QuestState.reserved("yuanxian:expedition_template"));
        assertTrue(QuestState.identity("yuanxian:expedition/not-a-uuid").isEmpty());assertFalse(QuestState.reserved("yuanxian:qianzhen/"+p));
    }
}
