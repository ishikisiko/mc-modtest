package com.example.yuanxian.entity.tactics;

/** One tracker value per phase. The upper bits are the server start time, not a client timer. */
public enum MotionCue {
    NONE, STEP, RETREAT, BOUND, CLIMB, SWIM, BANK, RISE, DESCEND, BRACE, BREACH, FEINT, AIM, CROUCH, GLIDE;

    private static final MotionCue[] CUES = values();
    private static final long CLOCK_MASK = (1L << 40) - 1;
    private final String clip = "tactic_" + name().toLowerCase(java.util.Locale.ROOT);

    public interface Tracker {
        long motionCue();
        void setMotionCue(long value);
    }

    public String clip() { return clip; }

    public long pack(long now, int duration, int side) {
        if (this == NONE) return 0;
        return (now & CLOCK_MASK) << 16 | (long) Math.clamp(duration, 1, 255) << 8 | (side < 0 ? 128 : 0) | ordinal();
    }

    public static MotionCue kind(long encoded) { return CUES[(int) (encoded & 127)]; }
    public static int side(long encoded) { return (encoded & 128) == 0 ? 1 : -1; }
    // The top byte holds a progress floor. A freeze changes the clock once, including for late trackers.
    public static long pause(long encoded, long now, long until) {
        if (encoded == 0 || until <= now) return encoded;
        long elapsed = Math.max(encoded >>> 56, now - ((encoded >>> 16) & CLOCK_MASK));
        int duration = (int) (encoded >>> 8) & 255;
        if (elapsed >= duration) return 0;
        return kind(encoded).pack(until - elapsed, duration, side(encoded)) | (elapsed << 56);
    }

    public static float progress(long encoded, long now, float partial) {
        if (encoded == 0) return 0;
        float elapsed = Math.max(encoded >>> 56, now - ((encoded >>> 16) & CLOCK_MASK) + partial);
        return Math.min(1f, elapsed / ((encoded >>> 8) & 255));
    }
}
