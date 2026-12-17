package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameTrOfflineTextTest {
    @Test
    public void looksUpSingleAndMultiLineUiTerms() {
        assertEquals("开始", GameTrOfflineText.lookupUiTerm("Start"));
        assertEquals("设置", GameTrOfflineText.lookupUiTerm("SETTINGS"));
        assertEquals("生命值", GameTrOfflineText.lookupUiTerm("HP"));
        assertEquals("等级", GameTrOfflineText.lookupUiTerm("LV."));
        assertEquals("退出键", GameTrOfflineText.lookupUiTerm("ESC"));
        assertEquals("开始\n选项\n退出", GameTrOfflineText.lookupUiTerm("Start\nOptions\nExit"));
        assertEquals("令人振奋\n鼓舞人心\n充满希望\n令人安慰\n算了",
            GameTrOfflineText.lookupUiTerm("Uplifting\nEncouraging\nHopeful\nComforting\nNevermind"));
        assertNull(GameTrOfflineText.lookupUiTerm("Start the battle now."));
        assertNull(GameTrOfflineText.lookupUiTerm("Start\nTalk to the guard."));
    }

    @Test
    public void fixesCommonOcrConfusionWithoutTouchingNumbers() {
        assertEquals("Open the door now.", GameTrOfflineText.fixOcrNoise("Open the d00r now."));
        assertEquals("My name is item", GameTrOfflineText.fixOcrNoise("Rny narne is itern"));
        assertEquals("I'm ready to fight", GameTrOfflineText.fixOcrNoise("l'm ready to f1ght"));
        assertEquals("HP 100 LV.12 MP 50", GameTrOfflineText.fixOcrNoise("HP 100 LV.12 MP 50"));
        assertEquals("Turn left at the corner.", GameTrOfflineText.fixOcrNoise("Turn left at the corner."));
        assertEquals("Learn to return", GameTrOfflineText.fixOcrNoise("Learn to return"));
    }

    @Test
    public void repairsPixelFontFragmentsAndHwConfusions() {
        assertEquals("uplifting\nEncouraging\nEASES YOUR WORRIES",
            GameTrOfflineText.fixOcrNoise("upL i fting\nEncO ur aging\nEASES YOUR HORRIES"));
        assertEquals("WHERE ARE YOU GOING?", GameTrOfflineText.fixOcrNoise("HHERE ARE YOU GOING?"));
        assertEquals("WHAT IS THIS WORLD?", GameTrOfflineText.fixOcrNoise("HHAT IS THIS HORLD?"));
        // Real words starting with H must never be corrupted to W
        assertEquals("HORROR HOUSE AT HOME", GameTrOfflineText.fixOcrNoise("HORROR HOUSE AT HOME"));
        // Normal valid adjacent words must never be falsely merged
        assertEquals("Go in to day room", GameTrOfflineText.fixOcrNoise("Go in to day room"));
    }

    @Test
    public void scoresAndDetectsPixelFontDegradation() {
        String broken = "upL i fting\nEncO ur aging\nEASES YOUR HORRIES";
        String clean = "Uplifting\nEncouraging\nEASES YOUR WORRIES";
        assertTrue(GameTrOfflineText.needsPixelRetry(broken));
        assertFalse(GameTrOfflineText.needsPixelRetry(clean));
        assertFalse(GameTrOfflineText.needsPixelRetry("Press E to open the locked door."));
        assertTrue(GameTrOfflineText.readabilityScore(clean) > GameTrOfflineText.readabilityScore(broken));
    }

    @Test
    public void detectsNearDuplicateFlickerFrames() {
        assertTrue(GameTrOfflineText.isNearDuplicate("Hello world.", "Hello wor1d."));
        assertTrue(GameTrOfflineText.isNearDuplicate("Press E to open the door.", "Press E to open the door!"));
        assertFalse(GameTrOfflineText.isNearDuplicate("Yes", "No"));
        assertFalse(GameTrOfflineText.isNearDuplicate("Start", "State"));
        assertFalse(GameTrOfflineText.isNearDuplicate("Where are you going?", "I found the rusted key."));
    }
}
