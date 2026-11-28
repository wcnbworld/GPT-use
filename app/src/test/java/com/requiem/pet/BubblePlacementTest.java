package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class BubblePlacementTest {
    @Test public void firstReplyIsAnchoredAbovePet() {
        assertArrayEquals(new int[] {175, 392},
            BubblePlacement.calculate(1080, 1920, 240, 500, 120, 132, 250, 100, 8));
    }

    @Test public void topEdgePlacesBubbleBelowPet() {
        assertArrayEquals(new int[] {175, 140},
            BubblePlacement.calculate(1080, 1920, 240, 0, 120, 132, 250, 100, 8));
    }

    @Test public void bottomEdgePlacesBubbleAbovePet() {
        assertArrayEquals(new int[] {175, 1680},
            BubblePlacement.calculate(1080, 1920, 240, 1788, 120, 132, 250, 100, 8));
    }

    @Test public void sideEdgesKeepEntireBubbleVisible() {
        assertArrayEquals(new int[] {0, 392},
            BubblePlacement.calculate(1080, 1920, 0, 500, 120, 132, 250, 100, 8));
        assertArrayEquals(new int[] {830, 392},
            BubblePlacement.calculate(1080, 1920, 960, 500, 120, 132, 250, 100, 8));
    }

    @Test public void draggingMovesTheAnchorAndResizingMovesItsCenter() {
        int[] before = BubblePlacement.calculate(1080, 1920, 240, 500, 120, 132, 250, 100, 8);
        int[] moved = BubblePlacement.calculate(1080, 1920, 400, 700, 120, 132, 250, 100, 8);
        assertEquals(160, moved[0] - before[0]);
        assertEquals(200, moved[1] - before[1]);
        assertArrayEquals(new int[] {435, 592},
            BubblePlacement.calculate(1080, 1920, 400, 700, 320, 352, 250, 100, 8));
    }

    @Test public void measuredTextHeightDeterminesWhichSideFits() {
        assertArrayEquals(new int[] {175, 102},
            BubblePlacement.calculate(1080, 1920, 240, 210, 120, 132, 250, 100, 8));
        assertArrayEquals(new int[] {175, 350},
            BubblePlacement.calculate(1080, 1920, 240, 210, 120, 132, 250, 260, 8));
    }

    @Test public void tightLandscapeUsesRoomierSideAndClamps() {
        assertArrayEquals(new int[] {875, 140},
            BubblePlacement.calculate(1920, 320, 940, 80, 120, 132, 250, 180, 8));
        assertArrayEquals(new int[] {875, 0},
            BubblePlacement.calculate(1920, 320, 940, 160, 120, 132, 250, 180, 8));
    }

    @Test public void tinyDisplayNeverProducesNegativeCoordinates() {
        assertArrayEquals(new int[] {0, 0},
            BubblePlacement.calculate(180, 160, 0, 0, 120, 132, 250, 260, 8));
    }

    @Test public void pointerFacesPetAboveAndBelowBubble() {
        assertFalse(BubblePlacement.pointsUp(392, 100, 500, 132));
        assertTrue(BubblePlacement.pointsUp(140, 100, 0, 132));
    }

    @Test public void pointerTracksPetWhenBubbleIsClampedToScreenEdge() {
        assertEquals(60, BubblePlacement.pointerX(60, 0, 250, 20));
        assertEquals(190, BubblePlacement.pointerX(1020, 830, 250, 20));
        assertEquals(125, BubblePlacement.pointerX(300, 175, 250, 20));
        assertEquals(20, BubblePlacement.pointerX(0, 0, 250, 20));
        assertEquals(230, BubblePlacement.pointerX(1080, 830, 250, 20));
        assertEquals(15, BubblePlacement.pointerX(100, 0, 30, 20));
    }
}
