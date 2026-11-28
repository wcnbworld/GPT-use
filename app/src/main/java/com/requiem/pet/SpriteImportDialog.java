package com.requiem.pet;
import android.app.*;
import android.graphics.Bitmap;
import android.widget.*;
import android.text.*;

/** Detection is a suggestion, never an irreversible interpretation of the user's artwork. */
final class SpriteImportDialog {
    interface Confirm {void save(int columns,int rows,int count,int first);}
    static AlertDialog show(Activity activity,FrameStore store,FrameStore.Candidate candidate,Confirm confirm) {
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*activity.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);
        TextView note=new TextView(activity);note.setText("图片 "+candidate.width+" × "+candidate.height+"。按从左到右、从上到下拆帧；识别结果请看首帧预览并确认。");box.addView(note);
        EditText columns=input(activity,box,"列数",candidate.guess[0]), rows=input(activity,box,"行数",candidate.guess[1]),start=input(activity,box,"起始帧（从 1 开始）",1),count=input(activity,box,"播放帧数（最多 512 帧）",(int)Math.min(512,(long)candidate.guess[0]*candidate.guess[1]));
        ImageView image=new ImageView(activity);image.setAdjustViewBounds(true);image.setMaxHeight(pad*12);box.addView(image,new LinearLayout.LayoutParams(-1,pad*10));TextView error=new TextView(activity);box.addView(error);
        final Bitmap[] preview={null};final boolean[] handedOff={false};
        ScrollView scroll=new ScrollView(activity);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("识别精灵图 · 网格拆帧").setView(scroll).setPositiveButton("按网格导入",null).setNeutralButton("作为单张图片",null).setNegativeButton("取消",null).create();
        Runnable update=()->{try {int c=Integer.parseInt(columns.getText().toString()),r=Integer.parseInt(rows.getText().toString()),n=Integer.parseInt(count.getText().toString()),first=Integer.parseInt(start.getText().toString())-1;new SpriteLayout(c,r,n,candidate.width,candidate.height,first);Bitmap next=store.preview(candidate,c,r,n,first);if(next==null)throw new IllegalArgumentException("无法读取首帧");image.setImageBitmap(next);if(preview[0]!=null)preview[0].recycle();preview[0]=next;error.setText("首帧预览 · 共 "+n+" 帧");}catch(Exception e){error.setText(e.getMessage()==null?"请输入有效行列和帧数":e.getMessage());}};
        TextWatcher watcher=new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int c,int a){}public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}public void afterTextChanged(Editable s){}};
        columns.addTextChangedListener(watcher);rows.addTextChangedListener(watcher);count.addTextChangedListener(watcher);start.addTextChangedListener(watcher);
        dialog.setOnShowListener(d->{update.run();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int c=Integer.parseInt(columns.getText().toString()),r=Integer.parseInt(rows.getText().toString()),n=Integer.parseInt(count.getText().toString()),first=Integer.parseInt(start.getText().toString())-1;new SpriteLayout(c,r,n,candidate.width,candidate.height,first);handedOff[0]=true;confirm.save(c,r,n,first);dialog.dismiss();}catch(Exception e){error.setText("请检查行列与播放帧数");}});dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{handedOff[0]=true;confirm.save(1,1,1,0);dialog.dismiss();});});
        dialog.setOnDismissListener(d->{image.setImageDrawable(null);if(preview[0]!=null)preview[0].recycle();if(!handedOff[0])candidate.discard();});dialog.show();return dialog;
    }
    private static EditText input(Activity a,LinearLayout box,String label,int value){TextView text=new TextView(a);text.setText(label);box.addView(text);EditText input=new EditText(a);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setText(String.valueOf(value));box.addView(input);return input;}
}
