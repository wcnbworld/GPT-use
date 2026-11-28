package com.requiem.pet;
import android.content.*;
import android.provider.Settings;
import android.net.Uri;
import android.graphics.Point;
import android.view.*;
final class RotationControl {
 static String execute(Context c,String mode){
  if(!Settings.System.canWrite(c)){
   Intent intent=new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.fromParts("package",c.getPackageName(),null));if(!(c instanceof android.app.Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(intent);
   return "尚未修改屏幕方向。请允许桌宠“修改系统设置”，然后再说一次指令。";
  }
  try{
   if(mode.equals("auto")){boolean ok=Settings.System.putInt(c.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,1);return ok&&Settings.System.getInt(c.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,0)==1?"已开启系统自动旋转。":"系统未开启自动旋转，请在显示设置中调整。";}
   WindowManager wm=(WindowManager)c.getSystemService(Context.WINDOW_SERVICE);if(wm==null)return "无法读取当前屏幕方向，未修改。";
   Display display=wm.getDefaultDisplay();Point size=new Point();display.getRealSize(size);int target=RotationCommand.target(mode,display.getRotation(),size.x,size.y);
   boolean locked=Settings.System.putInt(c.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,0),set=Settings.System.putInt(c.getContentResolver(),Settings.System.USER_ROTATION,target);
   boolean verified=locked&&set&&Settings.System.getInt(c.getContentResolver(),Settings.System.ACCELEROMETER_ROTATION,1)==0&&Settings.System.getInt(c.getContentResolver(),Settings.System.USER_ROTATION,-1)==target;
   return verified?"已关闭系统自动旋转，并"+(mode.equals("lock")?"锁定当前方向":mode.equals("portrait")?"设为竖屏方向":"设为横屏方向")+"；部分应用仍会使用自己的方向设置。":"系统未完整应用方向设置，请在显示设置中检查自动旋转和方向。";
  }catch(SecurityException denied){return "系统拒绝修改屏幕方向，请检查“修改系统设置”权限。";}
 }
}
