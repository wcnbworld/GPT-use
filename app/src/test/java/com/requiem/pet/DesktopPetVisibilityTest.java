package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;

public class DesktopPetVisibilityTest {
    @Test public void enabledVerifiedHomeShowsOverlay() {
        assertTrue(DesktopPetVisibility.show(true,true,false,false,true,false));
    }
    @Test public void disabledNeverShows() {
        assertFalse(DesktopPetVisibility.show(false,true,false,false,true,false));
    }
    @Test public void appAndUnknownWindowsHideOverlay() {
        assertFalse(DesktopPetVisibility.show(true,true,false,false,false,false));
        assertFalse(DesktopPetVisibility.show(true,true,false,true,true,false));
    }
    @Test public void lockAndScreenOffHideOverlay() {
        assertFalse(DesktopPetVisibility.show(true,true,true,false,true,false));
        assertFalse(DesktopPetVisibility.show(true,false,false,false,true,false));
    }
    @Test public void recentsHidesEvenWhenHostedByLauncher() {
        assertFalse(DesktopPetVisibility.show(true,true,false,false,true,true));
    }
    @Test public void recognizesRecentsWithoutRejectingNormalHome() {
        assertTrue(DesktopPetVisibility.recents("com.miui.home.recents.RecentsActivity"));
        assertTrue(DesktopPetVisibility.recents("Overview"));
        assertTrue(DesktopPetVisibility.recents("最近任务"));
        assertFalse(DesktopPetVisibility.recents("com.miui.home.launcher.Launcher"));
        assertFalse(DesktopPetVisibility.recents(null));
    }
}
