package com.example.yuanxian.sim.combat;

/** Durable person state. An entity UUID and an in-flight attack never belong in a save. */
public record NpcCombatProfile(double health, double maximumHealth, String weapon,
        long recoveryUntil, long revision, String lastAttacker, long lastDamageTick, Body body,
        java.util.Map<String, Long> cooldowns, int landingDelay) {
    public NpcCombatProfile(double health, double maximumHealth, String weapon, long recoveryUntil,
                            long revision, String lastAttacker, long lastDamageTick, Body body) {
        this(health, maximumHealth, weapon, recoveryUntil, revision, lastAttacker, lastDamageTick,
                body, java.util.Map.of(), 0);
    }

    public NpcCombatProfile {
        cooldowns = cooldowns == null ? java.util.Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(cooldowns));
        if (landingDelay < 0 || cooldowns.size() > 256 || cooldowns.entrySet().stream().anyMatch(e ->
                e.getKey().length() > 128 || !e.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || e.getValue() < 0))
            throw new IllegalArgumentException("invalid_npc_combat_cooldowns");
        if (!Double.isFinite(health) || !Double.isFinite(maximumHealth) || maximumHealth <= 0
                || health < 0 || health > maximumHealth || recoveryUntil < 0 || revision < 0
                || lastDamageTick < 0 || weapon == null || weapon.length() > 32768 || lastAttacker == null || lastAttacker.length() > 256)
            throw new IllegalArgumentException("invalid_npc_combat_profile");
        if (lastAttacker.startsWith("npc:") || lastAttacker.startsWith("player:"))
            com.example.yuanxian.sim.social.ActorRef.parse(lastAttacker);
    }

    public record Body(String dimension, String region, double x, double y, double z,
            double velocityX, double velocityY, double velocityZ, float fallDistance, int fireTicks, boolean grounded) {
        public boolean unresolved() { return !grounded || fireTicks > 0; }
        public Body {
            if (dimension == null || dimension.length() > 256 || region == null || region.length() > 256
                    || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || Math.abs(x) > 30000000 || Math.abs(z) > 30000000 || Math.abs(y) > 30000000
                    || !Double.isFinite(velocityX) || !Double.isFinite(velocityY) || !Double.isFinite(velocityZ)
                    || !Float.isFinite(fallDistance) || fallDistance < 0 || fireTicks < 0)
                throw new IllegalArgumentException("invalid_npc_combat_body");
        }
    }
}
