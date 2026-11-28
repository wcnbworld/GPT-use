package com.requiem.pet;

import android.content.Context;
import android.media.*;
import android.os.*;

/** Audible local alarm with an explicit stop and a one-minute timeout. */
final class TimerSound {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Ringtone ringtone;
    private static MediaPlayer chime;
    private static Vibrator vibrator;
    private static boolean active;
    private static String owner="";
    private static final Runnable timeout=()->stop();
    static boolean active(){return active;}
    static boolean ownedBy(String id){return active&&owner.equals(id);}
    static void stopOwner(String id){if(ownedBy(id))stop();}
    static void start(Context c){start(c,"timer");}
    static void start(Context c,String id){
        stop();active=true;owner=id;
        AudioAttributes audio=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        try{
            if(id.startsWith("reminder:")){
                chime=MediaPlayer.create(c,R.raw.reminder_chime,audio,0);
                if(chime!=null){chime.setLooping(true);chime.start();}
            }
            if(chime==null){
                android.net.Uri uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                ringtone=RingtoneManager.getRingtone(c,uri);
                if(ringtone==null)ringtone=RingtoneManager.getRingtone(c,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
                if(ringtone!=null){ringtone.setAudioAttributes(audio);if(Build.VERSION.SDK_INT>=28)ringtone.setLooping(true);ringtone.play();}
            }
        }catch(RuntimeException ignored){}
        try{vibrator=c.getSystemService(Vibrator.class);if(vibrator!=null && vibrator.hasVibrator())vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,500},0),audio);}catch(RuntimeException ignored){}
        main.postDelayed(timeout,60000);
    }
    static void stop(){
        main.removeCallbacks(timeout);
        if(ringtone!=null){try{ringtone.stop();}catch(RuntimeException ignored){}ringtone=null;}
        if(chime!=null){try{chime.stop();}catch(RuntimeException ignored){}chime.release();chime=null;}
        if(vibrator!=null){try{vibrator.cancel();}catch(RuntimeException ignored){}vibrator=null;}
        active=false;owner="";
    }
}
