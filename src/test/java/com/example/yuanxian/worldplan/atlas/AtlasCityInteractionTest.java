package com.example.yuanxian.worldplan.atlas;

import com.example.yuanxian.worldplan.travel.AtlasCityTravelRules;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AtlasCityInteractionTest {
    private final WorldAtlas.City city=new WorldAtlas.City("capital_donghai","沧海城","donghai",1200,64,-900);
    private final AtlasCityTravelRules rules=AtlasCityTravelRules.bundled();

    @Test void releaseRequiresTheSamePressedMarker() {
        var gesture=new AtlasCityInteraction(rules.clickSlopPixels());
        gesture.press(100,100,city.id());
        assertEquals(city.id(),gesture.release(101,100,city.id()).orElseThrow());
        gesture.press(100,100,null);assertTrue(gesture.release(100,100,city.id()).isEmpty());
        gesture.press(100,100,city.id());assertTrue(gesture.release(100,100,"capital_ximo").isEmpty());
    }
    @Test void dragOutAndBackAndReleaseWithoutDragEventCannotTriggerTravel() {
        var gesture=new AtlasCityInteraction(rules.clickSlopPixels());
        gesture.press(100,100,city.id());
        assertEquals(20,gesture.drag(120,100).x());
        gesture.drag(100,100);
        assertTrue(gesture.release(100,100,city.id()).isEmpty());
        gesture.press(100,100,city.id());
        assertTrue(gesture.release(120,100,city.id()).isEmpty());
    }
    @Test void scrollingResizingAndSubThresholdJitterHaveDistinctClickOutcomes() {
        var gesture=new AtlasCityInteraction(rules.clickSlopPixels());
        gesture.press(100,100,city.id());gesture.suppressClick();
        assertTrue(gesture.release(100,100,city.id()).isEmpty());
        gesture.press(100,100,city.id());gesture.cancel();
        assertTrue(gesture.release(100,100,city.id()).isEmpty());
        gesture.press(100,100,city.id());
        assertEquals(0,gesture.drag(101,100).x());
        assertEquals(city.id(),gesture.release(101,100,city.id()).orElseThrow());
    }
}
