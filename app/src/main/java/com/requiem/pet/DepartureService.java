package com.requiem.pet;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import org.json.*;
/** User-started location foreground service. Coordinates never leave this private store. */
public final class DepartureService extends Service implements LocationListener {
    private static volatile DepartureService current;private static volatile String lastStatus="出门提醒未开启",placeResult="";
    private final Handler main=new Handler(Looper.getMainLooper());private LocationManager locations;private DeparturePolicy policy;private boolean settingHome;private long pendingAt;private String pending="";private int radius;private boolean gpsSubscribed;private long lastGood=-1,trackingSince,placeRevision,collectionRevision;private String placeName="",captureToken="";private boolean foregroundStarted;private volatile long lastFixWall;private long lastObservedStamp=-1;private volatile double lastDistance=-1,lastAccuracy=-1;private volatile String deliveryStatus="";
    private volatile long receivedCount,acceptedCount,lastReceivedWall;private volatile String fixStatus="等待定位",probeStatus="",lastProvider="";
    private LocationListener probe;private long probeGeneration;private volatile boolean probing;
    private final Runnable probeTimeout=()->{cancelProbe();probeStatus="上次检查在30秒内未取得更新的准确位置；请检查位置服务、精确定位权限和室外信号";};
    static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("departure-location",0);}
    static synchronized int radius(Context c){
        android.content.SharedPreferences p=prefs(c);boolean upgraded=p.getInt("rangeVersion",0)>=1;
        int saved=p.getInt("radius",DepartureRange.DEFAULT),value=DepartureRange.resolveStored(saved,p.contains("radius"),upgraded);
        if(!upgraded||saved!=value)p.edit().putInt("radius",value).putInt("rangeVersion",1).apply();
        return value;
    }
    static boolean permitted(Context c){return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    static JSONObject snapshot(Context c){
        DepartureService service=current;
        try{PlaceBook book=PlaceStore.load(c);return JsonData.object("enabled",prefs(c).getBoolean("enabled",false),"hasHome",book.size()>0,"places",book.rows(),"placeLimit",PlaceBook.LIMIT,"adding",service!=null&&service.settingHome,"result",placeResult,"running",service!=null,"permission",permitted(c),"radius",radius(c),"status",service!=null?lastStatus:prefs(c).getBoolean("enabled",false)?"定位提醒未运行，请回到设置点击保存并开启":lastStatus,"lastFixAt",service==null?0:service.lastFixWall,"distanceMeters",service==null?-1:service.lastDistance,"accuracyMeters",service==null?-1:service.lastAccuracy,"deliveryStatus",service==null?"":service.deliveryStatus,"lastAt",prefs(c).getLong("lastAt",0),"diagnostics",service==null?JsonData.object("running",false):JsonData.object("received",service.receivedCount,"accepted",service.acceptedCount,"lastReceivedAt",service.lastReceivedWall,"provider",service.lastProvider,"fixStatus",service.fixStatus,"probeStatus",service.probeStatus,"probing",service.probing,"gpsSubscribed",service.gpsSubscribed));}
        catch(Exception invalid){return JsonData.object("enabled",prefs(c).getBoolean("enabled",false),"hasHome",false,"places",new JSONArray(),"placeError",true,"status",invalid.getMessage(),"radius",radius(c));}
    }
    static void clearResult(){placeResult="";}
    static void placesChanged(Context c){prefs(c).edit().remove("captureToken").apply();DepartureService s=current;if(s==null){if(PlaceStore.load(c).size()==0)stop(c);return;}s.pending="";s.settingHome=false;s.main.removeCallbacks(s.timeout);if(PlaceStore.load(c).size()==0){stop(c);return;}if(prefs(c).getBoolean("enabled",false))s.onStartCommand(new Intent(c,DepartureService.class).setAction("on"),0,0);else s.stopSelf();}
    static void cancelAdding(Context c){prefs(c).edit().remove("captureToken").apply();DepartureService s=current;if(s!=null&&s.settingHome){placesChanged(c);placeResult="已取消新增地点，已保存地点未更改";}}
    static void pause(Context c){prefs(c).edit().remove("captureToken").apply();c.stopService(new Intent(c,DepartureService.class));lastStatus="出门提醒已暂停，设置保留";}
    static void resumeSaved(Context c){
        if(current!=null||!prefs(c).getBoolean("enabled",false)||!PetRepository.get(c).overlayActive||!permitted(c))return;
        try{if(PlaceStore.load(c).size()==0)return;LocationManager manager=c.getSystemService(LocationManager.class);if(!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)&&!manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))return;c.startForegroundService(new Intent(c,DepartureService.class).setAction("on"));}
        catch(RuntimeException unavailable){lastStatus="设置已保留，定位提醒暂未运行，请保持软件前台重试";}
    }
    static void stop(Context c){prefs(c).edit().putBoolean("enabled",false).remove("captureToken").apply();c.stopService(new Intent(c,DepartureService.class));lastStatus="出门提醒已关闭";}
    @Override public void onCreate(){super.onCreate();current=this;locations=getSystemService(LocationManager.class);}
    private Notification foregroundNotification(boolean adding){
        NotificationManager nm=getSystemService(NotificationManager.class);NotificationChannel channel=new NotificationChannel("departure-location","出门位置提醒",NotificationManager.IMPORTANCE_LOW);channel.setSound(null,null);nm.createNotificationChannel(channel);
        PendingIntent open=PendingIntent.getActivity(this,81,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"departure-location").setSmallIcon(com.requiem.pet.R.drawable.ic_pet).setContentTitle("桌宠出门提醒").setContentText(adding?"正在获取当前位置以新增常驻地点":"低频检测离开常驻地点；可在软件设置中关闭").setContentIntent(open).setOngoing(true).setSound(null).build();
    }
    private void ensureForegroundBeforeStop(boolean adding){
        if(foregroundStarted)return;
        try{
            Notification notification=foregroundNotification(adding);
            if(Build.VERSION.SDK_INT>=29)startForeground(19,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(19,notification);
            foregroundStarted=true;
        }catch(RuntimeException ignored){}
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        boolean addingIntent=intent!=null&&"home".equals(intent.getAction());
        if(intent==null||!permitted(this)||!PetRepository.get(this).overlayActive){lastStatus="请先开启悬浮桌宠，并允许精确定位";ensureForegroundBeforeStop(addingIntent);stopSelf();return START_NOT_STICKY;}
        if(addingIntent){String incoming=intent.getStringExtra("captureToken");if(incoming==null||!incoming.equals(prefs(this).getString("captureToken",""))){if(!foregroundStarted){ensureForegroundBeforeStop(true);stopSelf();}return START_NOT_STICKY;}}
        if("check".equals(intent.getAction())&&settingHome){probeStatus="正在新增地点，请完成或取消后再检查";return START_NOT_STICKY;}
        cancelProbe();
        boolean wasSettingHome=settingHome;int previousRadius=radius;settingHome=addingIntent;captureToken=settingHome?intent.getStringExtra("captureToken"):"";radius=radius(this);
        if(!settingHome&&!prefs(this).getBoolean("enabled",false)){ensureForegroundBeforeStop(false);stopSelf();return START_NOT_STICKY;}
        try{
            PlaceBook book=PlaceStore.load(this);boolean preservePolicy=!settingHome&&!wasSettingHome&&policy!=null&&previousRadius==radius&&placeRevision==book.revision();placeRevision=book.revision();if(!preservePolicy){pending="";deliveryStatus="";lastObservedStamp=-1;lastGood=-1;lastFixWall=0;lastDistance=-1;lastAccuracy=-1;fixStatus="等待定位";}
            if(settingHome){if(intent.getLongExtra("placeRevision",-1)!=book.revision())throw new IllegalArgumentException("地点列表已变化，旧的定位请求已取消，请重试");placeName=book.prepareName(intent.getStringExtra("placeName"));collectionRevision=book.revision();placeResult="正在定位以新增“"+placeName+"”…";}
            else if(book.size()==0){lastStatus="请先添加常驻地点，原开关设置已保留";ensureForegroundBeforeStop(false);stopSelf();return START_NOT_STICKY;}
            Notification notification=foregroundNotification(settingHome);
            if(Build.VERSION.SDK_INT>=29)startForeground(19,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);else startForeground(19,notification);foregroundStarted=true;
            locations.removeUpdates(this);gpsSubscribed=false;trackingSince=SystemClock.elapsedRealtime();boolean registered=false;
            for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER})if(locations.isProviderEnabled(provider)){locations.requestLocationUpdates(provider,settingHome?5000:60000,0,this,Looper.getMainLooper());registered=true;if(provider.equals(LocationManager.GPS_PROVIDER))gpsSubscribed=true;if(provider.equals(LocationManager.NETWORK_PROVIDER)&&!settingHome)break;}
            if(!registered){lastStatus="系统定位已关闭，请在手机设置开启位置服务后重试";placeResult=lastStatus;settingHome=false;stopSelf();return START_NOT_STICKY;}
            if(!preservePolicy)policy=new DeparturePolicy(radius,prefs(this).getLong("lastAt",0));lastStatus=settingHome?"正在定位，请在常驻地点稍等；精度不足时不会保存":"正在低频检测位置，先确认进入任一常驻地点，再判断离开全部范围";
            main.removeCallbacks(timeout);if(settingHome)main.postDelayed(timeout,90000);main.removeCallbacks(deliver);main.postDelayed(deliver,15000);
            if(!settingHome)seedFreshLocation();
            if("check".equals(intent.getAction()))requestProbe();
        }catch(IllegalArgumentException invalid){lastStatus=invalid.getMessage();placeResult=lastStatus;ensureForegroundBeforeStop(settingHome);stopSelf();}catch(SecurityException denied){lastStatus="定位权限不可用，请重新允许精确定位";placeResult=lastStatus;settingHome=false;ensureForegroundBeforeStop(false);stopSelf();}catch(RuntimeException failure){lastStatus="系统未允许启动定位，请保持软件前台并检查位置服务";placeResult=lastStatus;settingHome=false;ensureForegroundBeforeStop(false);stopSelf();}
        return START_NOT_STICKY;
    }
    private void finishAddingFailure(String reason){if(captureToken.equals(prefs(this).getString("captureToken","")))prefs(this).edit().remove("captureToken").apply();settingHome=false;main.removeCallbacks(timeout);if(prefs(this).getBoolean("enabled",false))onStartCommand(new Intent(this,DepartureService.class).setAction("on"),0,0);else stopSelf();placeResult=reason;}
    private final Runnable timeout=()->{if(settingHome)finishAddingFailure("未取得足够准确的位置，未新增或更改地点，请到信号较好的位置重试");};
    @Override public void onLocationChanged(Location fix){
        long elapsed=SystemClock.elapsedRealtime(),stamp=fix.getElapsedRealtimeNanos()/1000000L;
        receivedCount++;lastReceivedWall=System.currentTimeMillis();lastProvider=fix.getProvider()==null?"未知来源":fix.getProvider();
        String rejected=DepartureFixPolicy.rejection(fix.getLatitude(),fix.getLongitude(),fix.hasAccuracy(),fix.getAccuracy(),stamp,elapsed,radius,settingHome?-1:lastObservedStamp);
        if(!rejected.isEmpty()){fixStatus=rejected;if(!settingHome&&!rejected.contains("重复"))fallbackGps();return;}
        acceptedCount++;fixStatus="已收到有效定位";lastObservedStamp=stamp;lastGood=stamp;lastFixWall=System.currentTimeMillis()-(elapsed-stamp);lastAccuracy=fix.getAccuracy();
        if(probing){cancelProbe();probeStatus="已取得更新的准确位置，离开判定见下方状态";}
        if(settingHome){
            if(!captureToken.equals(prefs(this).getString("captureToken",""))){finishAddingFailure("新增地点已取消，原有地点未更改");return;}
            try{PlaceStore.add(this,placeName,fix.getLatitude(),fix.getLongitude(),(double)fix.getAccuracy(),collectionRevision);}
            catch(Exception failed){finishAddingFailure(failed instanceof IllegalArgumentException?failed.getMessage():"地点保存失败，原有地点保留");return;}
            settingHome=false;main.removeCallbacks(timeout);String savedName=placeName;
            if(prefs(this).getBoolean("enabled",false)){onStartCommand(new Intent(this,DepartureService.class).setAction("on"),0,0);if(policy!=null)policy.observe(0,fix.getAccuracy(),stamp,System.currentTimeMillis());}else stopSelf();
            placeResult="已保存地点“"+savedName+"”，坐标仅存本机";lastStatus=prefs(this).getBoolean("enabled",false)?"位置检测运行中":"出门提醒未开启";return;
        }
        try{
            PlaceBook book=PlaceStore.load(this);if(book.size()==0){lastStatus="请先添加常驻地点";stop(this);return;}
            if(placeRevision!=book.revision()){placeRevision=book.revision();pending="";policy=new DeparturePolicy(radius,prefs(this).getLong("lastAt",0));}
            double distance=book.nearest(fix.getLatitude(),fix.getLongitude());lastDistance=distance;
            lastStatus="距最近地点约"+Math.round(distance)+"米，定位精度约"+Math.round(fix.getAccuracy())+"米";
            if(distance+fix.getAccuracy()<=radius){pending="";deliveryStatus="";}
            if(policy.observe(distance,fix.getAccuracy(),stamp,System.currentTimeMillis())){
                pending="已确认离开";pendingAt=elapsed;deliveryStatus="已确认离开，等待显示提醒";
            }
            if(pending.isEmpty()){
                long cooldown=policy.cooldownRemaining(System.currentTimeMillis());
                deliveryStatus=cooldown>0?"已提醒，冷却剩余约"+((cooldown+59999)/60000)+"分钟":policy.confirming()?"已超出范围，正在等待至少一分钟的连续定位确认":policy.armed()?"已确认在地点范围内，等待离开":"需先取得地点范围内的准确定位，才能判断本次离开";
            }
        }catch(Exception invalid){lastStatus="请先设置常驻地点";stopSelf();}
    }
    private void seedFreshLocation(){
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
        Location best=null;long now=SystemClock.elapsedRealtime();
        for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER})try{
            if(!locations.isProviderEnabled(provider))continue;Location fix=locations.getLastKnownLocation(provider);
            if(fix==null||!fix.hasAccuracy()||fix.getAccuracy()>Math.min(100,radius/2))continue;
            long stamp=fix.getElapsedRealtimeNanos()/1000000L;if(stamp>now||now-stamp>120000)continue;
            if(best==null||fix.getElapsedRealtimeNanos()>best.getElapsedRealtimeNanos())best=fix;
        }catch(RuntimeException ignored){}
        if(best!=null)onLocationChanged(best);
    }
    private void fallbackGps(){if(gpsSubscribed||checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;try{if(locations.isProviderEnabled(LocationManager.GPS_PROVIDER)){locations.requestLocationUpdates(LocationManager.GPS_PROVIDER,30000,0,this,Looper.getMainLooper());gpsSubscribed=true;lastStatus="定位更新不足，已尝试低频GPS；请到信号较好的位置";}}catch(RuntimeException ignored){lastStatus="未获得准确位置，请检查定位权限和系统位置服务";}}
    private void cancelProbe(){if(probing)probeStatus="位置检查已结束或取消";probeGeneration++;probing=false;main.removeCallbacks(probeTimeout);if(probe!=null&&locations!=null)try{locations.removeUpdates(probe);}catch(RuntimeException ignored){}probe=null;}
    private void requestProbe(){
        cancelProbe();if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){probeStatus="精确定位权限不可用，请重新授权";return;}final long ticket=probeGeneration;probing=true;probeStatus="正在检查当前位置（最长30秒），不会伪造离开事件";
        probe=new LocationListener(){public void onLocationChanged(Location fix){if(probing&&ticket==probeGeneration)DepartureService.this.onLocationChanged(fix);}public void onProviderDisabled(String p){}public void onProviderEnabled(String p){}public void onStatusChanged(String p,int s,Bundle b){}};
        boolean registered=false;
        for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER})try{if(locations.isProviderEnabled(provider)){locations.requestSingleUpdate(provider,probe,Looper.getMainLooper());registered=true;}}catch(SecurityException denied){cancelProbe();probeStatus="精确定位权限已失效，请重新授权";return;}catch(RuntimeException unavailable){/* Try the other provider. */}
        if(!probing||ticket!=probeGeneration)return;
        if(!registered){cancelProbe();probeStatus="未能请求定位，请检查系统位置服务与精确定位权限";return;}
        main.postDelayed(probeTimeout,30000);
    }
    private final Runnable deliver=new Runnable(){public void run(){
        if(!permitted(DepartureService.this)||!prefs(DepartureService.this).getBoolean("enabled",false)&&!settingHome){lastStatus="定位提醒已停止，请检查开关与权限";stopSelf();return;}
        long elapsed=SystemClock.elapsedRealtime();
        if(!settingHome&&elapsed-(lastGood>=0?lastGood:trackingSince)>120000)fallbackGps();
        if(!pending.isEmpty()){
            AiController ai=AiController.get(DepartureService.this);PetRepository pet=PetRepository.get(DepartureService.this);
            boolean unlocked=getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();
            DepartureDeliveryPolicy.State state=DepartureDeliveryPolicy.evaluate(true,pendingAt,lastGood,elapsed,lastDistance,lastAccuracy,radius,unlocked,pet.overlayActive,pet.quiet(),ai.gameQuietActive()||ai.gameTrActive(),ai.busy(),VoiceCaptureActivity.isActive());
            deliveryStatus=DepartureDeliveryPolicy.text(state);
            if(state==DepartureDeliveryPolicy.State.EXPIRED)pending="";
            else if(state==DepartureDeliveryPolicy.State.READY){
                JSONObject info=DeviceInfo.read(DepartureService.this,false);String text="好像出门啦，钥匙别落下。"+(info.has("battery_percent")?"手机还有"+info.optInt("battery_percent")+"%电。":"");
                if(PetService.batteryNotice(text)||ai.settings.proactiveNotifyAllowed("departure")){long sentAt=System.currentTimeMillis();policy.delivered(sentAt);prefs(DepartureService.this).edit().putLong("lastAt",sentAt).apply();ai.recordDeparture(text);pending="";deliveryStatus="出门提醒已显示";}
            }
        }
        main.postDelayed(this,15000);
    }};
    @Override public void onProviderDisabled(String provider){lastStatus="定位来源不可用，请检查系统位置服务";}
    @Override public void onProviderEnabled(String provider){}
    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    @Override public void onDestroy(){cancelProbe();try{if(locations!=null)locations.removeUpdates(this);}catch(RuntimeException ignored){}main.removeCallbacksAndMessages(null);if(current==this)current=null;foregroundStarted=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
