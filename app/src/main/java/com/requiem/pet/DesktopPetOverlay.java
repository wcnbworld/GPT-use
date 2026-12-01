package com.requiem.pet;

import android.app.KeyguardManager;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;

/** Owned by the existing accessibility service; no wallpaper or page detection involved. */
final class DesktopPetOverlay {
    private final PhoneControlService service;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WindowManager windows;
    private DesktopPetView view;
    private boolean attached, closed, receiverRegistered, recentWindow;
    private volatile String status = "等待返回桌面";
    private final Runnable check = this::checkVisibility;
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refresh(); }
    };

    DesktopPetOverlay(PhoneControlService service) {
        this.service = service;
        windows = service.getSystemService(WindowManager.class);
    }
    void start() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) service.registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        else service.registerReceiver(screen, filter);
        receiverRegistered = true;
        refresh();
    }
    String status() { return status; }
    void refresh() { if (!closed) { handler.removeCallbacks(check); handler.post(check); } }
    void windowChanged(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (DesktopPetVisibility.recents(event.getClassName())) recentWindow = true;
            else if (event.getClassName() != null && event.getClassName().toString().contains("Launcher")) recentWindow = false;
        }
        refresh();
    }
    void gaze(float screenX, float screenY) {
        if (attached && view != null) view.gaze(screenX, screenY);
    }
    private void checkVisibility() {
        if (closed) return;
        boolean enabled = service.getSharedPreferences("requiem", Context.MODE_PRIVATE).getBoolean("desktopLargePet", false);
        PowerManager power = service.getSystemService(PowerManager.class);
        KeyguardManager keyguard = service.getSystemService(KeyguardManager.class);
        boolean interactive = power != null && power.isInteractive();
        boolean locked = keyguard == null || keyguard.isKeyguardLocked();
        boolean home = false;
        AccessibilityNodeInfo root = null;
        AccessibilityWindowInfo window = null;
        if (enabled && interactive && !locked && !MainActivity.isForeground()) {
            try {
                root = service.getRootInActiveWindow();
                if (root != null && root.getPackageName() != null && service.isLauncherPackage(root.getPackageName().toString())) {
                    window = root.getWindow();
                    home = window != null && window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION
                            && window.isFocused() && root.isVisibleToUser()
                            && !DesktopPetVisibility.recents(window.getTitle());
                }
            } catch (RuntimeException unavailable) { home = false; }
            finally {
                if (window != null) window.recycle();
                if (root != null) root.recycle();
            }
        }
        if (DesktopPetVisibility.show(enabled, interactive, locked, MainActivity.isForeground(), home, recentWindow)) show();
        else {
            hide();
            status = !enabled ? "已关闭" : locked || !interactive ? "锁屏时隐藏" : "等待返回桌面";
        }
        if (!enabled && view != null) { view.release(); view = null; }
        // Only a root identity read, no descendant scan; compensates for missed window events.
        if (enabled && interactive) handler.postDelayed(check, 750L);
    }
    private void show() {
        if (view == null) view = new DesktopPetView(service);
        if (!view.ready()) { status = "形象加载失败，请关闭后重试"; return; }
        view.scale(service.getSharedPreferences("requiem", Context.MODE_PRIVATE).getInt("desktopLargePetSize", 100));
        if (!attached) {
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.setTitle("桌宠透明大形象");
            if (Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            try { windows.addView(view, params); attached = true; }
            catch (RuntimeException failure) { status = "系统未允许显示，请重新开启手机操作权限"; return; }
        }
        status = "桌面显示中 · 点击追视 · 操作穿透";
    }
    private void hide() {
        if (!attached || view == null) return;
        try { windows.removeViewImmediate(view); } catch (RuntimeException ignored) { }
        attached = false;
        view.resetGaze();
    }
    void close() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        hide();
        if (view != null) { view.release(); view = null; }
        if (receiverRegistered) { service.unregisterReceiver(screen); receiverRegistered = false; }
    }
}
