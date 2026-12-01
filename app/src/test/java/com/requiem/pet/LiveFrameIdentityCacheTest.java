package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveFrameIdentityCacheTest {
    @Test public void unchangedFrameIsVerifiedOnce() {
        LiveFrameIdentityCache<Object> cache = new LiveFrameIdentityCache<>();
        Object frame = new Object();
        assertTrue(cache.matches(frame, 1, () -> true));
        assertTrue(cache.matches(frame, 1, () -> { fail("repeated full-frame verification"); return false; }));
    }
    @Test public void differentImportedFrameCannotReuseTrustedResult() {
        LiveFrameIdentityCache<Object> cache = new LiveFrameIdentityCache<>();
        assertTrue(cache.matches(new Object(), 1, () -> true));
        assertFalse(cache.matches(new Object(), 1, () -> false));
    }
    @Test public void inPlaceFrameChangeInvalidatesTrustedResult() {
        LiveFrameIdentityCache<Object> cache = new LiveFrameIdentityCache<>();
        Object frame = new Object();
        assertTrue(cache.matches(frame, 1, () -> true));
        assertFalse(cache.matches(frame, 2, () -> false));
    }
    @Test public void changedUntrustedFrameCanBeReverified() {
        LiveFrameIdentityCache<Object> cache = new LiveFrameIdentityCache<>();
        Object frame = new Object();
        assertFalse(cache.matches(frame, 1, () -> false));
        assertTrue(cache.matches(frame, 2, () -> true));
    }
    @Test public void releasedReferenceInvalidatesDecisions() {
        LiveFrameIdentityCache<Object> cache = new LiveFrameIdentityCache<>();
        Object frame = new Object();
        assertTrue(cache.matches(frame, 1, () -> true));
        cache.clear();
        assertFalse(cache.matches(frame, 1, () -> false));
    }
}
