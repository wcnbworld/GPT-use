package com.requiem.pet;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.widget.RemoteViews;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * Dedicated 4x6 full-page home screen widget so the pet can occupy a single
 * standalone desktop page without modifying the user's static wallpaper on other pages.
 */
public final class PetFullWidgetProvider extends AppWidgetProvider {
    private static final String REFRESH = "com.requiem.pet.REFRESH_FULL_WIDGET";
    private static final String ACTION_PAT = "com.requiem.pet.FULL_WIDGET_PAT";
    private static final String ACTION_POSE = "com.requiem.pet.FULL_WIDGET_POSE";
    private static final String PREF_POSE_INDEX = "fullWidgetPoseIndex";
    private static final String PREF_CUSTOM_MSG = "fullWidgetCustomMsg";
    private static final String PREF_CUSTOM_MSG_AT = "fullWidgetCustomMsgAt";
    private static final long CUSTOM_MSG_TTL_MS = 20_000L;

    private static final String[] PAT_REPLIES = new String[]{
            "嘿嘿，摸头好舒服呀～",
            "被你摸头啦，今天也会乖乖陪着你！",
            "嗯嗯，再多陪我待一会儿嘛～",
            "收到摸头能量，精神满满！"
    };

    private static final ExecutorService worker = Executors.newSingleThreadExecutor();

    private static ComponentName component(Context c) {
        return new ComponentName(c, PetFullWidgetProvider.class);
    }

    static boolean hasWidgets(Context c) {
        try {
            return AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)).length > 0;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static void refresh(Context c) {
        try {
            if (hasWidgets(c)) {
                c.sendBroadcast(new Intent(c, PetFullWidgetProvider.class).setAction(REFRESH));
            }
        } catch (RuntimeException ignored) {}
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent == null ? "" : intent.getAction();
        if (REFRESH.equals(action)) {
            updateAsync(c, AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)), null);
        } else if (ACTION_PAT.equals(action)) {
            updateAsync(c, AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)), "pat");
        } else if (ACTION_POSE.equals(action)) {
            updateAsync(c, AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)), "pose");
        } else {
            super.onReceive(c, intent);
        }
    }

    @Override
    public void onDisabled(Context c) {
        WidgetThemeReceiver.schedule(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        updateAsync(c, ids, null);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager manager, int id, Bundle options) {
        updateAsync(c, new int[]{id}, null);
    }

    private void updateAsync(Context context, int[] ids, String interaction) {
        Context c = context.getApplicationContext();
        final PendingResult pending = goAsync();
        worker.execute(() -> {
            try {
                update(c, ids, interaction);
            } finally {
                if (pending != null) pending.finish();
            }
        });
    }

    private static PendingIntent openMain(Context c, int id, String page) {
        Intent intent = new Intent(c, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.parse("pet-full-widget://" + id + "/" + page))
                .putExtra("widgetPage", WidgetModel.page(page));
        return PendingIntent.getActivity(c, 5000 + id, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openChat(Context c, int id) {
        Intent intent = new Intent(c, ChatShortcutActivity.class)
                .setAction("com.requiem.pet.action.OPEN_FLOATING_CHAT")
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 6000 + id, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent broadcastAction(Context c, int reqCode, String action) {
        Intent intent = new Intent(c, PetFullWidgetProvider.class).setAction(action);
        return PendingIntent.getBroadcast(c, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void update(Context c, int[] ids, String interaction) {
        if (ids == null || ids.length == 0) return;
        SharedPreferences prefs = c.getSharedPreferences("requiem", Context.MODE_PRIVATE);
        String pack = Appearance.normalize(prefs.getString("appearance", "q"));
        boolean day = WidgetTheme.day(System.currentTimeMillis(), java.time.ZoneId.systemDefault());

        FrameStore store = new FrameStore(c);
        JSONObject counts = store.counts(pack);
        List<String> availableActions = collectActions(counts);

        int poseIdx = prefs.getInt(PREF_POSE_INDEX, 0);
        String targetAction = "idle";
        long now = System.currentTimeMillis();

        if ("pat".equals(interaction)) {
            targetAction = findPreferredAction(availableActions, new String[]{"pat", "headpat", "happy", "wave", "idle"});
            int msgIdx = (int) (Math.abs(now / 1000L) % PAT_REPLIES.length);
            prefs.edit()
                    .putString(PREF_CUSTOM_MSG, PAT_REPLIES[msgIdx])
                    .putLong(PREF_CUSTOM_MSG_AT, now)
                    .apply();
        } else if ("pose".equals(interaction) && !availableActions.isEmpty()) {
            poseIdx = (poseIdx + 1) % availableActions.size();
            targetAction = availableActions.get(poseIdx);
            prefs.edit()
                    .putInt(PREF_POSE_INDEX, poseIdx)
                    .putString(PREF_CUSTOM_MSG, "换个姿势陪着你～（当前：" + labelForAction(targetAction) + "）")
                    .putLong(PREF_CUSTOM_MSG_AT, now)
                    .apply();
        } else if (!availableActions.isEmpty()) {
            if (poseIdx < 0 || poseIdx >= availableActions.size()) poseIdx = 0;
            targetAction = availableActions.get(poseIdx);
        }

        String message = WidgetMessage.latest(c.getSharedPreferences("ai-history", Context.MODE_PRIVATE).getString("messages", "[]"));
        long customAt = prefs.getLong(PREF_CUSTOM_MSG_AT, 0L);
        if (customAt > 0L && now >= customAt && (now - customAt) < CUSTOM_MSG_TTL_MS) {
            String custom = prefs.getString(PREF_CUSTOM_MSG, "");
            if (custom != null && !custom.trim().isEmpty()) {
                message = custom;
            }
        }

        Bitmap image = null;
        try {
            image = renderAction(store, pack, counts, targetAction);
        } catch (RuntimeException | OutOfMemoryError ignored) {
            image = null;
        }

        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(c);
            int inkColor = c.getResources().getColor(day ? R.color.widget_day_ink : R.color.widget_night_ink, null);
            int btnInk = c.getResources().getColor(day ? R.color.widget_day_button_ink : R.color.widget_night_button_ink, null);
            int btnBg = day ? R.drawable.widget_button : R.drawable.widget_button_night;

            for (int id : ids) {
                RemoteViews view = new RemoteViews(c.getPackageName(), R.layout.pet_full_widget);
                view.setImageViewResource(R.id.full_widget_scene, day ? R.drawable.widget_day_scene : R.drawable.widget_night_scene);
                view.setInt(R.id.full_widget_message, "setBackgroundResource", day ? R.drawable.widget_speech : R.drawable.widget_speech_night);
                view.setTextColor(R.id.full_widget_message, inkColor);
                view.setTextViewText(R.id.full_widget_message, message);

                for (int btnId : new int[]{R.id.full_widget_pat, R.id.full_widget_pose, R.id.full_widget_chat, R.id.full_widget_home,R.id.full_widget_api_scheme}) {
                    view.setInt(btnId, "setBackgroundResource", btnBg);
                    view.setTextColor(btnId, btnInk);
                }

                if (image != null) {
                    view.setImageViewBitmap(R.id.full_widget_pet, image);
                } else {
                    view.setImageViewResource(R.id.full_widget_pet, R.drawable.app_icon_wink);
                }

                view.setOnClickPendingIntent(R.id.full_widget_pet, openMain(c, id, "home"));
                view.setOnClickPendingIntent(R.id.full_widget_message, openMain(c, id, "home"));
                view.setOnClickPendingIntent(R.id.full_widget_pat, broadcastAction(c, 7001, ACTION_PAT));
                view.setOnClickPendingIntent(R.id.full_widget_pose, broadcastAction(c, 7002, ACTION_POSE));
                view.setOnClickPendingIntent(R.id.full_widget_chat, openChat(c, id));
                view.setOnClickPendingIntent(R.id.full_widget_home, openMain(c, id, "home"));
                ApiSchemeReceiver.bind(c,view,R.id.full_widget_api_scheme);
                manager.updateAppWidget(id, view);
            }
        } catch (RuntimeException ignored) {
        } finally {
            if (image != null) image.recycle();
            WidgetThemeReceiver.schedule(c);
        }
    }

    private static List<String> collectActions(JSONObject counts) {
        List<String> list = new ArrayList<>();
        if (counts == null) return list;
        if (counts.optInt("idle") > 0) list.add("idle");
        Iterator<String> keys = counts.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if ("idle".equals(k) || k.startsWith("edge") || k.startsWith("peek")) continue;
            if (counts.optInt(k) > 0) list.add(k);
        }
        return list;
    }

    private static String findPreferredAction(List<String> available, String[] preferred) {
        for (String p : preferred) {
            for (String a : available) {
                if (a.equalsIgnoreCase(p) || a.toLowerCase(java.util.Locale.ROOT).contains(p)) {
                    return a;
                }
            }
        }
        return available.isEmpty() ? "idle" : available.get(0);
    }

    private static String labelForAction(String action) {
        if ("idle".equals(action)) return "待机";
        if ("wave".equals(action)) return "挥手";
        if ("pat".equals(action)) return "摸头";
        if ("eat".equals(action)) return "吃饭";
        if ("talk".equals(action) || "speak".equals(action)) return "说话";
        if ("walk_left".equals(action) || "walk_right".equals(action)) return "散步";
        return action;
    }

    private static Bitmap renderAction(FrameStore store, String pack, JSONObject counts, String preferredAction) {
        List<String> candidates = new ArrayList<>();
        if (preferredAction != null && counts.optInt(preferredAction) > 0) candidates.add(preferredAction);
        if (counts.optInt("idle") > 0 && !candidates.contains("idle")) candidates.add("idle");
        String fallback = FrameFallback.choose(counts, "idle");
        if (!fallback.isEmpty() && !candidates.contains(fallback)) candidates.add(fallback);

        for (String action : candidates) {
            int total = counts.optInt(action);
            int[] indices = "idle".equals(action)
                    ? WidgetModel.previewIndices(total)
                    : new int[]{Math.min(Math.max(0, total / 3), Math.max(0, total - 1)), 0};
            for (int index : indices) {
                try {
                    String data = store.previewFrame(pack, action, index);
                    int comma = data.indexOf(',');
                    if (comma < 0) continue;
                    byte[] png = Base64.decode(data.substring(comma + 1), Base64.DEFAULT);
                    Bitmap image = BitmapFactory.decodeByteArray(png, 0, png.length);
                    if (image == null) continue;
                    int[] pixels = new int[image.getWidth() * image.getHeight()];
                    image.getPixels(pixels, 0, image.getWidth(), 0, 0, image.getWidth(), image.getHeight());
                    int[] body = SpriteBounds.occupied(image.getWidth(), image.getHeight(), pixels);
                    if (body == null) {
                        image.recycle();
                        continue;
                    }
                    Bitmap trimmed = Bitmap.createBitmap(image, body[0], body[1], body[2] - body[0], body[3] - body[1]);
                    if (trimmed != image) image.recycle();
                    return trimmed;
                } catch (RuntimeException | OutOfMemoryError ignored) {}
            }
        }
        return null;
    }
}
