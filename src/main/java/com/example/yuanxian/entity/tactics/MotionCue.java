package com.example.yuanxian.entity.tactics;

/** One tracker value per phase. The upper bits are the server start time, not a client timer. */
public enum MotionCue {
    NONE, STEP, RETREAT, BOUND, CLIMB, SWIM, BANK, RISE, DESCEND, BRACE, BREACH, FEINT, AIM, CROUCH;

    private static final MotionCue[] CUES = values();
    private final String clip = "tactic_" + name().toLowerCase(java.util.Locale.ROOT);

    public String clip() { return clip; }

    public long pack(long now, int duration, int side) {
        if (this == NONE) return 0;
        return now << 16 | (long) Math.clamp(duration, 1, 255) << 8 | (side < 0 ? 128 : 0) | ordinal();
    }

    public static MotionCue kind(long encoded) { return CUES[(int) (encoded & 127)]; }
    public static int side(long encoded) { return (encoded & 128) == 0 ? 1 : -1; }
    public static float progress(long encoded, long now, float partial) {
        if (encoded == 0) return 0;
        return Math.clamp((now - (encoded >>> 16) + partial) / ((encoded >>> 8) & 255), 0f, 1f);
    }
}
