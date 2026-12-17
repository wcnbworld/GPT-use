package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameTrSceneTest {
    private ScreenChangePolicy.Signature frame(int color) {
        int[] pixels=new int[32*48];
        java.util.Arrays.fill(pixels,color);
        return new ScreenChangePolicy.Signature(900,1600,pixels);
    }

    @Test public void croppedAndFullScreensDoNotRetrigger() {
        GameTrScene scene=new GameTrScene();
        scene.observe(frame(0x303030));
        scene.accept("Open the door.\nTake the key!",false);
        for(int i=0;i<10;i++){
            scene.observe(frame(0x313131));
            assertTrue(scene.repeated("Take the key!"));
            assertTrue(scene.repeated("Take the key!\nOpen the door."));
            assertTrue(scene.repeated("Open the door. Take the key!"));
            assertFalse(scene.allowEmptyProbe());
        }
        assertFalse(scene.repeated("Open the door.\nRun!"));
        scene.observe(frame(0xeeeeee));
        assertTrue(scene.allowEmptyProbe());
        assertFalse(scene.repeated("Take the key!"));
    }

    @Test public void emptyReadDoesNotErasePriorOrRepeatVision() {
        GameTrSession s=new GameTrSession();
        s.select("game");
        s.remember("Start","开始");
        s.remember("","","");
        assertTrue(s.unchanged("Start"));
        s.scene.accept("",true);
        assertFalse(s.scene.allowEmptyProbe());
        s.select("other");
        assertTrue(s.scene.allowEmptyProbe());
    }

    @Test public void weakReadRequiresConfirmationAndChangedNumbersPass() {
        GameTrScene scene=new GameTrScene();
        assertFalse(scene.confirmWeak("Level 10!",true));
        assertFalse(scene.confirmWeak("Level 11!",true));
        assertTrue(scene.confirmWeak("Level 11!",true));
        scene.accept("Level 11!",false);
        assertFalse(scene.repeated("Level 10!"));
        assertFalse(scene.repeated("Level 12!"));
    }

    @Test public void shortDialogueSurvivesFiltering(){
        for(String line:new String[]{"No!","Wait!","Why?","Stop!","Go!"})
            assertEquals(line,GameTrPolicy.extractEnglishLines(line));
        assertEquals("",GameTrPolicy.extractEnglishLines("FPS 60\nHP 100"));
    }
}
