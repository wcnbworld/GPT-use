package com.requiem.pet;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;

/** Shared by the activity and overlay service, keeping a single source of truth. */
public final class PetRepository {
    private static PetRepository instance;
    public static synchronized PetRepository get(Context context) {
        if (instance == null) instance = new PetRepository(context.getApplicationContext());
        return instance;
    }
    private final SharedPreferences prefs;
    private final Context widgetContext;
    private final ActionCatalog catalog;
    private final FrameStore frames;
    private final java.util.Random actionRandom=new java.util.Random();
    private String passiveKey="", passiveId="idle";
    private long actionSequence, nextActionSequence, actionStartedAt, presentedSequence=-1;
    private final ReplyPresence replyPresence=new ReplyPresence();
    private long timedReplySequence=-1, heldReplySequence, heldReplyStartedAt;
    private boolean heldReplyPresented;
    private String heldReply="";
    private final java.util.Set<Object> wallpaperOwners=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    synchronized void wallpaperVisible(Object owner,boolean visible){if(visible)wallpaperOwners.add(owner);else wallpaperOwners.remove(owner);}
    private final PlaybackWait frameWait=new PlaybackWait();
    private final PetState state = new PetState();
    private final TouchReplies touchReplies;
    private final AiFlavorBook aiFlavors;
    private boolean aiFlavorEnabled=true,idleIsAi;
    private String aiFlavorScene="";
    private String touchReply;
    private long touchReplyAt,idleReplyAt;
    private String idleReply="",idleReplyContext="";
    private JSONArray journal;
    private long lastSaved;
    public volatile boolean overlayActive;

    private PetRepository(Context context) {
        widgetContext=context.getApplicationContext();prefs = context.getSharedPreferences("requiem", Context.MODE_PRIVATE); catalog=new ActionCatalog(context);frames=new FrameStore(context);
        if(!prefs.contains("singleAppearancePack"))prefs.edit().putString("singleAppearancePack",Appearance.normalize(prefs.getString("appearance","q"))).commit();
        SettingsDefaults.fill(prefs,SettingsUpgradePolicy.defaults("size",size(),"opacity",prefs.getInt("opacity",100),"edgeMode",edgeMode(),"snap",snap(),"wander",wander(),"quiet",quiet(),"reduceMotion",reduceMotion(),"touchThrough",touchThrough(),"petName",petName()));
        java.util.List<String> prior = new java.util.ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString("touchReplies", "[]"));
            for (int i = Math.max(0, saved.length() - LocalSayings.HISTORY); i < saved.length(); i++) prior.add(saved.optString(i));
        } catch (Exception ignored) { }
        touchReplies = new TouchReplies(new java.util.Random(), prior);
        aiFlavors=new AiFlavorBook(prefs.getString("aiFlavorHistory","{}"));
        touchReply = prefs.getString("touchReply", "嗯？是想找我聊两句吗？");
        state.hunger = prefs.getInt("hunger", 78);
        state.energy = prefs.getInt("energy", 86);
        state.mood = prefs.getInt("mood", 92);
        state.interactions = prefs.getLong("interactions", 0);
        state.companionSeconds = prefs.getLong("companion", 0);
        state.focusSeconds = prefs.getLong("focusTotal", 0);
        state.focusDeadline = prefs.getLong("deadline", 0);
        state.focusRemaining = prefs.getLong("remaining", 0);
        state.focusDuration = prefs.getLong("duration", 25 * 60_000);
        state.lastTick = prefs.getLong("lastTick", System.currentTimeMillis());
        state.action = prefs.getString("action", "idle");
        state.actionUntil = prefs.getLong("actionUntil", 0);
        try { journal = new JSONArray(prefs.getString("journal", "[]")); }
        catch (Exception ignored) { journal = new JSONArray(); }
    }

    public synchronized void tick() {
        long now = System.currentTimeMillis();
        boolean finished=frameWait.tick(state,appearance(),actionSequence,now,android.os.SystemClock.uptimeMillis(),overlayActive||!wallpaperOwners.isEmpty());
        if (finished) {
            addEvent("完成了一段专注", "focus");
            save();
        }
        if (now - lastSaved > 15_000) save();
    }
    public synchronized String action() { tick(); return shownAction(); }
    private String shownAction(){return heldReply.isEmpty()?state.action:heldReply;}
    public ActionCatalog catalog() { return catalog; }
    public String petName() { return prefs.getString("petName","桌宠"); }
    public synchronized boolean hasTrigger(String event,long hold) {
        JSONArray items=catalog.items(appearance());for(int i=0;i<items.length();i++)if(ActionRules.matches(items.optJSONObject(i),event,hold))return true;return false;
    }
    public synchronized boolean trigger(String event,long hold) {
        if(!hasTrigger(event,hold))return false;
        JSONObject choice=ActionRules.choose(catalog.items(appearance()),event,hold,actionRandom);
        if(choice!=null)playAction(choice.optString("id"));else {frameWait.clear();state.action="idle";state.actionUntil=0;save();}
        return true;
    }
    synchronized boolean playReplyAction() {
        if(replyPresence.active())return false;
        JSONObject choice=ActionRules.choose(catalog.items(appearance()),ActionRules.REPLY,0,actionRandom);
        if(choice==null)return false;
        playAction(choice.optString("id"));
        timedReplySequence=actionSequence;
        return true;
    }

    static void replyPresence(Context context,Object owner,boolean visible){
        PetRepository repository=get(context);
        boolean changed=visible?repository.beginReply(owner):repository.endReply(owner);
        if(changed)PetService.replyActionChanged();
    }

    synchronized boolean replying(){return replyPresence.active();}

    private synchronized boolean beginReply(Object owner){
        if(!replyPresence.begin(owner))return false;
        tick();
        JSONObject current=catalog.item(appearance(),state.action);
        if(timedReplySequence==actionSequence&&current!=null&&ActionRules.REPLY.equals(current.optString("trigger"))){
            heldReply=state.action;
            heldReplySequence=actionSequence;
            heldReplyStartedAt=actionStartedAt;
            heldReplyPresented=presentedSequence==actionSequence;
        }else{
            JSONObject choice=ActionRules.choose(catalog.items(appearance()),ActionRules.REPLY,0,actionRandom);
            if(choice==null)return true;
            heldReply=choice.optString("id");
            heldReplySequence=++nextActionSequence;
            heldReplyStartedAt=System.currentTimeMillis();
            heldReplyPresented=false;
        }
        return true;
    }

    private synchronized boolean endReply(Object owner){
        if(!replyPresence.end(owner))return false;
        if(!heldReply.isEmpty()&&actionSequence==heldReplySequence&&state.action.equals(heldReply))stopAction();
        heldReply="";
        return true;
    }

    public synchronized void playAction(String id) {
        JSONObject rule=catalog.item(appearance(),id);if(rule==null)return;
        frameWait.clear();actionSequence=++nextActionSequence;actionStartedAt=System.currentTimeMillis();
        state.action=id;state.actionUntil=ActionPlayback.deadline(id,rule.optString("trigger"),System.currentTimeMillis(),frames.actionDuration(appearance(),id,rule.optString("name"),rule.optLong("durationMs",4500),rule.optInt("fps",8),frames.frameCount(appearance(),id)));
        awaitingFrames(id,actionSequence);save();
    }
    public synchronized String passiveAction(String event) {
        String key=event+":"+appearance();
        if(!key.equals(passiveKey)){passiveKey=key;JSONObject r=ActionRules.choose(catalog.items(appearance()),event,0,actionRandom);passiveId=r==null?"idle":r.optString("id");}
        return passiveId;
    }
    public synchronized void awaitingFrames(String id,long sequence) {
        if(state.action.equals(id)&&state.actionUntil>0&&sequence==actionSequence)frameWait.begin(id,appearance(),sequence,android.os.SystemClock.uptimeMillis());
    }
    public synchronized void framesReady(String id,long sequence){framesReady(id,sequence,0);}
    public synchronized void framesReady(String id,long sequence,int count) {
        if(!heldReply.isEmpty()&&sequence==heldReplySequence&&id.equals(heldReply)){
            if(!heldReplyPresented){heldReplyPresented=true;heldReplyStartedAt=System.currentTimeMillis();}
            return;
        }
        JSONObject r=catalog.item(appearance(),id);
        if(sequence==actionSequence&&sequence!=presentedSequence&&state.action.equals(id)&&r!=null&&frameWait.show(state,appearance(),sequence,System.currentTimeMillis(),android.os.SystemClock.uptimeMillis(),frames.actionDuration(appearance(),id,r.optString("name"),r.optLong("durationMs",4500),r.optInt("fps",8),count))){
            presentedSequence=sequence;actionStartedAt=System.currentTimeMillis();save();
        }
    }

    public synchronized void webFramesShown(String pack,String id,long sequence,boolean authored){
        if(!overlayActive&&appearance().equals(pack))framesReady(id,sequence,authored?frames.frameCount(pack,id):0);
    }
    public synchronized void extendPlayback(String id,String pack,long sequence,long delay){
        if(sequence==actionSequence&&appearance().equals(pack)&&state.action.equals(id)&&state.actionUntil>0&&frameWait.finish(id,pack,sequence,android.os.SystemClock.uptimeMillis())){state.actionUntil+=Math.max(0,delay);actionStartedAt+=Math.max(0,delay);save();}
    }
    public synchronized void stopAction() {frameWait.clear();actionSequence=++nextActionSequence;state.action="idle";state.actionUntil=0;save();}
    public synchronized void cancelFrameWait() { frameWait.clear(); }
    public synchronized long actionSequence() { return heldReply.isEmpty()?actionSequence:heldReplySequence; }
    public synchronized void clearPassive() { passiveKey=""; }
    public boolean originalGif(String id){return originalGif(appearance(),id);}
    public boolean originalGif(String pack,String id){JSONObject item=catalog.item(pack,id);return item==null||GifPlayback.original(item.optString("gifTiming","original"));}
    public int actionScale(String id){return actionScale(appearance(),id);}
    public int actionScale(String pack,String id){JSONObject item=catalog.item(pack,id);return item==null?100:item.optInt("scalePercent",100);}
    public int actionFps(String id){return actionFps(appearance(),id);}
    public int actionFps(String pack,String id) { JSONObject item=catalog.item(pack,id);return item==null?8:item.optInt("fps",8); }
    public synchronized long[] holdThresholds() {
        java.util.TreeSet<Long> values=new java.util.TreeSet<>();JSONArray items=catalog.items(appearance());for(int i=0;i<items.length();i++){JSONObject r=items.optJSONObject(i);if("hold".equals(r.optString("trigger")))values.add(r.optLong("holdMs",1000));}
        long[] out=new long[values.size()];int n=0;for(long v:values)out[n++]=v;return out;
    }
    public int maxTaps() { int maximum=4;JSONArray items=catalog.items(appearance());for(int i=0;i<items.length();i++){String t=items.optJSONObject(i).optString("trigger");if(t.matches("click[1-8]"))maximum=Math.max(maximum,Integer.parseInt(t.substring(5)));}return maximum; }
    public synchronized boolean focusRunning() { return state.focusDeadline > 0; }
    public synchronized String touchReply() { return touchReply; }
    public synchronized void aiFlavorEnabled(boolean enabled){aiFlavorEnabled=enabled;if(!enabled){aiFlavors.clear();aiFlavorScene="";if(idleIsAi)idleReply="";prefs.edit().putString("aiFlavorHistory",aiFlavors.serialize()).apply();}}
    public synchronized void clearAiFlavors(){aiFlavors.clear();aiFlavorScene="";if(idleIsAi)idleReply="";prefs.edit().putString("aiFlavorHistory",aiFlavors.serialize()).apply();}
    public synchronized int aiFlavorTouchCount(){return aiFlavors.touchCount();}
    public synchronized int aiFlavorIdleCount(){return aiFlavors.idleCount();}
    public synchronized int flavorInteraction(String binding,String scene,long now){return flavorInteraction(binding,scene,now,false);}
    public synchronized int flavorInteraction(String binding,String scene,long now,boolean force){
        if(!aiFlavorEnabled)return -1;
        aiFlavors.bind(binding);aiFlavorScene=scene;
        if(!force){String line=aiFlavors.tap(now);if(!line.isEmpty())touchReply=line;}
        int ticket=force?aiFlavors.beginForce(now):aiFlavors.begin(now);
        prefs.edit().putString("aiFlavorHistory",aiFlavors.serialize()).putString("touchReply",touchReply).apply();
        return ticket;
    }
    public synchronized boolean finishFlavors(int ticket,String text,long now){boolean accepted=aiFlavors.finish(ticket,text,now,touchReplies.recent());prefs.edit().putString("aiFlavorHistory",aiFlavors.serialize()).apply();return accepted;}
    public synchronized String flavorAvoided(){java.util.List<String> ai=aiFlavors.recent(),local=touchReplies.recent();return new JSONArray(ai.subList(Math.max(0,ai.size()-20),ai.size())).toString()+new JSONArray(local.subList(Math.max(0,local.size()-16),local.size())).toString();}

    public synchronized boolean finishBubbleTap(long sequence){
        JSONObject rule=catalog.item(appearance(),state.action);
        if(rule!=null&&ActionPlayback.closesTapImmediately(sequence,actionSequence,rule.optString("trigger"),state.action,rule.optString("name"))){stopAction();return true;}
        return false;
    }
    public synchronized void cancelPointerAction(){
        JSONObject rule=catalog.item(appearance(),state.action);
        if(rule!=null&&rule.optString("trigger").matches("click[1-8]"))stopAction();
    }
    public synchronized void cancelActionForDrag(){
        if(!"idle".equals(state.action)||state.actionUntil>0)stopAction();
    }
    public synchronized void tapAction(){
        tick();touchReply=touchReplies.next(state.focusDeadline>0,java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
        touchReplyAt=System.currentTimeMillis();trigger("click1",0);save();
    }
    synchronized void wallpaperPat(String id){
        if(!"pat".equals(WallpaperActionPlayer.role(catalog.item(appearance(),id))))return;
        tick();touchReply=touchReplies.next(state.focusDeadline>0,java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
        touchReplyAt=System.currentTimeMillis();state.interact("touch",touchReplyAt);playAction(id);addEvent("轻轻摸了摸脑袋","touch");save();
    }
    public synchronized void interact(String kind) {
        tick();
        if ("touch".equals(kind)) touchReply = touchReplies.next(state.focusDeadline > 0,
            java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
        if("touch".equals(kind))touchReplyAt=System.currentTimeMillis();
        state.interact(kind, System.currentTimeMillis());
        if(!trigger("touch".equals(kind)?"click1":kind,0))stopAction();
        String title;
        switch (kind) {
            case "feed": title = "分享了一份小点心"; break;
            case "touch": title = "轻轻摸了摸脑袋"; break;
            case "sleep": title = "一起进入休息时间"; break;
            case "wake": title = petName()+"醒来了"; break;
            case "walk": title = "一起散了一会儿步"; break;
            case "happy": title = "分享了一点好心情"; break;
            default: return;
        }
        addEvent(title, kind);
        save();
    }
    public synchronized void focus(String command, int minutes) {
        tick();
        long now = System.currentTimeMillis();
        switch (command) {
            case "start":
                if (state.focusDeadline == 0 && state.focusRemaining == 0) {
                    state.startFocus(minutes, now); addEvent("开始专注陪伴", "focus");
                }
                break;
            case "pause": state.pauseFocus(now); break;
            case "resume": state.resumeFocus(now); break;
            case "cancel": state.cancelFocus(now); break;
        }
        save();
    }
    private void addEvent(String title, String kind) {
        try {
            JSONArray next = new JSONArray();
            next.put(new JSONObject().put("title", title).put("kind", kind).put("time", System.currentTimeMillis()));
            for (int i = 0; i < Math.min(49, journal.length()); i++) next.put(journal.get(i));
            journal = next;
        } catch (Exception ignored) { }
    }
    private String idleReply(){
        long now=System.currentTimeMillis();int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String context=focusRunning()?"focus":TouchReplies.night(hour)?"night":"day";
        if(idleReply.isEmpty()||!context.equals(idleReplyContext)||now<idleReplyAt||now-idleReplyAt>=45000){
            idleReply=aiFlavorEnabled?aiFlavors.idle(now):"";idleIsAi=!idleReply.isEmpty();if(idleReply.isEmpty())idleReply=touchReplies.idle(focusRunning(),hour);idleReplyAt=now;idleReplyContext=context;
            prefs.edit().putString("touchReplies",new JSONArray(touchReplies.recent()).toString()).putString("aiFlavorHistory",aiFlavors.serialize()).apply();
        }
        return idleReply;
    }
    public synchronized JSONObject snapshot(boolean permission) {
        tick();
        try {
            return new JSONObject().put("hunger", state.hunger).put("energy", state.energy)
                .put("mood", state.mood).put("action", shownAction()).put("visualResolved",true).put("actionSequence",actionSequence()).put("actionStartedAt",heldReply.isEmpty()?actionStartedAt:heldReplyStartedAt).put("touchReply", touchReply).put("touchReplyAt",touchReplyAt).put("idleReply",idleReply())
                .put("interactions", state.interactions).put("companionSeconds", state.companionSeconds)
                .put("focusSeconds", state.focusSeconds).put("focusRemaining", state.remaining(System.currentTimeMillis()))
                .put("focusRunning", state.focusDeadline > 0).put("overlayActive", overlayActive)
                .put("focusDuration", state.focusDuration)
                .put("overlayPermission", permission).put("native", true).put("journal", journal)
                .put("size", prefs.getInt("size", 128)).put("opacity", prefs.getInt("opacity", 100))
                .put("touchThrough",touchThrough()).put("petName",petName()).put("appearance", appearance()).put("edgeMode", edgeMode()).put("snap", prefs.getBoolean("snap", true)).put("wander", prefs.getBoolean("wander", false))
                .put("quiet", prefs.getBoolean("quiet", false)).put("reduceMotion", prefs.getBoolean("reduceMotion", false)).put("liveEffects", liveEffects()).put("eyeTracking", eyeTracking()).put("naturalBlink",naturalBlink()).put("expressionOverlay", expressionOverlay()).put("audioLipSync", audioLipSync()).put("wallpaperPetSize", prefs.getInt("wallpaperPetSize", prefs.getInt("desktopLargePetSize",100))).put("wallpaperPetX",prefs.getInt("wallpaperPetX",50)).put("wallpaperPetY",prefs.getInt("wallpaperPetY",54)).put("wallpaperAction",wallpaperAction()).put("wallpaperAutonomy",prefs.getString("wallpaperAutonomy","balanced")).put("wallpaperMode",wallpaperMode()).put("overlayMode",overlayMode()).put("desktopProactiveBubble",desktopProactiveBubble()).put("wallpaperBackground", PetWallpaperService.backgroundFile(widgetContext).isFile());
        } catch (Exception ignored) { return new JSONObject(); }
    }
    String wallpaperAction(){return prefs.getString("wallpaperAction_"+appearance(),"auto");}
    String wallpaperMode(){return "live2d".equals(prefs.getString("wallpaperMode","sprite"))?"live2d":"sprite";}
    public String overlayMode(){return "chibi_live2d".equals(prefs.getString("overlayMode","sprite"))?"chibi_live2d":"sprite";}
    public boolean chibiLive2dOverlay(){return "chibi_live2d".equals(overlayMode());}
    private String requireWallpaperAction(String id){if(!"auto".equals(id)&&!WallpaperActionPlayer.allowed(catalog.items(appearance()),new FrameStore(widgetContext).counts(appearance()),id))throw new IllegalArgumentException("请选择已导入的原地动作");return id;}
    public synchronized void wallpaperLayout(int x,int y,int size){
        if(!prefs.edit().putInt("wallpaperPetX",WallpaperLayout.percent(x)).putInt("wallpaperPetY",WallpaperLayout.percent(y)).putInt("wallpaperPetSize",WallpaperLayout.size(size)).commit())throw new IllegalArgumentException("布局保存失败");
        PetWallpaperService.changed();
    }
    public synchronized void setting(String key, String value) {
        SharedPreferences.Editor editor = prefs.edit();
        switch (key) {
            case "size": editor.putInt(key, Math.max(72, Math.min(200, Integer.parseInt(value)))); break;
            case "opacity": editor.putInt(key, Math.max(30, Math.min(100, Integer.parseInt(value)))); break;
            case "petName":
                String name=value.trim(); if(name.isEmpty()||name.length()>40)throw new IllegalArgumentException("名字需要 1–40 字");
                editor.putString(key,name); break;
            case "appearance":
                if (!Appearance.valid(value)) throw new IllegalArgumentException("形象无效");
                return; // One active library; legacy files remain available for rollback.
            case "wallpaperPetX": case "wallpaperPetY": editor.putInt(key,WallpaperLayout.percent(Integer.parseInt(value)));break;
            case "wallpaperAction": editor.putString("wallpaperAction_"+appearance(),requireWallpaperAction(value));break;
            case "wallpaperAutonomy": editor.putString(key,Arrays.asList("quiet","balanced","lively").contains(value)?value:"balanced");break;
            case "wallpaperMode": editor.putString(key,"live2d".equals(value)?"live2d":"sprite");break;
            case "overlayMode": editor.putString(key,"chibi_live2d".equals(value)?"chibi_live2d":"sprite");break;
            case "wallpaperPetSize": editor.putInt(key, Math.max(50, Math.min(150, Integer.parseInt(value)))); break;
            case "edgeMode": editor.putString(key, EdgeDock.mode(value)); break;
            case "desktopProactiveBubble": case "touchThrough": case "snap": case "wander": case "quiet": case "reduceMotion": case "liveEffects": case "eyeTracking": case "naturalBlink": case "expressionOverlay": case "audioLipSync": editor.putBoolean(key, "true".equals(value)); break;
            default: return;
        }
        if(!editor.commit())throw new IllegalArgumentException("设置保存失败，请检查存储空间");
        if(key.startsWith("wallpaper")||"eyeTracking".equals(key)||"naturalBlink".equals(key)||"reduceMotion".equals(key))PetWallpaperService.changed();
        if("overlayMode".equals(key)||"size".equals(key)||"opacity".equals(key)||"edgeMode".equals(key)||"snap".equals(key))PetService.settingsChanged();
        if("petName".equals(key)||"appearance".equals(key))PetWidgetProvider.refresh(widgetContext);
    }
    public String appearance() { return Appearance.normalize(prefs.getString("singleAppearancePack", "q")); }
    public float bodyHeight() { return Appearance.height(size(), appearance()); }
    public int size() { return prefs.getInt("size", 128); }
    public boolean touchThrough() { return prefs.getBoolean("touchThrough", false); }
    public float opacity() { return prefs.getInt("opacity", 100) / 100f; }
    public String edgeMode() { return prefs.getString("edgeMode", "head"); }
    public String dockStage(){String stage=prefs.getString("dockStage","head");return "half".equals(stage)?"half":"head";}
    public void dockStage(String stage){prefs.edit().putString("dockStage",stage).apply();}
    public synchronized DirectionalWalk.Selection wanderSelection(boolean left,boolean right,int preferred){
        return DirectionalWalk.choose(catalog.items(appearance()),frames.counts(appearance()),left,right,preferred,actionRandom);
    }
    public int dockSide() { return prefs.getInt("dockSide", -2); }
    public void dockSide(int side) { prefs.edit().putInt("dockSide", side).apply(); }
    public boolean snap() { return prefs.getBoolean("snap", true); }
    public boolean wander() { return prefs.getBoolean("wander", false); }
    boolean desktopProactiveBubble(){return prefs.getBoolean("desktopProactiveBubble",true);}
    public boolean quiet() { return prefs.getBoolean("quiet", false); }
    public boolean reduceMotion() { return prefs.getBoolean("reduceMotion", false); }
    public boolean liveEffects() { return prefs.getBoolean("liveEffects", true); }
    public boolean naturalBlink(){return prefs.getBoolean("naturalBlink",true);}
    public boolean eyeTracking() { return prefs.getBoolean("eyeTracking", liveEffects()); }
    public boolean expressionOverlay() { return prefs.getBoolean("expressionOverlay", liveEffects()); }
    public boolean audioLipSync() { return prefs.getBoolean("audioLipSync", liveEffects()); }
    public synchronized String actionTrigger(String id) { JSONObject r = catalog.item(appearance(), id); return r == null ? "" : r.optString("trigger"); }
    public synchronized String actionName(String id) { JSONObject r = catalog.item(appearance(), id); return r == null ? "" : r.optString("name"); }
    public void position(int x, int y) { prefs.edit().putInt("x", x).putInt("y", y).apply(); }
    public int x() { return prefs.getInt("x", 12); }
    public int y() { return prefs.getInt("y", 300); }
    public synchronized void save() {
        lastSaved = System.currentTimeMillis();
        prefs.edit().putInt("hunger", state.hunger).putInt("energy", state.energy).putInt("mood", state.mood)
            .putString("touchReply", touchReply).putString("touchReplies", new JSONArray(touchReplies.recent()).toString())
            .putLong("interactions", state.interactions).putLong("companion", state.companionSeconds)
            .putLong("focusTotal", state.focusSeconds).putLong("deadline", state.focusDeadline)
            .putLong("remaining", state.focusRemaining).putLong("lastTick", state.lastTick)
            .putLong("duration", state.focusDuration)
            .putString("action", state.action).putLong("actionUntil", state.actionUntil)
            .putString("journal", journal.toString()).apply();
    }
}
