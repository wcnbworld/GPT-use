package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class CountdownNoticeTest {
 @Test public void notificationDeadlineUsesRemainingMonotonicTime(){CountdownNotice s=CountdownNotice.at(151000,1000,1000000);assertTrue(s.running);assertEquals(150000,s.remaining);assertEquals(1150000,s.when);}
 @Test public void wallClockChangeDoesNotChangeRemaining(){CountdownNotice a=CountdownNotice.at(151000,1000,1000000),b=CountdownNotice.at(151000,1000,9000000);assertEquals(a.remaining,b.remaining);assertEquals(8000000,b.when-a.when);}
 @Test public void backgroundRecreationDoesNotRestartDuration(){CountdownNotice s=CountdownNotice.at(151000,121000,1000000);assertEquals(30000,s.remaining);assertEquals(1030000,s.when);}
 @Test public void overdueAndMissingNeverCreateRunningNotice(){for(long due:new long[]{0,-1,1000,900}){CountdownNotice s=CountdownNotice.at(due,1000,2000);assertFalse(s.running);assertEquals(0,s.remaining);}}
 @Test public void oldCancelActionCannotCancelReplacement(){assertFalse(CountdownNotice.same(7,6,1000));assertTrue(CountdownNotice.same(7,7,1000));assertFalse(CountdownNotice.same(7,7,0));}
 @Test public void rebootCannotReuseOldElapsedDeadline(){assertFalse(CountdownNotice.sameBoot(3,4));assertTrue(CountdownNotice.sameBoot(4,4));assertTrue(CountdownNotice.sameBoot(-1,4));}
}
