package com.requiem.pet;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import org.json.JSONObject;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

/** The key is encrypted with Android Keystore and never returned to JavaScript. */
public final class AiSettings {
    private final SharedPreferences prefs;
    private String cachedPersonaSource;
    private PersonaBook cachedPersonaBook;
    private synchronized PersonaBook readPersonaBook(){
        String raw=prefs.getString("personaState","{}");
        if(cachedPersonaBook==null||!raw.equals(cachedPersonaSource)){
            cachedPersonaBook=new PersonaBook(raw,AiProtocol.upgradePersona(prefs.getString("persona",AiProtocol.DEFAULT_PERSONA)),System.currentTimeMillis());
            cachedPersonaSource=raw;
            try{if(new JSONObject(raw).optInt("layoutVersion")<1)savePersonaBook(cachedPersonaBook);}
            catch(org.json.JSONException invalid){throw new IllegalArgumentException("人设记录无法读取，原记录保留",invalid);}
        }
        return cachedPersonaBook;
    }
    synchronized PersonaBook personaBook(){
        return new PersonaBook(readPersonaBook().serialize(),AiProtocol.DEFAULT_PERSONA,System.currentTimeMillis());
    }
    synchronized void savePersonaBook(PersonaBook book){
        String serialized=book.serialize();
        if(!prefs.edit().putString("personaState",serialized).putString("persona",book.effective()).remove("cloudPersonaRaw").commit())
            throw new IllegalArgumentException("人设保存失败，旧版本保留");
        cachedPersonaSource=serialized;cachedPersonaBook=book;
    }
    synchronized String personaBase(){return readPersonaBook().effective();}
    synchronized long personaRevision(){return readPersonaBook().revision();}

    public AiSettings(Context context) {this(context,false);}
    public AiSettings(Context context,boolean watch) {
        prefs = context.getSharedPreferences(watch?"ai-settings-watch":"ai-settings", Context.MODE_PRIVATE);
        if(watch&&!prefs.getBoolean("profileInitialized",false)){
            SharedPreferences daily=context.getSharedPreferences("ai-settings",Context.MODE_PRIVATE);
            SharedPreferences.Editor migration=prefs.edit();
            SettingsDefaults.put(migration,SettingsUpgradePolicy.missing(prefs.getAll(),AiRoutePolicy.migrate(daily.getAll())));
            migration.putBoolean("profileInitialized",true).commit();
        }
        if(!prefs.contains("profiles")){
            try{prefs.edit().putString("profiles",AiProfiles.remember(new JSONObject(),endpoint(),model(),vision(),thinking()).toString()).apply();}
            catch(Exception ignored){}
        }
        // Bind existing encrypted key to its existing host before introducing provider switching.
        if(prefs.contains("secret")){
            String scope=AiProvider.scope(endpoint());
            java.util.Map<String,Object> migrated=SettingsUpgradePolicy.legacyCredential(prefs.getAll(),scope);
            if(!migrated.isEmpty()||prefs.contains("secret:"+scope)&&prefs.contains("iv:"+scope)){
                SharedPreferences.Editor edit=prefs.edit();SettingsDefaults.put(edit,migrated);edit.remove("secret").remove("iv").commit();
            }
        }
        SettingsDefaults.fill(prefs,SettingsUpgradePolicy.defaults("endpoint",endpoint(),"model",model(),"persona",persona(),"imageSupport",vision(),"thinking",thinking(),"proactive",proactive(),"casual",casual(),"intervalSeconds",intervalSeconds(),"casualIntervalSeconds",casualIntervalSeconds(),"timedGreeting",timedGreeting()));

    }
    private javax.crypto.SecretKey encryptionKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if (!store.containsAlias("requiem-ai-secret")) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder("requiem-ai-secret", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        return (javax.crypto.SecretKey) store.getKey("requiem-ai-secret", null);
    }
    public synchronized String key() throws Exception {
        String encrypted = prefs.getString("secret:"+AiProvider.scope(endpoint()), "");
        if (encrypted.isEmpty()) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(128, Base64.decode(prefs.getString("iv:"+AiProvider.scope(endpoint()), ""), Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
    public synchronized void save(String endpoint, String model, String persona, String apiKey, boolean proactive,
                                  int intervalSeconds, boolean casual, int casualIntervalSeconds) throws Exception {
        save(endpoint,model,persona,apiKey,proactive,intervalSeconds,casual,casualIntervalSeconds,AiProtocol.vision(model));
    }
    public synchronized void save(String endpoint,String model,String persona,String apiKey,boolean proactive,
                                  int intervalSeconds,boolean casual,int casualIntervalSeconds,boolean imageSupport) throws Exception {
        save(endpoint,model,persona,apiKey,proactive,intervalSeconds,casual,casualIntervalSeconds,imageSupport,thinking());
    }
    public synchronized void save(String endpoint,String model,String persona,String apiKey,boolean proactive,
                                  int intervalSeconds,boolean casual,int casualIntervalSeconds,boolean imageSupport,String thinking) throws Exception {
        AiThinking.require(thinking,endpoint);
        IntervalValue.requireSeconds(intervalSeconds); IntervalValue.requireSeconds(casualIntervalSeconds);
        endpoint = AiProtocol.endpoint(endpoint);
        if (!model.matches("[a-zA-Z0-9._:/-]{1,120}")) throw new IllegalArgumentException("模型名称无效");
        if (persona.trim().isEmpty() || persona.codePointCount(0,persona.length()) > 8000) throw new IllegalArgumentException("角色设定需要 1–8000 个字符");
        SharedPreferences.Editor editor = prefs.edit().putString("endpoint", endpoint).putString("model", model)
            .remove("cloudPersonaRaw").putBoolean("imageSupport",imageSupport).putString("thinking",thinking).putString("persona", persona.trim()).putBoolean("proactive", proactive).putInt("intervalSeconds", intervalSeconds)
            .putBoolean("casual", casual).putInt("casualIntervalSeconds", casualIntervalSeconds);
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            if (apiKey.length() > 512 || apiKey.matches(".*[\\r\\n].*")) throw new IllegalArgumentException("API Key 格式无效");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, encryptionKey());
            editor.putString("secret:"+AiProvider.scope(endpoint), Base64.encodeToString(cipher.doFinal(apiKey.trim().getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP))
                .putString("iv:"+AiProvider.scope(endpoint), Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP));
        }
        if (proactive && !prefs.contains("secret:"+AiProvider.scope(endpoint)) && (apiKey == null || apiKey.trim().isEmpty())) throw new IllegalArgumentException("先保存 API Key 再开启主动对话");
        JSONObject profiles=AiProfiles.parse(prefs.getString("profiles","{}"));
        editor.putString("profiles",AiProfiles.remember(profiles,endpoint,model,imageSupport,thinking).toString());
        if(!persona.trim().equals(persona())){
            PersonaBook book=personaBook();book.replaceText(persona.trim(),"用户通过接口设置修改人设",System.currentTimeMillis());
            editor.putString("personaState",book.serialize()).putString("persona",book.effective());
        }
        if(!editor.commit())throw new java.io.IOException("接口设置保存失败，请检查存储空间");
    }
    public synchronized void assertNoKeysIn(String payload)throws Exception{
        for(String name:prefs.getAll().keySet())if(name.startsWith("secret:")){
            String scope=name.substring("secret:".length()),encrypted=prefs.getString(name,"");if(encrypted.isEmpty())continue;
            String secret;
            try{
                String iv=prefs.getString("iv:"+scope,"");if(iv.isEmpty())continue;
                Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,encryptionKey(),new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
                secret=new String(cipher.doFinal(Base64.decode(encrypted,Base64.NO_WRAP)),StandardCharsets.UTF_8);
            }catch(Exception unreadable){continue;}
            if(!secret.isEmpty()&&payload.contains(secret))throw new IllegalArgumentException("备份文本中含已配置的模型API Key，未上传；请先移除聊天或记忆中的密钥");
        }
    }
    public synchronized void clearKey() { prefs.edit().remove("secret:"+AiProvider.scope(endpoint())).remove("iv:"+AiProvider.scope(endpoint())).putBoolean("proactive", false).apply(); }
    public String endpoint() { return prefs.getString("endpoint", "https://api.deepseek.com/chat/completions"); }
    public String model() { return prefs.getString("model", AiProtocol.DEFAULT_MODEL); }
    public synchronized void savePersona(String value){
        PersonaBook book=personaBook();
        if(value==null||value.isBlank())throw new IllegalArgumentException("请填写角色设定");
        book.replaceText(value,"用户修改完整角色设定",System.currentTimeMillis());
        savePersonaBook(book);
    }
    public synchronized String persona() {
        String raw=prefs.getString("personaState","{}");
        if(raw.equals("{}"))return AiProtocol.upgradePersona(prefs.getString("persona",AiProtocol.DEFAULT_PERSONA));
        if(cachedPersonaBook==null||!raw.equals(cachedPersonaSource)){
            cachedPersonaBook=new PersonaBook(raw,prefs.getString("persona",AiProtocol.DEFAULT_PERSONA),System.currentTimeMillis());
            cachedPersonaSource=raw;
        }
        return cachedPersonaBook.effective();
    }
    public boolean ready() { return prefs.contains("secret:"+AiProvider.scope(endpoint())); }
    public JSONObject cloudSettings(long cooldown){return JsonData.object("persona",prefs.contains("cloudPersonaRaw")?prefs.getString("cloudPersonaRaw",""):persona(),"proactive_enabled",proactive(),"idle_seconds",intervalSeconds(),"cooldown_seconds",cooldown);}
    public boolean timedGreeting(){return prefs.getBoolean("timedGreeting",false);}
    public synchronized void restoreCloud(JSONObject cloud)throws Exception{restoreCloud(cloud,true);}
    public synchronized void restoreCloud(JSONObject cloud,boolean timed)throws Exception{
        JSONObject checked=CloudProtocol.settings(cloud);long interval=checked.getLong("idle_seconds");
        if(interval>IntervalValue.MAX_SECONDS)throw new IllegalArgumentException("电脑版问候间隔超过安卓支持的24小时；取消恢复设置后可仅合并数据");
        String persona=checked.getString("persona");
        PersonaBook restoredPersona=personaBook();
        restoredPersona.replaceText(persona.isEmpty()?AiProtocol.DEFAULT_PERSONA:persona,"用户从同步备份恢复人设",System.currentTimeMillis());
        if(!prefs.edit().putString("personaState",restoredPersona.serialize()).putString("persona",restoredPersona.effective()).putString("cloudPersonaRaw",persona)
            .putBoolean("proactive",checked.getBoolean("proactive_enabled")).putBoolean("timedGreeting",timed).putInt("intervalSeconds",(int)interval).commit())throw new java.io.IOException("本机设置写入失败");
    }
    public String thinking() { return prefs.getString("thinking", "default"); }
    public boolean vision() { return prefs.getBoolean("imageSupport",AiProtocol.vision(model())); }
    public boolean proactive() { return prefs.getBoolean("proactive", false); }
    static final String[] PROACTIVE_NOTIFY_CATEGORIES = {"chat", "news", "departure", "battery", "mail"};
    public boolean proactiveNotify() { return prefs.getBoolean("proactiveNotify", false); }
    public synchronized void saveProactiveNotify(boolean enabled) { prefs.edit().putBoolean("proactiveNotify", enabled).apply(); }
    public boolean proactiveNotifyCategory(String category) {
        if (category == null || category.trim().isEmpty()) return true;
        return prefs.getBoolean("proactiveNotify_" + category.trim(), true);
    }
    public synchronized void saveProactiveNotifyCategory(String category, boolean enabled) {
        if (category == null || category.trim().isEmpty()) return;
        prefs.edit().putBoolean("proactiveNotify_" + category.trim(), enabled).apply();
    }
    public boolean proactiveNotifyAllowed(String category) {
        return proactiveNotify() && proactiveNotifyCategory(category);
    }
    private JSONObject proactiveNotifyCategoriesSnapshot() throws Exception {
        JSONObject out = new JSONObject();
        for (String key : PROACTIVE_NOTIFY_CATEGORIES) out.put(key, proactiveNotifyCategory(key));
        return out;
    }
    public int intervalSeconds() { return prefs.contains("intervalSeconds") ? prefs.getInt("intervalSeconds", 600) : IntervalValue.legacyMinutes(prefs.getInt("interval", 10), 10); }
    public boolean casual() { return prefs.getBoolean("casual", true); }
    public int casualIntervalSeconds() { return prefs.contains("casualIntervalSeconds") ? prefs.getInt("casualIntervalSeconds", 1800) : IntervalValue.legacyMinutes(prefs.getInt("casualInterval", 30), 30); }
    public int bubbleSeconds() { return prefs.getInt("bubbleSeconds", 15); }
    public synchronized void saveBubble(int seconds) { prefs.edit().putInt("bubbleSeconds", BubblePages.requireSeconds(seconds)).apply(); }
    private JSONObject profilesSnapshot() throws Exception {
        JSONObject profiles=AiProfiles.parse(prefs.getString("profiles","{}"));
        // Legacy versions kept keys for inactive hosts but only one model. Expose presence,
        // even when that host's old model can no longer be recovered.
        for(String key:prefs.getAll().keySet())if(key.startsWith("secret:")){
            String scope=key.substring("secret:".length());
            if(!profiles.has(scope))profiles.put(scope,new JSONObject());
        }
        java.util.Iterator<String> scopes=profiles.keys();
        while(scopes.hasNext()){
            String scope=scopes.next();JSONObject host=profiles.optJSONObject(scope);
            if(host!=null)host.put("hasKey",prefs.contains("secret:"+scope));
        }
        return profiles;
    }
    public JSONObject snapshot() {
        try { return new JSONObject().put("endpoint", endpoint()).put("model", model()).put("persona", persona()).put("personaBase",personaBase()).put("personaRevision",personaRevision())
            .put("provider",AiProvider.identify(endpoint())).put("hasKey", ready()).put("proactive", proactive()).put("proactiveNotify", proactiveNotify()).put("proactiveNotifyCategories", proactiveNotifyCategoriesSnapshot()).put("intervalSeconds", intervalSeconds()).put("casual", casual())
            .put("casualIntervalSeconds", casualIntervalSeconds()).put("bubbleSeconds", bubbleSeconds()).put("vision", vision()).put("thinking",thinking()).put("profiles",profilesSnapshot()).put("timedGreeting",timedGreeting()); }
        catch (Exception ignored) { return new JSONObject(); }
    }
}
