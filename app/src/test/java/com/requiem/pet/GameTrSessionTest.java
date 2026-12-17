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

    @Test public void rollingRowsAndMenuChanges() {
        GameTrSession s=new GameTrSession();
        s.select("a");
        s.remember("Start\nSave","开始 保存");
        assertEquals("Load",s.delta("Save\nLoad"));
        assertEquals("Exit",s.delta("Start\nSave\nExit"));
        assertEquals("Save game",s.delta("Save game"));
        assertEquals("",s.delta("Save"));
        s.remember("Save\nLoad","Load","读取");
        assertNull(s.cached("Save\nLoad"));
        assertEquals("读取",s.cached("Load"));
        s.select("b");
        assertEquals("Load",s.delta("Load"));
    }

    @Test public void localCadenceAndOrientation() {
        GameTrSession s=new GameTrSession();
        assertEquals("",s.regionKey(720,1280));
        s.select("a");
        assertNotEquals(s.regionKey(720,1280),s.regionKey(1280,720));
        for(int i=0;i<3;i++) s.pace(false,false,true);
        assertEquals(3500,s.delay);
        s.pace(true,false,false);
        assertEquals(200,s.delay);
        s.pace(false,false,false);
        assertEquals(400,s.delay);
        for(int i=0;i<3;i++) s.pace(false,true,false);
        assertEquals(2000,s.delay);
    }

    @Test public void fastPathSkipsSecondReadForCompleteSubtitles() {
        GameTrSession s=new GameTrSession();
        assertFalse(s.waitForText("Where are you?",0,false));
        assertFalse(s.waitForText("Start",1,false));
        assertFalse(s.waitForText("Time to leave.",2,false));
        assertTrue(s.waitForText("I want to...",3,false));
        assertTrue(s.waitForText("I want to meet Dr.",300,false));
        assertFalse(s.waitForText("I want to meet Dr. Smith",910,false));
    }

    @Test public void doNotReuseChangedQuantitiesOrInstructions() {
        assertTrue(GameTrOfflineText.safeMatch("Inventory","lnventory"));
        assertFalse(GameTrOfflineText.safeMatch("Level 10","Level 11"));
        assertFalse(GameTrOfflineText.safeMatch("Buy 100","Buy 1000"));
        assertFalse(GameTrOfflineText.safeMatch("You can go","You can't go"));
        assertFalse(GameTrOfflineText.safeMatch("Attack +15%","Attack -15%"));
    }
}
