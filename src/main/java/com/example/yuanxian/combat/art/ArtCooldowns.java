package com.example.yuanxian.combat.art;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-thread ledger, keyed by art rather than hotbar slot or equipped stack.
 * Logout, respawn and dimension travel intentionally do not clear it. No offline entities retained.
 * Server stop clears transient cooldowns, consistently with other combat runtime state.
 */
public final class ArtCooldowns {
    private record Key(UUID player, String art) {}
    private record Window(long deadline, int duration) {}
    private final Map<Key, Window> deadlines = new HashMap<>();
    public int remaining(UUID player, String art, long now) {
        var window = deadlines.get(new Key(player, art));
        return window == null ? 0 : ArtMath.remaining(now, window.deadline());
    }
    public int duration(UUID player, String art) {
        var window = deadlines.get(new Key(player, art));
        return window == null ? 0 : window.duration();
    }
    public boolean ready(UUID player, String art, long now) { return remaining(player, art, now) == 0; }
    public void start(UUID player, String art, long now, int duration) {
        deadlines.put(new Key(player, art), new Window(ArtMath.deadline(now, duration), duration));
    }
    public void prune(long now) { deadlines.values().removeIf(window -> window.deadline() <= now); }
    public void clear() { deadlines.clear(); }
}
