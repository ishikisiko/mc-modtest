package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.FinisherStep;
import com.example.yuanxian.cultivation.data.HeartMethod.Slot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class CombatSession {
    private CombatStyleDefinition style;
    private AttackMoveDefinition externalMove;
    private boolean paidArt;
    private HeartContact heartContact;
    private final Set<Integer> attemptedEntityIds = new HashSet<>();

    private int nextMoveIndex;
    private int currentMoveIndex = -1;
    private long actionStartTick;
    private double requestedSpeed=1,actionSpeed=1;
    private int resolvedFrame=-1;
    private long comboDeadline = Long.MIN_VALUE;
    private long revision;
    private boolean bufferedIntent;
    private boolean pausedForDodge;
    private boolean durabilityCharged;
    private boolean bookkeepingApplied;
    private ResourceLocation weaponId;
    private ResourceLocation worldId;
    private float facingYaw;
    private net.minecraft.world.entity.Entity swordTarget;
    private boolean airborne;
    private float attackPitch;
    private CombatStopReason lastStopReason = CombatStopReason.COMPLETED;
    private HandContinuation handContinuation;
    private BasicCombat.Tier basicTier = BasicCombat.Tier.BASIC;
    private FinisherStep finisherStep = FinisherStep.NONE;
    private FinisherStep bufferedStep = FinisherStep.NONE;
    private java.util.UUID npcBufferedTarget;

    void npcBufferedTarget(java.util.UUID target) { npcBufferedTarget = target; }
    java.util.UUID npcBufferedTarget() { return npcBufferedTarget; }
    FinisherStep bufferedStep() { return bufferedStep; }

    void discardNpcBuffer() {
        npcBufferedTarget = null;
        bufferedIntent = false;
        bufferedStep = FinisherStep.NONE;
    }

    void basicTier(BasicCombat.Tier tier) { basicTier = tier; }
    public BasicCombat.Tier basicTier() { return basicTier; }
    public FinisherStep finisherStep() { return isFinisher() ? finisherStep : FinisherStep.NONE; }

    private record HandContinuation(ResourceLocation book, ItemStack held, int slot, int next, long until) {}

    void continueHand(ResourceLocation book, ItemStack held, int slot, int next, long until) {
        handContinuation = new HandContinuation(book, held, slot, next, until);
    }

    boolean matchesHand(ItemStack held, int slot, long now) {
        return handContinuation != null && handContinuation.held() == held && handContinuation.slot() == slot
                && now <= handContinuation.until();
    }

    int handStep(ResourceLocation book, ItemStack held, int slot, long now) {
        return matchesHand(held,slot,now) && handContinuation.book().equals(book) ? handContinuation.next() : 1;
    }

    public CombatSession(CombatStyleDefinition style) {
        this.style = Objects.requireNonNull(style, "style");
    }

    /** 各段及投影沿用同一动作的触发记录，攻心法和灵修各自记录。 */
    public static final class HeartContact {
        private final ResourceLocation technique;
        private final EnumSet<Slot> used = EnumSet.noneOf(Slot.class);
        private boolean resolving;
        private final long spiritSpent;
        private boolean armorSetAccepted;
        private java.util.Map<Integer, Double> poiseByTarget;
        private boolean dragonStep;
        private boolean usedDodge;
        private boolean airSneak;
        private double handPoise;

        /** 掐诀不属于某门绝技的施放，单独带上这一段的削韧。 */
        public static HeartContact hand(double poise) {
            var contact = new HeartContact(null);
            contact.handPoise = poise;
            return contact;
        }
        public double handPoise() { return handPoise; }

        public HeartContact(ResourceLocation technique) { this(technique, 0); }
        public HeartContact(ResourceLocation technique, long spiritSpent) {
            this.technique = technique;
            this.spiritSpent = spiritSpent;
        }
        public long spiritSpent() { return spiritSpent; }
        public boolean markArmorSetAccepted() {
            if (armorSetAccepted) return false;
            armorSetAccepted = true;
            return true;
        }
        public ResourceLocation technique() { return technique; }
        public void brace() { dragonStep = true; }
        public boolean braced() { return dragonStep; }
        public boolean usedDodge() { return usedDodge; }
        void dodge() { usedDodge = true; }
        public boolean airSneak() { return airSneak; }
        void recordAirSneak(boolean held) { airSneak |= held; }

        /** 多段、投影和飞行物沿用同一份逐目标上限，游龙身只放大这次施放。 */
        public double claimPoise(int target, double points, double limit) {
            if (!(points > 0)) return 0;
            if (poiseByTarget == null) poiseByTarget = new java.util.HashMap<>();
            double spent = poiseByTarget.getOrDefault(target, 0.0);
            double allowed = Math.min(points, limit - spent);
            poiseByTarget.put(target, spent + allowed);
            return dragonStep ? allowed * 2 : allowed;
        }
        public boolean ready(Slot slot) { return !resolving && !used.contains(slot); }
        public void begin() { resolving = true; }
        public void end() { resolving = false; }
        public void use(Slot slot) { used.add(slot); }
    }

    public CombatStyleDefinition style() {
        return style;
    }

    /**
     * Switches to the held weapon's style between actions. A different style restarts the combo
     * at its first move; the revision keeps counting, so clients never see it go backwards.
     */
    public void useStyle(CombatStyleDefinition replacement) {
        Objects.requireNonNull(replacement, "replacement");
        if (replacement.equals(style)) {
            return;
        }
        if (hasActiveAction()) {
            throw new IllegalStateException("Cannot change the combat style during an action");
        }
        style = replacement;
        resetCombo(CombatStopReason.WEAPON_CHANGED);
    }

    public IntentResult acceptIntent(
            long serverTick,
            ResourceLocation currentWeaponId,
            ResourceLocation currentWorldId,
            float serverFacingYaw) {
        return acceptIntent(serverTick, currentWeaponId, currentWorldId, serverFacingYaw, FinisherStep.NONE);
    }

    IntentResult acceptIntent(long serverTick, ResourceLocation currentWeaponId, ResourceLocation currentWorldId,
                              float serverFacingYaw, FinisherStep step) {
        Objects.requireNonNull(currentWeaponId, "currentWeaponId");
        Objects.requireNonNull(currentWorldId, "currentWorldId");
        expireCombo(serverTick);
        if (hasActiveAction()) {
            if (externalMove != null) return IntentResult.rejected(IntentDecision.REJECTED_TIMING);
            int actionTick = actionTick(serverTick);
            // A click on the completion tick itself (handled before this tick's session update)
            // is held too, so it starts the next move instead of being dropped.
            if (!currentMove().acceptsBuffer(actionTick) && actionTick < currentMove().totalTicks()) {
                return IntentResult.rejected(IntentDecision.REJECTED_TIMING);
            }
            if (bufferedIntent) {
                return IntentResult.rejected(IntentDecision.REJECTED_BUFFER_FULL);
            }
            bufferedIntent = true;
            bufferedStep = step;
            return new IntentResult(IntentDecision.BUFFERED, Optional.empty());
        }
        finisherStep = step;
        return new IntentResult(
                IntentDecision.STARTED,
                Optional.of(start(nextMoveIndex, serverTick, currentWeaponId, currentWorldId, serverFacingYaw)));
    }

    public TickResult tick(long serverTick) {
        return tick(serverTick, Float.NaN);
    }

    /**
     * Advances the action by server time. A buffered intent starts the next move as soon as the
     * current move reaches its {@code chainTick} (cancelling the rest of its recovery); without a
     * buffered intent the move plays to {@code totalTicks}. A chained move faces
     * {@code currentFacingYaw} when it is finite, otherwise the previous move's facing.
     */
    public TickResult tick(long serverTick, float currentFacingYaw) {
        expireCombo(serverTick);
        if (!hasActiveAction()) {
            return TickResult.none();
        }
        int actionTick = actionTick(serverTick);
        AttackMoveDefinition move = currentMove();
        boolean chain = bufferedIntent && move.chainsAt(actionTick);
        if (!chain && actionTick < move.totalTicks()) {
            return TickResult.none();
        }

        StopEvent stop = stopEvent(CombatStopReason.COMPLETED);
        boolean external = externalMove != null;
        int completedIndex = currentMoveIndex;
        FinisherStep nextStep = bufferedStep;
        clearAction();
        nextMoveIndex = external ? 0 : completedIndex + 1;
        if (nextMoveIndex >= style.moves().size()) {
            nextMoveIndex = 0;
        }

        if (chain) {
            finisherStep = nextStep;
            StartEvent start = start(
                    nextMoveIndex,
                    serverTick,
                    stop.weaponId(),
                    stop.worldId(),
                    Float.isFinite(currentFacingYaw) ? currentFacingYaw : stop.facingYaw());
            return new TickResult(Optional.of(stop), Optional.of(start));
        }

        comboDeadline = external || completedIndex == style.moves().size() - 1
                ? Long.MIN_VALUE
                : saturatedAdd(serverTick, style.comboTimeoutTicks());
        return new TickResult(Optional.of(stop), Optional.empty());
    }

    public Optional<StopEvent> interrupt(CombatStopReason reason) {
        Objects.requireNonNull(reason, "reason");
        if (!hasActiveAction()) {
            resetCombo(reason);
            return Optional.empty();
        }
        StopEvent stop = stopEvent(reason);
        clearAction();
        resetCombo(reason);
        return Optional.of(stop);
    }

    /** 收招换位保留下一式；缓冲的按键不能在闪身期间自行出剑。 */
    StopEvent dodgeRecovery(long tick) {
        var stop = stopEvent(CombatStopReason.RECOVERY_DODGE);
        nextMoveIndex = isExternal() ? 0 : (currentMoveIndex + 1) % style.moves().size();
        comboDeadline = isExternal() ? Long.MIN_VALUE : saturatedAdd(tick, style.comboTimeoutTicks());
        clearAction();
        return stop;
    }

    public void resetCombo(CombatStopReason reason) {
        handContinuation = null;
        pausedForDodge = false;
        nextMoveIndex = 0;
        comboDeadline = Long.MIN_VALUE;
        lastStopReason = Objects.requireNonNull(reason, "reason");
        finisherStep = bufferedStep = FinisherStep.NONE;
        bufferedIntent = false;
        attemptedEntityIds.clear();
    }

    public boolean markAttempted(int entityId) {
        return attemptedEntityIds.add(entityId);
    }

    public boolean wasAttempted(int entityId) {
        return attemptedEntityIds.contains(entityId);
    }

    public int attemptedTargetCount() {
        return attemptedEntityIds.size();
    }

    public int remainingTargetCapacity(int maximumTargets) {
        if (maximumTargets < 0) {
            throw new IllegalArgumentException("Maximum targets must be non-negative");
        }
        return Math.max(0, maximumTargets - attemptedEntityIds.size());
    }

    public boolean markDurabilityCharged() {
        if (durabilityCharged) {
            return false;
        }
        durabilityCharged = true;
        return true;
    }

    public boolean markBookkeepingApplied() {
        if (bookkeepingApplied) {
            return false;
        }
        bookkeepingApplied = true;
        return true;
    }

    public boolean hasActiveAction() {
        return currentMoveIndex >= 0;
    }

    public AttackMoveDefinition currentMove() {
        if (!hasActiveAction()) {
            throw new IllegalStateException("No active combat action");
        }
        return externalMove != null ? externalMove : style.move(currentMoveIndex);
    }

    public int actionTick(long serverTick) {
        if (!hasActiveAction()) {
            return -1;
        }
        double elapsed=Math.max(0L,serverTick-actionStartTick)*actionSpeed;
        return elapsed>Integer.MAX_VALUE?Integer.MAX_VALUE:(int)Math.floor(elapsed);
    }

    /** Freeze advances wall time but not the move, buffer window or future hit samples. */
    public void pauseOneTick() {
        if (hasActiveAction()) actionStartTick = saturatedAdd(actionStartTick, 1);
        if (comboDeadline != Long.MIN_VALUE) comboDeadline = saturatedAdd(comboDeadline, 1);
        var hand = handContinuation;
        if (hand != null) continueHand(hand.book(), hand.held(), hand.slot(), hand.next(), saturatedAdd(hand.until(), 1));
    }

    int resolvedFrame() { return resolvedFrame; }

    void pauseForDodge() { pausedForDodge = true; }
    boolean pausedForDodge() { return pausedForDodge; }
    void resumeAfterDodge() { pausedForDodge = false; }

    public void requestSpeed(double speed){if(!Double.isFinite(speed)||speed<0.5||speed>2)throw new IllegalArgumentException("Invalid attack speed");requestedSpeed=speed;}
    /** Resolve each crossed move frame once, including brief active windows at faster playback. */
    public void advanceFrames(long serverTick,java.util.function.IntConsumer resolve){
        if(!hasActiveAction())return;
        int last=Math.min(currentMove().totalTicks(),actionTick(serverTick));
        long current=revision;
        while(hasActiveAction()&&revision==current&&resolvedFrame<last)resolve.accept(++resolvedFrame);
    }
    public double actionSpeed(){return actionSpeed;}
    public long actionStartTick() { return actionStartTick; }

    public long actionEndTick() {
        return hasActiveAction()
                ? saturatedAdd(actionStartTick, (long)Math.ceil(currentMove().totalTicks()/actionSpeed))
                : Long.MIN_VALUE;
    }

    public long revision() {
        return revision;
    }

    public int nextMoveIndex() {
        return nextMoveIndex;
    }

    public long comboDeadline() {
        return comboDeadline;
    }

    public boolean bufferedIntent() {
        return bufferedIntent;
    }

    public ResourceLocation weaponId() {
        return weaponId;
    }

    public ResourceLocation worldId() {
        return worldId;
    }

    public float attackPitch() { return attackPitch; }
    public net.minecraft.world.entity.Entity swordTarget() { return swordTarget; }
    public boolean airborne() { return airborne; }
    void basicAim(boolean air, net.minecraft.world.entity.Entity target) {
        airborne = air;
        swordTarget = target;
    }
    void attackPitch(float pitch) { attackPitch = pitch; }

    void facingYaw(float yaw) { facingYaw = yaw; }

    public int currentMoveIndex() { return currentMoveIndex; }

    public float facingYaw() {
        return facingYaw;
    }

    public CombatStopReason lastStopReason() {
        return lastStopReason;
    }

    /** A single external skill action shares revision, hit bookkeeping and interruption; never chains. */
    public StartEvent startExternal(AttackMoveDefinition move, long tick, ResourceLocation weapon,
                                    ResourceLocation world, float yaw) {
        return startExternal(move, tick, weapon, world, yaw, false);
    }

    public StartEvent startExternal(AttackMoveDefinition move, long tick, ResourceLocation weapon,
                                    ResourceLocation world, float yaw, boolean paidArt) {
        return startExternal(move, tick, weapon, world, yaw, paidArt, null);
    }

    public StartEvent startExternal(AttackMoveDefinition move, long tick, ResourceLocation weapon,
                                    ResourceLocation world, float yaw, boolean paidArt, HeartContact heartContact) {
        if (hasActiveAction()) throw new IllegalStateException("Action already owned");
        externalMove = Objects.requireNonNull(move);
        this.paidArt = paidArt;
        this.heartContact = heartContact;
        resetCombo(CombatStopReason.COMPLETED);
        return start(0, tick, weapon, world, yaw);
    }

    public long nextRevision() { return revision == Long.MAX_VALUE ? 1 : revision + 1; }

    /** 出剑时分出命中记录。人物收招和后续连招都不能重置这一次的目标、耐久和心法触发记录。 */
    CombatSession waveLedger() {
        if (!isExternal()) throw new IllegalStateException("剑气只能从已经释放的招式发出");
        var hits = new CombatSession(style);
        hits.startExternal(currentMove(), actionStartTick, weaponId, worldId, facingYaw, paidArt, heartContact);
        hits.revision = revision;
        return hits;
    }

    /** Consume a cancelled charge's advertised revision so it cannot be reused by a later action. */
    public void discardPendingAction() {
        if (hasActiveAction()) throw new IllegalStateException("Cannot discard a running action");
        revision = nextRevision();
        resetCombo(CombatStopReason.CHARGE_CANCELLED);
    }

    public boolean isExternal() { return externalMove != null; }
    public boolean paidArt() { return isExternal() && paidArt; }
    public HeartContact heartContact() { return heartContact; }

    public boolean isFinisher() { return hasActiveAction() && !isExternal() && currentMoveIndex == style.moves().size() - 1; }

    private StartEvent start(
            int moveIndex,
            long serverTick,
            ResourceLocation currentWeaponId,
            ResourceLocation currentWorldId,
            float serverFacingYaw) {
        handContinuation = null;
        pausedForDodge = false;
        currentMoveIndex = moveIndex;
        actionStartTick = serverTick;
        actionSpeed=externalMove==null?requestedSpeed:1;resolvedFrame=-1;
        comboDeadline = Long.MIN_VALUE;
        bufferedIntent = false;
        bufferedStep = FinisherStep.NONE;
        attemptedEntityIds.clear();
        durabilityCharged = false;
        bookkeepingApplied = false;
        if (!isExternal()) heartContact = new HeartContact(null);
        weaponId = currentWeaponId;
        worldId = currentWorldId;
        facingYaw = serverFacingYaw;
        swordTarget = null;
        airborne = false;
        attackPitch = 0;
        revision = revision == Long.MAX_VALUE ? 1L : revision + 1L;
        lastStopReason = CombatStopReason.COMPLETED;
        return new StartEvent(currentMove(),actionStartTick,revision,weaponId,worldId,facingYaw,(float)actionSpeed);
    }

    private StopEvent stopEvent(CombatStopReason reason) {
        lastStopReason = reason;
        return new StopEvent(
                currentMove(), revision, reason, actionEndTick(), weaponId, worldId, facingYaw);
    }

    private void clearAction() {
        currentMoveIndex = -1;
        swordTarget = null;
        airborne = false;
        npcBufferedTarget = null;
        externalMove = null;
        paidArt = false;
        heartContact = null;
        bufferedIntent = false;
        bufferedStep = FinisherStep.NONE;
        attemptedEntityIds.clear();
        durabilityCharged = false;
        bookkeepingApplied = false;
    }

    private void expireCombo(long serverTick) {
        if (!hasActiveAction() && comboDeadline != Long.MIN_VALUE && serverTick > comboDeadline) {
            nextMoveIndex = 0;
            comboDeadline = Long.MIN_VALUE;
        }
    }

    private static long saturatedAdd(long value, long increment) {
        if (increment > 0 && value > Long.MAX_VALUE - increment) {
            return Long.MAX_VALUE;
        }
        return value + increment;
    }

    public enum IntentDecision {
        STARTED,
        BUFFERED,
        REJECTED_TIMING,
        REJECTED_BUFFER_FULL
    }

    public record IntentResult(IntentDecision decision, Optional<StartEvent> start) {
        public IntentResult {
            Objects.requireNonNull(decision, "decision");
            start = Objects.requireNonNull(start, "start");
        }

        private static IntentResult rejected(IntentDecision decision) {
            return new IntentResult(decision, Optional.empty());
        }
    }

    public record StartEvent(
            AttackMoveDefinition move,
            long startTick,
            long revision,
            ResourceLocation weaponId,
            ResourceLocation worldId,
            float facingYaw,
            float speed) {
    }

    public record StopEvent(
            AttackMoveDefinition move,
            long revision,
            CombatStopReason reason,
            long originalEndTick,
            ResourceLocation weaponId,
            ResourceLocation worldId,
            float facingYaw) {
    }

    public record TickResult(Optional<StopEvent> stop, Optional<StartEvent> start) {
        public TickResult {
            stop = Objects.requireNonNull(stop, "stop");
            start = Objects.requireNonNull(start, "start");
        }

        private static TickResult none() {
            return new TickResult(Optional.empty(), Optional.empty());
        }
    }
}
