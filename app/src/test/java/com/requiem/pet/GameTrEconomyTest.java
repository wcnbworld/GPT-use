package com.requiem.pet;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.requiem.pet.GameTrPolicy.useVision;

public class GameTrEconomyTest {
    @Test public void textOnlyNeverUploadsEvenWhenForced(){
        for(int i=0;i<32;i++) assertFalse(useVision("text",(i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0,(i&16)!=0));
    }
    @Test public void smartRequiresUncertainEnglishAndCrop(){
        assertEquals("smart",GameTrPolicy.onlineMode("unknown"));
        assertFalse(useVision("smart",true,true,true,true,true));
        assertFalse(useVision("smart",false,false,true,false,true));
        assertFalse(useVision("smart",false,false,false,true,true));
        assertFalse(useVision("smart",false,false,true,true,false));
        assertTrue(useVision("smart",false,false,true,true,true));
        assertFalse(useVision("quality",false,true,false,false,true));
        assertTrue(useVision("quality",true,true,false,false,true));
    }
    @Test public void onlyCurrentTextInUserMessage() throws Exception {
        org.json.JSONObject body=GameTrPolicy.ocrTextRequest("test","Take the key!");
        assertEquals("Take the key!",body.getJSONArray("messages").getJSONObject(1).getString("content"));
        assertFalse(body.toString().contains("image_url"));
        assertFalse(GameTrPolicy.visionRequest("test","a").toString().contains("上一条"));
    }
    @Test public void mixedMenuAndCachedRows(){
        GameTrSession s=new GameTrSession();
        s.select("game");
        s.remember("Golden bridge","金桥");
        assertEquals("开始\n金桥",s.knownRows("Start\nGolden bridge"));
        assertNull(s.knownRows("Start\nGolden gate"));
        s.select("other");
        assertNull(s.knownRows("Start\nGolden bridge"));
    }
}
