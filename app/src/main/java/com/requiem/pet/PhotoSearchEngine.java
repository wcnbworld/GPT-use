package com.requiem.pet;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.*;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import org.json.*;
import com.google.mlkit.vision.face.*;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Sequential, low-priority, local-only visual indexing. No image bytes go to chat or a server. */
final class PhotoSearchEngine {
    static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(()->{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();},"photo-search");t.setDaemon(true);return t;});
    static final class Match {final Uri uri;final float score;Match(Uri uri,float score){this.uri=uri;this.score=score;}}
    interface Listener {void update(int scanned,int total,int skipped,List<Match> matches,boolean done,String error);}
    static boolean hasAccess(Context c){return c.checkSelfPermission(Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED||Build.VERSION.SDK_INT>=34&&c.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED;}
    static boolean partial(Context c){return Build.VERSION.SDK_INT>=34&&c.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)!=PackageManager.PERMISSION_GRANTED&&hasAccess(c);}
    static Bitmap thumbnail(Context c,Uri uri,int size)throws Exception{
        if(Build.VERSION.SDK_INT>=29)return c.getContentResolver().loadThumbnail(uri,new Size(size,size),null);
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(java.io.InputStream in=c.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        o.inSampleSize=1;while(o.outWidth/o.inSampleSize>size*2||o.outHeight/o.inSampleSize>size*2)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;
        Bitmap b;try(java.io.InputStream in=c.getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)throw new java.io.IOException("无法解码照片");
        try(Cursor cur=c.getContentResolver().query(uri,new String[]{MediaStore.Images.ImageColumns.ORIENTATION},null,null,null)){
            if(cur!=null&&cur.moveToFirst()&&cur.getInt(0)!=0){Matrix m=new Matrix();m.postRotate(cur.getInt(0));Bitmap rotated=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(rotated!=b)b.recycle();b=rotated;}
        }catch(RuntimeException ignored){}return b;
    }
    static Bitmap analysisBitmap(Context c,Uri uri,int size)throws Exception{
        if(Build.VERSION.SDK_INT>=28)return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,source)->{
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,(float)size/Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
        });
        return thumbnail(c,uri,size);
    }
    static void search(Context context,PhotoQuery query,AtomicBoolean cancel,Listener listener){
        Context c=context.getApplicationContext();Handler main=new Handler(Looper.getMainLooper());
        WORK.execute(()->{
            if(cancel.get())return;
            ImageLabeler labeler=null;FaceDetector faces=null;TextRecognizer ocr=null;SQLiteDatabase db=null;
            int scanned=0,total=0,skipped=0;PhotoResultBuffer<Match> results=new PhotoResultBuffer<>(60);
            boolean portrait=PhotoQuery.PORTRAIT.equals(query.label),identity=PhotoQuery.ID_CARD.equals(query.label);
            try{
                if(!hasAccess(c))throw new SecurityException();
                db=c.openOrCreateDatabase("photo-labels-v1.db",Context.MODE_PRIVATE,null);
                db.execSQL("CREATE TABLE IF NOT EXISTS labels(uri TEXT PRIMARY KEY,fingerprint TEXT NOT NULL,labels TEXT NOT NULL)");
                db.execSQL("CREATE TABLE IF NOT EXISTS features_v2(uri TEXT, fingerprint TEXT, kind TEXT, score REAL, PRIMARY KEY(uri,kind))");
                if(portrait)faces=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).build());
                else if(identity)ocr=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
                else labeler=ImageLabeling.getClient(new ImageLabelerOptions.Builder().setConfidenceThreshold(0.5f).build());
                Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                try(Cursor cursor=c.getContentResolver().query(collection,new String[]{MediaStore.Images.Media._ID,MediaStore.Images.Media.DATE_MODIFIED,MediaStore.Images.Media.SIZE},null,null,MediaStore.Images.Media.DATE_ADDED+" DESC, "+MediaStore.Images.Media._ID+" DESC")){
                    if(cursor==null)throw new java.io.IOException();total=cursor.getCount();emit(main,cancel,listener,scanned,total,skipped,results.snapshot(),false,"");
                    while(!cancel.get()&&!results.full()&&cursor.moveToNext()){
                        if(!hasAccess(c))throw new SecurityException();
                        Uri uri=ContentUris.withAppendedId(collection,cursor.getLong(0));String fingerprint=cursor.getLong(1)+":"+cursor.getLong(2);
                        try{
                            float score=0;
                            if(portrait||identity){
                                boolean cached=false;
                                try(Cursor hit=db.rawQuery("SELECT score FROM features_v2 WHERE uri=? AND fingerprint=? AND kind=?",new String[]{uri.toString(),fingerprint,query.label})){if(hit.moveToFirst()){score=hit.getFloat(0);cached=true;}}
                                if(!cached){
                                    Bitmap image=analysisBitmap(c,uri,identity?1600:640);
                                    try{InputImage input=InputImage.fromBitmap(image,0);
                                        if(portrait)score=Tasks.await(faces.process(input)).isEmpty()?0:1;
                                        else score=IdPhotoEvidence.likely(Tasks.await(ocr.process(input)).getText())?1:0;
                                    }finally{image.recycle();}
                                    // Store only a category flag, never OCR text, document numbers or face coordinates.
                                    ContentValues values=new ContentValues();values.put("uri",uri.toString());values.put("fingerprint",fingerprint);values.put("kind",query.label);values.put("score",score);db.insertWithOnConflict("features_v2",null,values,SQLiteDatabase.CONFLICT_REPLACE);
                                }
                            }else{
                                JSONArray tags=null;
                                try(Cursor cached=db.rawQuery("SELECT labels FROM labels WHERE uri=? AND fingerprint=?",new String[]{uri.toString(),fingerprint})){if(cached.moveToFirst())tags=new JSONArray(cached.getString(0));}
                                if(tags==null){Bitmap image=analysisBitmap(c,uri,384);
                                    try{List<ImageLabel> labels=Tasks.await(labeler.process(InputImage.fromBitmap(image,0)));tags=new JSONArray();for(ImageLabel label:labels)tags.put(new JSONObject().put("text",label.getText()).put("score",label.getConfidence()));}finally{image.recycle();}
                                    ContentValues values=new ContentValues();values.put("uri",uri.toString());values.put("fingerprint",fingerprint);values.put("labels",tags.toString());db.insertWithOnConflict("labels",null,values,SQLiteDatabase.CONFLICT_REPLACE);
                                }
                                for(int i=0;i<tags.length();i++){JSONObject tag=tags.getJSONObject(i);score=Math.max(score,PhotoQuery.score(query.label,tag.getString("text"),(float)tag.getDouble("score")));}
                            }
                            if(score>0)results.add(uri.toString(),new Match(uri,score));
                        }catch(SecurityException denied){throw denied;}catch(Exception unreadable){skipped++;}
                        scanned++;if(scanned%10==0)emit(main,cancel,listener,scanned,total,skipped,results.snapshot(),false,"");
                    }
                }
                emit(main,cancel,listener,scanned,total,skipped,results.snapshot(),true,total>0&&skipped==scanned?"本次照片均未能识别，请检查照片是否可在本机打开后重试":"");
            }catch(SecurityException denied){emit(main,cancel,listener,scanned,total,skipped,Collections.emptyList(),true,"照片访问权限已变化，请重新授权后查找");}
            catch(OutOfMemoryError memory){emit(main,cancel,listener,scanned,total,skipped,results.snapshot(),true,"内存不足，已停止查找；请稍后重试");}
            catch(Exception failure){emit(main,cancel,listener,scanned,total,skipped,results.snapshot(),true,"暂时无法读取相册或启动识别，请稍后重试");}
            finally{if(labeler!=null)labeler.close();if(faces!=null)faces.close();if(ocr!=null)ocr.close();if(db!=null)db.close();}
        });
    }
    private static void emit(Handler h,AtomicBoolean cancel,Listener l,int n,int total,int skipped,List<Match> best,boolean done,String error){h.post(()->{if(!cancel.get())l.update(n,total,skipped,best,done,error);});}
}
