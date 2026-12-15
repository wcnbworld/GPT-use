package com.requiem.pet;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;

public final class MailReminderActivity extends Activity {
    private MailReminders mail;
    private LinearLayout content;
    private boolean working;
    private String result = "";

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        mail = new MailReminders(this);
        getWindow().setStatusBarColor(PetTheme.PAPER);
        getWindow().setNavigationBarColor(PetTheme.PAPER);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        render();
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(PetTheme.PAPER);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding,padding,padding,padding);
        scroll.addView(content);
        setContentView(scroll);
        text("邮件提醒",24);
        text("默认开启 IMAP 实时推送，来新邮件即刻提醒并展示摘要。",15);
        if (!result.isEmpty()) text(result,15);
        String freqLabel = mail.realtime() ? "实时推送（来信即提醒）" : (mail.minutes() + " 分钟轮询");
        button("检查模式 · " + freqLabel, () -> {
            int[] values = {0, 1, 5, 15, 30, 60};
            new AlertDialog.Builder(this).setTitle("邮件检查模式")
                .setItems(new String[]{"实时推送（推荐，来信即提醒）","每 1 分钟轮询","每 5 分钟轮询","每 15 分钟轮询","每 30 分钟轮询","每 60 分钟轮询"}, (dialog,index) -> {
                    if (values[index] == 0) {
                        mail.realtime(true);
                    } else {
                        mail.realtime(false);
                        mail.minutes(values[index]);
                    }
                    PetService.refreshMailWatcher();
                    render();
                }).show();
        });
        for (MailReminders.Provider provider : MailReminders.Provider.values()) addAccount(provider);
        button("返回设置",this::finish).setEnabled(true);
    }

    private void addAccount(MailReminders.Provider provider) {
        MailReminders.Account account = mail.account(provider);
        boolean connected = !account.address().isEmpty();
        text(provider.label,20);
        text(provider.host + ":993 · SSL/TLS",14);
        if (connected) {
            text(account.address(),15);
            String status = mail.status(provider);
            if (!status.isEmpty()) text(status,15);
            if (account.last() > 0) text("上次查信 " + DateFormat.getDateTimeInstance().format(new Date(account.last())),14);
            Switch enabled = new Switch(this);
            enabled.setText("新邮件气泡");
            enabled.setTextColor(0xff294735);
            enabled.setChecked(account.enabled());
            enabled.setEnabled(!working);
            enabled.setOnCheckedChangeListener((view,checked) -> { mail.enable(provider,checked); PetService.refreshMailWatcher(); });
            content.addView(enabled);
        }
        button(connected?"更新邮箱授权":"连接邮箱", () -> credentials(provider,account.address()));
        if (connected) {
            Button check = button("立即检查", () -> run(() -> {
                mail.check(provider,true);
                String status = mail.status(provider);
                return status.isEmpty()?"查信完成":status;
            }));
            check.setEnabled(!working && account.enabled());
            button("断开连接", () -> new AlertDialog.Builder(this).setMessage("断开 " + provider.label + " 并移除本机授权？")
                .setNegativeButton("取消",null).setPositiveButton("断开",(dialog,which) -> {
                    mail.disconnect(provider);
                    PetService.refreshMailWatcher();
                    result = "邮箱已断开";
                    render();
                }).show());
        }
    }

    private void credentials(MailReminders.Provider provider, String address) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        fields.setPadding(padding,0,padding,0);
        EditText email = field("邮箱地址",InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setText(address);
        EditText password = field(provider == MailReminders.Provider.GMAIL ? "Google 应用专用密码" : "搜狐客户端授权码",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(email);
        fields.addView(password);
        new AlertDialog.Builder(this).setTitle("连接" + provider.label).setView(fields).setNegativeButton("取消",null)
            .setPositiveButton("连接并测试",(dialog,which) -> {
                String login = email.getText().toString().trim();
                String secret = password.getText().toString().trim();
                password.setText("");
                String value = provider == MailReminders.Provider.GMAIL ? secret.replace(" ","") : secret;
                run(() -> { mail.connect(provider,login,value); PetService.refreshMailWatcher(); return provider.label + "已连接（已开启实时推送）"; });
            }).show();
    }

    private interface Task { String run() throws Exception; }
    private void run(Task task) {
        working = true;
        result = "正在连接邮箱…";
        render();
        MailReminders.IO.execute(() -> {
            String message;
            try { message = task.run(); }
            catch (MailInbox.LoginRejected e) { message = "邮箱拒绝登录，请确认已开启 IMAP 并使用专用密码"; }
            catch (IllegalArgumentException e) { message = "请检查邮箱地址和专用密码格式"; }
            catch (Exception e) { message = "邮箱连接失败，请检查网络和邮箱授权"; }
            final String response = message;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                working = false;
                result = response;
                render();
            });
        });
    }

    private EditText field(String hint, int type) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(type);
        field.setHint(hint);
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return field;
    }

    private void text(String label, int size) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(0xff294735);
        view.setPadding(0,10,0,10);
        content.addView(view);
    }

    private Button button(String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(0xff315c40);
        button.setAllCaps(false);
        button.setEnabled(!working);
        button.setOnClickListener(view -> action.run());
        content.addView(button,new LinearLayout.LayoutParams(-1,-2));
        return button;
    }
}
