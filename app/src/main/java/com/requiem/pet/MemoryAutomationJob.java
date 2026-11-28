package com.requiem.pet;

import android.app.job.*;
import android.content.*;

/** Persisted inexact OS maintenance; missed periods are coalesced into a single catch-up pass. */
public final class MemoryAutomationJob extends JobService {
    private final java.util.Set<JobParameters> activeJobs=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    static void schedule(Context context,org.json.JSONObject config){
        schedule(context,config,AiController.get(context).storyActive());
    }
    static void schedule(Context context,org.json.JSONObject config,boolean storyActive){
        JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(!storyActive&&!config.optBoolean("memory")&&!config.optBoolean("search")&&!config.optBoolean("briefing")&&!config.optBoolean("persona")){
            scheduler.cancel(22901);scheduler.cancel(22902);return;
        }
        java.time.ZonedDateTime now=java.time.ZonedDateTime.now(MemoryTime.zone(config.optString("zone")));
        java.time.ZonedDateTime next=now.toLocalDate().atStartOfDay(now.getZone()).plusHours(config.optInt("dayHour"));
        if(!next.isAfter(now))next=next.plusDays(1);
        java.time.ZonedDateTime brief=now.toLocalDate().atStartOfDay(now.getZone()).plusHours(config.optInt("briefHour",9));
        if(!brief.isAfter(now))brief=brief.plusDays(1);
        if(config.optBoolean("briefing")&&brief.isBefore(next))next=brief;
        scheduler.schedule(new JobInfo.Builder(22902,new ComponentName(context,MemoryAutomationJob.class))
            .setPersisted(true).setMinimumLatency(Math.max(1000,java.time.Duration.between(now,next).toMillis())).build());
        long period=Math.max(15,config.optInt("checkMinutes",30))*60000L;
        JobInfo pending=scheduler.getPendingJob(22901);
        if(pending!=null&&pending.getIntervalMillis()==period)return;
        JobInfo job=new JobInfo.Builder(22901,new ComponentName(context,MemoryAutomationJob.class))
            .setPersisted(true).setPeriodic(period).setBackoffCriteria(5*60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
        scheduler.schedule(job);
    }
    @Override public boolean onStartJob(JobParameters params){
        synchronized(activeJobs){activeJobs.add(params);}
        final boolean[] returning={true};
        final boolean[] completedSync={false};
        AiController.get(this).runMemoryAutomation(()->{
            synchronized(activeJobs){if(!activeJobs.remove(params))return;}
            try{
                AiController.get(this).rescheduleAutomation();
            }catch(RuntimeException ignored){
            }finally{
                if(returning[0])completedSync[0]=true;
                else jobFinished(params,false);
            }
        });
        returning[0]=false;
        return !completedSync[0];
    }
    @Override public boolean onStopJob(JobParameters params){
        boolean empty;
        synchronized(activeJobs){activeJobs.remove(params);empty=activeJobs.isEmpty();}
        if(empty)AiController.get(this).stopMemoryAutomation();
        return true;
    }
}
