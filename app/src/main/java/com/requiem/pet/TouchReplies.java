package com.requiem.pet;
import java.util.*;
/** Authored interaction/idle rotation; never invokes a model or claims to see the screen. */
final class TouchReplies {
    private final LocalSayings.Deck deck;
    TouchReplies(Random random,Collection<String> previous){deck=new LocalSayings.Deck(random,previous);}
    String next(boolean focused,int hour){return deck.next(focused?"touch_focus":night(hour)?"touch_night":"touch_day");}
    String idle(boolean focused,int hour){return deck.next(focused?"idle_focus":night(hour)?"idle_night":"idle_day");}
    static boolean night(int hour){return hour>=23||hour<6;}
    List<String> recent(){return deck.recent();}
}
