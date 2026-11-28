package com.requiem.pet;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Each audio playback and each proactive bubble owns its own visible reply interval. */
final class ReplyPresence {
    private final Set<Object> owners=Collections.newSetFromMap(new IdentityHashMap<>());

    boolean begin(Object owner){return owners.add(owner)&&owners.size()==1;}
    boolean end(Object owner){return owners.remove(owner)&&owners.isEmpty();}
    boolean active(){return !owners.isEmpty();}
}
