package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class AppearanceTest {
    @Test public void legacyQKeysStayUnchangedAndNormalKeysAreSeparate() {
        for (String action : new String[]{"idle","walk","touch","feed","sleep","happy","drag","focus"}) {
            assertEquals(action, Appearance.key("q", action));
            assertEquals("normal:" + action, Appearance.key("normal", action));
            assertNotEquals(Appearance.key("q", action), Appearance.key("normal", action));
        }
    }
    @Test public void togglingIsReversibleAndUnknownSavedValueRecoversToQ() {
        assertEquals("normal", Appearance.toggle("q")); assertEquals("q", Appearance.toggle("normal"));
        assertEquals("q", Appearance.normalize("old")); assertFalse(Appearance.valid("../normal"));
    }
    @Test(expected=IllegalArgumentException.class) public void invalidPackCannotWriteIntoQ() { Appearance.key("other", "idle"); }
    @Test(expected=IllegalArgumentException.class) public void invalidActionCannotTargetSettings() { Appearance.key("q", "revision"); }
    @Test public void fullBodyUsesIndependentProportions() { assertEquals(140.8f, Appearance.height(128, "q"), .01f); assertEquals(211.2f, Appearance.height(128, "normal"), .01f); }
}
