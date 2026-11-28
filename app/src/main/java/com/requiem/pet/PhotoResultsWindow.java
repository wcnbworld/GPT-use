package com.requiem.pet;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Independent draggable photo overlay. Grid scrolling never moves or rebuilds chat history. */
final class PhotoResultsWindow {
    private static PhotoResultsWindow current;
    private static final ExecutorService THUMBS=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(()->{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();},"photo-result-thumbs");t.setDaemon(true);return t;});
    private final Context context;private final WindowManager windows;private final Handler main=new Handler(Looper.getMainLooper());
    private final PhotoSearchHistory<Search> history=new PhotoSearchHistory<>(3);
    private final LruCache<String,Bitmap> thumbs=new LruCache<String,Bitmap>(8*1024*1024){@Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};
    private final Set<String> pending=new HashSet<>();
    private LinearLayout root;private WindowManager.LayoutParams bounds;private TextView title,status,page;private Button previous,next,action;private GridView grid;
    private final Runnable lifecycle=new Runnable(){@Override public void run(){if(closed)return;if(!Settings.canDrawOverlays(context)||context.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()){close();return;}main.postDelayed(this,1000);}};
    private final PhotoAdapter adapter=new PhotoAdapter();private volatile boolean closed;private Search running;private String displayed="";
    private static final class Search {
        final PhotoQuery query;final AtomicBoolean cancelled=new AtomicBoolean();List<PhotoSearchEngine.Match> matches=new ArrayList<>();String status="";boolean done,needsPermission,permissionPending;int first,top;
        Search(PhotoQuery q){query=q;}
    }
    static boolean handle(Context c,String prompt){PhotoQuery query=PhotoQuery.parse(prompt);if(query==null)return false;
        if(!Settings.canDrawOverlays(c)){Toast.makeText(c,"请先允许悬浮窗权限",Toast.LENGTH_SHORT).show();return true;}
        try{if(current==null)current=new PhotoResultsWindow(c.getApplicationContext());current.search(query);}catch(RuntimeException failure){closeAll();Toast.makeText(c,"照片窗口未能打开，请检查悬浮窗权限",Toast.LENGTH_LONG).show();}return true;
    }
    static void closeAll(){if(current!=null)current.close();}
    static Runnable hideForCapture(){PhotoResultsWindow w=current;if(w==null||w.closed)return ()->{};w.root.setVisibility(View.INVISIBLE);return ()->{if(current==w&&!w.closed)w.root.setVisibility(View.VISIBLE);};}
    private PhotoResultsWindow(Context c){context=c;windows=c.getSystemService(WindowManager.class);build();}
    private void build(){
        root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(10),dp(8),dp(10),dp(8));
        GradientDrawable bg=new GradientDrawable();bg.setColor(PetTheme.SURFACE);bg.setCornerRadius(dp(14));bg.setStroke(dp(1),PetTheme.LINE);root.setBackground(bg);root.setElevation(dp(8));
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);title=text("照片结果 · 拖动标题移动");title.setTextSize(16);title.setPadding(dp(4),dp(12),dp(4),dp(12));title.setContentDescription("照片结果，按住标题上下拖动窗口");header.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button close=button("关闭");close.setOnClickListener(v->close());header.addView(close);root.addView(header);
        title.setOnTouchListener(new View.OnTouchListener(){float x,y;int startX,startY;boolean dragged;@Override public boolean onTouch(View v,MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();startX=bounds.x;startY=bounds.y;dragged=false;return true;
                case MotionEvent.ACTION_MOVE:if(Math.abs(e.getRawX()-x)+Math.abs(e.getRawY()-y)>dp(6))dragged=true;if(dragged){bounds.x=startX+Math.round(e.getRawX()-x);bounds.y=startY+Math.round(e.getRawY()-y);fit();}return true;
                case MotionEvent.ACTION_UP:if(!dragged)v.performClick();return true;
                case MotionEvent.ACTION_CANCEL:return true;
                default:return false;
            }
        }});
        LinearLayout nav=new LinearLayout(context);nav.setGravity(Gravity.CENTER_VERTICAL);previous=button("上一组");next=button("下一组");page=text("");page.setGravity(Gravity.CENTER);previous.setOnClickListener(v->navigate(-1));next.setOnClickListener(v->navigate(1));nav.addView(previous);nav.addView(page,new LinearLayout.LayoutParams(0,-2,1));nav.addView(next);root.addView(nav);
        status=text("");status.setTextSize(13);status.setPadding(dp(4),dp(6),dp(4),dp(6));root.addView(status);
        grid=new GridView(context);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(5));grid.setVerticalSpacing(dp(5));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setAdapter(adapter);grid.setEmptyView(null);grid.setOnItemClickListener((p,v,pos,id)->{Search s=history.current();if(s!=null&&pos<s.matches.size())open(s.matches.get(pos));});root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        action=button("停止查找");action.setOnClickListener(v->{Search s=history.current();if(s==null)return;if(s.needsPermission)authorize(s);else{stop(s);s.status="已停止查找，保留已找到的照片";render();}});root.addView(action);
        bounds=new WindowManager.LayoutParams(1,1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);bounds.gravity=Gravity.TOP|Gravity.LEFT;
        Point display=screen();bounds.x=dp(12);bounds.y=Math.max(dp(24),display.y/5);fit();windows.addView(root,bounds);main.postDelayed(lifecycle,1000);
        root.getViewTreeObserver().addOnGlobalLayoutListener(()->{if(!closed){Point p=screen();int width=Math.max(1,Math.min(dp(420),p.x-dp(16))),height=Math.max(1,Math.min(dp(540),p.y-dp(32)));if(width!=bounds.width||height!=bounds.height)fit();}});
    }
    private Point screen(){Point p=new Point();windows.getDefaultDisplay().getSize(p);return p;}
    private void fit(){Point p=screen();bounds.width=Math.max(1,Math.min(dp(420),p.x-dp(16)));bounds.height=Math.max(1,Math.min(dp(540),p.y-dp(32)));bounds.x=PhotoWindowBounds.clamp(bounds.x,p.x,bounds.width);bounds.y=PhotoWindowBounds.clamp(bounds.y,p.y,bounds.height);if(root.getParent()!=null)try{windows.updateViewLayout(root,bounds);}catch(RuntimeException e){close();}}
    private void remember(){Search s=history.current();if(s!=null){s.first=grid.getFirstVisiblePosition();s.top=grid.getChildCount()==0?0:grid.getChildAt(0).getTop();}}
    private void navigate(int delta){remember();history.move(delta);displayed="";render();Search s=history.current();if(s!=null)grid.setSelectionFromTop(s.first,s.top);}
    private void search(PhotoQuery query){remember();for(Search old:history.all())if(old.needsPermission){stop(old);old.status="授权请求已取消，可重新提出查找";}if(running!=null&&!running.done){stop(running);running.status="已停止，保留本组结果";}Search s=new Search(query);history.add(s);displayed="";grid.setSelection(0);
        if(!query.supported){s.done=true;s.status="可说“帮我找一下相册里的人像”或“找身份证照片”。支持猫、狗、鸟、花、汽车、人像和身份证；暂不支持日期、颜色、持有人或组合条件。";render();return;}
        if(PhotoSearchEngine.hasAccess(context))start(s);else{s.needsPermission=true;s.status="需要照片权限，仅在手机本地识别已授权照片";render();}
    }
    private void start(Search s){if(running!=null&&running!=s&&!running.done){stop(running);running.status="已停止，保留本组结果";}s.needsPermission=false;s.done=false;s.status="正在准备本地识别…";running=s;render();
        PhotoSearchEngine.search(context,s.query,s.cancelled,(n,total,skipped,matches,done,error)->{
            if(closed||s.cancelled.get())return;s.matches=matches;s.done=done;
            s.status=!error.isEmpty()?error:(PhotoSearchEngine.partial(context)?"仅已授权照片 · ":"")+(done?"已检查 ":"正在检查 ")+n+" / "+total+" 张 · 找到 "+matches.size()+" 张"+(matches.size()>=60?"（本组最多60张）":"")+(done&&matches.isEmpty()?"，暂无匹配":"")+(skipped>0?" · "+skipped+" 张未能识别":"")+(PhotoQuery.ID_CARD.equals(s.query.label)?"\n仅按证件文字特征初筛，不核验真伪或持有人":"");
            if(history.current()==s)render();
        });
    }
    private void authorize(Search s){if(s.permissionPending)return;s.permissionPending=true;render();ResultReceiver result=new ResultReceiver(main){@Override protected void onReceiveResult(int code,Bundle data){s.permissionPending=false;if(closed||s.cancelled.get()||!history.all().contains(s))return;if(code==1&&history.current()==s)start(s);else if(code==1){s.needsPermission=false;s.done=true;s.status="已授权照片，请重新提出查找";render();}else{s.status="未获得照片权限，可再次授权或在系统设置中允许照片访问";render();}}};
        try{context.startActivity(new Intent(context,PhotoPermissionActivity.class).putExtra("result",result).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){s.permissionPending=false;s.status="无法打开授权，请在系统应用设置中允许照片访问";render();}}
    private void stop(Search s){s.cancelled.set(true);s.done=true;s.needsPermission=false;}
    private void render(){Search s=history.current();if(s==null||closed)return;title.setText((s.query.supported?s.query.chinese:"相册查找")+" · 拖动移动");page.setText(history.position()+" / "+history.size());previous.setEnabled(history.position()>1);next.setEnabled(history.position()<history.size());status.setText(s.status);action.setVisibility(s.needsPermission||!s.done?View.VISIBLE:View.GONE);action.setText(s.needsPermission?(s.permissionPending?"等待授权":"授权照片"):"停止查找");action.setEnabled(!s.permissionPending);
        String key=history.position()+":";for(PhotoSearchEngine.Match m:s.matches)key+=m.uri+"|";if(!key.equals(displayed)){displayed=key;adapter.notifyDataSetChanged();}}
    private void open(PhotoSearchEngine.Match match){
        if(!PhotoSearchEngine.hasAccess(context)){for(Search s:history.all()){stop(s);s.matches=new ArrayList<>();s.status="照片权限已变化，请重新查找并授权";}thumbs.evictAll();render();return;}
        Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(match.uri,"image/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("照片",match.uri));
        try{context.startActivity(intent);close();}catch(RuntimeException e){status.setText("照片无法打开，请确认照片仍存在且已安装图片查看器");}}
    private void close(){if(closed)return;closed=true;main.removeCallbacks(lifecycle);for(Search s:history.all())stop(s);thumbs.evictAll();try{windows.removeView(root);}catch(RuntimeException ignored){}if(current==this)current=null;}
    private final class PhotoAdapter extends BaseAdapter{
        @Override public int getCount(){Search s=history.current();return s==null?0:s.matches.size();}
        @Override public Object getItem(int p){return history.current().matches.get(p);}@Override public long getItemId(int p){return p;}
        @Override public boolean hasStableIds(){return true;}
        @Override public View getView(int pos,View reuse,android.view.ViewGroup parent){ImageView image=reuse instanceof ImageView?(ImageView)reuse:new ImageView(context);image.setLayoutParams(new AbsListView.LayoutParams(-1,dp(108)));image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackgroundColor(PetTheme.SOFT);
            PhotoSearchEngine.Match match=(PhotoSearchEngine.Match)getItem(pos);String key=match.uri.toString();image.setTag(key);image.setContentDescription("查看照片 "+(pos+1));Bitmap hit=thumbs.get(key);if(hit!=null){image.setImageBitmap(hit);return image;}image.setImageResource(android.R.drawable.ic_menu_gallery);
            if(pending.add(key))THUMBS.execute(()->{if(closed){main.post(()->pending.remove(key));return;}Bitmap b=null;try{b=PhotoSearchEngine.thumbnail(context,match.uri,192);}catch(Exception|OutOfMemoryError ignored){}final Bitmap loaded=b;main.post(()->{pending.remove(key);if(closed){if(loaded!=null)loaded.recycle();return;}if(loaded!=null){thumbs.put(key,loaded);for(int i=0;i<grid.getChildCount();i++){View cell=grid.getChildAt(i);if(key.equals(cell.getTag()))((ImageView)cell).setImageBitmap(loaded);}}});});return image;}
    }
    private TextView text(String value){TextView t=new TextView(context);t.setText(value);t.setTextColor(PetTheme.INK);t.setTextSize(14);return t;}
    private Button button(String value){Button b=new Button(context);b.setText(value);b.setTextSize(14);b.setTextColor(PetTheme.ACCENT);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);return b;}
    private int dp(int n){return Math.round(n*context.getResources().getDisplayMetrics().density);}
}
