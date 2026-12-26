package com.example.yuanxian.sim.engine;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.region.runtime.RegionGraph;
import com.example.yuanxian.sim.SimData;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.cli.SimCli;
import com.example.yuanxian.sim.combat.NpcCombatProfile;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.StateCodec;
import com.example.yuanxian.sim.model.WorldState;
import com.example.yuanxian.sim.life.LifeResident;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NpcCombatLedgerTest {
    static SimData data;
    static RegionGraph graph;
    static final String PLAYER = "player:00000000-0000-0000-0000-00000000000a";
    @BeforeAll static void setup() throws Exception {
        data = WorldSim.loadData(path -> Files.newInputStream(Path.of("src/main/resources").resolve(path)));
        graph = SimCli.buildGraph(Path.of("."), 21);
    }
    static SimContext ctx() {
        WorldState state = new WorldState(); state.seed = 21; state.tierId = "small"; state.genesisDaysPerYear = 6;
        var ctx = new SimContext(state, data, graph, 6);
        for (int i = 1; i <= 3; i++) {
            Person p = new Person(); p.id = i; p.given = "npc" + i; p.root = new int[]{10000, 0, 0, 0, 0};
            p.realm = data.realms().indexOf("qi_refining"); p.regionId = graph.regions().get(0).id();
            p.homeRegionId = p.regionId; com.example.yuanxian.sim.fate.NpcFateFixtures.assign(p); state.persons.put(i, p);
        }
        state.nextPersonId = 4; ctx.newDay(); return ctx;
    }
    static NpcCombatProfile profile(double health, long revision) {
        return new NpcCombatProfile(health, 20, "{id:\"yuanxian:qingfeng_sword\",count:1}",
                400, revision, PLAYER, 320, new NpcCombatProfile.Body("minecraft:overworld", "region", 2, 70, 3,
                    0, -0.5, 0, 9, 60, false));
    }
    @Test void bodyAndEquipmentCheckpointsPreserveTheEntireExistingPersonRecord() {
        for (int injury : new int[]{0,25}) {
            var ctx=ctx();var person=ctx.state.persons.get(1);
            person.injury=injury;person.injurerId=2;
            double health=20*(1-injury/100.0);
            var initial=new NpcCombatProfile(health,20,"",0,0,"",0,null);
            long epoch=NpcCombatLedger.claim(ctx,1,initial);
            var before=StateCodec.toJson(ctx.state,data.realms()).getAsJsonArray("persons").deepCopy();
            var body=new NpcCombatProfile.Body("minecraft:overworld",person.regionId,2,70,3,0,0,0,0,0,true);
            var moved=new NpcCombatProfile(health,20,"{id:\"yuanxian:qingfeng_sword\",count:1}",400,1,"",0,body);
            assertTrue(NpcCombatLedger.checkpoint(ctx,1,epoch,moved));
            assertEquals(before,StateCodec.toJson(ctx.state,data.realms()).getAsJsonArray("persons"));
            var restored=StateCodec.fromBytes(StateCodec.toBytes(ctx.state,data.realms()),data.realms());
            assertEquals(2,restored.persons.get(1).injurerId);
            assertEquals(injury,restored.persons.get(1).injury);
        }
    }
    @Test void actualDamageStillUpdatesOrClearsTheInjuryAttribution() {
        var ctx=ctx();ctx.state.persons.get(1).injurerId=2;
        long epoch=NpcCombatLedger.claim(ctx,1,new NpcCombatProfile(20,20,"",0,0,"",0,null));
        assertTrue(NpcCombatLedger.checkpoint(ctx,1,epoch,new NpcCombatProfile(15,20,"",0,1,"",0,null)));
        assertEquals(-1,ctx.state.persons.get(1).injurerId);
        assertEquals(25,ctx.state.persons.get(1).injury);
        assertTrue(NpcCombatLedger.checkpoint(ctx,1,epoch,new NpcCombatProfile(14,20,"",0,2,"npc:3",100,null)));
        assertEquals(3,ctx.state.persons.get(1).injurerId);
        assertTrue(NpcCombatLedger.checkpoint(ctx,1,epoch,new NpcCombatProfile(14,20,"",0,3,PLAYER,101,null)));
        assertEquals(-1,ctx.state.persons.get(1).injurerId);
    }
    @Test void oneLeaseRejectsOldBodiesAndDoesNotRefreshLosses() {
        var ctx = ctx(); long first = NpcCombatLedger.claim(ctx, 1, profile(20, 0));
        assertTrue(first > 0); assertEquals(-1, NpcCombatLedger.claim(ctx, 1, profile(20, 0)));
        assertTrue(NpcCombatLedger.checkpoint(ctx, 1, first, profile(7, 1)));
        assertFalse(NpcCombatLedger.checkpoint(ctx, 1, first, profile(19, 1)));
        assertTrue(NpcCombatLedger.release(ctx, 1, first));
        long second = NpcCombatLedger.claim(ctx, 1, profile(20, 0)); assertTrue(second > first);
        assertFalse(NpcCombatLedger.checkpoint(ctx, 1, first, profile(20, 2)));
        assertFalse(NpcCombatLedger.release(ctx, 1, first));
        assertEquals(7, ctx.state.combat.profiles.get(1).health());
    }
    @Test void saveRestoresLossesEquipmentAttributionAndFallingButNoLease() {
        var ctx = ctx();
        var base = profile(7, 4);
        var airborne = new NpcCombatProfile(base.health(), base.maximumHealth(), base.weapon(), base.recoveryUntil(),
                base.revision(), base.lastAttacker(), base.lastDamageTick(), base.body(),
                java.util.Map.of("yuanxian:tactics/step", 560L), 200);
        NpcCombatLedger.claim(ctx, 1, airborne);
        byte[] bytes = StateCodec.toBytes(ctx.state, data.realms());
        var restored = StateCodec.fromBytes(bytes, data.realms());
        assertEquals(airborne, restored.combat.profiles.get(1));
        assertTrue(restored.combat.leases.isEmpty()); assertTrue(restored.combat.engaged.isEmpty());
        assertArrayEquals(bytes, StateCodec.toBytes(restored, data.realms()));
    }
    @Test void oldSaveIsRejectedAndCurrentZeroHealthIsNeverMissingData() {
        var ctx = ctx(); var root = StateCodec.toJson(ctx.state, data.realms());
        root.addProperty("version", 4); root.remove("combat");
        assertThrows(com.example.yuanxian.sim.SimFormatException.class, () -> StateCodec.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8), data.realms()));
        var fresh = ctx();
        assertTrue(NpcCombatLedger.claim(fresh, 1, profile(20, 0)) > 0);
        fresh.state.combat.profiles.put(2, profile(0, 1));
        assertEquals(-1, NpcCombatLedger.claim(fresh, 2, profile(20, 0)));
    }
    @Test void realDeathIsIdempotentAndPlayerGrievancesKeepStableIdentity() {
        var ctx = ctx(); ctx.state.persons.get(1).masterId = 2;
        long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        assertTrue(NpcCombatLedger.die(ctx, 1, lease, PLAYER, "Alice", "player", 40));
        assertFalse(NpcCombatLedger.die(ctx, 1, lease, PLAYER, "Alice", "player", 40));
        assertFalse(ctx.state.persons.containsKey(1)); assertFalse(ctx.state.combat.profiles.containsKey(1));
        assertEquals(PLAYER, ctx.state.tombstones.get(1).killerActor);
        assertEquals(lease, ctx.state.tombstones.get(1).combatEpoch);
        assertTrue(ctx.state.combat.grievances.get(2).containsKey(PLAYER));
        assertEquals(-1, NpcCombatLedger.claim(ctx, 1, profile(20, 0)));
        assertEquals(1, ctx.state.chronicle.stream().filter(e -> e.type().equals("slain")).count());
        var restored = StateCodec.fromBytes(StateCodec.toBytes(ctx.state, data.realms()), data.realms());
        assertEquals(PLAYER, restored.tombstones.get(1).killerActor);
    }
    @Test void nascentBodyShattersOnceAndReprojectionKeepsTheSamePerson() {
        var ctx = ctx();
        Person victim = ctx.state.persons.get(1);
        victim.realm = data.realms().indexOf("nascent_soul");
        victim.masterId = 2;
        long oldLease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        assertTrue(NpcCombatLedger.die(ctx, 1, oldLease, PLAYER, "Alice", "player", 40));
        assertSame(victim, ctx.state.persons.get(1));
        assertEquals(2, victim.masterId);
        assertTrue(victim.nascentShattered);
        assertTrue(ctx.state.tombstones.isEmpty());
        assertTrue(ctx.state.combat.grievances.isEmpty());
        assertEquals(7.0, ctx.state.combat.profiles.get(1).health(), .000001);
        assertNull(ctx.state.combat.profiles.get(1).body());
        assertFalse(NpcCombatLedger.die(ctx, 1, oldLease, PLAYER, "Alice", "player", 40));
        long newLease = NpcCombatLedger.claim(ctx, 1, profile(20, 0));
        assertTrue(newLease > oldLease);
        assertTrue(NpcCombatLedger.die(ctx, 1, newLease, PLAYER, "Alice", "player", 40));
        assertFalse(ctx.state.persons.containsKey(1));
        assertEquals(PLAYER, ctx.state.tombstones.get(1).killerActor);
    }

    @Test void lotusStatePersistsAndOnlyCompletedReformationRestoresProtection() {
        var ctx = ctx();
        Person victim = ctx.state.persons.get(1);
        victim.realm = data.realms().indexOf("spirit_transformation");
        victim.foundationQuality = 1;
        victim.goldenCoreQuality = 1;
        assertFalse(NpcNascent.startReformation(ctx, victim, "Alice"));
        assertTrue(NpcNascent.shatter(ctx, victim, Deaths.TRAP, -1).isPresent());
        long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 0));
        assertFalse(NpcNascent.give(ctx, 1, lease + 1, "Alice"));
        assertTrue(NpcNascent.give(ctx, 1, lease, "Alice"));
        assertFalse(NpcNascent.give(ctx, 1, lease, "Alice"));
        assertTrue(NpcNascent.shatter(ctx, victim, Deaths.TRAP, -1).isEmpty());
        var saved = StateCodec.fromBytes(StateCodec.toBytes(ctx.state, data.realms()), data.realms());
        var loaded = new SimContext(saved, data, graph, 6);
        Person restored = saved.persons.get(1);
        assertTrue(restored.nascentShattered);
        saved.day = restored.nascentReformsOn;
        loaded.newDay();
        saved.combat.engaged.add(1);
        NpcNascent.daily(loaded, restored);
        assertTrue(restored.nascentShattered);
        saved.combat.engaged.remove(1);
        NpcNascent.daily(loaded, restored);
        assertFalse(restored.nascentShattered);
        assertTrue(NpcNascent.shatter(loaded, restored, Deaths.BEAST, -1).isPresent());
    }

    @Test void oldAgeAllowsTimeToFindALotusAndExplorationChecksTheFixedDaySeed() {
        var ctx = ctx();
        Person person = ctx.state.persons.get(1);
        person.realm = data.realms().indexOf("nascent_soul");
        person.birthDay = -(long) ctx.lifespanYears(person) * ctx.dpy;
        Lifespan.daily(ctx, person);
        assertTrue(person.nascentShattered);
        assertTrue(ctx.alive(person));
        assertTrue(person.nascentGraceUntil > ctx.day());
        for (int day = 0; day < 10000; day++) {
            ctx.state.day = day;
            ctx.newDay();
            if (!ctx.rng(person.id, Purpose.NASCENT_LOTUS)
                    .chance(com.example.yuanxian.cultivation.nascent.NascentRules.get().npcLotusChance())) continue;
            person.status = "at_sect";
            NpcNascent.explore(ctx, person);
            assertEquals(Long.MAX_VALUE, person.nascentReformsOn);
            person.status = "travelling";
            NpcNascent.explore(ctx, person);
            assertTrue(person.nascentReformsOn > day && person.nascentReformsOn < Long.MAX_VALUE);
            return;
        }
        fail("Fixture did not reach a seeded lotus find");
    }

    @Test void npcKillUsesExistingConsequencesAndEnvironmentNeverInventsNpcKiller() {
        var ctx = ctx(); long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        assertTrue(NpcCombatLedger.die(ctx, 1, lease, "npc:2", "npc2", "mob", 40));
        assertEquals(1, ctx.state.persons.get(2).kills); assertEquals(2, ctx.state.tombstones.get(1).killerId);
        long another = NpcCombatLedger.claim(ctx, 3, profile(20, 0));
        assertTrue(NpcCombatLedger.die(ctx, 3, another, "environment:fall", "", "fall", 40));
        assertEquals(-1, ctx.state.tombstones.get(3).killerId);
    }
    @Test void allNearFieldPeopleAreExcludedAsBothInitiatorAndVictimOfColdConflicts() {
        var ctx = ctx(); Person a = ctx.state.persons.get(1), b = ctx.state.persons.get(2);
        a.aggression = 100; b.aggression = 100;
        NpcCombatLedger.claim(ctx, 1, profile(20, 0));
        assertTrue(People.lifeResident(ctx, a)); assertFalse(People.lifeResident(ctx, b));
        assertFalse(Revenge.dares(ctx, a, b)); assertFalse(Revenge.dares(ctx, b, a));
    }
    @Test void releasingCombatRequiresANewWorkplaceArrival() {
        var ctx = ctx(); LifeResident resident = new LifeResident(); resident.personId = 1;
        resident.phase = "working"; resident.targetId = "shop"; resident.progressTicks = 95; resident.requiredTicks = 100;
        ctx.state.life.residents.put(1, resident);
        long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        assertTrue(NpcCombatLedger.engage(ctx, 1, lease, true));
        assertEquals(95, resident.progressTicks);
        assertTrue(NpcCombatLedger.engage(ctx, 1, lease, false));
        assertEquals("waiting", resident.phase); assertEquals(0, resident.progressTicks);
        assertEquals("", resident.targetId);
    }
    @Test void savingDuringCombatCannotResumeAnOldJobOnLoad() {
        var ctx = ctx(); LifeResident resident = new LifeResident(); resident.personId = 1;
        resident.phase = "working"; resident.targetId = "shop"; resident.progressTicks = 95; resident.requiredTicks = 100;
        ctx.state.life.residents.put(1, resident);
        long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        NpcCombatLedger.engage(ctx, 1, lease, true);
        var saved = com.example.yuanxian.sim.combat.NpcCombatCodec.write(ctx.state.combat);
        var restored = com.example.yuanxian.sim.combat.NpcCombatCodec.read(saved, ctx.state);
        assertEquals("waiting", resident.phase); assertEquals(0, resident.progressTicks);
        assertTrue(restored.leases.isEmpty()); assertTrue(restored.engaged.isEmpty());
        assertEquals(profile(7, 1), restored.profiles.get(1));
    }

    @Test void killingASectMemberRecordsPlayerEnmityEvenWithoutPlayerMembership() {
        var ctx = ctx(); var sect = new com.example.yuanxian.sim.model.Sect();
        sect.id = 1; sect.name = "test"; sect.homeRegionId = ctx.state.persons.get(1).regionId;
        sect.masterId = 3; ctx.state.sects.put(1, sect); ctx.state.persons.get(1).sectId = 1;
        ctx.state.persons.get(3).sectId = 1; ctx.state.persons.get(3).rank = "sect_master";
        ctx.membershipChanged();
        long lease = NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        assertTrue(NpcCombatLedger.die(ctx, 1, lease, PLAYER, "Alice", "player", 40));
        assertTrue(ctx.state.playerMembers.isEmpty());
        assertTrue(ctx.state.combat.sectGrievances.get(1).containsKey(PLAYER));
        assertEquals(com.example.yuanxian.sim.Admission.STANDING_TOO_LOW,
                PlayerAffairs.admission(ctx, PLAYER.substring(7), 1,
                    new com.example.yuanxian.sim.PlayerQualification("qi_refining", 0, true, 5000)).reason());
        var restored = StateCodec.fromBytes(StateCodec.toBytes(ctx.state, data.realms()), data.realms());
        assertEquals(ctx.state.combat.sectGrievances, restored.combat.sectGrievances);
    }

    @Test void malformedOrDuplicateCombatSaveFailsInsteadOfSilentlyResetting() {
        var ctx = ctx(); NpcCombatLedger.claim(ctx, 1, profile(7, 1));
        var root = StateCodec.toJson(ctx.state, data.realms());
        var entries = root.getAsJsonObject("combat").getAsJsonArray("profiles"); entries.add(entries.get(0).deepCopy());
        assertThrows(RuntimeException.class, () -> StateCodec.fromBytes(root.toString().getBytes(StandardCharsets.UTF_8), data.realms()));
        assertThrows(IllegalArgumentException.class, () -> profile(Double.NaN, 0));
    }
}
