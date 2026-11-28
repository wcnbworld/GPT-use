package com.requiem.pet;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.TextView;

/** A user-requested permission sheet; never opens the main application UI. */
public final class PhotoPermissionActivity extends Activity {
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        TextView text=new TextView(this);text.setText("允许访问照片后，可在悬浮聊天中查找猫等内容。仅搜索已授权的照片。");text.setTextSize(16);text.setPadding(28,28,28,28);text.setTextColor(PetTheme.INK);setContentView(text);
        if(PhotoSearchEngine.hasAccess(this)){complete();return;}
        if(saved==null){
            String[] permissions=Build.VERSION.SDK_INT>=34?new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}:Build.VERSION.SDK_INT>=33?new String[]{Manifest.permission.READ_MEDIA_IMAGES}:new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
            requestPermissions(permissions,81);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==81)complete();}
    private void complete(){ResultReceiver receiver=getIntent().getParcelableExtra("result");if(receiver!=null)receiver.send(PhotoSearchEngine.hasAccess(this)?1:0,Bundle.EMPTY);finish();}
}
