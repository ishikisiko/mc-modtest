package com.example.yuanxian.combat.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.yuanxian.combat.definition.CombatTestData;
import com.example.yuanxian.combat.definition.FinisherStep;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CombatSessionTest {
    private static final ResourceLocation WEAPON = CombatTestData.QINGFENG_SWORD;
    private static final ResourceLocation WORLD = ResourceLocation.withDefaultNamespace("overworld");

    private CombatSession session;

    @BeforeEach
    void setUp() {
        session = new CombatSession(CombatTestData.basicSword());
    }

    @Test
    void fasterActionsResolveEveryFrameOnceAndKeepTheirSpeedFrozenDuringTheMove() {
        session.requestSpeed(1.3);
        var start=session.acceptIntent(100,WEAPON,WORLD,0).start().orElseThrow();
        assertEquals(1.3,start.speed(),.00001);
        session.requestSpeed(.8);
        assertEquals(1.3,session.actionSpeed(),.00001);
        var frames=new java.util.ArrayList<Integer>();
        for(long tick=100;tick<=session.actionEndTick();tick++){
            session.advanceFrames(tick,frames::add);
            session.advanceFrames(tick,frames::add);
        }
        assertEquals(java.util.stream.IntStream.rangeClosed(0,start.move().totalTicks()).boxed().toList(),frames);
        assertTrue(frames.contains(start.move().activeStartTick()));
        assertTrue(session.tick(session.actionEndTick()).stop().isPresent());
    }

    @Test
    void hitStopDoesNotReplayResolvedFramesAtEitherPlaybackSpeed() {
        for(double speed:new double[]{.8,1.3}){
            var action=new CombatSession(CombatTestData.basicSword());action.requestSpeed(speed);
            action.acceptIntent(100,WEAPON,WORLD,0);
            var frames=new java.util.ArrayList<Integer>();action.advanceFrames(105,frames::add);int size=frames.size();
            for(int i=1;i<=4;i++){action.pauseOneTick();action.advanceFrames(105+i,frames::add);}
            assertEquals(size,frames.size());action.advanceFrames(110,frames::add);
            assertEquals(frames.size(),new java.util.HashSet<>(frames).size());
        }
    }
    @Test
    void anInterruptDuringFrameResolutionCannotResolveAnyLaterContacts() {
        session.requestSpeed(1.3);session.acceptIntent(100,WEAPON,WORLD,0);
        var frames=new java.util.ArrayList<Integer>();
        session.advanceFrames(110,frame->{frames.add(frame);if(frame==3)session.interrupt(CombatStopReason.DISALLOWED);});
        assertEquals(java.util.List.of(0,1,2,3),frames);assertFalse(session.hasActiveAction());
    }

    @Test
    void hitStopPreservesActionPhaseAndBufferedInputThenInterruptClearsIt() {
        var move = session.acceptIntent(100, WEAPON, WORLD, 20).start().orElseThrow().move();
        long frozenAt = 100 + move.bufferStartTick();
        session.acceptIntent(frozenAt, WEAPON, WORLD, 20);
        int phase = session.actionTick(frozenAt);
        for (int i = 1; i <= 4; i++) {
            session.pauseOneTick();
            assertEquals(phase, session.actionTick(frozenAt + i));
            assertTrue(session.bufferedIntent());
        }
        assertTrue(session.tick(100 + move.chainTick() + 4).start().isPresent());
        session.interrupt(CombatStopReason.DISALLOWED);
        assertFalse(session.hasActiveAction()); assertFalse(session.bufferedIntent());
        assertTrue(session.tick(1000).start().isEmpty());
    }

    @Test
    void fiveBufferedInputsAdvanceExactlyOneMoveAtATimeAndReset() {
        long tick = 100;
        CombatSession.StartEvent current = session.acceptIntent(tick, WEAPON, WORLD, 20.0F)
                .start().orElseThrow();
        for (int index = 0; index < 5; index++) {
            assertEquals(index, CombatTestData.basicSword().indexOf(current.move().id()));

            int bufferTick = current.move().bufferStartTick();
            assertEquals(
                    CombatSession.IntentDecision.BUFFERED,
                    session.acceptIntent(tick + bufferTick, WEAPON, WORLD, 20.0F).decision());
            CombatSession.TickResult transition = session.tick(
                    tick + current.move().chainTick());
            assertTrue(transition.stop().isPresent());
            assertEquals(CombatStopReason.COMPLETED, transition.stop().orElseThrow().reason());
            if (index < 4) {
                current = transition.start().orElseThrow();
                assertEquals(tick + CombatTestData.basicSword().move(index).chainTick(), current.startTick());
                tick = current.startTick();
            } else {
                assertTrue(transition.start().isPresent());
                assertEquals(
                        CombatTestData.basicSword().move(0).id(),
                        transition.start().orElseThrow().move().id());
            }
        }
    }

    @Test
    void bufferedDirectionBelongsToTheNextMoveAndOnlyTheFinisherUsesIt() {
        long tick = 0;
        var current = session.acceptIntent(tick, WEAPON, WORLD, 0, FinisherStep.FORWARD).start().orElseThrow();
        assertEquals(FinisherStep.NONE, session.finisherStep());
        for (int i = 0; i < 4; i++) {
            assertEquals(CombatSession.IntentDecision.BUFFERED, session.acceptIntent(
                    tick + current.move().bufferStartTick(), WEAPON, WORLD, 0, FinisherStep.RETREAT).decision());
            tick += current.move().chainTick();
            current = session.tick(tick).start().orElseThrow();
        }
        assertEquals(FinisherStep.RETREAT, session.finisherStep());
        session.interrupt(CombatStopReason.DISALLOWED);
        assertEquals(FinisherStep.NONE, session.finisherStep());
    }

    @Test
    void bufferedIntentStartsTheNextMoveAtTheChainTickNotBefore() {
        CombatSession.StartEvent first = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        int chainTick = first.move().chainTick();
        assertTrue(chainTick < first.move().totalTicks());
        assertEquals(
                CombatSession.IntentDecision.BUFFERED,
                session.acceptIntent(first.move().activeEndTick(), WEAPON, WORLD, 0.0F).decision());

        CombatSession.TickResult early = session.tick(chainTick - 1L, 45.0F);
        assertTrue(early.stop().isEmpty());
        assertTrue(early.start().isEmpty());

        CombatSession.TickResult chained = session.tick(chainTick, 45.0F);
        assertEquals(first.revision(), chained.stop().orElseThrow().revision());
        CombatSession.StartEvent second = chained.start().orElseThrow();
        assertEquals(CombatTestData.basicSword().move(1).id(), second.move().id());
        assertEquals(chainTick, second.startTick());
        assertEquals(45.0F, second.facingYaw());
        assertEquals(0, session.actionTick(chainTick));
    }

    @Test
    void withoutABufferedIntentTheMovePlaysToItsTotal() {
        CombatSession.StartEvent first = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        assertTrue(session.tick(first.move().chainTick()).stop().isEmpty());
        assertTrue(session.hasActiveAction());

        CombatSession.TickResult done = session.tick(first.move().totalTicks());
        assertTrue(done.stop().isPresent());
        assertTrue(done.start().isEmpty());
        assertEquals(1, session.nextMoveIndex());
    }

    @Test
    void clickDuringTheStrikeIsHeldAndClickAfterTheChainTickStartsAtOnce() {
        CombatSession.StartEvent first = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        int late = first.move().chainTick() + 1;
        assertTrue(session.tick(late).stop().isEmpty());
        assertEquals(
                CombatSession.IntentDecision.BUFFERED,
                session.acceptIntent(late + 1L, WEAPON, WORLD, 0.0F).decision());
        CombatSession.TickResult chained = session.tick(late + 1L);
        assertEquals(late + 1L, chained.start().orElseThrow().startTick());
    }

    @Test
    void clickOnTheCompletionTickIsHeldInsteadOfDropped() {
        CombatSession.StartEvent first = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        long total = first.move().totalTicks();
        assertEquals(
                CombatSession.IntentDecision.BUFFERED,
                session.acceptIntent(total, WEAPON, WORLD, 0.0F).decision());
        assertEquals(
                CombatTestData.basicSword().move(1).id(),
                session.tick(total).start().orElseThrow().move().id());
    }

    @Test
    void earlyAndSecondBufferedInputsCannotSkipMoves() {
        CombatSession.StartEvent start = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();

        assertEquals(
                CombatSession.IntentDecision.REJECTED_TIMING,
                session.acceptIntent(start.move().bufferStartTick() - 1L, WEAPON, WORLD, 0.0F).decision());
        assertEquals(
                CombatSession.IntentDecision.BUFFERED,
                session.acceptIntent(start.move().bufferStartTick(), WEAPON, WORLD, 0.0F).decision());
        assertEquals(
                CombatSession.IntentDecision.REJECTED_BUFFER_FULL,
                session.acceptIntent(start.move().bufferStartTick() + 1L, WEAPON, WORLD, 0.0F).decision());
        CombatSession.TickResult chained = session.tick(start.move().chainTick());
        assertEquals(
                CombatTestData.basicSword().move(1).id(),
                chained.start().orElseThrow().move().id());
    }

    @Test
    void earlyClickDuringTheHitIsBufferedForEveryMove() {
        for (int index = 0; index < CombatTestData.basicSword().moves().size(); index++) {
            var move = CombatTestData.basicSword().move(index);
            assertTrue(move.acceptsBuffer(move.activeStartTick()), move.id().toString());
            assertTrue(move.acceptsBuffer(move.activeEndTick()), move.id().toString());
            assertTrue(!move.acceptsBuffer(move.activeStartTick() - 1), move.id().toString());
        }
    }

    @Test
    void missesStillContinueAndTimeoutResets() {
        CombatSession.StartEvent first = session.acceptIntent(0, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        session.tick(first.move().totalTicks());
        assertEquals(1, session.nextMoveIndex());

        long expired = first.move().totalTicks() + CombatTestData.basicSword().comboTimeoutTicks() + 1L;
        CombatSession.StartEvent reset = session.acceptIntent(expired, WEAPON, WORLD, 0.0F)
                .start().orElseThrow();
        assertEquals(CombatTestData.basicSword().move(0).id(), reset.move().id());
    }

    @Test
    void interruptionsClearTransientStateAndRetainOriginalEndForRecovery() {
        CombatSession.StartEvent start = session.acceptIntent(50, WEAPON, WORLD, 30.0F)
                .start().orElseThrow();
        assertTrue(session.markAttempted(42));
        assertFalse(session.markAttempted(42));

        CombatSession.StopEvent stop = session.interrupt(CombatStopReason.WEAPON_CHANGED)
                .orElseThrow();

        assertEquals(50 + start.move().totalTicks(), stop.originalEndTick());
        assertFalse(session.hasActiveAction());
        assertFalse(session.wasAttempted(42));
        assertEquals(0, session.nextMoveIndex());
    }

    @Test
    void durabilityAndBookkeepingCanBeClaimedOnlyOncePerAction() {
        session.acceptIntent(0, WEAPON, WORLD, 0.0F);

        assertTrue(session.markDurabilityCharged());
        assertFalse(session.markDurabilityCharged());
        assertTrue(session.markBookkeepingApplied());
        assertFalse(session.markBookkeepingApplied());
    }

    @Test
    void targetCapacityRemainsBoundedAcrossActiveTicks() {
        session.acceptIntent(10, WEAPON, WORLD, 0.0F);

        assertEquals(3, session.remainingTargetCapacity(3));
        assertTrue(session.markAttempted(30));
        assertTrue(session.markAttempted(10));
        assertEquals(2, session.attemptedTargetCount());
        assertEquals(1, session.remainingTargetCapacity(3));
        assertTrue(session.markAttempted(20));
        assertEquals(0, session.remainingTargetCapacity(3));
        assertFalse(session.markAttempted(20));
        assertEquals(0, session.remainingTargetCapacity(3));
    }
}
