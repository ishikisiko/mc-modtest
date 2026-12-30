package com.example.yuanxian.sim.runtime.avatar;

import com.example.yuanxian.wilderness.WildernessRules;
import java.util.ArrayList;
import java.util.List;

/** 野外散修只与命簿化身共享容量，不占用人物编号。 */
public final class WildAvatarPlanner {
    private WildAvatarPlanner() { }
    public record Column(int x, int z) { }

    public static int available(WildernessRules.Rogues settings, int regionCount, int wildCount,
                                int sharedCount, int sharedLimit) {
        int wildSlots = Math.min(settings.maxPerRegion() - regionCount, settings.maxTotal() - wildCount);
        return Math.max(0, Math.min(wildSlots, sharedLimit - sharedCount));
    }

    /** Stable columns relative to a player's quantized chunk anchor; no settlement-time input. */
    public static List<Column> columns(long seed, long attempt, int anchorX, int anchorZ, WildernessRules.Rogues settings) {
        List<Column> out = new ArrayList<>();
        int radius = settings.spawnRadius(), side = 2 * radius + 1;
        for (int probe = 0; probe < settings.probesPerPerson(); probe++) {
            long h = WildernessRules.mix(seed ^ WildernessRules.mix(attempt) ^ WildernessRules.mix(((long) anchorX << 32)
                    ^ (anchorZ & 0xffffffffL)) ^ WildernessRules.mix(probe));
            int x = (int) Math.floorMod(h, (long) side) - radius;
            int z = (int) Math.floorMod(WildernessRules.mix(h), (long) side) - radius;
            int distance = x * x + z * z;
            if (distance >= settings.minDistance() * settings.minDistance() && distance <= radius * radius) {
                Column c = new Column(anchorX + x, anchorZ + z);
                if (!out.contains(c)) out.add(c);
            }
        }
        return List.copyOf(out);
    }
}
