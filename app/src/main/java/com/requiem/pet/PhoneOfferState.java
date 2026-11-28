package com.requiem.pet;

import java.util.*;
import org.json.*;

/** Volatile, expiring one-use offers. A model reply or a supplied command is never executable here. */
final class PhoneOfferState {
    private static final long TTL=5*60*1000L;
    private long created;private String reply="";
    private final LinkedHashMap<String,PhoneIntent.Action> pending=new LinkedHashMap<>();
    synchronized void clear(){pending.clear();reply="";}
    synchronized void offer(PhoneIntent.Proposal proposal,long now){clear();created=now;reply=proposal.reply;for(PhoneIntent.Action a:proposal.actions)pending.put(UUID.randomUUID().toString(),a);}
    private void expire(long now){if(now<created||now-created>=TTL)clear();}
    synchronized JSONArray snapshot(long now){expire(now);JSONArray result=new JSONArray();for(Map.Entry<String,PhoneIntent.Action> entry:pending.entrySet())result.put(JsonData.object("id",entry.getKey(),"label",entry.getValue().label));return result;}
    synchronized JSONArray forReply(String text,long now){return reply.equals(text)?snapshot(now):new JSONArray();}
    synchronized String take(String id,long now){expire(now);PhoneIntent.Action action=pending.get(id);if(action==null)throw new IllegalArgumentException("这个设置建议已过期或已处理，请重新说一下需求");clear();return action.command;}
}
