package com.requiem.pet;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.security.keystore.*;
import android.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

/** Snapshot adapter and restart-time transactional restore. Never replaces live SharedPreferences. */
final class FullBackup {
    static boolean restoredThisStart;
    static final String[] ROOTS={"files","databases","shared_prefs","no_backup"};
    static long version(Context c)throws Exception{android.content.pm.PackageInfo p=c.getPackageManager().getPackageInfo(c.getPackageName(),0);return android.os.Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static File work(Context c){File f=new File(c.getApplicationInfo().dataDir,"full-backup-work");f.mkdirs();return f;}
    static File history(Context c){return new File(work(c),"history.json");}
    static JSONObject status(Context c){try{return read(history(c));}catch(Exception ignored){return new JSONObject();}}
    static JSONObject read(File f)throws Exception{return new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));}
    static void atomic(File target,JSONObject json)throws Exception{AtomicFile file=new AtomicFile(target);FileOutputStream out=null;try{out=file.startWrite();out.write(json.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){if(out!=null)file.failWrite(out);throw e;}}
    static void recorded(Context c,String key,long value)throws Exception{JSONObject state=status(c);state.put(key,value);atomic(history(c),state);}
    static void remove(File f)throws IOException{if(!f.exists())return;if(java.nio.file.Files.isSymbolicLink(f.toPath()))throw new IOException("不支持符号链接");if(f.isDirectory()){File[] list=f.listFiles();if(list==null)throw new IOException("目录无法读取");for(File child:list)remove(child);}if(!f.delete())throw new IOException("临时文件无法清理");}
    static void copy(File from,File to)throws IOException{
        if(java.nio.file.Files.isSymbolicLink(from.toPath()))throw new IOException("不支持符号链接");
        if(from.isDirectory()){if(!to.isDirectory()&&!to.mkdirs())throw new IOException("无法创建备份目录");File[] list=from.listFiles();if(list==null)throw new IOException("无法读取目录");for(File child:list)copy(child,new File(to,child.getName()));return;}
        long size=from.length(),modified=from.lastModified();File parent=to.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("空间不足");
        try(InputStream in=new FileInputStream(from);FileOutputStream out=new FileOutputStream(to)){byte[] b=new byte[65536];int n;long bytes=0;while((n=in.read(b))!=-1){if(parent.getUsableSpace()<32L*1024*1024+n)throw new IOException("空间不足，原数据保留");out.write(b,0,n);bytes+=n;}out.getFD().sync();if(bytes!=size||from.length()!=size||from.lastModified()!=modified)throw new IOException("备份期间素材发生变化，请稍后重试");}
    }
    private static String alias(String name){if(name.startsWith("ai-settings"))return "requiem-ai-secret";if(name.equals("doubao-speech"))return "requiem-doubao-speech";if(name.equals("web-search"))return "requiem-web-search-secret";return "";}
    private static javax.crypto.SecretKey secret(String alias,boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias(alias)&&create){KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());generator.generateKey();}
        if(!store.containsAlias(alias))throw new IOException("接口密钥无法读取，请先重新保存对应接口设置");return (javax.crypto.SecretKey)store.getKey(alias,null);
    }
    static JSONObject preferences(Context c)throws Exception{
        JSONObject result=new JSONObject();File dir=new File(c.getApplicationInfo().dataDir,"shared_prefs");Set<String> names=new TreeSet<>(Arrays.asList("action_catalog","api-schemes","ai-history","ai-settings","ai-settings-watch","battery-reminders","countdown","crash_diagnostics","departure-location","device-calendar","doubao-speech","frames","game-quiet","google-account","headphone_announcements","news","news-game-gate","note-installation","note_drafts","notification_forwarding","overlay_lifecycle","reminders","requiem","sync-installation","timer_backend","together-auto","voice","web-search"));File[] files=dir.listFiles();if(files!=null)for(File f:files){String n=f.getName();if(n.endsWith(".xml"))names.add(n.substring(0,n.length()-4));else if(n.endsWith(".xml.bak"))names.add(n.substring(0,n.length()-8));}
        for(String name:names){if(MailReminders.PREFS.equals(name))continue;Map<String,?> values=c.getSharedPreferences(name,0).getAll();JSONObject items=new JSONObject();String alias=alias(name);
            for(Map.Entry<String,?> e:values.entrySet()){
                Object v=e.getValue();String k=e.getKey(),type=v instanceof Boolean?"boolean":v instanceof Integer?"int":v instanceof Long?"long":v instanceof Float?"float":v instanceof Set?"set":"string";
                if(!alias.isEmpty()&&(k.equals("secret")||k.startsWith("secret:"))){String ivKey="iv"+k.substring(6);Object iv=values.get(ivKey);if(!(v instanceof String)||!(iv instanceof String))continue;try{Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,secret(alias,false),new GCMParameterSpec(128,android.util.Base64.decode((String)iv,2)));v=new String(cipher.doFinal(android.util.Base64.decode((String)v,2)),StandardCharsets.UTF_8);type="credential";}catch(Exception ignored){continue;}}
                if(v instanceof Set)v=new JSONArray(new ArrayList<>((Set<?>)v));items.put(k,new JSONObject().put("type",type).put("value",v));
            }result.put(name,items);
        }return result;
    }
    static JSONObject snapshot(Context c,File target)throws Exception{
        if(!target.mkdirs())throw new IOException("无法创建备份临时目录");File data=new File(c.getApplicationInfo().dataDir);
        long frames=c.getSharedPreferences("frames",0).getLong("revision",0);JSONObject prefs=preferences(c);
        File journal=new File(c.getFilesDir(),"cloud_restore_journal.json");if(journal.exists()||new File(journal+".bak").exists())throw new IOException("当前有未完成的同步恢复，请稍后备份");
        copy(c.getFilesDir(),new File(target,"files"));copy(c.getNoBackupFilesDir(),new File(target,"no_backup"));
        File dbDir=new File(data,"databases");File[] dbs=dbDir.listFiles();if(dbs!=null)for(File source:dbs){String name=source.getName();if(name.endsWith("-wal")||name.endsWith("-shm")||name.endsWith("-journal"))continue;
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(source.getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
                db.beginTransaction();try{copy(source,new File(target,"databases/"+name));File wal=new File(source+"-wal");if(wal.exists())copy(wal,new File(target,"databases/"+name+"-wal"));}finally{db.endTransaction();}
            }
        }
        if(frames!=c.getSharedPreferences("frames",0).getLong("revision",0))throw new IOException("动作素材在备份时发生变化，请重试");
        atomic(new File(target,"preferences.json"),prefs);
        return new JSONObject().put("format",1).put("package","com.requiem.pet").put("createdAt",System.currentTimeMillis()).put("versionCode",version(c)).put("versionName",c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName).put("sourceRoot",data.getCanonicalPath());
    }
    static void prepareRestore(Context c,File stage,JSONObject info)throws Exception{
        if(!"com.requiem.pet".equals(info.optString("package"))||info.optInt("format")!=1)throw new IOException("不是本应用的完整备份");
        long current=version(c);if(info.optLong("versionCode")>current)throw new IOException("备份来自较新版本，请先更新桌宠再导入");
        JSONObject prefs=read(new File(stage,"preferences.json"));File out=new File(stage,"shared_prefs");if(!out.mkdirs())throw new IOException("无法准备设置目录");
        Iterator<String> names=prefs.keys();while(names.hasNext()){String name=names.next();if(!name.matches("[A-Za-z0-9_.-]{1,160}")||name.equals(".")||name.equals(".."))throw new IOException("设置名称无效");JSONObject items=prefs.getJSONObject(name);String alias=alias(name);
            // Rewrap exported credentials with this installation's Android Keystore.
            List<String> keys=new ArrayList<>();items.keys().forEachRemaining(keys::add);
            for(String k:keys){JSONObject value=items.getJSONObject(k);if(!value.optString("type").equals("credential"))continue;if(alias.isEmpty()||!(k.equals("secret")||k.startsWith("secret:")))throw new IOException("接口凭证格式无效");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,secret(alias,true));items.put(k,new JSONObject().put("type","string").put("value",android.util.Base64.encodeToString(cipher.doFinal(value.getString("value").getBytes(StandardCharsets.UTF_8)),2)));items.put("iv"+k.substring(6),new JSONObject().put("type","string").put("value",android.util.Base64.encodeToString(cipher.getIV(),2)));}
            try(FileOutputStream stream=new FileOutputStream(new File(out,name+".xml"))){org.xmlpull.v1.XmlSerializer xml=Xml.newSerializer();xml.setOutput(stream,"UTF-8");xml.startDocument("UTF-8",true);xml.startTag(null,"map");Iterator<String> list=items.keys();while(list.hasNext()){String k=list.next();JSONObject row=items.getJSONObject(k);String type=row.getString("type");Object value=row.get("value");if(type.equals("string"))value=value.toString().replace(info.getString("sourceRoot")+"/",new File(c.getApplicationInfo().dataDir).getCanonicalPath()+"/");if(!Arrays.asList("string","set","int","long","float","boolean").contains(type))throw new IOException("设置类型无效");xml.startTag(null,type);xml.attribute(null,"name",k);if(type.equals("string"))xml.text(value.toString());else if(type.equals("set")){JSONArray set=(JSONArray)value;for(int i=0;i<set.length();i++){xml.startTag(null,"string");xml.text(set.getString(i));xml.endTag(null,"string");}}else xml.attribute(null,"value",value.toString());xml.endTag(null,type);}xml.endTag(null,"map");xml.endDocument();stream.getFD().sync();}
        }
        File[] dbs=new File(stage,"databases").listFiles();if(dbs!=null)for(File file:dbs){if(file.getName().endsWith("-wal")||file.getName().endsWith("-shm"))continue;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READWRITE);Cursor check=db.rawQuery("PRAGMA quick_check",null)){if(!check.moveToFirst()||!"ok".equals(check.getString(0)))throw new IOException("聊天数据库完整性检查失败");}}
        for(String root:ROOTS){File dir=new File(stage,root);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("备份目录不完整");}
    }
    static void scheduleRestore(Context c,File stage,JSONObject info)throws Exception{atomic(new File(work(c),"restore.json"),new JSONObject().put("stage",stage.getName()).put("createdAt",info.getLong("createdAt")).put("state","pending"));}
    /** Runs before any settings, timers, services or repositories are initialized. */
    static void recover(Context c)throws Exception{
        try{BackupSwap.run(new File(c.getApplicationInfo().dataDir),work(c),phase->{},tx->{
            restoredThisStart=true;
            JSONObject h=status(c);h.remove("lastError");h.put("importedAt",tx.getLong("importedAt")).put("sourceCreatedAt",tx.getLong("createdAt"));atomic(history(c),h);
            try{c.getSystemService(android.app.NotificationManager.class).cancelAll();}catch(RuntimeException ignored){}
        });}catch(Exception failed){
            if(new File(work(c),"restore.json").exists())throw failed;
            JSONObject h=status(c);h.put("lastError","导入未完成，已恢复导入前数据");atomic(history(c),h);
        }
        File[] leftovers=work(c).listFiles();if(leftovers!=null)for(File file:leftovers){String name=file.getName();if(name.startsWith("export-")||name.startsWith("restore-"))try{remove(file);}catch(IOException ignored){}}
    }
}
