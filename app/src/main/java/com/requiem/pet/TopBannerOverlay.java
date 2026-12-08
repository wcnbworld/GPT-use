package com.requiem.pet;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Reliable top heads-up banner rendered via TYPE_APPLICATION_OVERLAY so OEM ROMs
 * (such as HyperOS/MIUI) cannot immediately retract proactive/news banners.
 */
final class TopBannerOverlay {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WindowManager activeWm;
    private static FrameLayout activeRoot;
    private static int activeToken = 0;
    private static Runnable pendingDismiss;

    private TopBannerOverlay() { }

    static boolean canShow(Context context) {
        if (context == null) return false;
        Context app = context.getApplicationContext();
        if (!Settings.canDrawOverlays(app)) return false;
        try {
            PowerManager pm = app.getSystemService(PowerManager.class);
            KeyguardManager km = app.getSystemService(KeyguardManager.class);
            if (pm != null && !pm.isInteractive()) return false;
            if (km != null && km.isKeyguardLocked()) return false;
        } catch (Exception ignored) { }
        return true;
    }

    static boolean show(Context context, String title, String body, long durationMs) {
        if (!canShow(context) || body == null || body.trim().isEmpty()) return false;
        final Context app = context.getApplicationContext();
        final String safeTitle = (title == null || title.trim().isEmpty()) ? "桌宠提醒" : title.trim();
        final String safeBody = body.trim();
        final long holdMs = Math.max(4500L, Math.min(10000L, durationMs));
        MAIN.post(() -> showOnMain(app, safeTitle, safeBody, holdMs));
        return true;
    }

    static void dismiss() {
        MAIN.post(() -> removeNow(++activeToken));
    }

    private static void showOnMain(Context app, String title, String body, long holdMs) {
        if (!canShow(app)) return;
        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;

        final int token = ++activeToken;
        removeNow(token);

        FrameLayout root = new FrameLayout(app);
        int hPad = dp(app, 12);
        root.setPadding(hPad, dp(app, 4), hPad, dp(app, 8));
        root.setClipToPadding(false);

        LinearLayout card = new LinearLayout(app);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(app, 14), dp(app, 12), dp(app, 12), dp(app, 12));
        card.setElevation(dp(app, 8));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(PetTheme.SURFACE);
        cardBg.setCornerRadius(dp(app, 18));
        cardBg.setStroke(dp(app, 1), PetTheme.LINE);
        card.setBackground(cardBg);

        FrameLayout iconWrap = new FrameLayout(app);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.OVAL);
        iconBg.setColor(PetTheme.SOFT);
        iconWrap.setBackground(iconBg);
        int iconBox = dp(app, 38);
        LinearLayout.LayoutParams iconWrapLp = new LinearLayout.LayoutParams(iconBox, iconBox);
        iconWrapLp.rightMargin = dp(app, 11);

        ImageView icon = new ImageView(app);
        icon.setImageResource(R.drawable.ic_pet);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconPad = dp(app, 7);
        icon.setPadding(iconPad, iconPad, iconPad, iconPad);
        iconWrap.addView(icon, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(iconWrap, iconWrapLp);

        LinearLayout textCol = new LinearLayout(app);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textColLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        LinearLayout headerRow = new LinearLayout(app);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(app);
        titleView.setText(title);
        titleView.setTextColor(PetTheme.ACCENT);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = new TextView(app);
        closeBtn.setText("×");
        closeBtn.setTextColor(PetTheme.HINT);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(dp(app, 8), 0, dp(app, 2), 0);
        closeBtn.setOnClickListener(v -> dismissAnimated(token));
        headerRow.addView(closeBtn, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        textCol.addView(headerRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView bodyView = new TextView(app);
        bodyView.setText(body);
        bodyView.setTextColor(PetTheme.INK);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        bodyView.setLineSpacing(dp(app, 2), 1f);
        bodyView.setMaxLines(5);
        bodyView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(app, 3);
        textCol.addView(bodyView, bodyLp);

        card.addView(textCol, textColLp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        root.addView(card, cardLp);

        final int swipeThreshold = dp(app, 26);
        final int tapSlop = dp(app, 12);
        card.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private long downAt;
            private boolean swiped;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (token != activeToken) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        cancelPendingDismiss();
                        downX = e.getRawX();
                        downY = e.getRawY();
                        downAt = System.currentTimeMillis();
                        swiped = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = e.getRawY() - downY;
                        if (dy < 0f) {
                            card.setTranslationY(dy * 0.85f);
                            if (dy < -swipeThreshold && !swiped) {
                                swiped = true;
                                dismissAnimated(token);
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!swiped) {
                            float moveY = Math.abs(e.getRawY() - downY);
                            float moveX = Math.abs(e.getRawX() - downX);
                            if (moveY < tapSlop && moveX < tapSlop && (System.currentTimeMillis() - downAt) < 450L) {
                                dismissAnimated(token);
                                try {
                                    Intent open = new Intent(app, MainActivity.class)
                                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                                    app.startActivity(open);
                                } catch (RuntimeException ignored) { }
                            } else {
                                card.animate().translationY(0f).setDuration(150L).start();
                                scheduleDismiss(token, 3500L);
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (!swiped) {
                            card.animate().translationY(0f).setDuration(150L).start();
                            scheduleDismiss(token, 3500L);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = statusBarHeight(app) + dp(app, 6);

        try {
            card.setTranslationY(-dp(app, 96));
            card.setAlpha(0f);
            wm.addView(root, lp);
            activeWm = wm;
            activeRoot = root;
            card.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(240L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
            scheduleDismiss(token, holdMs);
        } catch (RuntimeException failed) {
            removeNow(token);
        }
    }

    private static void scheduleDismiss(int token, long delayMs) {
        cancelPendingDismiss();
        pendingDismiss = () -> dismissAnimated(token);
        MAIN.postDelayed(pendingDismiss, delayMs);
    }

    private static void cancelPendingDismiss() {
        if (pendingDismiss != null) {
            MAIN.removeCallbacks(pendingDismiss);
            pendingDismiss = null;
        }
    }

    private static void dismissAnimated(int token) {
        if (token != activeToken) return;
        cancelPendingDismiss();
        FrameLayout root = activeRoot;
        if (root == null) return;
        View card = root.getChildCount() > 0 ? root.getChildAt(0) : root;
        card.animate().cancel();
        card.animate()
            .translationY(-dp(root.getContext(), 96))
            .alpha(0f)
            .setDuration(200L)
            .setInterpolator(new AccelerateInterpolator())
            .withEndAction(() -> removeNow(token))
            .start();
    }

    private static void removeNow(int token) {
        cancelPendingDismiss();
        FrameLayout root = activeRoot;
        WindowManager wm = activeWm;
        if (token != activeToken && root != null) {
            // Only remove if called for the active token or during replacement.
            return;
        }
        activeRoot = null;
        activeWm = null;
        if (root != null && wm != null) {
            try { wm.removeViewImmediate(root); } catch (RuntimeException ignored) { }
        }
    }

    private static int statusBarHeight(Context context) {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) {
            int h = context.getResources().getDimensionPixelSize(id);
            if (h > 0) return h;
        }
        return dp(context, 32);
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
