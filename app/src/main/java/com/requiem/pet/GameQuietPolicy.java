package com.requiem.pet;

/** Foreground identity only. Unknown observations never enter DND or hold it indefinitely. */
final class GameQuietPolicy {
    private boolean active;
    private String candidate="";
    private long entered=-1,left=-1,unknown=-1;
    boolean active(){return active;}
    // Hide immediately on verified entry, without starting the other DND effects early.
    boolean hideCharacter(){return active || entered>=0;}
    void reset(){active=false;candidate="";entered=left=unknown=-1;}
    boolean step(long now,boolean enabled,boolean connected,boolean unlocked,ForegroundContext.Info app,boolean game){
        if(!enabled||!connected||!unlocked){reset();return false;}
        if(app!=null&&app.verified()){
            unknown=-1;
            if(game){
                left=-1;
                if(!app.packageName.equals(candidate)||entered<0||now<entered){candidate=app.packageName;entered=now;}
                if(now-entered>=3000)active=true;
            }else{
                candidate="";entered=-1;
                if(active){if(left<0||now<left)left=now;if(now-left>=15000)reset();}
            }
        }else{
            if(unknown<0||now<unknown)unknown=now;
            if(active&&((left>=0&&now-left>=15000)||now-unknown>=30000))reset();
            else if(!active&&now-unknown>=15000){candidate="";entered=-1;}
        }
        return active;
    }
    long delay(long now){if(!active&&entered>=0)return Math.max(1000,3000-Math.max(0,now-entered));if(active&&left>=0)return Math.max(1000,Math.min(5000,15000-Math.max(0,now-left)));return 5000;}
    String status(){return active?left>=0?"已离开游戏，等待15秒恢复":"游戏免打扰中":entered>=0?"已识别游戏，等待3秒确认":"等待进入游戏";}
}
