package com.requiem.pet;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/** A bounded, user-requested location lookup. Only a public locality label leaves this class. */
final class ChatLocation {
    private static final String[] PROVIDERS={LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER};
    private static final ExecutorService GEOCODER=Executors.newSingleThreadExecutor(
        task->new Thread(task,"ChatGeocoder"));

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
            ||context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    static String area(Context context) throws IOException,InterruptedException {
        if(!permitted(context))throw new IOException("请打开桌宠主界面提问，并允许位置权限。也可以在系统设置中为桌宠开启位置权限。");
        LocationManager manager=context.getSystemService(LocationManager.class);
        if(manager==null||android.os.Build.VERSION.SDK_INT>=28&&!manager.isLocationEnabled())throw new IOException("请先在手机系统设置开启位置服务。");
        Location fix=findFix(manager);
        if(fix==null)throw new IOException("未取得近期定位。请保持桌宠主界面可见，到信号较好的地方再试一次。");
        if(!Geocoder.isPresent())throw new IOException("手机没有可用的地名查询服务，你可以直接告诉我所在城市或区域。");
        Future<String> lookup=GEOCODER.submit(()->{
            List<Address> addresses=new Geocoder(context,Locale.SIMPLIFIED_CHINESE)
                .getFromLocation(fix.getLatitude(),fix.getLongitude(),1);
            if(addresses==null||addresses.isEmpty())return "";
            Address a=addresses.get(0);
            String city=a.getLocality()!=null?a.getLocality():a.getAdminArea();
            String district=a.getSubLocality()!=null?a.getSubLocality():a.getSubAdminArea();
            return ChatLocationQuery.locality(city,district,fix.getAccuracy()<=250?a.getThoroughfare():null);
        });
        try {
            String label=lookup.get(6,TimeUnit.SECONDS);
            if(!label.isEmpty())return label;
        }catch(ExecutionException|TimeoutException unavailable){
            // A platform geocoder can be unavailable even after Android returns a valid fix.
        }finally{if(!lookup.isDone())lookup.cancel(true);}
        throw new IOException("已定位，但暂时无法识别地名。请直接告诉我所在城市或区域。");
    }

    private static Location findFix(LocationManager manager) throws InterruptedException {
        Location best=null;
        for(String provider:PROVIDERS){
            try{
                if(!manager.isProviderEnabled(provider))continue;
                Location last=manager.getLastKnownLocation(provider);
                if(usable(last)&&(best==null||last.getAccuracy()<best.getAccuracy()))best=last;
            }catch(SecurityException denied){/* Location permission may be revoked during the request. */}
            catch(RuntimeException unavailable){/* GPS provider may be unavailable. */}
        }
        if(best!=null&&best.getAccuracy()<=1000)return best;
        AtomicReference<Location> fresh=new AtomicReference<>();
        CountDownLatch available=new CountDownLatch(1);
        LocationListener listener=new LocationListener(){
            @Override public void onLocationChanged(Location location){
                if(usable(location)){fresh.compareAndSet(null,location);available.countDown();}
            }
            @Override public void onProviderEnabled(String provider){}
            @Override public void onProviderDisabled(String provider){}
            @Override public void onStatusChanged(String provider,int status,Bundle extras){}
        };
        boolean subscribed=false;
        try{
            for(String provider:PROVIDERS)try{
                if(!manager.isProviderEnabled(provider))continue;
                manager.requestSingleUpdate(provider,listener,Looper.getMainLooper());
                subscribed=true;
            }catch(SecurityException denied){/* Try a provider permitted by the current grant. */}
            catch(RuntimeException unavailable){/* Try the other enabled provider. */}
            if(subscribed)available.await(7500,TimeUnit.MILLISECONDS);
        }finally{
            if(subscribed)try{manager.removeUpdates(listener);}catch(RuntimeException unavailable){}
        }
        Location current=fresh.get();
        return current==null?best:current;
    }

    private static boolean usable(Location location) {
        if(location==null||!location.hasAccuracy()||!Float.isFinite(location.getAccuracy())
            ||location.getAccuracy()<=0||location.getAccuracy()>12000)return false;
        long age=SystemClock.elapsedRealtimeNanos()-location.getElapsedRealtimeNanos();
        return age>=0&&age<=TimeUnit.MINUTES.toNanos(2);
    }
}
