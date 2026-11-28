package com.requiem.pet;

import android.graphics.Rect;
import android.graphics.Point;
import android.view.Gravity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.WindowManager;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One direct character window. Docking crops its viewport without replacing its surface. */
final class PetOverlayWindow {
 private final WindowManager windows;
 private final PetView pet;
 private final WindowManager.LayoutParams logical,actual=new WindowManager.LayoutParams(),next=new WindowManager.LayoutParams();
 private final OverlayCrop.Stable stable=new OverlayCrop.Stable();
 private final Consumer<RuntimeException> failure;
 private final Runnable changed;
 private final BooleanSupplier canCrop;
 private final float maximumTouchOpacity;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private boolean active=true,added,pending,layoutRetry;
 private OverlayCrop crop=OverlayCrop.of(0,0,0,0,0,0);
 private final Runnable syncTask=this::syncPosted;
 private void syncPosted(){
  pending=false;
  if(active&&Settings.canDrawOverlays(pet.getContext()))try{sync();}catch(RuntimeException error){failure.accept(error);}
 }

 PetOverlayWindow(WindowManager windows,PetView pet,WindowManager.LayoutParams logical,Consumer<RuntimeException> failure,Runnable changed,BooleanSupplier canCrop,float maximumTouchOpacity){
  this.windows=windows;this.pet=pet;this.logical=logical;this.failure=failure;this.changed=changed;this.canCrop=canCrop;this.maximumTouchOpacity=maximumTouchOpacity;
  pet.windowBoundsChanged(this::schedule);
 }

 private void schedule(){
  if(active&&OverlayWindowMode.cropped(pet.dockWindowMode())&&!pet.dockRevealActive()&&!pending){
   pending=true;
   handler.post(syncTask);
  }
 }

 boolean needsLayoutRetry(){return layoutRetry;}

 void sync(){
  if(!active)return;
  boolean retry=layoutRetry;
  boolean docked=OverlayWindowMode.cropped(pet.dockWindowMode());
  // Keep the hit window in place during a sequence of taps.
  if(docked&&added&&!crop.empty&&!pet.dockRevealActive()&&!canCrop.getAsBoolean())return;

  // copyFrom mutates the local params even if WindowManager rejects the update.
  layoutRetry=true;
  next.copyFrom(logical);
  if(docked&&!pet.dockRevealActive()){
   String key=pet.windowCropKey();
   Rect bounds=pet.visibleArtworkBounds(key,logical.width,logical.height);
   crop=stable.update(key,logical.width,logical.height,bounds.left,bounds.top,bounds.right,bounds.bottom);
  }else{
   crop=OverlayCrop.of(logical.width,logical.height,0,0,logical.width,logical.height);
  }
  OverlayCrop viewport=crop.drawingViewport(logical.width,logical.height);
  next.x=viewport.screenX(logical.x);next.y=viewport.screenY(logical.y);
  next.width=viewport.width;next.height=viewport.height;
  if(docked&&pet.dockWindowSide()==1&&pet.dockWindowAngle()==0){
   Point screen=new Point();
   windows.getDefaultDisplay().getRealSize(screen);
   next.gravity=Gravity.TOP|Gravity.RIGHT;
   next.x=OverlayCrop.rightOffset(screen.x,next.x,next.width);
  }
  if(crop.empty){
   next.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
   next.alpha=OverlayTouchOpacity.effective(next.alpha,Build.VERSION.SDK_INT,maximumTouchOpacity,true);
  }
  int changes=actual.copyFrom(next);
  if(changes!=0||retry)OverlayTrace.record("window","x",next.x,"y",next.y,
   "width",next.width,"height",next.height,"gravity",next.gravity,
   "logicalX",logical.x,"logicalY",logical.y,"cropLeft",viewport.left,"cropTop",viewport.top);
  if(!added){windows.addView(pet,actual);added=true;}
  else if(changes!=0||retry)windows.updateViewLayout(pet,actual);
  pet.windowViewport(logical.width,logical.height,viewport);
  layoutRetry=false;
  changed.run();
 }

 PetView captureView(){return pet;}

 String boundsStatus(){
  if(!OverlayWindowMode.cropped(pet.dockWindowMode()))return "自由状态：角色直接悬浮窗口";
  return crop.empty?"空画面不接收触摸":"贴边窗口"+crop.width+"×"+crop.height;
 }

 void dispose(){
  active=false;
  handler.removeCallbacks(syncTask);
  pending=false;
  pet.windowBoundsChanged(null);
  pet.setVisibility(android.view.View.GONE);
  if(added)try{windows.removeViewImmediate(pet);}catch(RuntimeException error){failure.accept(error);}
  added=false;
  pet.releaseWindowResources();
 }
}
