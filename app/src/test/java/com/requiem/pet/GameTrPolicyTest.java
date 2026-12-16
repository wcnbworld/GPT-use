package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameTrPolicyTest {
    @Test public void extractsRealEnglishAndFiltersHudNoise() {
        String hudOnly = "HP 120/200\nMP 45\nFPS 60\nLV.12\n9999";
        assertEquals("", GameTrPolicy.extractEnglishLines(hudOnly));

        String dialogue = "HP 80/100\nPress A to open the rusty gate.\nAre you sure you want to continue?";
        String extracted = GameTrPolicy.extractEnglishLines(dialogue);
        assertTrue(extracted.contains("Press A to open the rusty gate."));
        assertTrue(extracted.contains("Are you sure you want to continue?"));
        assertFalse(extracted.contains("HP 80/100"));
    }

    @Test public void cleanTranslationSuppressesSilentAndEmptyReplies() {
        assertEquals("", GameTrPolicy.cleanTranslation("[SILENT]"));
        assertEquals("", GameTrPolicy.cleanTranslation("  [SILENT]  "));
        assertEquals("", GameTrPolicy.cleanTranslation("画面中没有需要翻译的英文"));
        assertEquals("按 A 打开生锈的铁门。", GameTrPolicy.cleanTranslation("```\n按 A 打开生锈的铁门。\n```"));
    }

    @Test public void duplicateDetectionIgnoresMinorPunctuationOrCaseChanges() {
        assertTrue(GameTrPolicy.isDuplicateText("Press A to open!", "press a to open"));
        assertFalse(GameTrPolicy.isDuplicateText("Press A to open", "Press B to cancel"));
    }
}
