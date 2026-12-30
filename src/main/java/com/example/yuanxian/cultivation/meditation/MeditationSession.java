package com.example.yuanxian.cultivation.meditation;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.AdvancementKind;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Objects;
import java.util.Optional;

final class MeditationSession {
    private MeditationState state;
    private MeditationMode mode;
    private final AdvancementContext advancement;
    private final StudyTarget study;
    private final ResourceLocation practice;
    private int practiceTicks;
    long refinementRevision = -1;
    int refinementDuration;

    boolean refining() { return refinementRevision >= 0; }
    private StudyProgress studyProgress;
    private ResourceLocation sourceRealm;
    private ResourceLocation sourceStage;
    private final double anchorX;
    private final double anchorY;
    private final double anchorZ;
    private final ResourceKey<Level> dimension;
    private int preparationTicks;
    private long activeMeditationTicks;
    private int advancementTicks;
    int foundationQuality;
    boolean foundationSuccess;
    StageDose stageDose;

    record StageDose(ResourceLocation item, int quality) {}
    private BasicBreathingSettlement.Remainders settlementRemainders =
            BasicBreathingSettlement.Remainders.ZERO;
    private long lastDuplicateFeedbackTick = Long.MIN_VALUE;

    MeditationSession(
            MeditationMode mode,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        this(mode, null, null, anchorX, anchorY, anchorZ, dimension);
    }

    MeditationSession(
            MeditationMode mode,
            ResourceLocation sourceRealm,
            ResourceLocation sourceStage,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        this.mode = Objects.requireNonNull(mode, "mode");
        if (mode == MeditationMode.STUDY || mode == MeditationMode.PRACTICE) {
            throw new IllegalArgumentException("Study sessions start through MeditationSession.study");
        }
        this.advancement = null;
        this.study = null;
        this.practice = null;
        this.sourceRealm = sourceRealm;
        this.sourceStage = sourceStage;
        this.state = MeditationState.preparing(mode);
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.dimension = Objects.requireNonNull(dimension, "dimension");
    }

    private MeditationSession(
            AdvancementContext advancement,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        this.mode = null;
        this.advancement = Objects.requireNonNull(advancement, "advancement");
        this.study = null;
        this.practice = null;
        this.sourceRealm = advancement.sourceRealm();
        this.sourceStage = advancement.sourceStage();
        this.state = advancement.definition().kind() == AdvancementKind.ORDINARY
                ? MeditationState.ADVANCING_ORDINARY
                : MeditationState.ADVANCING_BOTTLENECK;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.dimension = Objects.requireNonNull(dimension, "dimension");
    }

    private MeditationSession(
            StudyTarget study,
            StudyProgress progress,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        this.mode = MeditationMode.STUDY;
        this.advancement = null;
        this.study = Objects.requireNonNull(study, "study");
        this.practice = null;
        this.studyProgress = requireMatchingProgress(study, progress);
        this.sourceRealm = null;
        this.sourceStage = null;
        this.state = MeditationState.preparing(MeditationMode.STUDY);
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.dimension = Objects.requireNonNull(dimension, "dimension");
    }

    private MeditationSession(ResourceLocation practice, double x, double y, double z, ResourceKey<Level> dimension) {
        this.mode = MeditationMode.PRACTICE;
        this.advancement = null; this.study = null; this.practice = Objects.requireNonNull(practice);
        this.sourceRealm = null; this.sourceStage = null;
        this.state = MeditationState.preparing(mode);
        this.anchorX = x; this.anchorY = y; this.anchorZ = z; this.dimension = Objects.requireNonNull(dimension);
    }

    static MeditationSession practice(ResourceLocation technique, double x, double y, double z, ResourceKey<Level> dimension) {
        return new MeditationSession(technique, x, y, z, dimension);
    }

    Optional<ResourceLocation> practiceTarget() { return Optional.ofNullable(practice); }

    boolean advancePracticeBatch(int duration) {
        if (practice == null || !state.meditating()) return false;
        practiceTicks += BasicBreathingSettlement.SETTLEMENT_INTERVAL_TICKS;
        if (practiceTicks < duration) return false;
        practiceTicks = 0;
        return true;
    }

    /** A study (研读) session reading the manual in inventory slot {@code study.slot()}. */
    static MeditationSession study(
            StudyTarget study,
            StudyProgress progress,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        return new MeditationSession(study, progress, anchorX, anchorY, anchorZ, dimension);
    }

    static MeditationSession advancement(
            AdvancementContext advancement,
            double anchorX,
            double anchorY,
            double anchorZ,
            ResourceKey<Level> dimension) {
        return new MeditationSession(advancement, anchorX, anchorY, anchorZ, dimension);
    }

    MeditationState state() {
        return state;
    }

    ResourceKey<Level> dimension() {
        return dimension;
    }

    Optional<AdvancementContext> advancementContext() {
        return Optional.ofNullable(advancement);
    }

    Optional<StudyTarget> studyTarget() {
        return Optional.ofNullable(study);
    }

    boolean studying() {
        return study != null;
    }

    Optional<StudyProgress> studyProgress() {
        return Optional.ofNullable(studyProgress);
    }

    void updateStudyProgress(StudyProgress progress) {
        if (study == null) {
            throw new IllegalStateException("Only study sessions carry study progress");
        }
        studyProgress = requireMatchingProgress(study, progress);
    }

    private static StudyProgress requireMatchingProgress(StudyTarget study, StudyProgress progress) {
        Objects.requireNonNull(progress, "progress");
        if (!progress.techniqueId().equals(study.techniqueId())) {
            throw new IllegalArgumentException("Study progress must describe the studied technique");
        }
        return progress;
    }

    boolean matchesSource(ResourceLocation realm, ResourceLocation stage) {
        return (sourceRealm == null || sourceRealm.equals(realm))
                && (sourceStage == null || sourceStage.equals(stage));
    }

    /** 只跟随本轮吐纳已提交的晋层，保留坐标、调息计时和熟练度余量。 */
    void continueAfterAdvancement(CultivationProfile advanced) {
        if (!state.meditating() || (mode != MeditationMode.NORMAL && mode != MeditationMode.SPIRIT)) {
            throw new IllegalStateException("Only active cultivation can continue after advancement");
        }
        sourceRealm = advanced.realmId();
        sourceStage = advanced.stageId();
    }

    boolean moved(double x, double y, double z) {
        return Math.abs(x - anchorX) > MeditationManager.MOVEMENT_TOLERANCE
                || Math.abs(y - anchorY) > MeditationManager.MOVEMENT_TOLERANCE
                || Math.abs(z - anchorZ) > MeditationManager.MOVEMENT_TOLERANCE;
    }

    boolean advancePreparation() {
        if (!state.preparing()) {
            return false;
        }
        preparationTicks++;
        if (preparationTicks >= MeditationManager.PREPARATION_TICKS) {
            state = MeditationState.meditating(mode);
            return true;
        }
        return false;
    }

    boolean advanceMeditationTick() {
        if (!state.meditating()) {
            return false;
        }
        activeMeditationTicks++;
        return activeMeditationTicks % BasicBreathingSettlement.SETTLEMENT_INTERVAL_TICKS == 0;
    }

    boolean recoveryDue(int delay, int interval) {
        return state.meditating() && study == null && practice == null
                && activeMeditationTicks >= delay && (activeMeditationTicks - delay) % interval == 0;
    }

    BasicBreathingSettlement.Remainders settlementRemainders() {
        return settlementRemainders;
    }

    void settlementSucceeded(BasicBreathingSettlement.Remainders remainders) {
        settlementRemainders = Objects.requireNonNull(remainders, "remainders");
    }

    void downgradeToNormal() {
        if (state != MeditationState.MEDITATING_SPIRIT || mode != MeditationMode.SPIRIT) {
            throw new IllegalStateException("Only active spirit meditation can downgrade");
        }
        mode = MeditationMode.NORMAL;
        state = MeditationState.MEDITATING_NORMAL;
    }

    MeditationMode mode() {
        if (mode == null) {
            throw new IllegalStateException("Advancement sessions do not have a meditation mode");
        }
        return mode;
    }

    boolean advanceAdvancementTick() {
        if (!state.advancing()) {
            return false;
        }
        advancementTicks++;
        return advancementTicks >= advancement.definition().durationTicks();
    }

    boolean shouldReportAdvancementProgress() {
        return state.advancing()
                && advancementTicks > 0
                && advancementTicks < advancement.definition().durationTicks()
                && advancementTicks % MeditationManager.ADVANCEMENT_FEEDBACK_INTERVAL_TICKS == 0;
    }

    int advancementTicksRemaining() {
        return state.advancing()
                ? Math.max(0, advancement.definition().durationTicks() - advancementTicks)
                : 0;
    }

    int preparationTicksRemaining() {
        return state.preparing()
                ? MeditationManager.PREPARATION_TICKS - preparationTicks
                : 0;
    }

    boolean allowDuplicateFeedback(long serverTick) {
        if (lastDuplicateFeedbackTick == Long.MIN_VALUE
                || serverTick - lastDuplicateFeedbackTick >= MeditationManager.DUPLICATE_FEEDBACK_INTERVAL_TICKS) {
            lastDuplicateFeedbackTick = serverTick;
            return true;
        }
        return false;
    }

    MeditationStatus status(MeditationStopReason reason) {
        if (practice != null) return MeditationStatus.practice(state, preparationTicksRemaining(), reason, practice,
                refinementDuration, refinementDuration == 0 ? 0 : refinementDuration - practiceTicks);
        if (state.advancing()) {
            return new MeditationStatus(
                    state,
                    0,
                    reason,
                    Optional.of(advancement.definition().kind()),
                    advancement.definition().durationTicks(),
                    advancementTicksRemaining());
        }
        if (study != null) {
            return MeditationStatus.study(state, preparationTicksRemaining(), reason, studyProgress);
        }
        return new MeditationStatus(state, preparationTicksRemaining(), reason);
    }

    /** A replacement copy, even of the same technique, needs its own study session. */
    record StudyTarget(int slot, ResourceLocation techniqueId, long mentorSerial) {
        StudyTarget(int slot, ResourceLocation techniqueId) {
            this(slot, techniqueId, 0);
        }

        StudyTarget {
            if (mentorSerial < 0) throw new IllegalArgumentException("Invalid mentor copy");
            if (slot < 0) {
                throw new IllegalArgumentException("Inventory slot must be non-negative, got " + slot);
            }
            Objects.requireNonNull(techniqueId, "techniqueId");
        }
    }
}
