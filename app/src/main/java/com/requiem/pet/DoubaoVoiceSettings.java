package com.requiem.pet;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** The speech credential is independent from the chat credential and stays in native storage. */
final class DoubaoVoiceSettings {
    static final String VOICE = "doubao-online";
    static final String DEFAULT_SPEAKER = "zh_female_shuangkuaisisi_uranus_bigtts";
    static final String WENROU_XIAOYA = "zh_female_wenrouxiaoya_uranus_bigtts";
    static final String VIVI = "zh_female_vv_uranus_bigtts";
    private static final String KEY_ALIAS = "requiem-doubao-speech";
    private final SharedPreferences prefs;

    DoubaoVoiceSettings(Context context) {
        prefs = context.getSharedPreferences("doubao-speech", Context.MODE_PRIVATE);
    }

    private SecretKey encryptionKey(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (create && !store.containsAlias(KEY_ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        return (SecretKey) store.getKey(KEY_ALIAS,null);
    }

    static boolean supported(String speaker) {
        return DEFAULT_SPEAKER.equals(speaker) || WENROU_XIAOYA.equals(speaker) || VIVI.equals(speaker);
    }

    static String savedSpeaker(String saved) {
        if ("zh_female_wenrouxiaoya_moon_bigtts".equals(saved)) return WENROU_XIAOYA;
        return supported(saved) ? saved : DEFAULT_SPEAKER;
    }

    String speaker() {
        return savedSpeaker(prefs.getString("speaker", DEFAULT_SPEAKER));
    }

    DoubaoTtsProtocol.Profile profile(){
        String version=prefs.getString("version","preset");
        return new DoubaoTtsProtocol.Profile(version,"preset".equals(version)?speaker():prefs.getString("cloneId",""),
            prefs.getInt("speed",100),prefs.getInt("pitch",0),prefs.getInt("volume",100));
    }

    synchronized String key() throws Exception {
        String encrypted = prefs.getString("secret","");
        if (encrypted.isEmpty()) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,encryptionKey(false),
            new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(encrypted,Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }

    synchronized void save(String speaker,String key,String version,String cloneId,int speed,int pitch,int volume) throws Exception {
        if (!supported(speaker)) throw new IllegalArgumentException("请选择豆包女声音色");
        cloneId=cloneId==null?"":cloneId.trim();
        new DoubaoTtsProtocol.Profile(version,"preset".equals(version)?speaker:cloneId,speed,pitch,volume);
        key = key == null ? "" : key.trim();
        if (!key.isEmpty() && !key.matches("[!-~]{1,512}")) throw new IllegalArgumentException("语音 API Key 格式无效");
        SharedPreferences.Editor edit = prefs.edit().putString("speaker",speaker).putString("version",version)
            .putInt("speed",speed).putInt("pitch",pitch).putInt("volume",volume);
        if(!"preset".equals(version))edit.putString("cloneId",cloneId);
        if (!key.isEmpty()) {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,encryptionKey(true));
            edit.putString("secret",Base64.encodeToString(cipher.doFinal(key.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP))
                .putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP));
        }
        if (!edit.commit()) throw new IOException("豆包语音设置保存失败");
    }

    boolean clear() {
        return prefs.edit().remove("secret").remove("iv").commit();
    }

    JSONObject snapshot() {
        return JsonData.object("speaker",speaker(),"hasKey",prefs.contains("secret"),
            "version",prefs.getString("version","preset"),"cloneId",prefs.getString("cloneId",""),
            "speed",prefs.getInt("speed",100),"pitch",prefs.getInt("pitch",0),"volume",prefs.getInt("volume",100));
    }
}
