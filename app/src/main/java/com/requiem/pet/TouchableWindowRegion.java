package com.requiem.pet;

import android.graphics.Region;
import android.view.View;
import android.view.ViewTreeObserver;
import java.lang.reflect.*;
import java.util.function.Supplier;

/** Optional Android internal-insets bridge; never synthesizes or forwards touches to other apps. */
final class TouchableWindowRegion implements View.OnAttachStateChangeListener {
    private final View view;
    private final Supplier<Region> region;
    private ViewTreeObserver observer;
    private Object listener;
    private Method remove,setInsets;
    private Field touchableRegion;
    private boolean pending,failed;
    private String status="等待悬浮窗口连接";
    private final Runnable update=new Runnable(){@Override public void run(){pending=false;if(!failed&&listener!=null&&view.isAttachedToWindow())view.requestLayout();}};
    TouchableWindowRegion(View view,Supplier<Region> region){this.view=view;this.region=region;view.addOnAttachStateChangeListener(this);}
    String status(){return status;}
    void changed(){if(!failed&&listener!=null&&!pending&&view.isAttachedToWindow()){pending=true;view.postDelayed(update,80);}}
    @Override public void onViewAttachedToWindow(View attached){
        failed=false;
        try{
            Class<?> type=Class.forName("android.view.ViewTreeObserver$OnComputeInternalInsetsListener");
            Class<?> info=Class.forName("android.view.ViewTreeObserver$InternalInsetsInfo");
            setInsets=info.getMethod("setTouchableInsets",int.class);touchableRegion=info.getField("touchableRegion");
            remove=ViewTreeObserver.class.getMethod("removeOnComputeInternalInsetsListener",type);
            listener=Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->{
                if(method.getName().equals("hashCode"))return System.identityHashCode(proxy);
                if(method.getName().equals("equals"))return args!=null&&args.length==1&&proxy==args[0];
                if(method.getName().equals("toString"))return "PetTouchableRegion";
                if(method.getName().equals("onComputeInternalInsets")&&!failed){
                    try{((Region)touchableRegion.get(args[0])).set(region.get());setInsets.invoke(args[0],3);status="按角色轮廓接收触摸";}
                    catch(ReflectiveOperationException|RuntimeException unavailable){failed=true;status="系统未接受精确触摸区域";}
                }
                return null;
            });
            observer=view.getViewTreeObserver();ViewTreeObserver.class.getMethod("addOnComputeInternalInsetsListener",type).invoke(observer,listener);
            status="轮廓触摸已连接";changed();
        }catch(ReflectiveOperationException|RuntimeException unavailable){failed=true;status="系统不支持精确触摸区域";listener=null;}
    }
    @Override public void onViewDetachedFromWindow(View detached){
        view.removeCallbacks(update);pending=false;
        if(observer!=null&&observer.isAlive()&&listener!=null&&remove!=null)try{remove.invoke(observer,listener);}catch(ReflectiveOperationException|RuntimeException ignored){}
        listener=null;observer=null;
    }
}
