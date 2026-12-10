package org.telegram.messenger;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

public class MessageReminder {

    public static final String ACTION_REMIND = "org.telegram.messenger.ACTION_MESSAGE_REMIND";
    private static final String PREFS = "msg_reminders";

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void schedule(Context context, int account, long dialogId, int messageId, String text, long time) {
        try {
            final JSONArray list = new JSONArray(prefs(context).getString("list", "[]"));
            final JSONObject object = new JSONObject();
            object.put("a", account);
            object.put("d", dialogId);
            object.put("m", messageId);
            object.put("t", time);
            object.put("x", text == null ? "" : text);
            list.put(object);
            prefs(context).edit().putString("list", list.toString()).apply();
            setAlarm(context, account, dialogId, messageId, object.getString("x"), time);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void setAlarm(Context context, int account, long dialogId, int messageId, String text, long time) {
        final AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        final Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REMIND);
        intent.putExtra("account", account);
        intent.putExtra("dialog", dialogId);
        intent.putExtra("message", messageId);
        intent.putExtra("text", text);
        final PendingIntent pendingIntent = PendingIntent.getBroadcast(context, requestCode(dialogId, messageId), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pendingIntent);
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, time, pendingIntent);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int requestCode(long dialogId, int messageId) {
        return (int) (Math.abs(dialogId) ^ (messageId * 31));
    }

    static void removeFired(Context context, int account, long dialogId, int messageId) {
        try {
            final JSONArray list = new JSONArray(prefs(context).getString("list", "[]"));
            final JSONArray kept = new JSONArray();
            for (int i = 0; i < list.length(); i++) {
                final JSONObject object = list.getJSONObject(i);
                final boolean same = object.optInt("a") == account && object.optLong("d") == dialogId && object.optInt("m") == messageId;
                if (!same) {
                    kept.put(object);
                }
            }
            prefs(context).edit().putString("list", kept.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
