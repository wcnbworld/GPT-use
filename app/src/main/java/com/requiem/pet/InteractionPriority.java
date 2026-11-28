package com.requiem.pet;
import java.util.*;
/** Renewable input leases expire if a UI closes without releasing them. */
final class InteractionPriority {
    private final Map<String,Long> inputs=new HashMap<>();private long manualUntil;
    synchronized void input(String source,boolean active,long now){if(active)inputs.put(source,now+15000);else inputs.remove(source);}
    synchronized void manual(long now){manualUntil=now+8000;}
    synchronized boolean blocked(long now){inputs.values().removeIf(expiry->expiry<=now);return !inputs.isEmpty()||now<manualUntil;}
}
