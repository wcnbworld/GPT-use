package com.requiem.pet;
import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.TextView;
/** Internal runtime camera grant for an explicitly requested torch operation; no image capture. */
public final class PhonePermissionActivity extends Activity {
 private boolean requested,completed;
 @Override public void onCreate(Bundle saved){super.onCreate(saved);TextView text=new TextView(this);text.setText("切换手电筒需要相机权限，不采集画面。");text.setTextColor(PetTheme.INK);text.setTextSize(16);text.setPadding(32,24,32,24);setContentView(text);requested=saved!=null&&saved.getBoolean("requested",false);
  if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){complete();return;}
  if(!requested){requested=true;requestPermissions(new String[]{Manifest.permission.CAMERA},79);}
 }
 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("requested",requested);}
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==79)complete();}
 private void complete(){if(completed)return;completed=true;AiController ai=AiController.get(this);long created=getIntent().getLongExtra("created",-1),now=SystemClock.elapsedRealtime();int ticket=getIntent().getIntExtra("ticket",-1);
  String result;if(ticket!=ai.phoneActionTicket()||created<0||now<created||now-created>120000)result="本次手电筒请求已取消或过期，未切换；需要时请重新提出。";
  else result=TorchControl.apply(this,getIntent().getBooleanExtra("on",false));
  if(ticket==ai.phoneActionTicket()){ai.phonePermissionReceipt(result);PetService.timerNotice(result);}else android.widget.Toast.makeText(this,result,android.widget.Toast.LENGTH_SHORT).show();finish();
 }
}
