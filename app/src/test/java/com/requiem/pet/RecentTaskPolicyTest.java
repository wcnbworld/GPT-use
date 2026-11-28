package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class RecentTaskPolicyTest {
    @Test public void exactAppLabelsNeverMatchSimilarAppsOrArbitraryPageText(){
        assertTrue(RecentTaskPolicy.label("微信","微信"));assertTrue(RecentTaskPolicy.label("微信，已锁定","微信"));
        assertFalse(RecentTaskPolicy.label("企业微信","微信"));assertFalse(RecentTaskPolicy.label("微信支付","微信"));assertFalse(RecentTaskPolicy.label("关闭微信","微信"));
        assertTrue(RecentTaskPolicy.cardId("com.miui.home:id/task_view"));assertFalse(RecentTaskPolicy.cardId("com.miui.home:id/clear_all_tasks"));assertFalse(RecentTaskPolicy.cardId("com.miui.home:id/task_title"));
        assertFalse(RecentTaskPolicy.host("com.tencent.mm"));assertTrue(RecentTaskPolicy.host("com.miui.home"));
    }
    @Test public void lockedAndDismissControlsCannotBeConfusedWithClearAll(){
        assertTrue(RecentTaskPolicy.locked("已锁定"));assertTrue(RecentTaskPolicy.locked("Unlock"));assertTrue(RecentTaskPolicy.locked("Locked"));
        assertFalse(RecentTaskPolicy.locked("Unlocked"));assertFalse(RecentTaskPolicy.locked("未锁定"));
        assertTrue(RecentTaskPolicy.dismissal("关闭"));assertTrue(RecentTaskPolicy.dismissal("Dismiss task"));assertFalse(RecentTaskPolicy.dismissal("清空全部"));assertFalse(RecentTaskPolicy.dismissal("关闭所有应用"));
    }
    @Test public void miuiHorizontalAndVerticalLayoutsUseDifferentRemovalGestures(){
        RecentTaskPolicy.Box target=new RecentTaskPolicy.Box(80,300,480,1100),right=new RecentTaskPolicy.Box(580,300,980,1100),lower=new RecentTaskPolicy.Box(80,1200,480,2000);
        float[] horizontal=RecentTaskPolicy.gesture("com.miui.home",target,Arrays.asList(target,right),1080,2400);
        assertEquals(horizontal[0],horizontal[2],0);assertTrue(horizontal[3]<horizontal[1]);
        float[] grid=RecentTaskPolicy.gesture("com.miui.home",target,Arrays.asList(target,right,lower),1080,2400);
        assertEquals(grid[1],grid[3],0);assertTrue(grid[2]<grid[0]);
        float[] other=RecentTaskPolicy.gesture("com.miui.home",right,Arrays.asList(target,right,lower),1080,2400);assertTrue(other[2]>other[0]);
    }
    @Test public void unknownLayoutAndFullScreenNodesNeverAuthorizeBlindSwiping(){
        RecentTaskPolicy.Box target=new RecentTaskPolicy.Box(80,300,480,1100);
        for(String host:new String[]{"com.miui.home","com.android.launcher3","untrusted"}){
            try{RecentTaskPolicy.gesture(host,target,Collections.singletonList(target),1080,2400);fail();}catch(IllegalArgumentException expected){}
        }
        assertFalse(new RecentTaskPolicy.Box(0,0,1080,2400).usable(1080,2400));assertFalse(new RecentTaskPolicy.Box(-10,0,400,1000).usable(1080,2400));
    }
}
