package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class WakeGreetingFlowTest {
 static final class Clock implements WakeGreetingFlow.Timer {
  long now;final TreeMap<Long,List<Runnable>> events=new TreeMap<>();
  public void after(long delay,Runnable action){events.computeIfAbsent(now+delay,k->new ArrayList<>()).add(action);}
  public void clear(){events.clear();}
  void advance(long delta){long end=now+delta;while(!events.isEmpty()&&events.firstKey()<=end){Map.Entry<Long,List<Runnable>> entry=events.pollFirstEntry();now=entry.getKey();for(Runnable r:entry.getValue())r.run();}now=end;}
 }
 static final class Player implements WakeGreetingFlow.Player {
  boolean playing;Runnable callback;int stops;
  public void play(Runnable finished){playing=true;callback=finished;}
  public void stop(){playing=false;stops++;}
 }
 @Test public void recognitionWaitsForSpeechCompletionAndTailDrain(){Clock clock=new Clock();Player p=new Player();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(p,clock,()->{assertFalse(p.playing);listens[0]++;});flow.start();clock.advance(1000);assertEquals(0,listens[0]);p.callback.run();assertFalse(p.playing);clock.advance(299);assertEquals(0,listens[0]);clock.advance(1);assertEquals(1,listens[0]);clock.advance(10000);assertEquals(1,listens[0]);}
 @Test public void missingEngineOrStalledCallbackTimesOutAndStillListensExactlyOnce(){Clock clock=new Clock();Player p=new Player();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(p,clock,()->listens[0]++);flow.start();Runnable late=p.callback;clock.advance(6000);assertFalse(p.playing);assertEquals(0,listens[0]);late.run();clock.advance(300);assertEquals(1,listens[0]);late.run();clock.advance(10000);assertEquals(1,listens[0]);}
 @Test public void cancellationDuringInitializationRejectsLateCompletion(){Clock clock=new Clock();Player p=new Player();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(p,clock,()->listens[0]++);flow.start();Runnable late=p.callback;flow.cancel();late.run();clock.advance(20000);assertFalse(p.playing);assertEquals(0,listens[0]);}
 @Test public void goingToBackgroundDuringDrainDoesNotStartMicrophone(){Clock clock=new Clock();Player p=new Player();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(p,clock,()->listens[0]++);flow.start();p.callback.run();clock.advance(150);flow.cancel();clock.advance(10000);assertEquals(0,listens[0]);}
 @Test public void restartedGreetingRejectsOldEngineCallback(){Clock clock=new Clock();Player p=new Player();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(p,clock,()->listens[0]++);flow.start();Runnable old=p.callback;flow.start();old.run();clock.advance(300);assertTrue(p.playing);assertEquals(0,listens[0]);p.callback.run();clock.advance(300);assertEquals(1,listens[0]);}
 @Test public void synchronousFailureCanFallThroughWithoutWaitingSixSeconds(){Clock clock=new Clock();int[] listens={0};WakeGreetingFlow flow=new WakeGreetingFlow(new WakeGreetingFlow.Player(){public void play(Runnable done){done.run();}public void stop(){}},clock,()->listens[0]++);flow.start();clock.advance(300);assertEquals(1,listens[0]);}
 @Test public void timeoutCanReportFailureAndCompleteReentrantlyWithoutDoubleListening(){Clock clock=new Clock();int[] outcomes={0,0};Runnable[] done={null};WakeGreetingFlow flow=new WakeGreetingFlow(new WakeGreetingFlow.Player(){public void play(Runnable callback){done[0]=callback;}public void stop(){}public void timeout(){outcomes[0]++;done[0].run();}},clock,()->outcomes[1]++);flow.start();clock.advance(6300);assertEquals(1,outcomes[0]);assertEquals(1,outcomes[1]);clock.advance(10000);assertEquals(1,outcomes[1]);}
}
