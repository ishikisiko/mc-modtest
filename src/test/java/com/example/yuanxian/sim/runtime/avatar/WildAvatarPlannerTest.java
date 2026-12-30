package com.example.yuanxian.sim.runtime.avatar;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.wilderness.WildernessRules;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class WildAvatarPlannerTest {
    @Test void regionalAndSharedLimitsApplyAcrossPlayersWithoutLedgerCandidates() {
        var settings = new WildernessRules.Rogues(100, 64, 96, 20, 3, 12, 24, 8);
        assertEquals(3, WildAvatarPlanner.available(settings, 0, 0, 0, 40));
        assertEquals(1, WildAvatarPlanner.available(settings, 2, 5, 7, 40));
        assertEquals(0, WildAvatarPlanner.available(settings, 3, 3, 3, 40));
        assertEquals(0, WildAvatarPlanner.available(settings, 0, 12, 12, 40));
        assertEquals(1, WildAvatarPlanner.available(settings, 0, 11, 11, 40));
        assertEquals(1, WildAvatarPlanner.available(settings, 0, 2, 39, 40));
        assertEquals(0, WildAvatarPlanner.available(settings, 0, 2, 40, 40));
        assertEquals(0, WildAvatarPlanner.available(settings, 0, 2, 40, 0));
    }

    @Test void safePlacementColumnsAreStableBoundedAndHaveNoDayOrActiveChunkInput() {
        var settings = WildernessRules.bundled().rogues();
        boolean found = false;
        for (int attempt = 0; attempt < 100; attempt++) {
            List<WildAvatarPlanner.Column> columns = WildAvatarPlanner.columns(77,attempt,-40,72,settings);
            assertEquals(columns,WildAvatarPlanner.columns(77,attempt,-40,72,settings));
            assertTrue(columns.size()<=settings.probesPerPerson());
            assertEquals(columns.size(),new HashSet<>(columns).size());
            for(var c:columns) {
                found=true; long dx=c.x()+40,dz=c.z()-72,d=dx*dx+dz*dz;
                assertTrue(d>=settings.minDistance()*settings.minDistance());
                assertTrue(d<=settings.spawnRadius()*settings.spawnRadius());
            }
        }
        assertTrue(found);
    }
}
