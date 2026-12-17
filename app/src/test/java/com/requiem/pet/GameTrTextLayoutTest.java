package com.requiem.pet;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class GameTrTextLayoutTest {
    @Test
    public void mergesWrappedSentenceInSameDialogueBox() {
        GameTrTextLayout.Line l1 = new GameTrTextLayout.Line("i am", 100, 500, 220, 532);
        GameTrTextLayout.Line l2 = new GameTrTextLayout.Line("gemini", 100, 540, 260, 572);
        assertEquals("i am gemini", GameTrTextLayout.mergeBlocks(Collections.singletonList(Arrays.asList(l1, l2))));
    }

    @Test
    public void mergesHyphenatedWordWrapWithoutSpace() {
        GameTrTextLayout.Line l1 = new GameTrTextLayout.Line("You found a com-", 80, 400, 320, 430);
        GameTrTextLayout.Line l2 = new GameTrTextLayout.Line("puter on the desk.", 80, 438, 300, 468);
        assertEquals("You found a computer on the desk.", GameTrTextLayout.mergeBlocks(Collections.singletonList(Arrays.asList(l1, l2))));
    }

    @Test
    public void keepsSeparateBlocksAndMenuButtonsApart() {
        GameTrTextLayout.Line b1 = new GameTrTextLayout.Line("Start", 100, 100, 180, 130);
        GameTrTextLayout.Line b2 = new GameTrTextLayout.Line("Options", 100, 145, 200, 175);
        GameTrTextLayout.Line b3 = new GameTrTextLayout.Line("Exit", 100, 190, 160, 220);
        assertEquals("Start\nOptions\nExit", GameTrTextLayout.mergeBlocks(Collections.singletonList(Arrays.asList(b1, b2, b3))));

        GameTrTextLayout.Line top = new GameTrTextLayout.Line("Quest Log", 50, 40, 200, 70);
        GameTrTextLayout.Line bottom = new GameTrTextLayout.Line("Talk to the guard.", 80, 700, 380, 730);
        assertEquals("Quest Log\nTalk to the guard.", GameTrTextLayout.mergeBlocks(Arrays.asList(
            Collections.singletonList(top),
            Collections.singletonList(bottom)
        )));
    }

    @Test
    public void mergesCenteredDialogueLinesWithLargeGapSplit() {
        GameTrTextLayout.Line l1 = new GameTrTextLayout.Line("Press E to open", 200, 600, 440, 630);
        GameTrTextLayout.Line l2 = new GameTrTextLayout.Line("the locked door.", 220, 638, 420, 668);
        assertEquals("Press E to open the locked door.", GameTrTextLayout.mergeBlocks(Collections.singletonList(Arrays.asList(l1, l2))));

        GameTrTextLayout.Line s1 = new GameTrTextLayout.Line("First sentence.", 100, 500, 340, 530);
        GameTrTextLayout.Line s2 = new GameTrTextLayout.Line("Second sentence.", 100, 570, 350, 600);
        assertEquals("First sentence.\nSecond sentence.", GameTrTextLayout.mergeBlocks(Collections.singletonList(Arrays.asList(s1, s2))));
    }

    @Test
    public void mergesPlainTextFallbackAndRespectsSpeakerLabels() {
        assertEquals("i am gemini", GameTrTextLayout.mergePlainText("i am \n gemini"));
        assertEquals("You found a computer.", GameTrTextLayout.mergePlainText("You found a com-\nputer."));
        assertEquals("Alice: Wait here.\nBob: Okay!", GameTrTextLayout.mergePlainText("Alice: Wait here.\nBob: Okay!"));
    }
}
