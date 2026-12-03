package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class DesktopBubbleLayoutTest {
    @Test public void matchesTheReferenceAreaAndAvoidsPhysicalInsets() {
        assertEquals(new DesktopBubbleLayout.Frame(23,941,530,166),
            DesktopBubbleLayout.frame(576,1280,0,0,24));
        DesktopBubbleLayout.Frame frame = DesktopBubbleLayout.frame(900,420,45,28,65);
        assertTrue(frame.x() >= 45);
        assertTrue(frame.x()+frame.width() <= 900-28);
        assertTrue(frame.y()+frame.height() <= 420-65);
    }

    @Test public void launcherPackageAloneDoesNotQualifyAsHome() {
        String home = "com.miui.home";
        assertTrue(DesktopBubbleLayout.isHome(home,home,true,true,true,"Launcher"));
        assertFalse(DesktopBubbleLayout.isHome(home,"com.example.mail",true,true,true,"Launcher"));
        assertFalse(DesktopBubbleLayout.isHome(home,home,false,true,true,"Launcher"));
        assertFalse(DesktopBubbleLayout.isHome(home,home,true,false,true,"Launcher"));
        assertFalse(DesktopBubbleLayout.isHome(home,home,true,true,false,"Launcher"));
        assertFalse(DesktopBubbleLayout.isHome(home,home,true,true,true,"RecentsActivity"));
        assertFalse(DesktopBubbleLayout.isHome("",home,true,true,true,"Launcher"));
    }
}
