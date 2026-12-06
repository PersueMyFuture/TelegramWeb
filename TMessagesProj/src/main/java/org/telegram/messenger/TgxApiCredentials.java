package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

/**
 * Fork feature: lets the user override the login api_id / api_hash from the login page.
 * Values are stored in "mainconfig" and applied to BuildVars before the network stack starts.
 */
public class TgxApiCredentials {

    private static final String PREFS = "mainconfig";
    private static final String KEY_ID = "tgx_api_id";
    private static final String KEY_HASH = "tgx_api_hash";

    private static final int DEFAULT_ID = 4;
    private static final String DEFAULT_HASH = "014b35b6184100b085b0d0572f9b5103";

    public static void apply(Context context) {
        try {
            Context ctx = context != null ? context : ApplicationLoader.applicationContext;
            if (ctx == null) {
                return;
            }
            SharedPreferences preferences = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            int id = preferences.getInt(KEY_ID, 0);
            String hash = preferences.getString(KEY_HASH, null);
            if (id > 0 && isHashValid(hash)) {
                BuildVars.APP_ID = id;
                BuildVars.APP_HASH = hash;
                FileLog.d("tgx api credentials applied id=" + id);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static int getApiId(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ID, BuildVars.APP_ID);
    }

    public static String getApiHash(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HASH, BuildVars.APP_HASH);
    }

    public static boolean isHashValid(String hash) {
        if (hash == null || hash.length() != 32) {
            return false;
        }
        for (int i = 0; i < hash.length(); i++) {
            char c = hash.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    private static void save(Context context, int id, String hash) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (id <= 0 || !isHashValid(hash)) {
            editor.remove(KEY_ID).remove(KEY_HASH);
            BuildVars.APP_ID = DEFAULT_ID;
            BuildVars.APP_HASH = DEFAULT_HASH;
        } else {
            editor.putInt(KEY_ID, id).putString(KEY_HASH, hash);
            BuildVars.APP_ID = id;
            BuildVars.APP_HASH = hash;
        }
        FileLog.d("tgx api credentials saved id=" + id + " valid=" + (id > 0 && isHashValid(hash)));
        editor.commit();
    }

    public static void restartApp(Context context) {
        try {
            Intent intent = new Intent(context, LaunchActivity.class);
            intent.setAction(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            android.app.PendingIntent pendingIntent = android.app.PendingIntent.getActivity(context, 0, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
            pendingIntent.send();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        System.exit(0);
    }

    public static void showDialog(BaseFragment fragment) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        final int padding = AndroidUtilities.dp(20);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padding, AndroidUtilities.dp(4), padding, 0);

        final EditText idInput = new EditText(activity);
        idInput.setHint(LocaleController.getString(R.string.LoginApiId));
        idInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        idInput.setTextSize(16);
        idInput.setTypeface(Typeface.MONOSPACE);
        idInput.setText(String.valueOf(getApiId(activity)));
        container.addView(idInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText hashInput = new EditText(activity);
        hashInput.setHint(LocaleController.getString(R.string.LoginApiHash));
        hashInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        hashInput.setTextSize(16);
        hashInput.setTypeface(Typeface.MONOSPACE);
        hashInput.setText(getApiHash(activity));
        LinearLayout.LayoutParams hashParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hashParams.topMargin = AndroidUtilities.dp(8);
        container.addView(hashInput, hashParams);

        final TextView referenceView = new TextView(activity);
        referenceView.setText(LocaleController.getString(R.string.LoginApiReference));
        referenceView.setTextSize(14);
        referenceView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        referenceView.setGravity(Gravity.CENTER_HORIZONTAL);
        referenceView.setPadding(0, AndroidUtilities.dp(14), 0, 0);
        referenceView.setOnClickListener(v -> Browser.openUrl(activity, "https://deepwiki.com/thedemons/opentele/2.4-api-system#1"));
        container.addView(referenceView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.LoginApiCredentials));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            int id;
            try {
                id = Integer.parseInt(idInput.getText().toString().trim());
            } catch (Exception e) {
                id = 0;
            }
            String hash = hashInput.getText().toString().trim().toLowerCase();
            if (id <= 0 || !isHashValid(hash)) {
                Toast.makeText(activity, LocaleController.getString(R.string.LoginApiCredentialsInvalid), Toast.LENGTH_LONG).show();
                return;
            }
            save(activity, id, hash);
            Toast.makeText(activity, LocaleController.getString(R.string.LoginApiCredentialsRestart), Toast.LENGTH_LONG).show();
            restartApp(activity);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setNeutralButton(LocaleController.getString(R.string.Reset), (dialog, which) -> {
            save(activity, 0, null);
            Toast.makeText(activity, LocaleController.getString(R.string.LoginApiCredentialsRestart), Toast.LENGTH_LONG).show();
            restartApp(activity);
        });
        builder.show();
    }
}
