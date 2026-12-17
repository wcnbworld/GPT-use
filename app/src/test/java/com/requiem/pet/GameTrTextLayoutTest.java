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

    private static GameTrTextLayout.Line line(String text,int left,int top,int width) {
        return new GameTrTextLayout.Line(text,left,top,left+width,top+24);
    }
    private static String layout(GameTrTextLayout.Line... lines) {
        java.util.List<java.util.List<GameTrTextLayout.Line>> blocks=new java.util.ArrayList<>();
        for(GameTrTextLayout.Line l:lines) blocks.add(Collections.singletonList(l));
        return GameTrTextLayout.mergeBlocks(blocks);
    }

    @Test public void reconstructsOutOfOrderSpeechAndOptions() {
        assertEquals("Alice: I never thought that we would meet again in this place.\nYes\nNo\nMaybe later\nPress E to continue",
            layout(line("HP 100/100",0,0,100),line("Gold 500",600,0,90),
                line("place.",100,190,66),line("Alice",100,100,80),
                line("I never thought that we",100,130,260),line("would meet again in this",100,160,280),
                line("No",100,250,32),line("Yes",100,220,46),line("Maybe later",100,280,128),
                line("Press E to continue",100,310,220)));
    }

    @Test public void separatesColumnsAndCompletedSentences() {
        assertEquals("I want to go home.\nYou must find the key.",layout(
            line("I want to",10,10,120),line("You must",400,10,110),
            line("go home.",10,40,110),line("find the key.",400,40,158)));
        assertEquals("Hello.\nGoodbye.",layout(line("Hello.",10,10,120),line("Goodbye.",10,40,120)));
        assertEquals("Yes\nNo",layout(line("No",58,10,40),line("Yes",10,11,40)));
    }

    @Test public void arrowSelectionDoesNotChangeMenuText() {
        String merged=layout(line("→ Yes",20,30,80),line("▶ No",20,60,80),line("→ Maybe later",20,90,180));
        assertEquals("Yes\nNo\nMaybe later",GameTrPolicy.extractEnglishLines(merged));
    }

    @Test public void repairsSplitAndGluedWords() {
        assertEquals("This is a beautiful place.",layout(line("This is a beauti-",20,0,180),line("ful place.",20,28,120)));
        assertEquals("I can't believe it!",layout(line("Ican'tbelieveit!",0,0,160)));
        assertEquals("I want to go home.",layout(line("go home.",120,1,120),line("I want to",10,0,100)));
    }

    @Test public void weakReadRequiresSameAreaAndRecentAgreement() {
        GameTrScene scene=new GameTrScene();
        assertFalse(scene.confirmWeak("Go home.",true,50,60,12,100));
        assertFalse(scene.confirmWeak("Go horne.",true,51,61,12,400));
        assertTrue(scene.confirmWeak("Go home.",true,50,60,12,600));
        assertFalse(scene.confirmWeak("Go home.",true,50,300,12,700));
        assertFalse(scene.confirmWeak("Go home.",true,50,300,12,2500));
    }
}
