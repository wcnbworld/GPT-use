package com.requiem.pet;
/** Verified window metadata uses the same provenance contract as foreground recognition. */
final class ScreenWindowTarget {
    final int id;
    final ForegroundContext.Info app;
    ScreenWindowTarget(int id,String pkg,String label){
        if(id<0||!ForegroundContext.valid(pkg))throw new IllegalArgumentException("无法确认截图窗口身份");
        this.id=id;app=new ForegroundContext.Info("ready","window",pkg,label);
    }
}
