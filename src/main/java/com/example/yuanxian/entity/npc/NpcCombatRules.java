package com.example.yuanxian.entity.npc;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Gameplay values have one authored source, independent of NPC appearance. */
public record NpcCombatRules(int schema, String weapon, double health, double attack, double speed,
        double followRange, int decisionTicks, int reactionTicks, double pursuitRadius,
        int lostTargetTicks, double retreatFraction, double escapeDistance, double approachSpeed,
        double retreatSpeed, int defenseGap, int recoveryDelayTicks, int healIntervalTicks, double healFraction,
        int playerKillStandingPenalty, int attributionTicks, java.util.Map<String, java.util.List<String>> defenseTraining,
        com.example.yuanxian.entity.tactics.TacticalRules tactics) {
    private static final String PATH = "/data/yuanxian/npc_combat/rules.json";
    private static final NpcCombatRules INSTANCE = load();
    public NpcCombatRules {
        java.util.Objects.requireNonNull(tactics, "缺少战斗走位规则");
        defenseTraining = java.util.Map.copyOf(defenseTraining);
        if (defenseTraining.values().stream().anyMatch(pair -> pair.size() != 2 || pair.getFirst().equals(pair.getLast())))
            throw new IllegalArgumentException("修士身法需要各一门闪身和护身");
        if (schema != 2 || weapon == null || !weapon.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || !positive(health) || !positive(attack) || !positive(speed) || !positive(followRange)
                || decisionTicks < 1 || reactionTicks < 1 || !positive(pursuitRadius)
                || lostTargetTicks < 1 || !(retreatFraction > 0 && retreatFraction < 1)
                || !positive(escapeDistance) || !positive(approachSpeed) || !positive(retreatSpeed)
                || defenseGap < 0 || recoveryDelayTicks < 1 || healIntervalTicks < 1 || !(healFraction > 0 && healFraction <= 1)
                || attributionTicks < 0 || playerKillStandingPenalty < 0 || playerKillStandingPenalty > 100)
            throw new IllegalArgumentException("invalid_npc_combat_rules");
    }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    public static NpcCombatRules get() { return INSTANCE; }
    private static NpcCombatRules load() {
        try (var stream = NpcCombatRules.class.getResourceAsStream(PATH)) {
            if (stream == null) throw new IllegalStateException("Missing " + PATH);
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), NpcCombatRules.class);
        } catch (java.io.IOException ex) { throw new IllegalStateException(PATH, ex); }
    }
}
