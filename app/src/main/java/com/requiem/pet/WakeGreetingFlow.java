package com.requiem.pet;
/** Serial greeting -> drain -> listening handoff. Timer and callbacks share one thread. */
final class WakeGreetingFlow {
    interface Player {void play(Runnable finished);void stop();default void timeout(){}}
    interface Timer {void after(long millis,Runnable action);void clear();}
    private final Player player;private final Timer timer;private final Runnable listen;
    private int generation;private boolean active,settling;
    WakeGreetingFlow(Player player,Timer timer,Runnable listen){this.player=player;this.timer=timer;this.listen=listen;}
    void start(){cancel();active=true;final int ticket=generation;timer.after(6000,()->{if(active&&!settling&&ticket==generation){player.timeout();finish(ticket);}});player.play(()->finish(ticket));}
    private void finish(int ticket){
        if(!active||settling||ticket!=generation)return;
        settling=true;timer.clear();player.stop();
        timer.after(300,()->{if(!active||ticket!=generation)return;active=false;settling=false;listen.run();});
    }
    void cancel(){generation++;active=false;settling=false;timer.clear();player.stop();}
}
