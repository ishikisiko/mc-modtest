package com.example.yuanxian.boss.lair;

import java.util.UUID;

/** A bound but unloaded boss is still alive. Only an explicit receipt or a new month changes its slot. */
public final class LairProgress {
    public enum State { DORMANT, READY, ACTIVE, CLEARED }
    /** 还没有击败记录。 */
    public static final long NEVER = -1;
    private State state;
    private UUID boss;
    private long clearedMonth = NEVER;

    public LairProgress(String savedState, UUID savedBoss, long savedMonth) {
        try {
            state = State.valueOf(savedState);
            if ((state == State.ACTIVE || state == State.CLEARED) != (savedBoss != null))
                throw new IllegalArgumentException("Inconsistent boss identity");
            boss = savedBoss;
            if (state == State.CLEARED) clearedMonth = savedMonth;
        } catch (RuntimeException invalid) {
            state = State.DORMANT;
            boss = null;
        }
    }

    public State state() { return state; }
    public UUID boss() { return boss; }
    public long clearedMonth() { return clearedMonth; }
    public boolean bind(UUID id) {
        if (state != State.READY || id == null) return false;
        boss = id;
        state = State.ACTIVE;
        return true;
    }
    public boolean died(UUID id, long month) {
        if (state != State.ACTIVE || !boss.equals(id)) return false;
        state = State.CLEARED;
        clearedMonth = month;
        return true;
    }
    /** 换月后首领可以再次出场。只比较是否同月，改动每月天数也不会把它锁住。 */
    public boolean renew(long month) {
        if (state != State.CLEARED || clearedMonth == month) return false;
        boss = null;
        clearedMonth = NEVER;
        state = State.READY;
        return true;
    }
    /** Only failed admission or an explicit Peaceful-removal receipt permits a replacement. */
    public boolean retry(UUID id) {
        if (state != State.ACTIVE || !boss.equals(id)) return false;
        boss = null;
        state = State.READY;
        return true;
    }
}
