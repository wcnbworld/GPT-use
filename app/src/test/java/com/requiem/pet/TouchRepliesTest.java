package com.requiem.pet;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class TouchRepliesTest {
    @Test public void repeatedTouchesNeverReuseTheLastFiveLines() {
        TouchReplies replies = new TouchReplies(new Random(17), Collections.emptyList());
        ArrayDeque<String> recent = new ArrayDeque<>(); HashSet<String> unique = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String line = replies.next(false, 12);
            assertFalse(line.isEmpty()); assertFalse(recent.contains(line)); unique.add(line);
            recent.addLast(line); if (recent.size() > 5) recent.removeFirst();
        }
        assertTrue(unique.size() >= 12);
    }
    @Test public void savedRecentLinesRemainExcludedAfterRestart() {
        TouchReplies replies = new TouchReplies(new Random(4), Collections.emptyList());
        for (int i = 0; i < 5; i++) replies.next(false, 12);
        TouchReplies restarted = new TouchReplies(new Random(4), replies.recent());
        assertFalse(replies.recent().contains(restarted.next(false, 12)));
    }
    @Test public void daytimeClicksExcludeFortyRecentLinesEvenWithIdleRotationAndRestart(){
        TouchReplies replies=new TouchReplies(new Random(47),Collections.emptyList());
        ArrayDeque<String> recent=new ArrayDeque<>();
        for(int i=0;i<500;i++){
            if(i==170)replies=new TouchReplies(new Random(47),replies.recent());
            String line=replies.next(false,12);assertFalse(recent.contains(line));
            recent.addLast(line);while(recent.size()>40)recent.removeFirst();
            if(i%3==0)replies.idle(false,12);
        }
    }
    @Test public void idleAndNightContinueRotatingAfterExhaustion(){
        TouchReplies replies=new TouchReplies(new Random(9),Collections.emptyList());
        for(boolean night:new boolean[]{false,true}){
            ArrayDeque<String> recent=new ArrayDeque<>();int limit=night?9:24;
            for(int i=0;i<120;i++){
                String line=replies.idle(false,night?0:12);assertFalse(recent.contains(line));
                recent.addLast(line);while(recent.size()>limit)recent.removeFirst();
            }
        }
    }
    @Test public void nightAndFocusSelectionsDoNotBorrowDaytimeLines(){
        TouchReplies replies=new TouchReplies(new Random(15),Collections.emptyList());
        HashSet<String> day=new HashSet<>();for(int i=0;i<200;i++)day.add(replies.next(false,12));
        for(int i=0;i<100;i++){assertFalse(day.contains(replies.next(false,0)));assertFalse(day.contains(replies.next(true,12)));}
        assertTrue(replies.recent().size()<=LocalSayings.HISTORY);
    }
    @Test public void focusAndNightHaveDifferentLinesAndStillAvoidRecentRepeats() {
        TouchReplies replies = new TouchReplies(new Random(8), Collections.emptyList());
        HashSet<String> focused = new HashSet<>();
        for (int i = 0; i < 8; i++) focused.add(replies.next(true, 12));
        assertTrue(focused.size() >= 6);
        ArrayDeque<String> recent = new ArrayDeque<>();
        for (int i = 0; i < 20; i++) {
            String line = replies.next(false, 0);
            assertFalse(focused.contains(line)); assertFalse(recent.contains(line));
            recent.addLast(line); if (recent.size() > 5) recent.removeFirst();
        }
    }
}
