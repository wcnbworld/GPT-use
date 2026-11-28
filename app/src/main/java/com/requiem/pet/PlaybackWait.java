package com.requiem.pet;

/** A decode may finish late: pause only its current action, never a newer action/pack. */
final class PlaybackWait {
    private String action="",pack="";private long sequence,until;
    void begin(String action,String pack,long sequence,long now){this.action=action;this.pack=pack;this.sequence=sequence;until=now+60000;}
    boolean waiting(String action,String pack,long sequence,long now){return now<until && this.sequence==sequence && this.action.equals(action) && this.pack.equals(pack);}
    boolean finish(String action,String pack,long sequence,long now){if(!waiting(action,pack,sequence,now))return false;clear();return true;}
    boolean tick(PetState state,String pack,long sequence,long wallNow,long uptime,boolean active){
        boolean defer=waiting(state.action,pack,sequence,uptime);
        long deadline=state.actionUntil;if(defer)state.actionUntil=0;
        boolean finished=state.tick(wallNow,active);if(defer)state.actionUntil=deadline;
        return finished;
    }
    boolean show(PetState state,String pack,long sequence,long wallNow,long uptime,long duration){
        if(state.actionUntil<=0||!finish(state.action,pack,sequence,uptime))return false;
        state.actionUntil=wallNow+duration;return true;
    }
    void clear(){until=0;action="";pack="";}
}
