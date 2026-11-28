package com.requiem.pet;
import org.json.*;

/** Once per power/discharge cycle; pending reminders are validated again before display. */
final class BatteryReminderPolicy {
    enum Event {NONE,PLUGGED,FULL,LOW}
    private boolean initialized,wasPlugged,fullIssued,lowIssued;private boolean baseline=true;
    private int percent=-1;private boolean plugged,full;private Event pending=Event.NONE;private long readyAt,expires;
    BatteryReminderPolicy(String state){try{JSONObject s=new JSONObject(state);initialized=s.optBoolean("initialized");wasPlugged=s.optBoolean("plugged");fullIssued=s.optBoolean("fullIssued");lowIssued=s.optBoolean("lowIssued");}catch(Exception ignored){}}
    void observe(int level,boolean connected,boolean complete,int threshold,long now,boolean plugOn,boolean fullOn,boolean lowOn){
        if(level<0||level>100){pending=Event.NONE;return;}
        percent=level;plugged=connected;full=complete||level==100;
        if(baseline){baseline=false;if(!initialized||wasPlugged!=connected){fullIssued=connected&&full;lowIssued=!connected&&level<=threshold;}else{fullIssued|=connected&&full;lowIssued|=!connected&&level<=threshold;}initialized=true;wasPlugged=connected;return;}
        boolean newPlug=connected&&!wasPlugged;
        if(newPlug||!connected)fullIssued=false;
        if(connected||level>=threshold+5)lowIssued=false;
        Event next=Event.NONE;
        if(newPlug&&plugOn)next=Event.PLUGGED;
        if(connected&&full&&!fullIssued){fullIssued=true;if(fullOn)next=Event.FULL;}
        if(!connected&&level<=threshold&&!lowIssued){lowIssued=true;if(lowOn)next=Event.LOW;}
        wasPlugged=connected;
        if(!valid(pending,threshold,plugOn,fullOn,lowOn))pending=Event.NONE;
        if(next!=Event.NONE){pending=next;readyAt=now+3000;expires=now+600000;}
    }
    private boolean valid(Event event,int threshold,boolean plugOn,boolean fullOn,boolean lowOn){return event==Event.PLUGGED?plugOn&&plugged&&!full:event==Event.FULL?fullOn&&plugged&&full:event==Event.LOW&&lowOn&&!plugged&&percent<=threshold;}
    Event take(long now,boolean allowed,int threshold,boolean plugOn,boolean fullOn,boolean lowOn){
        if(pending!=Event.NONE&&(now>expires||!valid(pending,threshold,plugOn,fullOn,lowOn)))pending=Event.NONE;
        if(!allowed||pending==Event.NONE||now<readyAt)return Event.NONE;
        Event result=pending;pending=Event.NONE;return result;
    }
    void clearPending(){pending=Event.NONE;}
    void thresholdChanged(int level,boolean connected,int threshold){if(level>=0&&level<=100)lowIssued=!connected&&level<=threshold;}
    String text(Event event){return event==Event.PLUGGED?"已接通电源，当前电量"+percent+"%。":event==Event.FULL?"电量已充满。":event==Event.LOW?"电量剩余"+percent+"%，记得找个方便的时候充电。":"";}
    String encode(){return JsonData.object("initialized",initialized,"plugged",wasPlugged,"fullIssued",fullIssued,"lowIssued",lowIssued).toString();}
}
