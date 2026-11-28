package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;

public class StreamBubbleStateTest {
    @Test public void dismissingSearchOrDraftKeepsFinalResultVisible(){
        StreamBubbleState state=new StreamBubbleState();
        assertTrue(state.preview(1));state.dismiss();
        assertFalse(state.preview(1));assertTrue(state.complete(1));
        assertFalse(state.preview(1));
    }
    @Test public void laterRequestResetsPreviewAndOldUpdatesCannotReplaceIt(){
        StreamBubbleState state=new StreamBubbleState();
        assertTrue(state.preview(1));state.dismiss();
        assertTrue(state.preview(2));assertFalse(state.preview(1));assertFalse(state.complete(1));
        assertTrue(state.complete(2));assertFalse(state.preview(2));
    }
    @Test public void finalWithoutPreviewAndRepeatedLocalReceiptsStillDisplay(){
        StreamBubbleState state=new StreamBubbleState();
        assertTrue(state.complete(0));assertTrue(state.complete(0));
        assertFalse(state.preview(0));assertTrue(state.preview(1));assertTrue(state.complete(1));
    }
}
