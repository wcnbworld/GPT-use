package com.requiem.pet;

import org.junit.Test;

import static org.junit.Assert.*;

public class ReplyPresenceTest {
    @Test public void bubbleAndSpeechKeepTheReplyActiveUntilBothEnd() {
        for (boolean closeBubbleFirst : new boolean[]{true,false}) {
            ReplyPresence presence=new ReplyPresence();
            Object bubble=new Object(), speech=new Object();
            assertTrue(presence.begin(bubble));
            assertFalse(presence.begin(speech));
            assertFalse(presence.end(closeBubbleFirst?bubble:speech));
            assertTrue(presence.active());
            assertTrue(presence.end(closeBubbleFirst?speech:bubble));
            assertFalse(presence.active());
        }
    }

    @Test public void duplicateCallbacksAndOldWindowsCannotEndTheCurrentReply() {
        ReplyPresence presence=new ReplyPresence();
        Object oldBubble=new Object(), newBubble=new Object();
        assertFalse(presence.end(oldBubble));
        assertTrue(presence.begin(oldBubble));
        assertFalse(presence.begin(oldBubble));
        assertTrue(presence.end(oldBubble));
        assertTrue(presence.begin(newBubble));
        assertFalse(presence.end(oldBubble));
        assertTrue(presence.active());
        assertTrue(presence.end(newBubble));
    }
}
