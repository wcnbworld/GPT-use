package com.requiem.pet;

/** Repeated state announcements for the same app/window do not change foreground identity. */
final class ForegroundEventGate {
    private String lastPackage="";
    private int lastWindow=-1;
    private long lastAt=-1;
    boolean acceptState(String pkg,int window,long now){
        boolean same=pkg!=null&&!pkg.isEmpty()&&window>=0&&pkg.equals(lastPackage)&&window==lastWindow;
        if(same&&lastAt>=0&&now>=lastAt&&now-lastAt<1500)return false;
        lastPackage=pkg==null?"":pkg;lastWindow=window;lastAt=now;return true;
    }
    void windowsChanged(){lastPackage="";lastWindow=-1;lastAt=-1;}
}
