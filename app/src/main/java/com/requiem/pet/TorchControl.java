package com.requiem.pet;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.camera2.*;
import android.os.SystemClock;
final class TorchControl {
 static String execute(Context c,boolean on){
  if(c.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
   Intent intent=new Intent(c,PhonePermissionActivity.class).putExtra("on",on).putExtra("ticket",AiController.get(c).phoneActionTicket()).putExtra("created",SystemClock.elapsedRealtime());
   if(!(c instanceof android.app.Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(intent);
   return "尚未切换手电筒。请允许相机权限；授权后会执行本次请求，不采集照片或画面。";
  }
  return apply(c,on);
 }
 static String apply(Context c,boolean on){
  if(c.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return "未允许相机权限，手电筒未切换；可到应用权限中允许后重试。";
  CameraManager camera=(CameraManager)c.getSystemService(Context.CAMERA_SERVICE);if(camera==null)return "当前设备没有可用的手电筒服务。";
  try{String selected=null;for(String id:camera.getCameraIdList()){CameraCharacteristics info=camera.getCameraCharacteristics(id);if(!Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)))continue;if(selected==null)selected=id;if(Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(info.get(CameraCharacteristics.LENS_FACING))){selected=id;break;}}
   if(selected==null)return "这台设备没有可用闪光灯，无法开启手电筒。";
   camera.setTorchMode(selected,on);return "已请求"+(on?"打开":"关闭")+"手电筒。";
  }catch(CameraAccessException failure){return "摄像头正在使用或闪光灯暂不可用，未能切换手电筒；关闭相机取景后可重试。";}catch(SecurityException denied){return "系统拒绝切换手电筒，请检查相机权限。";}
 }
}
