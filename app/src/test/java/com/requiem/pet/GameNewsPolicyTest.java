package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class GameNewsPolicyTest {
    private ForegroundContext.Info app(String source){return new ForegroundContext.Info("ready",source,"com.example.game","游戏");}
    @Test public void confirmedSystemCategoryOrManualChoiceStopsNews(){
        assertTrue(GameNewsPolicy.blocked(true,app("root"),true,Collections.emptySet()));
        assertTrue(GameNewsPolicy.blocked(true,app("window"),false,Collections.singleton("com.example.game")));
        assertFalse(GameNewsPolicy.blocked(false,app("root"),true,Collections.singleton("com.example.game")));
    }
    @Test public void cachedIdentityAndUnknownScreensNeverPretendToBeConfirmedGame(){
        assertFalse(GameNewsPolicy.blocked(true,app("cached"),true,Collections.singleton("com.example.game")));
        assertFalse(GameNewsPolicy.blocked(true,ForegroundContext.unknown("permission"),false,Collections.emptySet()));
        assertFalse(GameNewsPolicy.blocked(true,null,false,Collections.emptySet()));
    }
    @Test public void leavingGameImmediatelyAllowsOriginalNewsSchedule(){
        Set<String> selected=Collections.singleton("com.example.game");
        assertTrue(GameNewsPolicy.blocked(true,app("root"),false,selected));
        ForegroundContext.Info home=new ForegroundContext.Info("ready","window","com.miui.home","桌面");
        assertFalse(GameNewsPolicy.blocked(true,home,false,selected));
        assertFalse(GameNewsPolicy.blocked(true,new ForegroundContext.Info("ready","root","com.example.reader","游戏新闻"),false,selected));
    }
}
