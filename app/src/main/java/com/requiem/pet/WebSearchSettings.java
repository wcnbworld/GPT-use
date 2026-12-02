package com.requiem.pet;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import org.json.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

/** Only the optional Tavily key is stored here; native search reuses the user's Ark credential. */
final class WebSearchSettings {
    private final SharedPreferences prefs;
    WebSearchSettings(Context context){prefs=context.getSharedPreferences("web-search",Context.MODE_PRIVATE);
        SettingsDefaults.fill(prefs,SettingsUpgradePolicy.defaults("backend","deepseek","mode","auto","enabled",true));
        if(!prefs.getBoolean("deepseekDefaultMigrated",false)||!prefs.getBoolean("naturalSearchMigrated",false))prefs.edit().putBoolean("deepseekDefaultMigrated",true).putBoolean("naturalSearchMigrated",true).commit();
    }
    private javax.crypto.SecretKey secret()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);String alias="requiem-web-search-secret";
        if(!store.containsAlias(alias)){KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();}
        return (javax.crypto.SecretKey)store.getKey(alias,null);
    }
    synchronized String key()throws Exception{if(!prefs.contains("secret"))return "";Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));return new String(c.doFinal(Base64.decode(prefs.getString("secret",""),Base64.NO_WRAP)),StandardCharsets.UTF_8);}
    synchronized void save(boolean enabled,String backend,String mode,String key)throws Exception{
        if(!backend.equals("deepseek")&&!backend.equals("doubao")&&!backend.equals("doubao-plugin")&&!backend.equals("tavily")&&!backend.equals("google"))throw new IllegalArgumentException("搜索服务设置无效");
        if(!mode.equals("explicit")&&!mode.equals("auto")&&!mode.equals("always"))throw new IllegalArgumentException("搜索触发方式无效");
        key=key.trim();if(key.length()>512||key.matches("(?s).*[\\r\\n].*"))throw new IllegalArgumentException("搜索Key格式无效");
        if(!key.isEmpty()&&!key.startsWith("tvly-"))throw new IllegalArgumentException("此处仅填写Tavily搜索Key；DeepSeek、豆包和Google复用模型接口Key，不要把模型Key填到这里");
        if(enabled&&backend.equals("tavily")&&key.isEmpty()&&!prefs.contains("secret"))throw new IllegalArgumentException("请先填写Tavily搜索Key，或选择豆包原生联网");
        SharedPreferences.Editor edit=prefs.edit().putBoolean("enabled",enabled).putString("backend",backend).putString("mode",mode);
        if(!key.isEmpty()){Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,secret());edit.putString("secret",Base64.encodeToString(c.doFinal(key.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP)).putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP));}
        if(!edit.commit())throw new java.io.IOException("联网搜索设置保存失败");
    }
    synchronized void clearKey(){prefs.edit().remove("secret").remove("iv").putBoolean("enabled",false).apply();}
    boolean enabled(){return prefs.getBoolean("enabled",true);}String backend(){return prefs.getString("backend","deepseek");}String mode(){return prefs.getString("mode","auto");}
    JSONObject snapshot(){return JsonData.object("enabled",enabled(),"backend",backend(),"mode",mode(),"hasKey",prefs.contains("secret"));}
    synchronized void assertNoKeyIn(String payload)throws Exception{
        for(String field:prefs.getAll().keySet())if(field.equals("secret")||field.startsWith("secret:")){
            String suffix=field.substring(6);if(!prefs.contains("iv"+suffix))continue;
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv"+suffix,""),Base64.NO_WRAP)));
            String value=new String(c.doFinal(Base64.decode(prefs.getString(field,""),Base64.NO_WRAP)),StandardCharsets.UTF_8);
            if(!value.isEmpty()&&payload.contains(value))throw new IllegalArgumentException("备份文本含搜索Key，未上传；请先清理文字中的凭证");
        }
    }
}
