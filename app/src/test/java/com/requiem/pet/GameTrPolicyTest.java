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

    @Test public void fineGridDetectsTinyDialogueTextChangesAndIgnoresMaskedPetBubble() {
        byte[] base = new byte[GameTrPolicy.FINE_COLS * GameTrPolicy.FINE_ROWS];
        byte[] same = base.clone();
        assertFalse(GameTrPolicy.fineGridChanged(base, same));

        // Masking a region (e.g. pet bubble appearing) must NOT trigger a change.
        byte[] maskedBubble = base.clone();
        for (int i = 100; i < 400; i++) maskedBubble[i] = -1;
        assertFalse(GameTrPolicy.fineGridChanged(base, maskedBubble));

        // Changing just 8 cells (tiny new English dialogue in same box) MUST trigger.
        byte[] newText = base.clone();
        for (int i = 5000; i < 5008; i++) newText[i] = 15;
        assertTrue(GameTrPolicy.fineGridChanged(base, newText));
    }

    @Test public void eligibleRetriggersWhenSameBoxTextChangesOrShrinks() {
        int[] colors = new int[ScreenChangePolicy.COLUMNS * ScreenChangePolicy.ROWS];
        java.util.Arrays.fill(colors, 0x00808080);
        ScreenChangePolicy.Signature sig = new ScreenChangePolicy.Signature(1080, 2400, colors);
        GameTrPolicy policy = new GameTrPolicy();
        assertFalse(policy.eligible(1000L, sig, "img:1", true, false, "game", false));
        assertTrue(policy.eligible(1250L, sig, "img:1", true, false, "game", false));
        policy.attempted(1250L, 1);
        policy.completed(1300L, sig, "img:1", 1, true);
        // Same frame stays silent.
        assertFalse(policy.eligible(2500L, sig, "img:1", true, false, "game", false));
        // Same dialogue box position, only text changed (different imageKey) MUST trigger.
        assertFalse(policy.eligible(2600L, sig, "img:2", true, false, "game", false));
        assertTrue(policy.eligible(2850L, sig, "img:2", true, false, "game", false));
    }

    @Test public void eligibleTriggersDespiteContinuousBackgroundAnimation() {
        int[] colors = new int[ScreenChangePolicy.COLUMNS * ScreenChangePolicy.ROWS];
        java.util.Arrays.fill(colors, 0x00808080);
        ScreenChangePolicy.Signature sig = new ScreenChangePolicy.Signature(1080, 2400, colors);
        GameTrPolicy policy = new GameTrPolicy();
        // Blinking cursor / animated background changes imageKey every 200ms:
        assertFalse(policy.eligible(1000L, sig, "anim:1", true, false, "game", false));
        assertFalse(policy.eligible(1200L, sig, "anim:2", true, false, "game", false));
        assertFalse(policy.eligible(1400L, sig, "anim:3", true, false, "game", false));
        // Once MAX_SETTLE_WAIT_MS (650ms) elapses, MUST trigger instead of starving forever!
        assertTrue(policy.eligible(1700L, sig, "anim:4", true, false, "game", false));
    }
}
