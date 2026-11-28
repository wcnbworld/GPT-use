package com.requiem.pet;
import java.util.Set;
/** Auto-owned sessions only. A user's stop lasts until the foreground app actually changes. */
final class AutoWatchPolicy {
    enum Action { NONE, START, STOP, WAIT }
    private long leftAt=-1;
    private String suppressed="",lastTarget="",permissionApp="";
    static int seconds(int value){if(value<1||value>600)throw new IllegalArgumentException("离开后停止时间需要1–600秒");return value;}
    static boolean target(ForegroundContext.Info app,Set<String> selected){return app!=null&&app.verified()&&selected.contains(app.packageName);}
    static boolean frameAllowed(ForegroundContext.Info captured,ForegroundContext.Info current,Set<String> selected){return target(captured,selected)&&target(current,selected)&&captured.packageName.equals(current.packageName);}
    long remainingSeconds(long now,int delay){return leftAt<0?0:Math.max(0,(seconds(delay)*1000L-Math.max(0,now-leftAt)+999)/1000);}
    void reset(){leftAt=-1;suppressed="";lastTarget="";permissionApp="";}
    void observePermissionContext(ForegroundContext.Info app,String own){if(app!=null&&app.verified()&&!app.packageName.equals(own)&&!app.packageName.equals(permissionApp))permissionApp="";}
    boolean mayRequestPermission(ForegroundContext.Info app){return app!=null&&app.verified()&&!app.packageName.equals(permissionApp)&&!suppressed(app);}
    void permissionRequested(ForegroundContext.Info app){permissionApp=app.packageName;}
    void manualStop(ForegroundContext.Info app){suppressed=app!=null&&app.verified()?app.packageName:lastTarget;leftAt=-1;}
    boolean suppressed(ForegroundContext.Info app){return app!=null&&app.packageName.equals(suppressed)&&!suppressed.isEmpty();}
    Action step(boolean enabled,Set<String> selected,ForegroundContext.Info app,boolean running,boolean owned,boolean ready,boolean temporaryUi,long now,int delay){
        seconds(delay);
        if(!enabled){leftAt=-1;return owned?Action.STOP:Action.NONE;}
        if(app!=null&&app.verified()&&!app.packageName.equals(suppressed))suppressed="";
        if(target(app,selected)){
            lastTarget=app.packageName;leftAt=-1;
            return !running&&ready&&!suppressed(app)?Action.START:Action.NONE;
        }
        // Unconfirmed foreground, including a floating input, must not reset the leave deadline.
        if(!owned){leftAt=-1;return Action.NONE;}
        if(leftAt<0)leftAt=now;
        return now-leftAt>=delay*1000L?Action.STOP:Action.WAIT;
    }
}
