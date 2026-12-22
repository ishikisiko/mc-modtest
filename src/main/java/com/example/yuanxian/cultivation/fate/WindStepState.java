package com.example.yuanxian.cultivation.fate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Saved air charge and shared cooldown. Logging in never manufactures a landing. */
public record WindStepState(boolean airSpent, long readyAt, boolean extraGranted) {
    public WindStepState(boolean airSpent, long readyAt) { this(airSpent, readyAt, false); }
    public static final WindStepState EMPTY = new WindStepState(true, 0);
    public static final Codec<WindStepState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("air_spent", true).forGetter(WindStepState::airSpent),
            Codec.LONG.optionalFieldOf("ready_at", 0L).forGetter(WindStepState::readyAt),
            Codec.BOOL.optionalFieldOf("extra_granted", false).forGetter(WindStepState::extraGranted)
    ).apply(i, WindStepState::new));

    public WindStepState {
        if (readyAt < 0) throw new IllegalArgumentException("Invalid wind step cooldown");
    }

    public boolean canAirDodge(long now) { return !airSpent && (extraGranted || now >= readyAt); }

    public WindStepState avoidedInAir() {
        return airSpent && !extraGranted ? new WindStepState(false, readyAt, true) : this;
    }

    /** A geometrically observed landing restores the charge, never the cooldown. */
    public WindStepState landed() { return airSpent || extraGranted ? new WindStepState(false, readyAt) : this; }

    public WindStepState dodged(boolean airborne, long now, int cooldownTicks) {
        if (now < 0 || cooldownTicks < 0) throw new IllegalArgumentException("Invalid dodge time");
        long end = now > Long.MAX_VALUE - cooldownTicks ? Long.MAX_VALUE : now + cooldownTicks;
        return new WindStepState(airborne || airSpent, Math.max(readyAt, end), extraGranted);
    }

    /** Death/operator reset removes a benefit without making an active cooldown ready. */
    public WindStepState clearAirCharge() { return airSpent && !extraGranted ? this : new WindStepState(true, readyAt); }
}
