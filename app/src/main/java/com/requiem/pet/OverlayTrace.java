package com.requiem.pet;

import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayDeque;

/** Bounded geometry and timing history for the existing local diagnostic export. */
final class OverlayTrace {
    private static final ArrayDeque<JSONObject> events=new ArrayDeque<>();
    static synchronized void record(String event,Object... fields){
        JSONObject row=JsonData.object("atMs",SystemClock.uptimeMillis(),"event",event);
        for(int i=0;i+1<fields.length;i+=2)try{row.put(String.valueOf(fields[i]),fields[i+1]);}
        catch(org.json.JSONException ignored){}
        while(events.size()>=160)events.removeFirst();
        events.addLast(row);
    }
    static synchronized JSONArray snapshot(){return new JSONArray(events);}
}
