package com.example.yuanxian.entity.flight;

import com.example.yuanxian.network.FlyingSwordInputFlags;

/** Pure authority policy, shared by the entity and focused source tests. No player transforms accepted. */
public final class FlyingSwordFlight {
    public enum Phase { TAKEOFF, HOVER, CRUISE, BOOST, LANDING, EMPTY_DESCENT }
    public record Motion(double x, double y, double z) { }
    private static final FlyingSwordRules RULES = FlyingSwordRules.get();
    private FlyingSwordFlight() { }
    public static boolean fresh(long now, long last, int timeout) {
        return last != Long.MIN_VALUE && now >= last && now - last <= timeout;
    }
    public static Phase phase(boolean landing, long qi, boolean creative, byte flags, int age, FlyingSwordRules.Flight r) {
        if (!creative && qi <= 0) return Phase.EMPTY_DESCENT;
        if (landing) return Phase.LANDING;
        if (age < RULES.takeoffTicks()) return Phase.TAKEOFF;
        boolean horizontal = axis(flags, 1, 2) != 0 || axis(flags, 4, 8) != 0;
        if (horizontal && FlyingSwordInputFlags.has(flags, FlyingSwordInputFlags.BOOST)
                && (creative || qi > r.lowQi())) return Phase.BOOST;
        return horizontal ? Phase.CRUISE : Phase.HOVER;
    }
    public static double cost(Phase phase, FlyingSwordRules.Flight r) {
        return phase == Phase.EMPTY_DESCENT ? 0 : phase == Phase.BOOST ? r.boostCost() : r.cruiseCost();
    }
    public static Motion step(Motion v, byte flags, float yaw, Phase phase, int emptyTicks, FlyingSwordRules.Flight r) {
        return step(v, flags, yaw, phase, emptyTicks, r, 0);
    }
    public static Motion step(Motion v, byte flags, float yaw, Phase phase, int emptyTicks, FlyingSwordRules.Flight r, int roadLevel) {
        double f = axis(flags, 1, 2), s = axis(flags, 4, 8), up = axis(flags, 16, 32);
        double norm = Math.max(1, Math.hypot(f, s)); f /= norm; s /= norm;
        double a = Math.toRadians(yaw), dx = -Math.sin(a)*f + Math.cos(a)*s, dz = Math.cos(a)*f + Math.sin(a)*s;
        double speed = phase == Phase.BOOST ? r.boost() : r.cruise();
        // 再快的话前方区块来不及载入，飞剑会自己缓降。
        if (phase == Phase.BOOST || phase == Phase.CRUISE) speed = Math.min(RULES.speedCap(), speed * (1 + .2 * roadLevel));
        boolean empty = phase == Phase.EMPTY_DESCENT;
        if (empty) { speed = emptyTicks <= RULES.emptySteeringTicks() ? RULES.emptyHorizontalSpeed() : 0; }
        double x = f == 0 && s == 0 ? v.x*RULES.drag() : v.x+(dx*speed-v.x)*r.response();
        double z = f == 0 && s == 0 ? v.z*RULES.drag() : v.z+(dz*speed-v.z)*r.response();
        double h = Math.hypot(x,z); if (h > speed) { x *= speed/h; z *= speed/h; }
        double targetY = empty || phase == Phase.LANDING ? -RULES.landingSpeed()
                : phase == Phase.TAKEOFF ? r.vertical() : up*r.vertical();
        double y = v.y+(targetY-v.y)*r.response();
        // Empty flight can never climb or hover, even immediately after a rising boost.
        if (empty || phase == Phase.LANDING) y = Math.min(-RULES.landingSpeed(), y);
        return new Motion(x,y,z);
    }
    private static int axis(byte f, int pos, int neg) { return ((f & pos)!=0?1:0)-((f & neg)!=0?1:0); }
}
