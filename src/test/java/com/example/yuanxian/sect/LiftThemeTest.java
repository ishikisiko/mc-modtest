package com.example.yuanxian.sect;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LiftThemeTest {
    @Test void serializesAndFallsBackToPavilion() {
        assertEquals("pavilion", LiftTheme.PAVILION.getSerializedName());
        assertEquals("cloud", LiftTheme.CLOUD.getSerializedName());
        assertEquals("gear", LiftTheme.GEAR.getSerializedName());

        assertEquals(LiftTheme.CLOUD, LiftTheme.byName("cloud"));
        assertEquals(LiftTheme.GEAR, LiftTheme.byName("GEAR"));
        assertEquals(LiftTheme.PAVILION, LiftTheme.byName("unknown"));
        assertEquals(LiftTheme.PAVILION, LiftTheme.byName(null));

        assertEquals(LiftTheme.PAVILION, LiftTheme.byId(-1));
        assertEquals(LiftTheme.CLOUD, LiftTheme.byId(LiftTheme.CLOUD.ordinal()));
        assertEquals(LiftTheme.GEAR, LiftTheme.byId(LiftTheme.GEAR.ordinal()));
        assertEquals(LiftTheme.PAVILION, LiftTheme.byId(99));
    }
}
