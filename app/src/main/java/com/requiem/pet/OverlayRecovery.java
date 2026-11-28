package com.requiem.pet;
/** A temporary permission/window loss never cancels the user's requested session. */
final class OverlayRecovery {
 enum State {OFF,WAITING,ACTIVE}
 static State state(boolean requested,boolean permission){return !requested?State.OFF:permission?State.ACTIVE:State.WAITING;}
 static boolean replaceDetached(boolean permission,boolean attached,long since,long now){return permission&&!attached&&since>0&&now-since>=3000;}
 static boolean showCharacter(boolean screenOn,boolean waiting,long hiddenUntil,long now){return screenOn&&!waiting&&now>=hiddenUntil;}
 static boolean resume(boolean requested,boolean running,boolean permission){return requested&&!running&&permission;}
}
