package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameTrSessionTest {
    @Test public void waitForTypewriterButBoundContinuousGrowth() {
        GameTrSession session = new GameTrSession();
        assertTrue(session.waitForText("I am", 0, false));
        assertTrue(session.waitForText("I am going", 500, false));
        assertFalse(session.waitForText("I am going", 950, false));
        assertTrue(session.waitForText("Come", 1100, false));
        assertFalse(session.waitForText("Come over here", 3000, false));
        assertFalse(session.waitForText("Exit", 3100, true));
    }

    @Test public void movingBackgroundAndGameSwitch() {
        GameTrSession session = new GameTrSession();
        session.select("game.a");
        session.remember("Save", "存档");
        assertTrue(session.unchanged("Save"));
        session.select("game.b");
        assertFalse(session.unchanged("Save"));
        assertNull(session.cached("Save"));
        assertFalse(GameTrSession.matches("game.a", "game.b", true));
        assertFalse(GameTrSession.matches("", "", true));
        session.select("game.a");
        assertEquals("存档", session.cached("Save"));
        session.probed(500);
        assertFalse(session.canProbe(15000));
        assertTrue(session.canProbe(15500));
    }

    @Test public void shortMenuWordsSurviveHudFilter() {
        for (String word : new String[]{"Exit","Load","Shop","Save"}) {
            assertEquals(word, GameTrPolicy.extractEnglishLines(word));
        }
        assertEquals("", GameTrPolicy.extractEnglishLines("FPS 60"));
    }
}
