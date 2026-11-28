package com.requiem.pet;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ScreenChangePolicyTest {
    private int[] screen(int color) {
        int[] colors = new int[ScreenChangePolicy.COLUMNS * ScreenChangePolicy.ROWS];
        Arrays.fill(colors, color); return colors;
    }
    private ScreenChangePolicy.Signature signature(int[] colors) {
        return new ScreenChangePolicy.Signature(720, 1280, colors);
    }
    private ScreenChangePolicy analysed(int[] colors) {
        ScreenChangePolicy policy = new ScreenChangePolicy(); policy.observed(signature(colors)); return policy;
    }
    @Test public void firstCaptureRunsAndIdenticalScreenStaysQuiet() {
        ScreenChangePolicy policy = new ScreenChangePolicy();
        assertFalse(policy.needsAnalysis(null));
        assertTrue(policy.needsAnalysis(signature(screen(0x9988aa))));
        policy.observed(signature(screen(0x9988aa)));
        for (int i = 0; i < 20; i++) assertFalse(policy.needsAnalysis(signature(screen(0x9988aa))));
    }
    @Test public void statusClockBatteryAndNavigationCannotTrigger() {
        int[] colors = screen(0x808080);
        ScreenChangePolicy policy = analysed(colors);
        Arrays.fill(colors, 0, 32 * 3, 0xffffff);
        Arrays.fill(colors, 32 * 46, colors.length, 0x000000);
        assertFalse(policy.needsAnalysis(signature(colors)));
    }
    @Test public void smallNoiseAndTinyBadgesAreIgnored() {
        int[] colors = screen(0x808080);
        ScreenChangePolicy policy = analysed(colors);
        Arrays.fill(colors, 0x838383);
        Arrays.fill(colors, 32 * 20, 32 * 20 + 8, 0xffffff);
        assertFalse(policy.needsAnalysis(signature(colors)));
    }
    @Test public void newAppOrVisiblePanelTriggers() {
        int[] colors = screen(0x808080);
        ScreenChangePolicy policy = analysed(colors);
        Arrays.fill(colors, 32 * 15, 32 * 23, 0xffffff);
        assertTrue(policy.needsAnalysis(signature(colors)));
        assertTrue(policy.needsAnalysis(signature(screen(0x222233))));
    }
    @Test public void gradualChangesAccumulateAgainstLastAnalysedFrame() {
        ScreenChangePolicy policy = analysed(screen(0x808080));
        assertFalse(policy.needsAnalysis(signature(screen(0x838383))));
        // Ignored captures do not replace the reference and hide accumulating differences.
        assertTrue(policy.needsAnalysis(signature(screen(0x888888))));
    }
    @Test public void petMovementAndBubbleDisappearanceAreIgnored() {
        int[] before = screen(0x808080), after = screen(0x808080);
        Arrays.fill(before, 32 * 10, 32 * 20, ScreenChangePolicy.MASKED);
        Arrays.fill(after, 32 * 10, 32 * 20, 0xffffff);
        Arrays.fill(before, 32 * 25, 32 * 32, 0x000000);
        Arrays.fill(after, 32 * 25, 32 * 32, ScreenChangePolicy.MASKED);
        ScreenChangePolicy policy = analysed(before);
        assertFalse(policy.needsAnalysis(signature(after)));
        Arrays.fill(after, 32 * 35, 32 * 40, 0xffffff);
        assertTrue(policy.needsAnalysis(signature(after)));
    }
    @Test public void resetAndRotationPermitFreshAnalysis() {
        int[] colors = screen(0x808080);
        ScreenChangePolicy policy = analysed(colors);
        assertTrue(policy.needsAnalysis(new ScreenChangePolicy.Signature(1280, 720, colors)));
        policy.reset();
        assertTrue(policy.needsAnalysis(signature(colors)));
    }
    @Test public void failedAttemptDoesNotConsumeTheScreenAndSilentSuccessDoes() {
        ScreenChangePolicy policy = new ScreenChangePolicy();
        ScreenChangePolicy.Signature frame = signature(screen(0x808080));
        assertTrue(policy.needsAnalysis(frame));
        // Failure never calls observed; even a [SILENT] successful response does.
        assertTrue(policy.needsAnalysis(frame));
        policy.observed(frame);
        assertFalse(policy.needsAnalysis(frame));
    }
    @Test public void signatureOwnsAnImmutableCopy() {
        int[] colors = screen(0x808080);
        ScreenChangePolicy policy = analysed(colors);
        Arrays.fill(colors, 0xffffff);
        assertFalse(policy.needsAnalysis(signature(screen(0x808080))));
    }
    @Test public void returningToTheSameDesktopDoesNotRepeatItsCommentary() {
        ScreenChangePolicy policy = analysed(screen(0x808080));
        policy.observed(signature(screen(0xffffff)));
        assertFalse(policy.needsAnalysis(signature(screen(0x808080))));
        assertTrue(policy.needsAnalysis(signature(screen(0x222233))));
    }
    @Test public void recentScreenMemoryIsBoundedAndResetClearsAllScreens() {
        ScreenChangePolicy policy = analysed(screen(0));
        int last=0;
        for (int i = 0; i < 24; i++) {last=((i%5*50)<<16)|((i/5*50)<<8)|50;policy.observed(signature(screen(last)));}
        assertTrue(policy.needsAnalysis(signature(screen(0))));
        assertFalse(policy.needsAnalysis(signature(screen(last))));
        policy.reset();
        assertTrue(policy.needsAnalysis(signature(screen(last))));
    }
}
