package com.requiem.pet;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

final class MailReminders {
    static final String PREFS = "mail-reminders";
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final int MAX_STORED_PREVIEWS = 5;

    enum Provider {
        GMAIL("Gmail", "imap.gmail.com"),
        SOHU("搜狐邮箱", "imap.sohu.com");
        final String label;
        final String host;
        Provider(String label, String host) { this.label = label; this.host = host; }
    }

    record Account(String address, String revision, boolean enabled, long last, int pending) {}

    private final SharedPreferences prefs;
    MailReminders(Context context) { prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    Account account(Provider provider) {
        String key = provider.name() + ".";
        return new Account(prefs.getString(key+"address",""), prefs.getString(key+"revision",""),
            prefs.getBoolean(key+"enabled",false), prefs.getLong(key+"last",0), prefs.getInt(key+"pending",0));
    }

    boolean realtime() { return prefs.getBoolean("realtime", true); }

    void realtime(boolean value) { prefs.edit().putBoolean("realtime", value).apply(); }

    int minutes() { return prefs.getInt("minutes", 15); }

    void minutes(int value) { prefs.edit().putInt("minutes",value).apply(); }

    String decryptPassword(Provider provider) throws Exception {
        String prefix = provider.name() + ".";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false),
            new GCMParameterSpec(128, Base64.decode(prefs.getString(prefix+"iv",""), Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(prefs.getString(prefix+"secret",""), Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    void markLoginRejected(Provider provider, String revision) {
        synchronized (MailReminders.class) {
            Account current = account(provider);
            if (current.enabled() && current.revision().equals(revision)) {
                prefs.edit().putString(provider.name()+".status", "登录失败，请更新授权码").apply();
            }
        }
    }

    String status(Provider p) { return prefs.getString(p.name()+".status",""); }

    void enable(Provider provider, boolean enabled) {
        synchronized (MailReminders.class) {
            if (account(provider).address().isEmpty()) return;
            String prefix = provider.name()+".";
            prefs.edit().putBoolean(prefix+"enabled",enabled)
                .putString(prefix+"revision",UUID.randomUUID().toString()).putLong(prefix+"due",0).apply();
        }
    }

    void disconnect(Provider provider) {
        synchronized (MailReminders.class) {
            SharedPreferences.Editor edit = prefs.edit();
            for (String key : prefs.getAll().keySet()) if (key.startsWith(provider.name()+".")) edit.remove(key);
            edit.apply();
        }
    }

    boolean due(Provider provider) {
        long now = System.currentTimeMillis();
        long due = prefs.getLong(provider.name()+".due",0);
        return now >= due || due-now > minutes()*60_000L;
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        String alias = "requiem-mail-reminder";
        if (create && !ks.containsAlias(alias)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        return (SecretKey)ks.getKey(alias,null);
    }

    void connect(Provider provider, String address, String password) throws Exception {
        if (!address.matches("[A-Za-z0-9._%+\\-]{1,120}@[A-Za-z0-9.\\-]{2,150}") || !password.matches("[!-~]{1,128}"))
            throw new IllegalArgumentException("请填写有效邮箱地址和专用密码");
        String prefix = provider.name()+".";
        Account previous = account(provider);
        boolean same = previous.address().equalsIgnoreCase(address);
        MailInbox.CheckResult result = MailInbox.checkWithPreviews(provider.host,address,password,
            same?prefs.getLong(prefix+"validity",0):0,same?prefs.getLong(prefix+"next",0):0);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key(true));
        String encrypted = Base64.encodeToString(cipher.doFinal(password.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        synchronized (MailReminders.class) {
            if (!account(provider).revision().equals(previous.revision())) throw new IOException("邮箱配置已改变");
            SharedPreferences.Editor edit = prefs.edit().putString(prefix+"address",address)
                .putString(prefix+"revision",UUID.randomUUID().toString()).putBoolean(prefix+"enabled",true)
                .putString(prefix+"secret",encrypted).putString(prefix+"iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP));
            if (!same) edit.remove(prefix+"previews");
            storeResult(edit,prefix,result,same?account(provider).pending():0);
            if (!edit.commit()) throw new IOException("邮箱配置保存失败");
        }
    }

    private void storeResult(SharedPreferences.Editor edit, String prefix, MailInbox.CheckResult result, int pending) {
        long now = System.currentTimeMillis();
        MailInbox.Cursor cursor = result.cursor();
        edit.putLong(prefix+"validity",cursor.validity()).putLong(prefix+"next",cursor.next())
            .putInt(prefix+"pending",(int)Math.min(9999L,(long)pending+cursor.arrivals())).putLong(prefix+"last",now)
            .putLong(prefix+"due",now+minutes()*60_000L).putString(prefix+"status","");
        if (result.previews() != null && !result.previews().isEmpty()) {
            JSONArray merged = new JSONArray();
            for (MailInbox.Preview p : result.previews()) {
                if (merged.length() >= MAX_STORED_PREVIEWS) break;
                JSONObject o = new JSONObject();
                try {
                    o.put("from", p.from());
                    o.put("subject", p.subject());
                    o.put("snippet", p.snippet());
                    merged.put(o);
                } catch (Exception ignored) { }
            }
            JSONArray existing = readPreviews(prefix);
            for (int i = 0; i < existing.length() && merged.length() < MAX_STORED_PREVIEWS; i++) {
                JSONObject prev = existing.optJSONObject(i);
                if (prev != null) merged.put(prev);
            }
            edit.putString(prefix+"previews", merged.toString());
        }
    }

    private JSONArray readPreviews(String prefix) {
        try {
            String raw = prefs.getString(prefix+"previews", "");
            if (raw != null && !raw.isEmpty()) return new JSONArray(raw);
        } catch (Exception ignored) { }
        return new JSONArray();
    }

    String formatNotice(Provider provider, Account shown) {
        int count = Math.max(1, shown.pending());
        JSONArray list;
        synchronized (MailReminders.class) {
            list = readPreviews(provider.name() + ".");
        }
        if (list.length() == 0) {
            return provider.label + "有 " + count + " 封新邮件";
        }
        if (count == 1) {
            JSONObject item = list.optJSONObject(0);
            if (item == null) return provider.label + "有 1 封新邮件";
            String from = item.optString("from", "").trim();
            String subject = item.optString("subject", "").trim();
            String snippet = item.optString("snippet", "").trim();
            StringBuilder sb = new StringBuilder();
            sb.append(provider.label).append("新邮件");
            if (!from.isEmpty()) sb.append("｜发件人：").append(from);
            if (!subject.isEmpty()) sb.append("\n主题：").append(subject);
            if (!snippet.isEmpty()) sb.append("\n内容：").append(snippet);
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder();
        sb.append(provider.label).append("有 ").append(count).append(" 封新邮件：");
        int limit = Math.min(list.length(), 3);
        for (int i = 0; i < limit; i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;
            String from = item.optString("from", "").trim();
            String subject = item.optString("subject", "").trim();
            String snippet = item.optString("snippet", "").trim();
            sb.append("\n").append(i + 1).append(". ");
            if (!from.isEmpty()) sb.append("[").append(from).append("] ");
            if (!subject.isEmpty()) sb.append(subject);
            if (!snippet.isEmpty()) {
                if (!subject.isEmpty()) sb.append("：");
                sb.append(snippet.length() > 48 ? snippet.substring(0, 48).trim() + "…" : snippet);
            }
        }
        return sb.toString();
    }

    void check(Provider provider, boolean force) {
        Account start = account(provider);
        if (!start.enabled() || start.address().isEmpty()) return;
        String prefix = provider.name()+".";
        long now = System.currentTimeMillis();
        if (!force && !due(provider)) return;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(prefs.getString(prefix+"iv",""),Base64.NO_WRAP)));
            String password = new String(cipher.doFinal(Base64.decode(prefs.getString(prefix+"secret",""),Base64.NO_WRAP)),StandardCharsets.UTF_8);
            MailInbox.CheckResult result = MailInbox.checkWithPreviews(provider.host,start.address(),password,prefs.getLong(prefix+"validity",0),prefs.getLong(prefix+"next",0));
            synchronized (MailReminders.class) {
                Account current = account(provider);
                if (!current.enabled() || !current.revision().equals(start.revision())) return;
                SharedPreferences.Editor edit = prefs.edit();
                storeResult(edit,prefix,result,current.pending());
                edit.apply();
            }
        } catch (Exception failure) {
            synchronized (MailReminders.class) {
                Account current = account(provider);
                if (!current.enabled() || !current.revision().equals(start.revision())) return;
                String status = failure instanceof MailInbox.LoginRejected ? "登录失败，请更新授权码" : "暂时无法查信，将自动重试";
                prefs.edit().putString(prefix+"status",status).putLong(prefix+"due",now+minutes()*60_000L).apply();
            }
        }
    }

    void delivered(Provider provider, Account shown) {
        synchronized (MailReminders.class) {
            Account current = account(provider);
            if (current.revision().equals(shown.revision())) {
                int remaining = Math.max(0, current.pending() - shown.pending());
                SharedPreferences.Editor edit = prefs.edit().putInt(provider.name()+".pending", remaining);
                if (remaining == 0) edit.remove(provider.name()+".previews");
                edit.apply();
            }
        }
    }
}
