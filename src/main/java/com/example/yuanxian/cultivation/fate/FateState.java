package com.example.yuanxian.cultivation.fate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

/** 已经确认的天命和战斗计时随玩家保存。可选目录来自同步注册表。 */
public record FateState(long revision, List<String> selected, boolean confirmed, long recoveryReadyAt,
        int healingTicks, double healingPerTick, long hunterReadyAt,
        PillAegisState pillAegis, TemperedBonesState temperedBones,
        SwordHeartState swordHeart, WindStepState windStep, FireSpiritCooldownState fireSpirit, PhoenixState phoenix) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Codec<List<String>> IDS = Codec.string(1, FateSelection.ID_LENGTH)
            .listOf(0, FateSelection.MAX_POINTS);
    public static final Codec<FateState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.optionalFieldOf("revision", 0L).forGetter(FateState::revision),
            IDS.optionalFieldOf("selected", List.of()).forGetter(FateState::selected),
            Codec.BOOL.optionalFieldOf("confirmed", false).forGetter(FateState::confirmed),
            Codec.LONG.optionalFieldOf("recovery_ready_at", 0L).forGetter(FateState::recoveryReadyAt),
            Codec.intRange(0, 24000).optionalFieldOf("healing_ticks", 0).forGetter(FateState::healingTicks),
            Codec.DOUBLE.optionalFieldOf("healing_per_tick", 0.0).forGetter(FateState::healingPerTick),
            Codec.LONG.optionalFieldOf("hunter_ready_at", 0L).forGetter(FateState::hunterReadyAt),
            PillAegisState.CODEC.optionalFieldOf("pill_aegis", PillAegisState.EMPTY).forGetter(FateState::pillAegis),
            TemperedBonesState.CODEC.optionalFieldOf("tempered_bones", TemperedBonesState.EMPTY).forGetter(FateState::temperedBones),
            SwordHeartState.CODEC.optionalFieldOf("sword_heart", SwordHeartState.EMPTY).forGetter(FateState::swordHeart),
            WindStepState.CODEC.optionalFieldOf("wind_step", WindStepState.EMPTY).forGetter(FateState::windStep),
            FireSpiritCooldownState.CODEC.optionalFieldOf("fire_spirit", FireSpiritCooldownState.EMPTY).forGetter(FateState::fireSpirit),
            PhoenixState.CODEC.optionalFieldOf("phoenix", PhoenixState.EMPTY).forGetter(FateState::phoenix)
    ).apply(i, FateState::new));
    public FateState {
        java.util.Objects.requireNonNull(pillAegis, "pillAegis");
        java.util.Objects.requireNonNull(temperedBones, "temperedBones");
        java.util.Objects.requireNonNull(swordHeart, "swordHeart");
        java.util.Objects.requireNonNull(windStep, "windStep");
        java.util.Objects.requireNonNull(fireSpirit, "fireSpirit");
        java.util.Objects.requireNonNull(phoenix, "phoenix");
        selected = List.copyOf(selected);
        if (revision < 0 || selected.size() > FateSelection.MAX_POINTS || new HashSet<>(selected).size() != selected.size()
                || selected.stream().anyMatch(id -> id.length() > FateSelection.ID_LENGTH || !ID.matcher(id).matches())
                || (!confirmed && !selected.isEmpty()) || healingTicks < 0 || healingTicks > 24000
                || !Double.isFinite(healingPerTick) || healingPerTick < 0
                || recoveryReadyAt < 0 || hunterReadyAt < 0) throw new IllegalArgumentException("Invalid fate state");
    }
    public static FateState empty() {
        return new FateState(0, List.of(), false, 0, 0, 0, 0, PillAegisState.EMPTY, TemperedBonesState.EMPTY,
                SwordHeartState.EMPTY, WindStepState.EMPTY, FireSpiritCooldownState.EMPTY, PhoenixState.EMPTY);
    }
    public FateState confirm(List<String> picks) {
        if (confirmed) throw new IllegalStateException("已经确认天命");
        return new FateState(Math.addExact(revision, 1), picks, true, recoveryReadyAt, healingTicks, healingPerTick,
                hunterReadyAt, pillAegis, temperedBones, swordHeart, windStep, fireSpirit, phoenix);
    }
    public FateState timers(long recovery, int ticks, double perTick, long hunter) {
        return new FateState(revision, selected, confirmed, recovery, ticks, perTick, hunter,
                pillAegis, temperedBones, swordHeart, windStep, fireSpirit, phoenix);
    }
    public FateState withPillAegis(PillAegisState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, state, temperedBones, swordHeart, windStep, fireSpirit, phoenix);
    }
    public FateState withTemperedBones(TemperedBonesState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, pillAegis, state, swordHeart, windStep, fireSpirit, phoenix);
    }
    public FateState withSwordHeart(SwordHeartState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, pillAegis, temperedBones, state, windStep, fireSpirit, phoenix);
    }
    public FateState withWindStep(WindStepState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, pillAegis, temperedBones, swordHeart, state, fireSpirit, phoenix);
    }
    public FateState withFireSpirit(FireSpiritCooldownState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, pillAegis, temperedBones, swordHeart, windStep, state, phoenix);
    }
    public FateState withPhoenix(PhoenixState state) {
        return new FateState(revision, selected, confirmed, recoveryReadyAt,
                healingTicks, healingPerTick, hunterReadyAt, pillAegis, temperedBones, swordHeart, windStep, fireSpirit, state);
    }
    public FateState afterDeath() {
        return timers(recoveryReadyAt, 0, 0, hunterReadyAt)
                .withPillAegis(pillAegis.clearShield()).withTemperedBones(TemperedBonesState.EMPTY)
                .withSwordHeart(swordHeart.clearOpening()).withWindStep(windStep.clearAirCharge()).withPhoenix(phoenix.emptyReserve());
    }
    public FateState resetChoices() {
        return new FateState(Math.addExact(revision, 1), List.of(), false,
                recoveryReadyAt, 0, 0, hunterReadyAt, pillAegis.clearShield(), TemperedBonesState.EMPTY,
                swordHeart.clearOpening(), windStep.clearAirCharge(), fireSpirit, phoenix.emptyReserve());
    }
}
