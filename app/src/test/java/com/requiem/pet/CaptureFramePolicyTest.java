package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class CaptureFramePolicyTest {
    @Test public void RetainedChatFramesCannotBeAttachedAfterHidingOverlay(){
        assertTrue(CaptureFramePolicy.fresh(100,0)); // unchanged screen without an overlay is still valid
        long hide=9_000_000_000L;
        assertFalse(CaptureFramePolicy.fresh(hide-1,hide));
        assertFalse(CaptureFramePolicy.fresh(0,hide));
        assertFalse(CaptureFramePolicy.fresh(-1,hide));
        assertTrue(CaptureFramePolicy.fresh(hide+500_000_000L,hide));
    }
}
