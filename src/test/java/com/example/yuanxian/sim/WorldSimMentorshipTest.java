package com.example.yuanxian.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.example.yuanxian.sim.combat.NpcCombatProfile;
import com.example.yuanxian.sim.commerce.AuctionPurchases;
import com.example.yuanxian.sim.data.SectProgressionRules;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.mentorship.MentorRules.Path;
import com.example.yuanxian.sim.mentorship.MentorSchools.Teacher;
import com.example.yuanxian.sim.mentorship.MentorState.Duty;
import com.example.yuanxian.sim.mentorship.MentorState.End;
import com.example.yuanxian.sim.mentorship.MentorState.Order;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WorldSimMentorshipTest {
    private static final int DPY = 24;
    private static WorldPlan plan;
    private static SimData data;
    private static byte[] opening;
    private static final String ALICE = "00000000-0000-0000-0000-00000000000a";
    private static final String BOB = "00000000-0000-0000-0000-00000000000b";
    private static final PlayerQualification PLAIN = new PlayerQualification("qi_refining", 1, true, 30);
    private static final BooleanSupplier NO_COMMIT = () -> fail("校验未通过时不能提交背包");

    private WorldSim sim;
    private SectView branch;
    private int elder;
    private Path path;

    @BeforeAll
    static void plannedSectFamily() throws Exception {
        // 简化命簿图只有独立宗门。荐书必须验证实际世界规划生成的分宗、总舵和主宗。
        try (var in = WorldPlanRules.class.getResourceAsStream(WorldPlanRules.RESOURCE)) {
            var rules = new WorldPlanRules(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            plan = new WorldPlan(0, rules);
            data = WorldSim.loadData(rules.capitals.lifeOpener(p -> WorldSimMentorshipTest.class.getResourceAsStream("/" + p)));
            opening = WorldSim.genesis(plan.seed(), plan.graph(), data, "small", DPY).toBytes();
        }
    }

    @BeforeEach
    void selectBranchElder() {
        sim = WorldSim.fromBytes(opening, plan.graph(), data);
        branch = sim.sects(false).stream().filter(s -> s.tierId().equals(SectProgressionRules.BRANCH))
                .filter(s -> s.parentSectId() >= 0).findFirst().orElseThrow();
        elder = sim.membersAt(branch.id()).stream()
                .filter(p -> p.rank().equals("elder") && p.status().equals("at_sect"))
                .findFirst().orElseThrow().id();
        path = teacher(elder).tracks().keySet().stream().map(MentorRules.get()::path)
                .filter(p -> p.kind().equals("art")).findFirst().orElseThrow();
    }

    private Teacher teacher(int id) {
        return sim.mentorship().teachers(branch.id()).stream().filter(t -> t.id() == id).findFirst().orElseThrow();
    }

    private void apprentice(String player) {
        String name = player.equals(ALICE) ? "Alice" : "Bob";
        sim.joinSect(player, name, branch.id(), PLAIN, true);
        sim.promotePlayer(player, name, "inner");
        sim.apprentice(player, name, elder, path.id());
    }

    private void reload() {
        sim = WorldSim.fromBytes(sim.toBytes(), plan.graph(), data);
    }

    private void editElder(Consumer<JsonObject> edit) {
        var json = JsonParser.parseString(new String(sim.toBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        for (var row : json.getAsJsonArray("persons")) {
            var person = row.getAsJsonObject();
            if (person.get("id").getAsInt() != elder) continue;
            edit.accept(person);
            sim = WorldSim.fromBytes(json.toString().getBytes(StandardCharsets.UTF_8),
                    plan.graph(), data);
            return;
        }
        fail("命簿里找不到长老 " + elder);
    }

    private Order offer(String player, Duty duty, boolean tuition) {
        return sim.mentorship().offers(player, tuition).stream().filter(o -> o.duty() == duty)
                .findFirst().orElseThrow();
    }

    @Test
    void onlyTheCurrentTeacherCanGrantVolumesTheyKnow() {
        var master = teacher(elder);
        var person = sim.person(elder).orElseThrow();
        int count = MentorRules.get().realms().indexOf(person.realmId()) + 1;
        assertEquals(count, master.taught(path.id()));
        assertTrue(sim.aptitudes(elder).get(path.skill()) >= MentorRules.get().teacherFloor().get(count - 1));
        String last = path.key(count - 1);
        assertTrue(sim.mentorship().studied(elder).contains("yuanxian:" + path.volumes().get(count - 1)));
        var otherPath = MentorRules.get().paths().stream().filter(p -> !master.tracks().containsKey(p.id()))
                .findFirst().orElseThrow();
        sim.joinSect(ALICE, "Alice", branch.id(), PLAIN, true);
        assertEquals("rank_too_low", assertThrows(IllegalArgumentException.class,
                () -> sim.apprentice(ALICE, "Alice", elder, path.id())).getMessage());
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), last, -1, true, NO_COMMIT));
        sim.promotePlayer(ALICE, "Alice", "inner");
        assertThrows(IllegalArgumentException.class, () -> sim.apprentice(ALICE, "Alice", elder, otherPath.id()));
        assertEquals(-1, sim.playerMember(ALICE).orElseThrow().masterId());
        sim.apprentice(ALICE, "Alice", elder, path.id());
        reload();
        assertEquals(master, teacher(elder));
        assertEquals(path.id(), sim.mentorship().view(ALICE).path());
        assertTrue(sim.mentorship().here(ALICE, elder));
        assertFalse(sim.mentorship().here(ALICE, branch.masterId()));
        var head = teacher(branch.masterId());
        var headPath = MentorRules.get().path(head.tracks().keySet().iterator().next());
        assertFalse(sim.mentorship().grant(ALICE, head.id(), headPath.id(), headPath.key(0), -1, true, NO_COMMIT));
        assertFalse(sim.mentorship().grant(BOB, elder, path.id(), last, -1, true, NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, elder, otherPath.id(), otherPath.key(0), -1, true, NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), path.key(count), -1, true, NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), last, -1, true, () -> false));
        assertFalse(sim.mentorship().view(ALICE).copies().containsKey(last));
        assertTrue(sim.mentorship().grant(ALICE, elder, path.id(), last, -1, true, () -> true));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), last, -1, true, NO_COMMIT));
    }

    @Test
    void demotionToOuterRevokesCurrentTeacherPrivileges() {
        apprentice(ALICE);
        sim.settleSectMonth(sim.mentorship().month() + 1);
        assertTrue(sim.mentorship().canClaimMonth(ALICE, elder));
        sim.promotePlayer(ALICE, "Alice", "outer");
        assertFalse(sim.mentorship().here(ALICE, elder));
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, sim.mentorship().month(), NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), path.key(0), -1, true, NO_COMMIT));
    }

    @ParameterizedTest
    @CsvSource({
            "river, hengjiang_jianjue, canglang_jianzhen",
            "mountain, huti_jianzhen, hushan_jianzhen"
    })
    void personalSwordVolumesBelongToTheirTeachersTrack(String track, String second, String third) {
        var teacher = sim.sects(false).stream().flatMap(s -> sim.mentorship().teachers(s.id()).stream())
                .filter(t -> t.taught(track) >= 3).findFirst().orElseThrow();
        int id = teacher.id();
        sim.joinSect(ALICE, "Alice", sim.person(id).orElseThrow().sectId(), PLAIN, true);
        sim.promotePlayer(ALICE, "Alice", "inner");
        sim.apprentice(ALICE, "Alice", id, track);
        assertEquals(track, sim.mentorship().view(ALICE).path());
        assertFalse(sim.mentorship().grant(ALICE, id, "", "art:" + second, -1, true, NO_COMMIT));
        assertTrue(sim.mentorship().grant(ALICE, id, track, "art:" + second, -1, true, () -> true));
        assertTrue(sim.mentorship().grant(ALICE, id, track, "art:" + third, -1, true, () -> true));
        reload();
        assertTrue(sim.validMentorCopy(ALICE, "art:" + second, 1));
        assertTrue(sim.validMentorCopy(ALICE, "art:" + third, 1));
    }

    @Test
    void theOpeningSectRosterHasATeacherForEveryConfiguredPath() {
        var offered = new java.util.HashSet<String>();
        for (var sect : sim.sects(false)) {
            var teachers = sim.mentorship().teachers(sect.id());
            assertFalse(teachers.isEmpty(), sect.name());
            for (var teacher : teachers) {
                assertFalse(teacher.tracks().isEmpty());
                teacher.tracks().forEach((track, count) -> {
                    var course = MentorRules.get().path(track);
                    assertTrue(count > 0 && count <= course.volumes().size(), track);
                    offered.add(track);
                });
            }
        }
        for (var course : MentorRules.get().paths()) assertTrue(offered.contains(course.id()), course.name());
    }

    @Test
    void breakthroughSupportFollowsTheDiscipleAcrossTeachers() {
        apprentice(ALICE);
        String realm = PLAIN.realmId();
        assertFalse(sim.mentorship().claimProtection(ALICE, elder, "spirit_transformation", NO_COMMIT));
        assertFalse(sim.mentorship().claimProtection(ALICE, elder, realm, () -> false));
        assertTrue(sim.mentorship().claimProtection(ALICE, elder, realm, () -> true));
        reload();
        assertTrue(sim.mentorship().depart(ALICE, elder, false, key -> false));
        sim.apprentice(ALICE, "Alice", branch.masterId());
        assertFalse(sim.mentorship().claimProtection(ALICE, branch.masterId(), realm, NO_COMMIT));
    }

    @Test
    void monthlyClaimStartsNextMonthAndDoesNotResetOnChangingTeachers() {
        sim.settleSectMonth(8);
        apprentice(ALICE);
        assertEquals(8, sim.mentorship().view(ALICE).since());
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, 8, NO_COMMIT));
        sim.settleSectMonth(9);
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, 8, NO_COMMIT));
        assertFalse(sim.mentorship().claimMonth(ALICE, branch.masterId(), 9, NO_COMMIT));
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, 9, () -> false));
        assertTrue(sim.mentorship().claimMonth(ALICE, elder, 9, () -> true));
        reload();
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, 9, NO_COMMIT));
        assertTrue(sim.mentorship().depart(ALICE, elder, false, key -> false));
        sim.apprentice(ALICE, "Alice", branch.masterId());
        assertEquals(9, sim.mentorship().view(ALICE).claimed());
        assertFalse(sim.mentorship().claimMonth(ALICE, branch.masterId(), 9, NO_COMMIT));
        sim.settleSectMonth(10);
        assertFalse(sim.mentorship().claimMonth(ALICE, elder, 10, NO_COMMIT));
        assertTrue(sim.mentorship().claimMonth(ALICE, branch.masterId(), 10, () -> true));
    }

    @Test
    void cancellingFromAnOldTrailPageCannotDropAReacceptedOrder() {
        apprentice(ALICE);
        var order = offer(ALICE, Duty.BOOK, true);
        assertTrue(sim.mentorship().take(ALICE, order, true));
        long first = sim.mentorship().view(ALICE).orderSerial();
        assertTrue(first > 0);
        reload();
        assertTrue(sim.mentorship().cancel(ALICE, first));
        assertFalse(sim.mentorship().cancel(ALICE, first));
        assertTrue(sim.mentorship().take(ALICE, order, true));
        assertFalse(sim.mentorship().cancel(ALICE, first));
        assertTrue(sim.mentorship().current(ALICE, order));
        assertFalse(sim.hasFreeLesson(ALICE));
    }

    @Test
    void twoDisciplesAcceptTheSameBookOnlyOnePaysAndEarnsTuition() {
        apprentice(ALICE);
        apprentice(BOB);
        var first = offer(ALICE, Duty.BOOK, true);
        var second = offer(BOB, Duty.BOOK, false);
        assertEquals(elder, first.target());
        assertEquals(first.target(), second.target());
        assertEquals(first.need(), second.need());
        assertTrue(first.tuition());
        assertTrue(sim.mentorship().take(ALICE, first, true));
        assertTrue(sim.mentorship().take(BOB, second, false));
        reload();
        assertEquals(first, sim.mentorship().view(ALICE).order());
        assertEquals(second, sim.mentorship().view(BOB).order());
        var attempts = new AtomicInteger();
        BooleanSupplier inventory = () -> attempts.incrementAndGet() == 2;
        assertFalse(sim.mentorship().complete(ALICE, first, inventory));
        assertFalse(sim.npcPurchasedManuals(elder).containsKey("yuanxian:" + first.need()));
        assertFalse(sim.hasFreeLesson(ALICE));
        assertTrue(sim.mentorship().current(ALICE, first));
        assertTrue(sim.mentorship().current(BOB, second));
        assertTrue(sim.mentorship().complete(ALICE, first, inventory));
        assertEquals(2, attempts.get());
        assertFalse(sim.mentorship().complete(ALICE, first, NO_COMMIT));
        assertFalse(sim.mentorship().complete(BOB, second, NO_COMMIT));
        assertNull(sim.mentorship().view(BOB).pending());
        assertFalse(sim.hasFreeLesson(BOB));
        reload();
        assertNull(sim.mentorship().view(BOB).order());
        assertNull(sim.mentorship().view(ALICE).pending());
        assertEquals(1, sim.mentorship().view(ALICE).free());
        assertFalse(sim.consumeFreeLesson(ALICE, branch.masterId()));
        assertFalse(sim.consumeFreeLesson(BOB, elder));
        assertTrue(sim.consumeFreeLesson(ALICE, elder));
        assertFalse(sim.consumeFreeLesson(ALICE, elder));
        assertFalse(sim.hasFreeLesson(ALICE));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aDeliveredOrPurchasedManualCanOnlyBeTaughtAfterDailyStudy(boolean purchased) {
        apprentice(ALICE);
        var order = offer(ALICE, Duty.BOOK, false);
        String item = "yuanxian:" + order.need();
        String key = "art:" + order.need();
        assertTrue(sim.mentorship().take(ALICE, order, false));
        if (purchased) {
            assertTrue(sim.deliverAuctionPurchase(new AuctionPurchases.Purchase(
                    "auction", elder, AuctionPurchases.Kind.MANUAL, item, 1)));
            assertFalse(sim.mentorship().complete(ALICE, order, NO_COMMIT));
        } else {
            assertTrue(sim.mentorship().complete(ALICE, order, () -> true));
        }
        reload();
        assertEquals(Boolean.FALSE, sim.npcPurchasedManuals(elder).get(item));
        assertFalse(teacher(elder).extras().contains(key));
        assertFalse(sim.mentorship().grant(ALICE, elder, "", key, -1, true, NO_COMMIT));
        // 闭关当日结束，避免随机出行影响研读后的当面传法。
        editElder(p -> {
            p.addProperty("status", "secluded");
            p.addProperty("status_until", sim.day());
        });
        sim.step(DPY);
        assertEquals(Boolean.TRUE, sim.npcPurchasedManuals(elder).get(item));
        assertTrue(teacher(elder).extras().contains(key));
        var news = sim.mentorship().notice(ALICE);
        assertTrue(news.returned());
        assertTrue(news.newBooks().contains(key));
        assertFalse(news.withdrawn(), "读档时已清退旧托付，日结不应重复提醒");
        assertTrue(sim.mentorship().grant(ALICE, elder, "", key, -1, true, () -> true));
        sim.step(DPY);
        assertFalse(sim.mentorship().notice(ALICE).newBooks().contains(key));
    }

    @Test
    void onlyTheOtherDiscipleIsNotifiedWhenSomeoneElseFillsARequest() {
        apprentice(ALICE);
        apprentice(BOB);
        var order = offer(ALICE, Duty.BOOK, true);
        assertTrue(sim.mentorship().take(ALICE, order, true));
        assertTrue(sim.mentorship().take(BOB, order, true));
        assertTrue(sim.mentorship().complete(ALICE, order, () -> true));
        sim.step(DPY);
        assertFalse(sim.mentorship().notice(ALICE).withdrawn());
        assertTrue(sim.mentorship().notice(BOB).withdrawn());
        sim.step(DPY);
        assertFalse(sim.mentorship().notice(BOB).withdrawn());
    }

    @Test
    void oneTreatmentPerInjuryEvenWhenTheWoundRemains() {
        apprentice(ALICE);
        apprentice(BOB);
        long epoch = sim.claimCombat(elder, new NpcCombatProfile(100, 100, "", 0, 0, "", 0, null));
        assertTrue(sim.checkpointCombat(elder, epoch, new NpcCombatProfile(30, 100, "", 0, 1, "", 1, null)));
        var order = offer(ALICE, Duty.HEAL, false);
        assertTrue(sim.mentorship().take(ALICE, order, false));
        assertTrue(sim.mentorship().take(BOB, order, false));
        assertFalse(sim.mentorship().complete(ALICE, order, () -> false));
        assertEquals(70, sim.person(elder).orElseThrow().injury());
        assertTrue(sim.mentorship().complete(ALICE, order, () -> true));
        assertFalse(sim.mentorship().complete(BOB, order, NO_COMMIT));
        assertTrue(sim.releaseCombat(elder, epoch));
        reload();
        int remaining = Math.max(0, 70 - MentorRules.get().healPoints());
        assertEquals(remaining, sim.person(elder).orElseThrow().injury());
        assertEquals(100 - remaining, sim.combatProfile(elder).orElseThrow().health(), 0.0001);
        assertTrue(sim.mentorship().offers(BOB, false).stream().noneMatch(o -> o.duty() == Duty.HEAL));
        assertEquals(order.thanks(), sim.mentorship().view(ALICE).pending());
        assertFalse(sim.mentorship().claimThanks(BOB, order.thanks(), NO_COMMIT));
        assertFalse(sim.mentorship().claimThanks(ALICE, order.thanks(), () -> false));
        assertTrue(sim.mentorship().claimThanks(ALICE, order.thanks(), () -> true));
        assertFalse(sim.mentorship().claimThanks(ALICE, order.thanks(), NO_COMMIT));
    }

    @Test
    void aNewHitBeforeDailySettlementCannotReactivateTheOtherDisciplesOldOrder() {
        apprentice(ALICE);
        apprentice(BOB);
        long epoch = sim.claimCombat(elder, new NpcCombatProfile(100, 100, "", 0, 0, "", 0, null));
        assertTrue(sim.checkpointCombat(elder, epoch, new NpcCombatProfile(60, 100, "", 0, 1, "", 1, null)));
        var old = offer(ALICE, Duty.HEAL, false);
        assertTrue(sim.mentorship().take(ALICE, old, false));
        assertTrue(sim.mentorship().take(BOB, old, false));
        assertTrue(sim.mentorship().complete(ALICE, old, () -> true));
        long revision = sim.combatProfile(elder).orElseThrow().revision();
        assertTrue(sim.checkpointCombat(elder, epoch,
                new NpcCombatProfile(40, 100, "", 0, revision + 1, "", 2, null)));
        assertFalse(sim.mentorship().complete(BOB, old, NO_COMMIT));
        var fresh = offer(BOB, Duty.HEAL, false);
        assertTrue(sim.mentorship().take(BOB, fresh, false));
        assertFalse(sim.mentorship().complete(BOB, old, NO_COMMIT));
        assertTrue(sim.mentorship().complete(BOB, fresh, () -> true));
        assertTrue(sim.releaseCombat(elder, epoch));
    }

    @Test
    void aReservedCopyIsNotUsableUntilCollectionSucceeds() {
        apprentice(ALICE);
        String key = path.key(0);
        assertTrue(sim.mentorship().grant(ALICE, elder, path.id(), key, -1, false, () -> true));
        reload();
        var reserved = sim.mentorship().view(ALICE).copies().get(key);
        assertFalse(reserved.held());
        assertFalse(sim.validMentorCopy(ALICE, key, reserved.serial()));
        assertFalse(sim.mentorship().replaceCopy(ALICE, key, reserved, () -> false));
        assertEquals(reserved, sim.mentorship().view(ALICE).copies().get(key));
        assertTrue(sim.mentorship().replaceCopy(ALICE, key, reserved, () -> true));
        assertTrue(sim.validMentorCopy(ALICE, key, reserved.serial() + 1));
    }

    @Test
    void replacementInvalidatesOnlyTheOldSerialAndSurvivesResignation() {
        apprentice(ALICE);
        apprentice(BOB);
        String key = path.key(0);
        assertTrue(sim.mentorship().grant(ALICE, elder, path.id(), key, -1, true, () -> true));
        var old = sim.mentorship().view(ALICE).copies().get(key);
        assertFalse(sim.mentorship().replaceCopy(BOB, key, old, NO_COMMIT));
        assertFalse(sim.mentorship().replaceCopy(ALICE, key, old, () -> false));
        assertTrue(sim.validMentorCopy(ALICE, key, old.serial()));
        assertTrue(sim.mentorship().replaceCopy(ALICE, key, old, () -> true));
        assertFalse(sim.mentorship().replaceCopy(ALICE, key, old, NO_COMMIT));
        assertTrue(sim.mentorship().depart(ALICE, elder, false, ignored -> false));
        reload();
        assertEquals(End.RESIGNED, sim.mentorship().view(ALICE).history().get(elder).end());
        assertFalse(sim.validMentorCopy(ALICE, key, old.serial()));
        assertFalse(sim.validMentorCopy(BOB, key, old.serial() + 1));
        assertTrue(sim.validMentorCopy(ALICE, key, old.serial() + 1));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), path.key(1), -1, true, NO_COMMIT));
    }

    @Test
    void graduationRefersToTheFirstUntaughtVolumeAndOnlyAdvancesOnDelivery() {
        apprentice(ALICE);
        int next = teacher(elder).taught(path.id());
        assertFalse(sim.mentorship().depart(ALICE, elder, true, key -> false));
        assertTrue(sim.mentorship().depart(ALICE, elder, true, path.key(next - 1)::equals));
        reload();
        var letter = sim.mentorship().view(ALICE).history().get(elder);
        assertEquals(End.GRADUATED, letter.end());
        assertEquals(next, letter.next());
        int successor = sim.mentorship().successor(letter);
        assertEquals(branch.parentSectId(), sim.person(successor).orElseThrow().sectId());
        assertFalse(sim.mentorship().grant(ALICE, successor, path.id(), path.key(next - 1), elder, true, NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, successor, path.id(), path.key(next), elder, true, () -> false));
        assertEquals(letter, sim.mentorship().view(ALICE).history().get(elder));
        assertTrue(sim.mentorship().grant(ALICE, successor, path.id(), path.key(next), elder, true, () -> true));
        assertEquals(next + 1, sim.mentorship().view(ALICE).history().get(elder).next());
        assertFalse(sim.mentorship().grant(ALICE, successor, path.id(), path.key(next), elder, true, NO_COMMIT));
    }

    @Test
    void deathClosesBothDisciplesOrdersAndLeavesAPersonalLegacy() {
        apprentice(ALICE);
        apprentice(BOB);
        assertTrue(sim.mentorship().grant(ALICE, elder, path.id(), path.key(0), -1, true, () -> true));
        var order = offer(ALICE, Duty.BOOK, false);
        assertTrue(sim.mentorship().take(ALICE, order, false));
        assertTrue(sim.mentorship().take(BOB, order, false));
        long epoch = sim.claimCombat(elder, new NpcCombatProfile(20, 20, "", 0, 0, "", 0, null));
        assertTrue(sim.combatDeath(elder, epoch, "environment:fall", "", "fall", 0));
        reload();
        assertFalse(sim.person(elder).orElseThrow().alive());
        assertFalse(sim.mentorship().active(ALICE, elder));
        assertFalse(sim.mentorship().complete(BOB, order, NO_COMMIT));
        assertNull(sim.mentorship().view(ALICE).order());
        assertNull(sim.mentorship().view(BOB).order());
        var history = sim.mentorship().view(ALICE).history().get(elder);
        assertEquals(End.DIED, history.end());
        assertEquals(1, history.next());
        assertEquals(0, sim.mentorship().view(BOB).history().get(elder).next());
        assertTrue(sim.mentorship().claimLegacy(ALICE, history, () -> true));
        assertFalse(sim.mentorship().claimLegacy(ALICE, history, NO_COMMIT));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void departureFromTheSectRevokesOrdersAndNewGrants(boolean teacherLeaves) {
        apprentice(ALICE);
        var order = offer(ALICE, Duty.BOOK, false);
        assertTrue(sim.mentorship().take(ALICE, order, false));
        if (teacherLeaves) {
            editElder(p -> {
                p.addProperty("sect", -1);
                p.addProperty("rank", "rogue");
            });
            assertFalse(sim.mentorship().complete(ALICE, order, NO_COMMIT));
            sim.step(DPY);
        } else {
            sim.leaveSect(ALICE, "Alice");
        }
        reload();
        assertEquals(-1, sim.playerMember(ALICE).orElseThrow().masterId());
        assertEquals(End.LEFT, sim.mentorship().view(ALICE).history().get(elder).end());
        assertNull(sim.mentorship().view(ALICE).order());
        assertFalse(sim.mentorship().complete(ALICE, order, NO_COMMIT));
        assertFalse(sim.mentorship().grant(ALICE, elder, path.id(), path.key(0), -1, true, NO_COMMIT));
    }

    @Test
    void codecRejectsTeachingPastTheEndOfThePath() {
        assertThrows(SimFormatException.class, () -> editElder(p ->
                p.getAsJsonObject("teachings").addProperty(path.id(), path.volumes().size() + 1)));
    }
}
