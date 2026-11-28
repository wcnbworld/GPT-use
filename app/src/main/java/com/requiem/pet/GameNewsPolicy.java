package com.requiem.pet;
import java.util.Set;
/** Games must be identified by Android metadata or the user's explicit selection, never by a model guess. */
final class GameNewsPolicy {
    static boolean blocked(boolean enabled,ForegroundContext.Info app,boolean systemGame,Set<String> selected){
        return enabled&&app!=null&&app.verified()&&(systemGame||selected.contains(app.packageName));
    }
}
