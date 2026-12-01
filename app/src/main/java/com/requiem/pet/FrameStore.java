package com.requiem.pet;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import android.provider.OpenableColumns;
import android.database.Cursor;
import org.json.*;
import java.io.*;
import java.util.*;

/** Original files are retained; large images/sheet regions are sampled only for display. */
public final class FrameStore {
    public static final Set<String> ACTIONS=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(ActionRules.IDS)));
    private static final Object LOCK = new Object();
    private final Context context;
    private final SharedPreferences prefs;
    private final File directory;
    private final ActionCatalog catalog;
    private final int displaySizeOverride;
    private final boolean stationaryOnly;
    String fallbackAction(String pack,String action){if(!stationaryOnly)return FrameFallback.choose(counts(pack),action);return !"idle".equals(action)&&frameCount(pack,"idle")>0&&"idle".equals(WallpaperActionPlayer.role(catalog.item(pack,"idle")))?"idle":"";}
    public FrameStore(Context context) { this(context,0); }
    FrameStore(Context context,int displaySize) {this(context,displaySize,false);}
    FrameStore(Context context,int displaySize,boolean stationary) {
        stationaryOnly=stationary;
        displaySizeOverride=Math.max(0,Math.min(512,displaySize));
        this.context=context.getApplicationContext();prefs=context.getSharedPreferences("frames",Context.MODE_PRIVATE);
        directory=new File(context.getFilesDir(),"frames");directory.mkdirs();catalog=new ActionCatalog(context);
    }
    public long revision(){synchronized(LOCK){return prefs.getLong("revision",0);}}
    private JSONArray paths(String pack,String action){try{return new JSONArray(prefs.getString(Appearance.key(pack,action),"[]"));}catch(Exception ignored){return new JSONArray();}}
    private JSONArray displayPaths(String pack,String action){
        if(("edge_left".equals(action)||"edge_right".equals(action))&&!prefs.contains(Appearance.key(pack,action))&&catalog.contains(pack,action))return paths(pack,"edge_idle");
        return paths(pack,action);
    }
    private int count(JSONArray paths){int n=0;for(int i=0;i<paths.length();i++){JSONObject o=paths.optJSONObject(i);n+=o==null?1:o.optInt("count",1);}return n;}
    public JSONObject counts(String pack){synchronized(LOCK){JSONObject result=new JSONObject();JSONArray items=catalog.items(pack);for(int i=0;i<items.length();i++)try{String id=items.getJSONObject(i).getString("id");result.put(id,count(displayPaths(pack,id)));}catch(Exception ignored){}return result;}}
    public static final class Candidate {
        final File file; final int width,height; final int[] guess;final boolean gif;
        Candidate(File file,int width,int height,int[] guess){this.file=file;this.width=width;this.height=height;this.guess=guess;this.gif=false;}
        Candidate(File file,int width,int height){this.file=file;this.width=width;this.height=height;this.guess=new int[]{1,1,1};this.gif=true;}
        void discard(){file.delete();}
    }
    public Candidate prepare(Uri uri) throws IOException {
        File file=new File(directory,UUID.randomUUID()+".frame");
        try {
            try(InputStream in=context.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
                if(in==null)throw new IOException("无法读取图片");byte[] prefix=new byte[6];int head=0,n;while(head<6&&(n=in.read(prefix,head,6-head))!=-1)head+=n;out.write(prefix,0,head);boolean gif=GifImage.isGif(prefix);long copied=head;byte[] buffer=new byte[8192];while((n=in.read(buffer))!=-1){copied+=n;if(gif&&copied>GifImage.MAX_BYTES)throw new IOException("GIF不能超过32MB");out.write(buffer,0,n);}
            }
            byte[] header=new byte[6];try(InputStream probe=new FileInputStream(file)){probe.read(header);}
            if(GifImage.isGif(header)){if(file.length()>GifImage.MAX_BYTES)throw new IOException("GIF不能超过32MB");GifImage image=new GifImage(java.nio.file.Files.readAllBytes(file.toPath()));return new Candidate(file,image.width(),image.height());}
            BitmapFactory.Options b=new BitmapFactory.Options();b.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),b);
            if(b.outWidth<=0||b.outHeight<=0||!Arrays.asList("image/png","image/webp","image/jpeg").contains(b.outMimeType))throw new IOException("请选择可读取的 GIF / PNG / WebP / JPEG");
            Bitmap probe=decode(file.getPath(),256);if(probe==null)throw new IOException("图片数据损坏，原有动作保持不变");
            String name="";try(Cursor cursor=context.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);}catch(Exception ignored){}
            int[] pixels=new int[probe.getWidth()*probe.getHeight()];probe.getPixels(pixels,0,probe.getWidth(),0,0,probe.getWidth(),probe.getHeight());
            int[] guess=SpriteLayout.guess(name,probe.getWidth(),probe.getHeight(),pixels);probe.recycle();
            return new Candidate(file,b.outWidth,b.outHeight,guess);
        }catch(IOException|RuntimeException|OutOfMemoryError e){file.delete();if(e instanceof IOException)throw (IOException)e;throw new IOException("图片读取失败，请重试；原素材未改变",e);}
    }
    private void appendGif(Candidate c,JSONArray next,List<File> generated)throws IOException {
        byte[] bytes=java.nio.file.Files.readAllBytes(c.file.toPath());final int[] bounds={c.width,c.height,0,0};
        new GifImage(bytes).decode((w,h,pixels,delay)->{for(int y=0;y<h;y++)for(int x=0;x<w;x++)if((pixels[y*w+x]>>>24)!=0){bounds[0]=Math.min(bounds[0],x);bounds[1]=Math.min(bounds[1],y);bounds[2]=Math.max(bounds[2],x+1);bounds[3]=Math.max(bounds[3],y+1);}});
        if(bounds[2]<=bounds[0]||bounds[3]<=bounds[1])throw new IOException("GIF没有可见画面，原素材保持不变");
        final long[] written={0};
        new GifImage(bytes).decode((w,h,pixels,delay)->{
            if(next.length()>=512)throw new IOException("合计最多导入512帧");
            int width=bounds[2]-bounds[0],height=bounds[3]-bounds[1];Bitmap original=null,small=null;
            File frame=new File(directory,UUID.randomUUID()+".frame");generated.add(frame);
            try{
                original=Bitmap.createBitmap(pixels,bounds[1]*w+bounds[0],w,width,height,Bitmap.Config.ARGB_8888);
                float factor=Math.min(1f,512f/Math.max(width,height));small=factor<1?Bitmap.createScaledBitmap(original,Math.max(1,Math.round(width*factor)),Math.max(1,Math.round(height*factor)),true):original;
                try(OutputStream out=new FileOutputStream(frame)){if(!small.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("GIF帧保存失败");}
                written[0]+=frame.length();if(written[0]>128L*1024*1024)throw new IOException("GIF导入后体积过大，请缩短动画");
                next.put(new JSONObject().put("file",frame.getName()).put("columns",1).put("rows",1).put("count",1).put("first",0).put("delayMs",delay));
            }catch(JSONException invalid){throw new IOException(invalid);}finally{if(small!=null&&small!=original)small.recycle();if(original!=null)original.recycle();}
        });
    }
    public void importImages(String pack,String action,List<Uri> uris)throws IOException {
        if(!catalog.contains(pack,action)||uris.isEmpty()||uris.size()>512)throw new IOException("请选择1–512帧，动作必须存在");
        List<Candidate> staged=new ArrayList<>();List<File> generated=new ArrayList<>();JSONArray next=new JSONArray();
        try{for(Uri uri:uris){Candidate c=prepare(uri);staged.add(c);if(c.gif)appendGif(c,next,generated);else next.put(c.file.getName());if(next.length()>512)throw new IOException("合计最多导入512帧");}boolean timed=false;for(int i=0;i<next.length();i++){JSONObject v=next.optJSONObject(i);if(v!=null&&v.optInt("delayMs")>0)timed=true;}if(timed)for(int i=0;i<next.length();i++)if(next.optJSONObject(i)==null)try{next.put(i,new JSONObject().put("file",next.getString(i)).put("columns",1).put("rows",1).put("count",1).put("first",0).put("delayMs",Math.max(20,1000/Math.max(1,catalog.item(pack,action).optInt("fps",8)))));}catch(JSONException invalid){throw new IOException(invalid);}commit(pack,action,next);for(Candidate c:staged)if(c.gif)c.discard();}
        catch(IOException|RuntimeException|OutOfMemoryError e){for(Candidate c:staged)c.discard();for(File f:generated)f.delete();if(e instanceof IOException)throw (IOException)e;throw new IOException("动作导入失败，原素材保持不变",e);}
    }
    public void commitCandidate(String pack,String action,Candidate c,int columns,int rows,int frames,int first)throws IOException {
        if(c.gif){List<File> generated=new ArrayList<>();try{JSONArray next=new JSONArray();appendGif(c,next,generated);commit(pack,action,next);}catch(Exception|OutOfMemoryError failure){for(File file:generated)file.delete();if(failure instanceof IOException)throw(IOException)failure;throw new IOException("GIF导入失败，原素材保持不变",failure);}finally{c.discard();}return;}
        try{
            SpriteLayout layout=new SpriteLayout(columns,rows,frames,c.width,c.height,first);JSONArray next=new JSONArray();
            if(columns==1&&rows==1&&first==0)next.put(c.file.getName());
            else next.put(new JSONObject().put("file",c.file.getName()).put("columns",columns).put("rows",rows).put("count",layout.count).put("first",first));
            // A region decode confirms the grid before replacing the existing action.
            Bitmap test=decodeEntry(next.get(0),0,128);if(test==null)throw new IOException("此图片无法拆帧，请用单张图片导入");test.recycle();
            commit(pack,action,next);
        }catch(Exception|OutOfMemoryError e){c.discard();if(e instanceof IOException)throw(IOException)e;throw new IOException(e.getMessage(),e);}
    }
    private void commit(String pack,String action,JSONArray next)throws IOException {
        synchronized(LOCK){
            if(!catalog.contains(pack,action))throw new IOException("动作已删除，未导入素材");
            JSONArray previous=paths(pack,action);
            if(!prefs.edit().putString(Appearance.key(pack,action),next.toString()).putLong("revision",revision()+1).commit())throw new IOException("素材保存失败");
            deleteFiles(previous);
        }
        PetWidgetProvider.refresh(context);
    }
    public void reset(String pack,String action){
        if(!Appearance.valid(pack)||!ActionRules.validId(action))return;
        boolean updated;
        synchronized(LOCK){
            JSONArray previous=paths(pack,action);
            updated=prefs.edit().putString(Appearance.key(pack,action),"[]").putLong("revision",revision()+1).commit();
            if(updated)deleteFiles(previous);
        }
        if(updated)PetWidgetProvider.refresh(context);
    }
    private void deleteFiles(JSONArray paths){for(int i=0;i<paths.length();i++){JSONObject o=paths.optJSONObject(i);String name=o==null?paths.optString(i):o.optString("file");if(name.matches("[a-f0-9-]+\\.frame"))new File(directory,name).delete();}}
    private Bitmap decode(String path,int edge){BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(path,o);int sample=1;while(sample<(1<<28)&&Math.max(o.outWidth,o.outHeight)/(sample*2.0)>=edge*2.0)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;return BitmapFactory.decodeFile(path,o);}
    private Bitmap decodeEntry(Object entry,int index,int edge)throws IOException {
        if(entry instanceof String)return decode(new File(directory,(String)entry).getPath(),edge);
        JSONObject v=(JSONObject)entry;
        try{
            BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(new File(directory,v.getString("file")).getPath(),false);
            try{
                SpriteLayout layout=new SpriteLayout(v.getInt("columns"),v.getInt("rows"),v.getInt("count"),decoder.getWidth(),decoder.getHeight(),v.optInt("first",0));
                return region(decoder,layout,index,edge);
            }finally{decoder.recycle();}
        }catch(JSONException|RuntimeException e){throw new IOException("精灵图读取失败",e);}
    }
    private Bitmap region(BitmapRegionDecoder decoder,SpriteLayout layout,int index,int edge)throws IOException {
        if(Thread.currentThread().isInterrupted())throw new IOException("已取消读取");
        int[] b=layout.rect(index,decoder.getWidth(),decoder.getHeight());BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;
        while(o.inSampleSize<(1<<28)&&Math.max(b[2]-b[0],b[3]-b[1])/(o.inSampleSize*2.0)>=edge*2.0)o.inSampleSize*=2;
        return decoder.decodeRegion(new Rect(b[0],b[1],b[2],b[3]),o);
    }
    public List<Bitmap> load(String pack,String action){return load(pack,action,true);}
    List<Bitmap> load(String pack,String action,boolean fallback){
        synchronized(LOCK){
            List<Bitmap> result=loadPaths(displayPaths(pack,action),Integer.MAX_VALUE,pack);
            if(fallback&&result.isEmpty()&&!"idle".equals(action)&&!Thread.currentThread().isInterrupted())result=loadPaths(paths(pack,"idle"),Integer.MAX_VALUE,pack);
            return result;
        }
    }
    int[] frameDurations(String pack,String action){
        synchronized(LOCK){
            JSONArray entries=displayPaths(pack,action);if(entries.length()==0)return new int[0];int[] delays=new int[entries.length()];
            for(int i=0;i<delays.length;i++){JSONObject row=entries.optJSONObject(i);if(row==null||row.optInt("count",1)!=1||row.optInt("delayMs")<20)return new int[0];delays[i]=row.optInt("delayMs");}return delays;
        }
    }
    long actionDuration(String pack,String action,String name,long configured,int fps,int count){int[] delays=frameDurations(pack,action);JSONObject rule=catalog.item(pack,action);if(count>0&&delays.length>0&&(rule==null||GifPlayback.original(rule.optString("gifTiming","original")))){long duration=FrameTiming.duration(delays,delays.length);return delays.length>1&&ActionPlayback.headPat(action,name)?duration:Math.max(configured,duration);}return ActionPlayback.actionDuration(action,name,configured,fps,count);}
    boolean largeSheet(String pack,String action){synchronized(LOCK){JSONArray entries=displayPaths(pack,action);for(int i=0;i<entries.length();i++){JSONObject row=entries.optJSONObject(i);if(row!=null&&row.optInt("count",1)>8&&FrameLoadPolicy.largeSheet(new File(directory,row.optString("file")).length(),row.optInt("count",1)))return true;}return false;}}
    int frameCount(String pack,String action){synchronized(LOCK){return count(displayPaths(pack,action));}}
    List<Bitmap> loadInitial(String pack,String action,boolean fallback){
        synchronized(LOCK){
            List<Bitmap> result=loadPaths(displayPaths(pack,action),FrameLoadPolicy.initialLimit(frameDurations(pack,action).length>0),pack);
            if(fallback&&result.isEmpty()&&!"idle".equals(action)&&!Thread.currentThread().isInterrupted())result=loadPaths(paths(pack,"idle"),FrameLoadPolicy.initialLimit(frameDurations(pack,"idle").length>0),pack);
            return result;
        }
    }
    private List<Bitmap> loadPaths(JSONArray paths,int limit,String pack){
        synchronized(LOCK){
            int size=Math.max(displaySizeOverride,context.getSharedPreferences("requiem",Context.MODE_PRIVATE).getInt("size",128));
            int pixels=SheetDecodePlan.displayPixels(size,pack,context.getResources().getDisplayMetrics().density);
            int edge=Math.max(32,(pixels+1)/2);
            List<Bitmap> out=loadPathsAttempt(paths,limit,edge);
            // A full action can exceed the available heap while the previous role is still visible.
            // Retry the entire clip at lower decode resolution; never substitute its first 8 frames.
            while(out.isEmpty()&&paths.length()>0&&edge>32&&!Thread.currentThread().isInterrupted()){
                edge=Math.max(32,edge/2);out=loadPathsAttempt(paths,limit,edge);
            }
            return out;
        }
    }
    private List<Bitmap> loadPathsAttempt(JSONArray paths,int limit,int edge){
        List<Bitmap> out=new ArrayList<>();
        try{
            for(int i=0;i<paths.length()&&out.size()<limit;i++){
                if(Thread.currentThread().isInterrupted())throw new IOException("已取消读取");
                Object entry=paths.get(i);
                if(entry instanceof JSONObject){
                    JSONObject v=(JSONObject)entry;
                    String path=new File(directory,v.getString("file")).getPath();
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(path,options);
                    int columns=v.getInt("columns"),rows=v.getInt("rows");
                    SpriteLayout original=new SpriteLayout(columns,rows,v.getInt("count"),options.outWidth,options.outHeight,v.optInt("first",0));
                    int sample=SheetDecodePlan.sample(options.outWidth,options.outHeight,columns,rows,edge*2,SheetDecodePlan.sheetBudget(Runtime.getRuntime().maxMemory()));
                    if(sample>0){
                        options.inJustDecodeBounds=false;options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
                        Bitmap sheet=BitmapFactory.decodeFile(path,options);if(sheet==null)throw new IOException("精灵图无法显示");
                        try{
                            SpriteLayout layout=new SpriteLayout(columns,rows,original.count,sheet.getWidth(),sheet.getHeight(),original.first);
                            for(int k=0;k<layout.count&&out.size()<limit;k++){
                                if(Thread.currentThread().isInterrupted())throw new IOException("已取消读取");
                                int[] b=layout.rect(k,sheet.getWidth(),sheet.getHeight());
                                Bitmap frame=Bitmap.createBitmap(sheet,b[0],b[1],b[2]-b[0],b[3]-b[1]);
                                if(frame==sheet)frame=sheet.copy(Bitmap.Config.ARGB_8888,false);
                                if(frame==null)throw new IOException("精灵图无法显示");out.add(frame);
                            }
                        }finally{sheet.recycle();}
                    }else{
                        BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(path,false);
                        try{for(int k=0;k<original.count&&out.size()<limit;k++){Bitmap frame=region(decoder,original,k,edge);if(frame==null)throw new IOException("精灵图无法显示");out.add(frame);}}
                        finally{decoder.recycle();}
                    }
                }else {Bitmap frame=decodeEntry(entry,0,edge);if(frame==null)throw new IOException("图片无法显示");out.add(frame);}
            }
        }
        catch(Exception|OutOfMemoryError e){for(Bitmap b:out)b.recycle();out.clear();}
        return out;
    }
    public String thumbnail(String pack,String action){return previewFrame(pack,action,0);}
    public String previewFrame(String pack,String action,int index){
        synchronized(LOCK){
            JSONArray paths=displayPaths(pack,action);if(paths.length()==0)return "";int target=Math.floorMod(index,Math.max(1,count(paths)));
            try{
                for(int i=0;i<paths.length();i++){Object entry=paths.get(i);int n=entry instanceof JSONObject?((JSONObject)entry).optInt("count",1):1;if(target>=n){target-=n;continue;}
                    Bitmap source=decodeEntry(entry,target,128);if(source==null)return "";
                    float scale=Math.min(1,256f/Math.max(source.getWidth(),source.getHeight()));Bitmap small=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(source.getWidth()*scale)),Math.max(1,Math.round(source.getHeight()*scale)),true);
                    ByteArrayOutputStream out=new ByteArrayOutputStream();small.compress(Bitmap.CompressFormat.PNG,100,out);if(small!=source)small.recycle();source.recycle();return "data:image/png;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
                }
            }catch(Exception|OutOfMemoryError ignored){}return "";
        }
    }
    Bitmap preview(Candidate c,int columns,int rows,int frames,int first)throws IOException{
        try {return decodeEntry(new JSONObject().put("file",c.file.getName()).put("columns",columns).put("rows",rows).put("count",frames).put("first",first),0,256);}catch(JSONException e){throw new IOException(e);}
    }
}
