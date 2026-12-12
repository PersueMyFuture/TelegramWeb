package org.telegram.messenger;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;

public class MessageReminder {

    public static final String ACTION_REMIND = "org.telegram.messenger.ACTION_MESSAGE_REMIND";
    private static final String PREFS = "msg_reminders";
    private static HashMap<String, Long> cache;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(long dialogId, int messageId) {
        return dialogId + ":" + messageId;
    }

    public static JSONArray getList() {
        Context context = ApplicationLoader.applicationContext;
        try {
            return new JSONArray(prefs(context).getString("list", "[]"));
        } catch (Exception e) {
            FileLog.e(e);
            return new JSONArray();
        }
    }


    public static int countAll() {
        return getList().length();
    }

    public static int countForDialog(long dialogId) {
        final org.json.JSONArray list = getList();
        int count = 0;
        for (int i = 0; i < list.length(); i++) {
            if (list.optJSONObject(i) != null && list.optJSONObject(i).optLong("d") == dialogId) {
                count++;
            }
        }
        return count;
    }

    public static long getReminderTime(long dialogId, int messageId) {
        if (cache == null) {
            rebuildCache();
        }
        final Long value = cache.get(key(dialogId, messageId));
        return value == null ? 0 : value;
    }

    private static void rebuildCache() {
        final HashMap<String, Long> map = new HashMap<>();
        try {
            final JSONArray list = getList();
            for (int i = 0; i < list.length(); i++) {
                final JSONObject object = list.getJSONObject(i);
                map.put(key(object.optLong("d"), object.optInt("m")), object.optLong("t"));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        cache = map;
    }

    public static void schedule(Context context, int account, long dialogId, int messageId, String text, long time) {
        try {
            final JSONArray list = new JSONArray(prefs(context).getString("list", "[]"));
            final JSONArray kept = new JSONArray();
            for (int i = 0; i < list.length(); i++) {
                final JSONObject object = list.getJSONObject(i);
                if (!(object.optLong("d") == dialogId && object.optInt("m") == messageId)) {
                    kept.put(object);
                }
            }
            final JSONObject object = new JSONObject();
            object.put("a", account);
            object.put("d", dialogId);
            object.put("m", messageId);
            object.put("t", time);
            object.put("x", text == null ? "" : text);
            kept.put(object);
            prefs(context).edit().putString("list", kept.toString()).apply();
            setAlarm(context, account, dialogId, messageId, object.getString("x"), time);
            rebuildCache();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static PendingIntent buildPendingIntent(Context context, int account, long dialogId, int messageId, String text, int flags) {
        final Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REMIND);
        intent.putExtra("account", account);
        intent.putExtra("dialog", dialogId);
        intent.putExtra("message", messageId);
        intent.putExtra("text", text);
        return PendingIntent.getBroadcast(context, requestCode(dialogId, messageId), intent,
                flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void setAlarm(Context context, int account, long dialogId, int messageId, String text, long time) {
        final AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        final PendingIntent pendingIntent = buildPendingIntent(context, account, dialogId, messageId, text,
                PendingIntent.FLAG_UPDATE_CURRENT);
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                exact = alarmManager.canScheduleExactAlarms();
            } catch (Throwable ignore) {
            }
        }
        try {
            if (exact && Build.VERSION.SDK_INT >= 23) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pendingIntent);
            } else if (Build.VERSION.SDK_INT >= 23) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pendingIntent);
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, time, pendingIntent);
            }
        } catch (Throwable e) {
            FileLog.e(e);
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pendingIntent);
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, time, pendingIntent);
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private static int requestCode(long dialogId, int messageId) {
        return (int) (Math.abs(dialogId) ^ (messageId * 31));
    }

    public static void cancel(Context context, long dialogId, int messageId) {
        try {
            final AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null) {
                final PendingIntent pendingIntent = buildPendingIntent(context, 0, dialogId, messageId, "",
                        PendingIntent.FLAG_UPDATE_CURRENT);
                alarmManager.cancel(pendingIntent);
                pendingIntent.cancel();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        removeFired(context, -1, dialogId, messageId);
    }

    static void removeFired(Context context, int account, long dialogId, int messageId) {
        try {
            final JSONArray list = new JSONArray(prefs(context).getString("list", "[]"));
            final JSONArray kept = new JSONArray();
            for (int i = 0; i < list.length(); i++) {
                final JSONObject object = list.getJSONObject(i);
                final boolean same = object.optLong("d") == dialogId && object.optInt("m") == messageId
                        && (account < 0 || object.optInt("a") == account);
                if (!same) {
                    kept.put(object);
                }
            }
            prefs(context).edit().putString("list", kept.toString()).apply();
            cache = null;
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
